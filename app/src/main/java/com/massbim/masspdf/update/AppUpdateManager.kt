package com.massbim.masspdf.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.massbim.masspdf.BuildConfig
import com.massbim.masspdf.R
import com.massbim.masspdf.data.prefs.CachedUpdateData
import com.massbim.masspdf.data.prefs.PendingUpdateData
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import com.squareup.moshi.Moshi
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

data class AvailableUpdateInfo(
    val versionTag: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val sha256Digest: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AvailableUpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data object Throttled : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class ApkValidationResult {
    data class Valid(val file: File) : ApkValidationResult()
    data class Invalid(val message: String) : ApkValidationResult()
}

class AppUpdateManager(
    private val context: Context,
    private val prefs: UserPreferencesRepository,
    private val okHttp: OkHttpClient = defaultOkHttpClient(),
    private val api: GitHubUpdateApi = defaultGitHubApi(okHttp),
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
    private val githubLatestWebUrl: String = GITHUB_LATEST_WEB_URL,
    private val githubReleaseDownloadBase: String = GITHUB_RELEASE_DOWNLOAD_BASE,
    private val rawChangelogBaseUrl: String = RAW_CHANGELOG_BASE_URL,
    allowUntrustedTestHosts: Boolean = false
) {

    private val verifier = ApkIntegrityVerifier(context, allowUntrustedTestHosts)

    suspend fun cleanupOldApkCaches() = withContext(dispatchers.io) {
        val internalUpdates = File(context.cacheDir, "updates")
        internalUpdates.listFiles()?.forEach { it.delete() }

        val externalUpdates = context.externalCacheDir?.let { File(it, "updates") }
        externalUpdates?.listFiles()?.forEach { it.delete() }
    }

    fun getUpdateCacheSizeBytes(): Long {
        val internal = File(context.cacheDir, "updates").listFiles()?.sumOf { it.length() } ?: 0L
        val external = context.externalCacheDir?.let { File(it, "updates") }
            ?.listFiles()?.sumOf { it.length() } ?: 0L
        return internal + external
    }

    suspend fun checkForUpdates(forceManual: Boolean): UpdateCheckResult = withContext(dispatchers.io) {
        val now = System.currentTimeMillis()
        if (!forceManual && now - prefs.getLastUpdateCheckMs() < TWELVE_HOURS_MS) {
            return@withContext UpdateCheckResult.Throttled
        }

        var cachedUpdate = prefs.getCachedUpdate()
        if (cachedUpdate != null && !isVersionNewer(cachedUpdate.versionTag, BuildConfig.VERSION_NAME)) {
            prefs.clearCachedUpdate()
            cachedUpdate = null
        }

        // Only send ETag when we actually have a cached release payload to restore on HTTP 304
        val savedEtag = if (cachedUpdate != null) prefs.getGithubEtag() else null
        var apiStatusCode: Int? = null

        try {
            val response = api.getLatestRelease(ifNoneMatch = savedEtag)
            apiStatusCode = response.code()
            val apiResult = handleApiReleaseResponse(response, cachedUpdate, savedEtag, now)
            if (apiResult != null) {
                return@withContext apiResult
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Fall through to GitHub web release fallback below
        }

        checkViaGithubWebFallback(cachedUpdate, now)?.let { return@withContext it }

        cachedUpdate?.takeIf { isVersionNewer(it.versionTag, BuildConfig.VERSION_NAME) }
            ?.toAvailableUpdateInfo()
            ?.let { return@withContext UpdateCheckResult.UpdateAvailable(it) }

        return@withContext when (apiStatusCode) {
            403, 429 -> UpdateCheckResult.Error(
                context.getString(R.string.error_update_rate_limit, apiStatusCode)
            )
            null -> UpdateCheckResult.Error(context.getString(R.string.error_update_network))
            else -> UpdateCheckResult.Error(
                context.getString(R.string.error_update_generic_code, apiStatusCode)
            )
        }
    }

    private suspend fun handleApiReleaseResponse(
        response: Response<GitHubReleaseResponse>,
        cachedUpdate: CachedUpdateData?,
        savedEtag: String?,
        now: Long
    ): UpdateCheckResult? {
        val newEtag = response.headers()["ETag"]

        if (response.code() == 304) {
            prefs.saveUpdateCheckMetadata(newEtag ?: savedEtag, now)
            val cachedInfo = cachedUpdate?.takeIf {
                isVersionNewer(it.versionTag, BuildConfig.VERSION_NAME)
            }?.toAvailableUpdateInfo()
            return cachedInfo?.let { UpdateCheckResult.UpdateAvailable(it) } ?: UpdateCheckResult.UpToDate
        }

        if (!response.isSuccessful) return null

        val release = response.body() ?: run {
            prefs.saveUpdateCheckMetadata(newEtag, now)
            return UpdateCheckResult.UpToDate
        }

        val remoteVersion = release.tagName.trim()
        if (!isVersionNewer(remoteVersion, BuildConfig.VERSION_NAME)) {
            prefs.clearCachedUpdate()
            prefs.saveUpdateCheckMetadata(newEtag, now)
            return UpdateCheckResult.UpToDate
        }

        val apkAsset = pickUniversalApkAsset(release.assets)
            ?: return UpdateCheckResult.Error(context.getString(R.string.error_update_no_apk, remoteVersion))

        if (!verifier.isAllowedUrl(apkAsset.browserDownloadUrl)) {
            return UpdateCheckResult.Error(context.getString(R.string.error_update_untrusted_url))
        }

        val shaUrl = release.assets.firstOrNull {
            it.name.equals("${apkAsset.name}.sha256", ignoreCase = true)
        }?.browserDownloadUrl
            ?: release.assets.firstOrNull {
                it.name.endsWith(".sha256", ignoreCase = true)
            }?.browserDownloadUrl
        val sha256 = normalizeSha256(apkAsset.digest) ?: fetchSha256FromUrl(shaUrl)
            ?: return UpdateCheckResult.Error(context.getString(R.string.error_update_missing_sha, remoteVersion))

        val rawNotes = if (ReleaseNotesParser.isLegacyAutoNotes(release.body)) {
            null
        } else {
            formatReleaseNotes(release.body)
        }
        val finalNotes = rawNotes
            ?: fetchChangelogNotesForTag(remoteVersion)
            ?: formatReleaseNotes(release.body)
            ?: context.getString(R.string.update_default_notes, remoteVersion)

        val info = AvailableUpdateInfo(
            versionTag = remoteVersion,
            releaseTitle = release.name?.takeIf { it.isNotBlank() } ?: "Mass PDF $remoteVersion",
            releaseNotes = finalNotes,
            apkUrl = apkAsset.browserDownloadUrl,
            apkName = apkAsset.name,
            apkSizeBytes = apkAsset.size,
            sha256Digest = sha256
        )
        prefs.saveUpdateCheckMetadata(newEtag, now, info.toCachedUpdateData())
        return UpdateCheckResult.UpdateAvailable(info)
    }

    private suspend fun checkViaGithubWebFallback(cachedUpdate: CachedUpdateData?, now: Long): UpdateCheckResult? {
        return try {
            val noRedirectClient = okHttp.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
            val req = Request.Builder()
                .url(githubLatestWebUrl)
                .header("User-Agent", USER_AGENT)
                .build()

            val remoteTag = noRedirectClient.newCall(req).execute().use { res ->
                val location = res.header("Location")
                if (res.isRedirect && !location.isNullOrBlank()) {
                    extractTagFromReleaseUrl(location)
                } else {
                    null
                }
            } ?: return null

            if (!isVersionNewer(remoteTag, BuildConfig.VERSION_NAME)) {
                prefs.clearCachedUpdate()
                prefs.saveUpdateCheckMetadata(null, now)
                return UpdateCheckResult.UpToDate
            }

            if (cachedUpdate != null && cachedUpdate.versionTag.equals(remoteTag, ignoreCase = true)) {
                prefs.saveUpdateCheckMetadata(null, now)
                return UpdateCheckResult.UpdateAvailable(cachedUpdate.toAvailableUpdateInfo())
            }

            val apkName = DEFAULT_RELEASE_APK_NAME
            val apkUrl = "$githubReleaseDownloadBase/$remoteTag/$apkName"
            val shaUrl = "$apkUrl.sha256"
            val sha256 = fetchSha256FromUrl(shaUrl) ?: return null
            val apkSize = fetchRemoteContentLength(apkUrl)
            val changelogNotes = fetchChangelogNotesForTag(remoteTag)
                ?: context.getString(R.string.update_default_notes, remoteTag)

            val info = AvailableUpdateInfo(
                versionTag = remoteTag,
                releaseTitle = "Mass PDF $remoteTag",
                releaseNotes = changelogNotes,
                apkUrl = apkUrl,
                apkName = apkName,
                apkSizeBytes = apkSize,
                sha256Digest = sha256
            )
            prefs.saveUpdateCheckMetadata(null, now, info.toCachedUpdateData())
            UpdateCheckResult.UpdateAvailable(info)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchChangelogNotesForTag(remoteTag: String): String? {
        val cleanTag = remoteTag.trim()
        val candidateUrls = buildList {
            if (isSafeReleaseTag(cleanTag)) {
                add("$rawChangelogBaseUrl/$cleanTag/CHANGELOG.md")
            }
            add("$rawChangelogBaseUrl/main/CHANGELOG.md")
        }
        return candidateUrls.firstNotNullOfOrNull { url -> fetchChangelogFromUrl(url, cleanTag) }
    }

    private fun fetchChangelogFromUrl(url: String, cleanTag: String): String? {
        if (!verifier.isAllowedUrl(url)) return null
        return try {
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            okHttp.newCall(req).execute().use { res ->
                if (!res.isSuccessful || !verifier.isAllowedResponseOrigin(res.request.url)) {
                    return null
                }
                val body = res.body ?: return null
                val markdown = readBoundedUtf8(body, 256 * 1024) ?: return null
                val section = extractChangelogSection(markdown, cleanTag)
                formatReleaseNotes(section)?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchRemoteContentLength(url: String): Long {
        if (!verifier.isAllowedUrl(url)) return 0L
        return try {
            val req = Request.Builder().head().url(url).header("User-Agent", USER_AGENT).build()
            okHttp.newCall(req).execute().use { res ->
                if (!res.isSuccessful || !verifier.isAllowedResponseOrigin(res.request.url)) return 0L
                val len = res.header("Content-Length")?.toLongOrNull() ?: 0L
                len.coerceAtLeast(0L)
            }
        } catch (_: Exception) {
            0L
        }
    }

    private fun fetchSha256FromUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank() || !verifier.isAllowedUrl(rawUrl)) return null
        return try {
            val req = Request.Builder().url(rawUrl).header("User-Agent", USER_AGENT).build()
            okHttp.newCall(req).execute().use { res ->
                if (!res.isSuccessful || !verifier.isAllowedResponseOrigin(res.request.url)) return null
                val body = res.body ?: return null
                val raw = readBoundedUtf8(body, 4096) ?: return null
                val token = raw.trim().split(Regex("\\s+")).firstOrNull()
                normalizeSha256(token)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readBoundedUtf8(body: ResponseBody, maxBytes: Int): String? {
        if (body.contentLength() > maxBytes.toLong()) return null
        val buffer = ByteArray(4096)
        val out = ByteArrayOutputStream()
        var total = 0
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    suspend fun savePendingUpdateForPermission(info: AvailableUpdateInfo) {
        prefs.savePendingUpdate(
            PendingUpdateData(
                versionTag = info.versionTag,
                apkUrl = info.apkUrl,
                apkName = info.apkName,
                sha256 = info.sha256Digest,
                releaseNotes = info.releaseNotes
            )
        )
    }

    suspend fun clearPendingUpdate() {
        prefs.clearPendingUpdate()
    }

    fun openInstallUnknownAppsSettings(): Boolean = try {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    suspend fun downloadAndValidateApk(apkUrl: String, apkName: String, expectedSha256: String?): ApkValidationResult =
        withContext(dispatchers.io) {
            ApkInstallerHelper.downloadAndValidateApk(
                context = context,
                okHttp = okHttp,
                verifier = verifier,
                apkUrl = apkUrl,
                apkName = apkName,
                expectedSha256 = expectedSha256
            )
        }

    fun validateDownloadedApk(file: File, expectedSha256: String?): ApkValidationResult =
        verifier.validateDownloadedApk(file, expectedSha256)

    fun launchApkInstaller(apkFile: File): Boolean =
        ApkInstallerHelper.launchApkInstaller(context, EXPECTED_PACKAGE_NAME, apkFile)

    private fun pickUniversalApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null
        return apkAssets.firstOrNull {
            it.name.contains("universal", ignoreCase = true) ||
                (
                    !it.name.contains("arm64", ignoreCase = true) &&
                        !it.name.contains("armeabi", ignoreCase = true) &&
                        !it.name.contains("x86", ignoreCase = true)
                    )
        } ?: apkAssets.first()
    }

    private fun AvailableUpdateInfo.toCachedUpdateData(): CachedUpdateData = CachedUpdateData(
        versionTag = versionTag,
        releaseTitle = releaseTitle,
        releaseNotes = releaseNotes,
        apkUrl = apkUrl,
        apkName = apkName,
        apkSizeBytes = apkSizeBytes,
        sha256Digest = sha256Digest
    )

    private fun CachedUpdateData.toAvailableUpdateInfo(): AvailableUpdateInfo = AvailableUpdateInfo(
        versionTag = versionTag,
        releaseTitle = releaseTitle,
        releaseNotes = releaseNotes,
        apkUrl = apkUrl,
        apkName = apkName,
        apkSizeBytes = apkSizeBytes,
        sha256Digest = sha256Digest
    )

    companion object {
        const val EXPECTED_PACKAGE_NAME = "com.massbim.masspdf"
        const val MAX_APK_SIZE_BYTES = 50L * 1024L * 1024L
        private const val TWELVE_HOURS_MS = 12L * 60L * 60L * 1000L
        private const val USER_AGENT = "MassPDF-Android"
        private const val DEFAULT_RELEASE_APK_NAME = "Mass-PDF-Terbaru.apk"
        private const val GITHUB_LATEST_WEB_URL = "https://github.com/bimofakot/mass-pdf/releases/latest"
        private const val GITHUB_RELEASE_DOWNLOAD_BASE = "https://github.com/bimofakot/mass-pdf/releases/download"
        private const val RAW_CHANGELOG_BASE_URL = "https://raw.githubusercontent.com/bimofakot/mass-pdf"

        private fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()

        private fun defaultGitHubApi(client: OkHttpClient): GitHubUpdateApi {
            val moshi = Moshi.Builder().build()
            return Retrofit.Builder()
                .baseUrl("https://api.github.com/")
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GitHubUpdateApi::class.java)
        }

        fun extractChangelogSection(changelogMarkdown: String, versionTag: String): String? =
            ReleaseNotesParser.extractChangelogSection(changelogMarkdown, versionTag)

        fun formatReleaseNotes(rawBody: String?): String? = ReleaseNotesParser.formatReleaseNotes(rawBody)

        fun isSafeReleaseTag(tag: String?): Boolean = ReleaseNotesParser.isSafeReleaseTag(tag)

        fun extractTagFromReleaseUrl(locationOrUrl: String): String? =
            ReleaseNotesParser.extractTagFromReleaseUrl(locationOrUrl)

        fun normalizeSha256(rawDigest: String?): String? = ApkIntegrityVerifier.normalizeSha256(rawDigest)

        fun isTrustedGithubHost(host: String?): Boolean = ApkIntegrityVerifier.isTrustedGithubHost(host)

        fun isTrustedGithubApkUrl(rawUrl: String): Boolean = ApkIntegrityVerifier.isTrustedGithubApkUrl(rawUrl)

        fun isVersionNewer(remoteVersion: String, currentVersion: String): Boolean =
            ReleaseNotesParser.isVersionNewer(remoteVersion, currentVersion)
    }
}

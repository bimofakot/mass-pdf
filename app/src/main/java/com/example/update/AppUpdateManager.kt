package com.example.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.files.IntentPdfImporter
import com.example.data.prefs.CachedUpdateData
import com.example.data.prefs.PendingUpdateData
import com.example.data.prefs.UserPreferencesRepository
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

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
    private val prefs: UserPreferencesRepository
) {

    private val moshi = Moshi.Builder().build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private val api: GitHubUpdateApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubUpdateApi::class.java)

    suspend fun cleanupOldApkCaches() = withContext(Dispatchers.IO) {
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

    suspend fun checkForUpdates(forceManual: Boolean): UpdateCheckResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceManual) {
            val lastCheck = prefs.getLastUpdateCheckMs()
            if (now - lastCheck < TWELVE_HOURS_MS) {
                return@withContext UpdateCheckResult.Throttled
            }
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
            val newEtag = response.headers()["ETag"]

            if (response.code() == 304) {
                prefs.saveUpdateCheckMetadata(newEtag ?: savedEtag, now)
                val cachedInfo = cachedUpdate?.takeIf {
                    isVersionNewer(it.versionTag, BuildConfig.VERSION_NAME)
                }?.toAvailableUpdateInfo()
                if (cachedInfo != null) {
                    return@withContext UpdateCheckResult.UpdateAvailable(cachedInfo)
                }
                return@withContext UpdateCheckResult.UpToDate
            }

            if (response.isSuccessful) {
                val release = response.body()
                if (release == null) {
                    prefs.saveUpdateCheckMetadata(newEtag, now)
                    return@withContext UpdateCheckResult.UpToDate
                }

                val remoteVersion = release.tagName.trim()
                if (!isVersionNewer(remoteVersion, BuildConfig.VERSION_NAME)) {
                    prefs.clearCachedUpdate()
                    prefs.saveUpdateCheckMetadata(newEtag, now)
                    return@withContext UpdateCheckResult.UpToDate
                }

                val apkAsset = pickUniversalApkAsset(release.assets)
                    ?: return@withContext UpdateCheckResult.Error(
                        "Versi baru ($remoteVersion) tersedia, namun file APK belum diunggah di rilis ini."
                    )

                if (!isTrustedGithubApkUrl(apkAsset.browserDownloadUrl)) {
                    return@withContext UpdateCheckResult.Error(
                        "Tautan unduhan pembaruan tidak berasal dari domain GitHub resmi."
                    )
                }

                val sha256 = normalizeSha256(apkAsset.digest)
                    ?: fetchSha256FromUrl(
                        release.assets.firstOrNull {
                            it.name.equals("${apkAsset.name}.sha256", ignoreCase = true)
                        }?.browserDownloadUrl
                            ?: release.assets.firstOrNull {
                                it.name.endsWith(".sha256", ignoreCase = true)
                            }?.browserDownloadUrl
                    )
                    ?: return@withContext UpdateCheckResult.Error(
                        "Rilis $remoteVersion tidak menyertakan checksum keamanan SHA-256."
                    )

                val isLegacyAutoNotes = release.body?.lineSequence()?.any { raw ->
                    val trimmed = raw.trim()
                    trimmed.startsWith("## What's Changed", ignoreCase = true) ||
                        trimmed.startsWith("### What's Changed", ignoreCase = true) ||
                        trimmed.equals("What's Changed", ignoreCase = true)
                } == true
                val rawNotes = if (isLegacyAutoNotes) null else formatReleaseNotes(release.body)
                val finalNotes = rawNotes
                    ?: fetchChangelogNotesForTag(remoteVersion)
                    ?: formatReleaseNotes(release.body)
                    ?: "Pembaruan Mass PDF $remoteVersion membawa peningkatan stabilitas, keamanan, dan performa aplikasi."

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
                return@withContext UpdateCheckResult.UpdateAvailable(info)
            }
        } catch (_: Exception) {
            // Fall through to GitHub web release fallback below
        }

        // Fallback when api.github.com returns 403/429 (unauthenticated IP rate limit) or fails
        val webFallback = checkViaGithubWebFallback(cachedUpdate, now)
        if (webFallback != null) {
            return@withContext webFallback
        }

        // Last resort: return already-discovered newer update if cached locally
        val cachedFallback = cachedUpdate?.takeIf {
            isVersionNewer(it.versionTag, BuildConfig.VERSION_NAME)
        }?.toAvailableUpdateInfo()
        if (cachedFallback != null) {
            return@withContext UpdateCheckResult.UpdateAvailable(cachedFallback)
        }

        return@withContext when (apiStatusCode) {
            403, 429 -> UpdateCheckResult.Error(
                "Batas permintaan GitHub tercapai (kode $apiStatusCode). Coba lagi beberapa menit lagi."
            )
            null -> UpdateCheckResult.Error(
                "Tidak dapat terhubung ke GitHub. Pastikan internet aktif lalu coba lagi."
            )
            else -> UpdateCheckResult.Error(
                "Belum bisa memeriksa pembaruan sekarang (kode $apiStatusCode)."
            )
        }
    }

    private suspend fun checkViaGithubWebFallback(
        cachedUpdate: CachedUpdateData?,
        now: Long
    ): UpdateCheckResult? {
        return try {
            val noRedirectClient = okHttp.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
            val req = Request.Builder()
                .url(GITHUB_LATEST_WEB_URL)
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
            val apkUrl = "$GITHUB_RELEASE_DOWNLOAD_BASE/$remoteTag/$apkName"
            val shaUrl = "$apkUrl.sha256"
            val sha256 = fetchSha256FromUrl(shaUrl) ?: return null
            val apkSize = fetchRemoteContentLength(apkUrl)
            val changelogNotes = fetchChangelogNotesForTag(remoteTag)
                ?: "Pembaruan Mass PDF $remoteTag membawa peningkatan stabilitas, keamanan, dan performa aplikasi."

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
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchChangelogNotesForTag(remoteTag: String): String? {
        val cleanTag = remoteTag.trim()
        val candidateUrls = buildList {
            if (isSafeReleaseTag(cleanTag)) {
                add("https://raw.githubusercontent.com/bimofakot/mass-pdf/$cleanTag/CHANGELOG.md")
            }
            add("https://raw.githubusercontent.com/bimofakot/mass-pdf/main/CHANGELOG.md")
        }
        for (url in candidateUrls) {
            if (!isTrustedGithubApkUrl(url)) continue
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .build()
                okHttp.newCall(req).execute().use { res ->
                    if (!res.isSuccessful || !res.request.url.isHttps) continue
                    val body = res.body ?: continue
                    val markdown = readBoundedUtf8(body, 256 * 1024) ?: continue
                    val section = extractChangelogSection(markdown, cleanTag)
                    val formatted = formatReleaseNotes(section)
                    if (!formatted.isNullOrBlank()) {
                        return formatted
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun fetchRemoteContentLength(url: String): Long {
        if (!isTrustedGithubApkUrl(url)) return 0L
        return try {
            val req = Request.Builder()
                .head()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()
            okHttp.newCall(req).execute().use { res ->
                if (!res.isSuccessful || !res.request.url.isHttps) return 0L
                val len = res.header("Content-Length")?.toLongOrNull() ?: 0L
                len.coerceAtLeast(0L)
            }
        } catch (_: Exception) {
            0L
        }
    }

    private fun fetchSha256FromUrl(rawUrl: String?): String? {
        if (rawUrl.isNullOrBlank() || !isTrustedGithubApkUrl(rawUrl)) return null
        return try {
            val req = Request.Builder()
                .url(rawUrl)
                .header("User-Agent", USER_AGENT)
                .build()
            okHttp.newCall(req).execute().use { res ->
                if (!res.isSuccessful || !res.request.url.isHttps) return null
                val body = res.body ?: return null
                val raw = readBoundedUtf8(body, 4096) ?: return null
                val token = raw.trim().split(Regex("\\s+")).firstOrNull()
                normalizeSha256(token)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readBoundedUtf8(body: okhttp3.ResponseBody, maxBytes: Int): String? {
        if (body.contentLength() > maxBytes.toLong()) return null
        val buffer = ByteArray(4096)
        val out = java.io.ByteArrayOutputStream()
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



    fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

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

    fun openInstallUnknownAppsSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun downloadAndValidateApk(
        apkUrl: String,
        apkName: String,
        expectedSha256: String?
    ): ApkValidationResult = withContext(Dispatchers.IO) {
        if (!isTrustedGithubApkUrl(apkUrl)) {
            return@withContext ApkValidationResult.Invalid(
                "Tautan unduhan tidak valid atau tidak terenkripsi."
            )
        }
        val normalizedExpected = normalizeSha256(expectedSha256)
            ?: return@withContext ApkValidationResult.Invalid(
                "Checksum keamanan SHA-256 tidak tersedia. Pemasangan dibatalkan."
            )

        val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = sanitizeApkName(apkName)
        val targetFile = IntentPdfImporter.resolveConfinedTargetFile(updateDir, safeName)
            ?: return@withContext ApkValidationResult.Invalid("Nama file pembaruan tidak valid.")
        val tempFile = IntentPdfImporter.resolveConfinedTargetFile(
            updateDir,
            ".tmp_${System.currentTimeMillis()}_$safeName"
        ) ?: return@withContext ApkValidationResult.Invalid("Nama file pembaruan tidak valid.")
        if (tempFile.exists()) tempFile.delete()
        if (targetFile.exists()) targetFile.delete()

        return@withContext try {
            val request = Request.Builder().url(apkUrl).build()
            okHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ApkValidationResult.Invalid(
                        "Gagal mengunduh file pembaruan (kode ${response.code})."
                    )
                }
                if (!response.request.url.isHttps ||
                    !isTrustedGithubHost(response.request.url.host)
                ) {
                    return@withContext ApkValidationResult.Invalid(
                        "Pengalihan unduhan ke domain tidak dikenal diblokir."
                    )
                }
                val body = response.body ?: return@withContext ApkValidationResult.Invalid(
                    "Server tidak mengirimkan isi file pembaruan."
                )
                if (body.contentLength() > MAX_APK_SIZE_BYTES) {
                    return@withContext ApkValidationResult.Invalid(
                        "Ukuran file pembaruan melebihi batas aman."
                    )
                }
                body.byteStream().use { input ->
                    IntentPdfImporter.copyWithSizeLimit(input, tempFile, MAX_APK_SIZE_BYTES)
                }
            }

            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            validateDownloadedApk(targetFile, normalizedExpected)
        } catch (t: Throwable) {
            targetFile.delete()
            if (t is kotlinx.coroutines.CancellationException) throw t
            ApkValidationResult.Invalid(
                "Pengunduhan file pembaruan gagal atau terputus. Coba lagi nanti."
            )
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    fun validateDownloadedApk(file: File, expectedSha256: String?): ApkValidationResult {
        if (!file.exists() || file.length() <= 0L) {
            return ApkValidationResult.Invalid(
                "File pembaruan kosong atau rusak. Silakan coba unduh ulang."
            )
        }

        val normalizedExpected = normalizeSha256(expectedSha256)
        if (normalizedExpected == null) {
            file.delete()
            return ApkValidationResult.Invalid(
                "Checksum keamanan SHA-256 tidak tersedia. Pemasangan dibatalkan."
            )
        }

        val actualHash = computeSha256(file)
        if (!actualHash.equals(normalizedExpected, ignoreCase = true)) {
            file.delete()
            return ApkValidationResult.Invalid(
                "Pemeriksaan keamanan SHA-256 gagal. File unduhan mungkin tidak utuh."
            )
        }

        val archiveInfo = getArchivePackageInfo(file)
        if (archiveInfo?.packageName != EXPECTED_PACKAGE_NAME) {
            file.delete()
            return ApkValidationResult.Invalid(
                "File APK tidak cocok dengan paket resmi Mass PDF ($EXPECTED_PACKAGE_NAME)."
            )
        }

        val installedCertDigests = getInstalledSigningDigests()
        if (installedCertDigests.isNotEmpty()) {
            val archiveCertDigests = extractSigningDigests(archiveInfo)
            if (archiveCertDigests.isEmpty() ||
                archiveCertDigests.none { it in installedCertDigests }
            ) {
                file.delete()
                return ApkValidationResult.Invalid(
                    "Tanda tangan digital APK tidak cocok dengan aplikasi terpasang."
                )
            }
        }

        return ApkValidationResult.Valid(file)
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(file: File): android.content.pm.PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.GET_SIGNATURES
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledSigningDigests(): Set<String> {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
            }
            extractSigningDigests(pkgInfo)
        } catch (_: Exception) {
            emptySet()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSigningDigests(pkgInfo: android.content.pm.PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners ?: pkgInfo.signingInfo?.signingCertificateHistory
        } else {
            pkgInfo.signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return signatures.mapNotNull { sig ->
            runCatching {
                md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    fun launchApkInstaller(apkFile: File): Boolean {
        val sessionLaunched = runCatching {
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(EXPECTED_PACKAGE_NAME)
                setSize(apkFile.length())
                setInstallReason(PackageManager.INSTALL_REASON_USER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    setRequestUpdateOwnership(true)
                }
            }
            val sessionId = packageInstaller.createSession(params)
            packageInstaller.openSession(sessionId).use { session ->
                session.openWrite("mass_pdf_update", 0, apkFile.length()).use { out ->
                    apkFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                    session.fsync(out)
                }
                val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                    action = UpdateInstallReceiver.ACTION_INSTALL_RESULT
                    putExtra(UpdateInstallReceiver.EXTRA_APK_PATH, apkFile.absolutePath)
                }
                val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val statusIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    pendingFlags
                )
                session.commit(statusIntent.intentSender)
            }
            true
        }.getOrDefault(false)

        if (sessionLaunched) return true
        return launchLegacyViewInstaller(apkFile)
    }

    private fun launchLegacyViewInstaller(apkFile: File): Boolean {
        return try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun pickUniversalApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null
        return apkAssets.firstOrNull {
            it.name.contains("universal", ignoreCase = true) ||
                (!it.name.contains("arm64", ignoreCase = true) &&
                    !it.name.contains("armeabi", ignoreCase = true) &&
                    !it.name.contains("x86", ignoreCase = true))
        } ?: apkAssets.first()
    }

    private fun sanitizeApkName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace("..", "_")
            .trim()
            .ifBlank { "Mass-PDF-Update.apk" }
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    private fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                md.update(buffer, 0, bytesRead)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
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
        private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
        private val DETAILS_BLOCK_REGEX = Regex("<details\\b[^>]*>[\\s\\S]*?</details>", RegexOption.IGNORE_CASE)
        private val HTML_COMMENT_REGEX = Regex("<!--[\\s\\S]*?-->")
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val FENCED_CODE_REGEX = Regex("```[\\s\\S]*?```")
        private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)\\]\\([^)]+\\)")
        private val HR_REGEX = Regex("^[-*_]{3,}$")
        private val TRAILING_PR_REF_REGEX = Regex("\\s+by\\s+@\\S+\\s+in\\s+https?://\\S+$", RegexOption.IGNORE_CASE)
        private val TRAILING_URL_REGEX = Regex("\\s+https?://\\S+$", RegexOption.IGNORE_CASE)

        fun extractChangelogSection(changelogMarkdown: String, versionTag: String): String? {
            val cleanVersion = versionTag.trim().removePrefix("v").removePrefix("V")
            if (cleanVersion.isBlank()) return null
            val lines = changelogMarkdown.lines()
            val headerRegex = Regex("^##\\s+\\[v?${Regex.escape(cleanVersion)}\\].*$", RegexOption.IGNORE_CASE)
            var collecting = false
            val collected = mutableListOf<String>()
            for (line in lines) {
                val trimmed = line.trim()
                if (!collecting) {
                    if (headerRegex.matches(trimmed)) {
                        collecting = true
                    }
                } else {
                    if (trimmed.startsWith("## [") || trimmed == "---") {
                        break
                    }
                    collected.add(line)
                }
            }
            return collected.joinToString("\n").trim().takeIf { it.isNotBlank() }
        }

        fun formatReleaseNotes(rawBody: String?): String? {
            val source = rawBody?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val withoutBoilerplateBlocks = source
                .replace(HTML_COMMENT_REGEX, "")
                .replace(DETAILS_BLOCK_REGEX, "")
                .replace(FENCED_CODE_REGEX, "")
                .replace(HTML_TAG_REGEX, "")

            val cleanedLines = mutableListOf<String>()
            for (rawLine in withoutBoilerplateBlocks.lines()) {
                var line = rawLine.trim()
                if (line.isBlank() || HR_REGEX.matches(line)) {
                    if (cleanedLines.isNotEmpty() && cleanedLines.last().isNotEmpty()) {
                        cleanedLines.add("")
                    }
                    continue
                }
                if (line.startsWith(">")) {
                    line = line.removePrefix(">").trim()
                    if (line.isBlank()) continue
                }
                val isBullet = line.startsWith("- ") || line.startsWith("* ")
                if (line.startsWith("Rilis resmi", ignoreCase = true) ||
                    line.contains("Verifikasi Keamanan", ignoreCase = true) ||
                    (!isBullet && (line.contains("SHA-256", ignoreCase = true) || line.contains("Checksum", ignoreCase = true))) ||
                    line.equals("Mass-PDF-Terbaru.apk:", ignoreCase = true) ||
                    line.equals("`Mass-PDF-Terbaru.apk`:", ignoreCase = true) ||
                    line.equals("Mass-PDF-Terbaru.apk", ignoreCase = true) ||
                    SHA256_REGEX.matches(line) ||
                    line.startsWith("**Full Changelog**", ignoreCase = true) ||
                    line.startsWith("Full Changelog:", ignoreCase = true) ||
                    line.contains("What's Changed", ignoreCase = true) ||
                    line.contains("New Contributors", ignoreCase = true) ||
                    line.startsWith("https://", ignoreCase = true) ||
                    line.startsWith("http://", ignoreCase = true)
                ) {
                    continue
                }

                // Clean inline markdown formatting & links
                line = line
                    .replace(MARKDOWN_LINK_REGEX, "$1")
                    .replace("**", "")
                    .replace("__", "")
                    .replace("`", "")
                    .replace(TRAILING_PR_REF_REGEX, "")
                    .replace(TRAILING_URL_REGEX, "")
                    .trim()

                if (line.isBlank()) continue

                if (line.startsWith("### ") || line.startsWith("## ")) {
                    val heading = line.removePrefix("### ").removePrefix("## ").trim().trimEnd(':')
                    if (heading.isNotBlank()) {
                        if (cleanedLines.isNotEmpty() && cleanedLines.last().isNotEmpty()) {
                            cleanedLines.add("")
                        }
                        cleanedLines.add("$heading:")
                    }
                } else if (line.startsWith("- ") || line.startsWith("* ")) {
                    val bulletText = line.substring(2).trim()
                    if (bulletText.isNotBlank()) {
                        cleanedLines.add("• $bulletText")
                    }
                } else {
                    cleanedLines.add(line)
                }
            }

            while (cleanedLines.isNotEmpty() && cleanedLines.last().isEmpty()) {
                cleanedLines.removeAt(cleanedLines.lastIndex)
            }
            val result = cleanedLines.joinToString("\n").trim()
            return result.takeIf { it.isNotBlank() }
        }

        private val SAFE_RELEASE_TAG_REGEX = Regex("^[A-Za-z0-9._-]+$")

        fun isSafeReleaseTag(tag: String?): Boolean {
            val trimmed = tag?.trim().orEmpty()
            return trimmed.isNotEmpty() &&
                trimmed != "." &&
                trimmed != ".." &&
                SAFE_RELEASE_TAG_REGEX.matches(trimmed)
        }

        fun extractTagFromReleaseUrl(locationOrUrl: String): String? {
            val marker = "/releases/tag/"
            val idx = locationOrUrl.indexOf(marker)
            if (idx < 0) return null
            val tail = locationOrUrl.substring(idx + marker.length)
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
            return tail.takeIf { isSafeReleaseTag(it) }
        }

        fun normalizeSha256(rawDigest: String?): String? {
            val trimmed = rawDigest?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val hex = trimmed.removePrefix("sha256:").removePrefix("SHA256:").trim()
            return hex.takeIf { SHA256_REGEX.matches(it) }?.lowercase()
        }

        fun isTrustedGithubHost(host: String?): Boolean {
            val normalized = host?.trim()?.lowercase()?.trimEnd('.') ?: return false
            return normalized == "github.com" ||
                normalized == "api.github.com" ||
                normalized == "githubusercontent.com" ||
                normalized.endsWith(".githubusercontent.com")
        }

        fun isTrustedGithubApkUrl(rawUrl: String): Boolean {
            return try {
                val parsed = URI(rawUrl.trim())
                parsed.scheme.equals("https", ignoreCase = true) &&
                    isTrustedGithubHost(parsed.host)
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Compares semantic versions numerically so e.g. 1.10.0 > 1.2.0.
         */
        fun isVersionNewer(remoteVersion: String, currentVersion: String): Boolean {
            val remoteParts = parseNumericVersion(remoteVersion)
            val currentParts = parseNumericVersion(currentVersion)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        private fun parseNumericVersion(raw: String): List<Int> {
            val clean = raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore("-")
                .substringBefore("+")
            if (clean.isBlank()) return listOf(0)
            return clean.split(".").map { part ->
                part.filter { it.isDigit() }.toIntOrNull() ?: 0
            }
        }
    }
}

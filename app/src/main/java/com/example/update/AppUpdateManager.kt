package com.example.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.prefs.PendingUpdateData
import com.example.data.prefs.UserPreferencesRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AvailableUpdateInfo(
    val versionTag: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val sha256Digest: String?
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

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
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

        val savedEtag = prefs.getGithubEtag()
        return@withContext try {
            val response = api.getLatestRelease(ifNoneMatch = savedEtag)
            val newEtag = response.headers()["ETag"]
            prefs.saveUpdateCheckMetadata(newEtag ?: savedEtag, now)

            if (response.code() == 304) {
                return@withContext UpdateCheckResult.UpToDate
            }

            if (!response.isSuccessful) {
                return@withContext UpdateCheckResult.Error(
                    "Belum bisa memeriksa pembaruan sekarang (kode ${response.code()})."
                )
            }

            val release = response.body() ?: return@withContext UpdateCheckResult.UpToDate
            val remoteVersion = release.tagName.trim()
            if (!isVersionNewer(remoteVersion, BuildConfig.VERSION_NAME)) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val apkAsset = pickUniversalApkAsset(release.assets)
                ?: return@withContext UpdateCheckResult.Error(
                    "Versi baru ($remoteVersion) tersedia, namun file APK belum diunggah di rilis ini."
                )

            UpdateCheckResult.UpdateAvailable(
                AvailableUpdateInfo(
                    versionTag = remoteVersion,
                    releaseTitle = release.name?.takeIf { it.isNotBlank() } ?: "Mass PDF $remoteVersion",
                    releaseNotes = formatReleaseNotes(release.body),
                    apkUrl = apkAsset.browserDownloadUrl,
                    apkName = apkAsset.name,
                    apkSizeBytes = apkAsset.size,
                    sha256Digest = normalizeSha256(apkAsset.digest)
                )
            )
        } catch (_: Exception) {
            UpdateCheckResult.Error(
                "Tidak dapat terhubung ke GitHub. Pastikan internet aktif lalu coba lagi."
            )
        }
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

    suspend fun startApkDownload(
        apkUrl: String,
        apkName: String,
        expectedSha256: String?,
        onDownloadCompleted: (ApkValidationResult) -> Unit
    ): Long? = withContext(Dispatchers.IO) {
        try {
            val baseCache = context.externalCacheDir ?: context.cacheDir
            val updateDir = File(baseCache, "updates").apply { mkdirs() }
            val safeName = apkName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
            val targetFile = File(updateDir, safeName)
            if (targetFile.exists()) targetFile.delete()

            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(apkUrl)).apply {
                setTitle("Memperbarui Mass PDF")
                setDescription("Mengunduh $safeName...")
                setMimeType("application/vnd.android.package-archive")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                setDestinationUri(Uri.fromFile(targetFile))
            }

            val downloadId = dm.enqueue(request)
            prefs.saveActiveDownloadId(downloadId)

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val finishedId = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                    if (finishedId != downloadId) return

                    try {
                        context.unregisterReceiver(this)
                    } catch (_: Exception) {
                    }

                    val query = DownloadManager.Query().setFilterById(downloadId)
                    var downloadSucceeded = false
                    dm.query(query)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            if (statusIdx >= 0) {
                                downloadSucceeded =
                                    cursor.getInt(statusIdx) == DownloadManager.STATUS_SUCCESSFUL
                            }
                        }
                    }

                    if (!downloadSucceeded) {
                        targetFile.delete()
                        onDownloadCompleted(
                            ApkValidationResult.Invalid(
                                "Pengunduhan file pembaruan gagal atau dibatalkan."
                            )
                        )
                        return
                    }

                    val validation = validateDownloadedApk(targetFile, expectedSha256)
                    onDownloadCompleted(validation)
                }
            }

            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_EXPORTED
            )

            downloadId
        } catch (_: Exception) {
            null
        }
    }

    fun validateDownloadedApk(file: File, expectedSha256: String?): ApkValidationResult {
        if (!file.exists() || file.length() <= 0L) {
            return ApkValidationResult.Invalid(
                "File pembaruan kosong atau rusak. Silakan coba unduh ulang."
            )
        }

        val archivePackageName = try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }
            pkgInfo?.packageName
        } catch (_: Exception) {
            null
        }

        if (archivePackageName != EXPECTED_PACKAGE_NAME) {
            file.delete()
            return ApkValidationResult.Invalid(
                "File APK tidak cocok dengan paket resmi Mass PDF ($EXPECTED_PACKAGE_NAME)."
            )
        }

        if (!expectedSha256.isNullOrBlank()) {
            val actualHash = computeSha256(file)
            if (!actualHash.equals(expectedSha256, ignoreCase = true)) {
                file.delete()
                return ApkValidationResult.Invalid(
                    "Pemeriksaan keamanan SHA-256 gagal. File unduhan mungkin tidak utuh."
                )
            }
        }

        return ApkValidationResult.Valid(file)
    }

    fun launchApkInstaller(apkFile: File): Boolean {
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

    private fun normalizeSha256(rawDigest: String?): String? {
        val trimmed = rawDigest?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return trimmed.removePrefix("sha256:").removePrefix("SHA256:").trim()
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

    private fun formatReleaseNotes(rawBody: String?): String {
        val cleaned = rawBody?.trim()
        return if (cleaned.isNullOrBlank()) {
            "Perbaikan stabilitas, peningkatan performa membaca PDF, dan penyegaran tampilan."
        } else {
            cleaned.replace("###", "").replace("**", "").trim()
        }
    }

    companion object {
        const val EXPECTED_PACKAGE_NAME = "com.massbim.masspdf"
        private const val TWELVE_HOURS_MS = 12L * 60L * 60L * 1000L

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

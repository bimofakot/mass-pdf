package com.massbim.masspdf.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.massbim.masspdf.R
import com.massbim.masspdf.data.files.IntentPdfImporter
import java.io.File
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.Request

internal object ApkInstallerHelper {

    @Suppress("TooGenericExceptionCaught")
    fun downloadAndValidateApk(
        context: Context,
        okHttp: OkHttpClient,
        verifier: ApkIntegrityVerifier,
        apkUrl: String,
        apkName: String,
        expectedSha256: String?
    ): ApkValidationResult {
        if (!verifier.isAllowedUrl(apkUrl)) {
            return ApkValidationResult.Invalid(context.getString(R.string.error_update_invalid_download_url))
        }
        val normalizedExpected = ApkIntegrityVerifier.normalizeSha256(expectedSha256)
            ?: return ApkValidationResult.Invalid(context.getString(R.string.error_update_sha_aborted))

        val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = ApkIntegrityVerifier.sanitizeApkName(apkName)
        val targetFile = IntentPdfImporter.resolveConfinedTargetFile(updateDir, safeName)
            ?: return ApkValidationResult.Invalid(context.getString(R.string.error_update_invalid_filename))
        val tempFile = IntentPdfImporter.resolveConfinedTargetFile(
            updateDir,
            ".tmp_${System.currentTimeMillis()}_$safeName"
        ) ?: return ApkValidationResult.Invalid(context.getString(R.string.error_update_invalid_filename))
        if (tempFile.exists()) tempFile.delete()
        if (targetFile.exists()) targetFile.delete()

        return try {
            val request = Request.Builder().url(apkUrl).build()
            okHttp.newCall(request).execute().use { response ->
                val errorResult = verifyDownloadResponse(context, verifier, response)
                if (errorResult != null) return errorResult
                val body = response.body ?: return ApkValidationResult.Invalid(
                    context.getString(R.string.error_update_empty_body)
                )
                body.byteStream().use { input ->
                    IntentPdfImporter.copyWithSizeLimit(input, tempFile, AppUpdateManager.MAX_APK_SIZE_BYTES)
                }
            }

            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            verifier.validateDownloadedApk(targetFile, normalizedExpected)
        } catch (t: Throwable) {
            targetFile.delete()
            if (t is CancellationException) throw t
            ApkValidationResult.Invalid(context.getString(R.string.error_update_download_interrupted))
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun verifyDownloadResponse(
        context: Context,
        verifier: ApkIntegrityVerifier,
        response: okhttp3.Response
    ): ApkValidationResult.Invalid? {
        if (!response.isSuccessful) {
            return ApkValidationResult.Invalid(
                context.getString(R.string.error_update_download_http, response.code)
            )
        }
        if (!verifier.isAllowedResponseOrigin(response.request.url)) {
            return ApkValidationResult.Invalid(context.getString(R.string.error_update_redirect_untrusted))
        }
        val body = response.body ?: return ApkValidationResult.Invalid(
            context.getString(R.string.error_update_empty_body)
        )
        if (body.contentLength() > AppUpdateManager.MAX_APK_SIZE_BYTES) {
            return ApkValidationResult.Invalid(context.getString(R.string.error_update_size_exceeded))
        }
        return null
    }

    fun launchApkInstaller(context: Context, expectedPackageName: String, apkFile: File): Boolean {
        val sessionLaunched = runCatching {
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(expectedPackageName)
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
                    apkFile.inputStream().use { input -> input.copyTo(out) }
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

        return sessionLaunched || launchLegacyViewInstaller(context, apkFile)
    }

    private fun launchLegacyViewInstaller(context: Context, apkFile: File): Boolean = try {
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

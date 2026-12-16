package com.massbim.masspdf.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import java.io.File

class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return

        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                cleanupUpdateCache(context)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                // User cancelled installation
            }
            else -> {
                // Fall back to standard FileProvider installer if OEM blocks PackageInstaller session
                val apkFile = resolveConfinedUpdateApk(context, apkPath)
                if (apkFile != null) {
                    launchFallbackViewInstaller(context, apkFile)
                }
            }
        }
    }

    private fun resolveConfinedUpdateApk(context: Context, apkPath: String?): File? {
        if (apkPath.isNullOrBlank()) return null
        return runCatching {
            val updatesDir = File(context.cacheDir, "updates").canonicalFile
            val candidate = File(apkPath).canonicalFile
            if (candidate.exists() &&
                candidate.isFile &&
                candidate.path.startsWith(updatesDir.path + File.separator)
            ) {
                candidate
            } else {
                null
            }
        }.getOrNull()
    }

    private fun launchFallbackViewInstaller(context: Context, apkFile: File) {
        runCatching {
            val apkUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
        }
    }

    private fun cleanupUpdateCache(context: Context) {
        runCatching {
            File(context.cacheDir, "updates").listFiles()?.forEach { it.delete() }
            context.externalCacheDir?.let { ext ->
                File(ext, "updates").listFiles()?.forEach { it.delete() }
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.massbim.masspdf.action.INSTALL_UPDATE_RESULT"
        const val EXTRA_APK_PATH = "extra_apk_path"
    }
}

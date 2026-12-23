package com.massbim.masspdf.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.massbim.masspdf.R
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import okhttp3.HttpUrl

class ApkIntegrityVerifier(
    private val context: Context,
    private val allowUntrustedTestHosts: Boolean = false,
    private val installedSigningDigestsOverride: Set<String>? = null
) {

    fun isAllowedUrl(rawUrl: String): Boolean {
        if (allowUntrustedTestHosts) {
            return runCatching {
                val parsed = URI(rawUrl.trim())
                parsed.scheme.equals("http", ignoreCase = true) ||
                    parsed.scheme.equals("https", ignoreCase = true)
            }.getOrDefault(false)
        }
        return isTrustedGithubApkUrl(rawUrl)
    }

    fun isAllowedResponseOrigin(url: HttpUrl): Boolean {
        if (allowUntrustedTestHosts) return true
        return url.isHttps && isTrustedGithubHost(url.host)
    }

    fun validateDownloadedApk(file: File, expectedSha256: String?): ApkValidationResult {
        if (!file.exists() || file.length() <= 0L) {
            return ApkValidationResult.Invalid(context.getString(R.string.error_update_file_corrupt))
        }

        val normalizedExpected = normalizeSha256(expectedSha256)
        if (normalizedExpected == null) {
            file.delete()
            return ApkValidationResult.Invalid(context.getString(R.string.error_update_sha_aborted))
        }

        val actualHash = computeSha256(file)
        if (!actualHash.equals(normalizedExpected, ignoreCase = true)) {
            file.delete()
            return ApkValidationResult.Invalid(context.getString(R.string.error_update_sha_mismatch))
        }

        val archiveInfo = getArchivePackageInfo(file)
        if (archiveInfo?.packageName != AppUpdateManager.EXPECTED_PACKAGE_NAME) {
            file.delete()
            return ApkValidationResult.Invalid(
                context.getString(
                    R.string.error_update_package_mismatch,
                    AppUpdateManager.EXPECTED_PACKAGE_NAME
                )
            )
        }

        val installedCertDigests = installedSigningDigestsOverride ?: getInstalledSigningDigests()
        val archiveCertDigests = extractSigningDigests(archiveInfo)
        if (installedCertDigests.isEmpty() ||
            archiveCertDigests.isEmpty() ||
            archiveCertDigests.none { it in installedCertDigests }
        ) {
            file.delete()
            return ApkValidationResult.Invalid(
                context.getString(R.string.error_update_signature_mismatch)
            )
        }

        return ApkValidationResult.Valid(file)
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(file: File): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                file.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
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

    @Suppress("DEPRECATION")
    private fun getInstalledSigningDigests(): Set<String> = try {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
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

    @Suppress("DEPRECATION")
    private fun extractSigningDigests(pkgInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners ?: pkgInfo.signingInfo?.signingCertificateHistory
        } else {
            pkgInfo.signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return signatures.mapNotNull { sig ->
            runCatching {
                md.digest(sig.toByteArray()).joinToString("") { "%02x".format(Locale.ROOT, it) }
            }.getOrNull()
        }.toSet()
    }

    companion object {
        private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")

        fun normalizeSha256(rawDigest: String?): String? {
            val trimmed = rawDigest?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val hex = trimmed.removePrefix("sha256:").removePrefix("SHA256:").trim()
            return hex.takeIf { SHA256_REGEX.matches(it) }?.lowercase(Locale.ROOT)
        }

        fun isTrustedGithubHost(host: String?): Boolean {
            val normalized = host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
            return normalized == "github.com" ||
                normalized == "api.github.com" ||
                normalized == "githubusercontent.com" ||
                normalized.endsWith(".githubusercontent.com")
        }

        fun isTrustedGithubApkUrl(rawUrl: String): Boolean = try {
            val parsed = URI(rawUrl.trim())
            parsed.scheme.equals("https", ignoreCase = true) &&
                isTrustedGithubHost(parsed.host)
        } catch (_: Exception) {
            false
        }

        fun sanitizeApkName(raw: String): String {
            val cleaned = raw.replace(Regex("""[\\/:*?"<>|]"""), "_")
                .replace("..", "_")
                .trim()
                .ifBlank { "Mass-PDF-Update.apk" }
            return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
        }

        fun computeSha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(16 * 1024)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    md.update(buffer, 0, bytesRead)
                }
            }
            return md.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
        }
    }
}

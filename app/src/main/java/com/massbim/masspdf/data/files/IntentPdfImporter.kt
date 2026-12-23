package com.massbim.masspdf.data.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.massbim.masspdf.R
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import com.massbim.masspdf.pdf.PdfValidationResult
import com.massbim.masspdf.pdf.PdfValidator
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

class IntentPdfImporter(
    private val context: Context,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    private val savedDir = File(context.filesDir, SAVED_DIR_NAME).apply { mkdirs() }
    private val legacyImportedDir = File(context.cacheDir, LEGACY_IMPORTED_DIR_NAME)
    private val sharedDir = File(context.cacheDir, SharePdfHelper.SHARED_DIR_NAME).apply { mkdirs() }
    private val sampleDir = File(context.cacheDir, SAMPLE_DIR_NAME)

    /**
     * Migrates any legacy imported PDFs from cacheDir/imported_pdfs into permanent filesDir/saved_pdfs,
     * and cleans only temporary share copies (never deleting user PDFs in saved_pdfs).
     */
    suspend fun migrateAndCleanTemporaryCaches(): Boolean = withContext(dispatchers.io) {
        var migratedAny = false
        if (legacyImportedDir.exists()) {
            savedDir.mkdirs()
            legacyImportedDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && it.name.endsWith(".pdf", ignoreCase = true) }
                ?.forEach { legacyFile ->
                    val dest = resolveConfinedTargetFile(savedDir, legacyFile.name)
                    if (dest != null && !dest.exists()) {
                        runCatching {
                            legacyFile.copyTo(dest, overwrite = false)
                            dest.setLastModified(legacyFile.lastModified())
                            legacyFile.delete()
                            migratedAny = true
                        }
                    } else if (dest != null && dest.exists()) {
                        legacyFile.delete()
                    }
                }
        }

        savedDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith(TEMP_IMPORT_PREFIX)) {
                file.delete()
            }
        }

        val shareCutoff = System.currentTimeMillis() - ONE_DAY_MS
        sharedDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < shareCutoff) {
                file.delete()
            }
        }
        migratedAny
    }

    fun getTemporaryShareCacheSizeBytes(): Long {
        val sharedBytes = sharedDir.listFiles()?.sumOf { it.length() } ?: 0L
        val sampleBytes = sampleDir.listFiles()?.sumOf { it.length() } ?: 0L
        return sharedBytes + sampleBytes
    }

    fun clearTemporaryShareCache() {
        sharedDir.listFiles()?.forEach { it.delete() }
        sampleDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun importFromIntentUri(uri: Uri): ImportedPdfResult = withContext(dispatchers.io) {
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        when (scheme) {
            "https" -> downloadHttpsPdf(uri)
            "http" -> ImportedPdfResult.Error(
                context.getString(R.string.error_import_http_cleartext)
            )
            "content", "file" -> copyLocalOrContentPdf(uri)
            else -> ImportedPdfResult.Error(
                context.getString(R.string.error_import_unknown_scheme)
            )
        }
    }

    private fun copyLocalOrContentPdf(uri: Uri): ImportedPdfResult {
        var tempFile: File? = null
        return try {
            val originalName = resolveDisplayName(uri)
            val safeFileName = sanitizePdfName(originalName)
            val uniquePrefix = shortSha256(uri.toString())
            val resolvedFile = resolveConfinedTargetFile(savedDir, "${uniquePrefix}__$safeFileName")
                ?: return ImportedPdfResult.Error(context.getString(R.string.error_import_unsafe_filename))
            val stagedFile = resolveConfinedTargetFile(
                savedDir,
                "$TEMP_IMPORT_PREFIX${uniquePrefix}_${System.currentTimeMillis()}.pdf"
            ) ?: return ImportedPdfResult.Error(context.getString(R.string.error_import_unsafe_filename))
            tempFile = stagedFile

            val opened = context.contentResolver.openInputStream(uri)?.use { input ->
                copyWithSizeLimit(input, stagedFile, MAX_IMPORT_PDF_BYTES)
                true
            } ?: false
            if (!opened) {
                stagedFile.delete()
                return ImportedPdfResult.Error(context.getString(R.string.error_import_sender_unreadable))
            }

            finalizeStagedImport(
                stagedFile = stagedFile,
                targetFile = resolvedFile,
                docTitle = originalName,
                folderLabel = FOLDER_SAVED,
                saveFailedRes = R.string.error_import_save_failed
            )
        } catch (_: FileSizeLimitExceededException) {
            tempFile?.delete()
            ImportedPdfResult.Error(context.getString(R.string.error_import_size_limit, MAX_IMPORT_PDF_MB))
        } catch (_: SecurityException) {
            tempFile?.delete()
            ImportedPdfResult.Error(context.getString(R.string.error_import_sender_permission))
        } catch (_: Exception) {
            tempFile?.delete()
            ImportedPdfResult.Error(context.getString(R.string.error_import_copy_failed))
        }
    }

    private val noRedirectClient: OkHttpClient = httpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private fun downloadHttpsPdf(uri: Uri): ImportedPdfResult {
        val initialUrl = uri.toString().toHttpUrlOrNull()
            ?: return ImportedPdfResult.Error(context.getString(R.string.error_import_invalid_url_name))
        val urlName = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "Dokumen_Web.pdf"
        val displayName = sanitizePdfName(urlName)
        val uniquePrefix = shortSha256(uri.toString())
        val targetFile = resolveConfinedTargetFile(savedDir, "${uniquePrefix}__$displayName")
            ?: return ImportedPdfResult.Error(context.getString(R.string.error_import_invalid_url_name))
        val stagedFile = resolveConfinedTargetFile(
            savedDir,
            "$TEMP_IMPORT_PREFIX${uniquePrefix}_${System.currentTimeMillis()}.pdf"
        ) ?: return ImportedPdfResult.Error(context.getString(R.string.error_import_invalid_url_name))

        return try {
            val downloadError = downloadWithValidatedRedirects(initialUrl, stagedFile)
            if (downloadError != null) {
                stagedFile.delete()
                return downloadError
            }

            finalizeStagedImport(
                stagedFile = stagedFile,
                targetFile = targetFile,
                docTitle = displayName,
                folderLabel = FOLDER_WEB_LINK,
                saveFailedRes = R.string.error_import_download_save_failed
            )
        } catch (ce: CancellationException) {
            stagedFile.delete()
            throw ce
        } catch (_: FileSizeLimitExceededException) {
            stagedFile.delete()
            ImportedPdfResult.Error(context.getString(R.string.error_import_size_limit, MAX_IMPORT_PDF_MB))
        } catch (_: Exception) {
            stagedFile.delete()
            ImportedPdfResult.Error(context.getString(R.string.error_import_network))
        }
    }

    private fun downloadWithValidatedRedirects(initialUrl: HttpUrl, stagedFile: File): ImportedPdfResult.Error? {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECT_HOPS) {
            val targetError = validateHopTarget(currentUrl, isRedirectHop = hop > 0)
            if (targetError != null) return targetError

            when (val step = executeHop(currentUrl, stagedFile, canRedirect = hop < MAX_REDIRECT_HOPS)) {
                is HopResult.Completed -> return step.error
                is HopResult.Redirect -> currentUrl = step.nextUrl
            }
        }
        return ImportedPdfResult.Error(context.getString(R.string.error_import_too_many_redirects))
    }

    private fun executeHop(url: HttpUrl, stagedFile: File, canRedirect: Boolean): HopResult {
        val request = Request.Builder().url(url).build()
        return noRedirectClient.newCall(request).execute().use { response ->
            if (response.isRedirect) {
                resolveRedirectHop(url, response.header("Location"), canRedirect)
            } else {
                HopResult.Completed(copyVerifiedResponseBody(response, stagedFile))
            }
        }
    }

    private fun resolveRedirectHop(baseUrl: HttpUrl, location: String?, canRedirect: Boolean): HopResult {
        if (!canRedirect) {
            return HopResult.Completed(
                ImportedPdfResult.Error(context.getString(R.string.error_import_too_many_redirects))
            )
        }
        if (location.isNullOrBlank()) {
            return HopResult.Completed(ImportedPdfResult.Error(context.getString(R.string.error_import_network)))
        }
        val nextUrl = baseUrl.resolve(location)
        return if (nextUrl != null) {
            HopResult.Redirect(nextUrl)
        } else {
            HopResult.Completed(
                ImportedPdfResult.Error(context.getString(R.string.error_import_redirect_http))
            )
        }
    }

    private fun copyVerifiedResponseBody(response: okhttp3.Response, stagedFile: File): ImportedPdfResult.Error? {
        val preCheckError = validateHttpResponse(response)
        if (preCheckError != null) return preCheckError
        val body = response.body ?: return ImportedPdfResult.Error(
            context.getString(R.string.error_import_empty_web_body)
        )
        body.byteStream().use { input ->
            copyWithSizeLimit(input, stagedFile, MAX_IMPORT_PDF_BYTES)
        }
        return null
    }

    private sealed interface HopResult {
        data class Redirect(val nextUrl: HttpUrl) : HopResult
        data class Completed(val error: ImportedPdfResult.Error?) : HopResult
    }

    private fun validateHopTarget(url: HttpUrl, isRedirectHop: Boolean): ImportedPdfResult.Error? {
        if (!url.isHttps) {
            val msgRes = if (isRedirectHop) {
                R.string.error_import_redirect_http
            } else {
                R.string.error_import_http_cleartext
            }
            return ImportedPdfResult.Error(context.getString(msgRes))
        }
        return when (checkRemoteHostSafety(url.host)) {
            HostSafetyResult.SAFE -> null
            HostSafetyResult.BLOCKED -> ImportedPdfResult.Error(
                context.getString(R.string.error_import_blocked_host)
            )
            HostSafetyResult.DNS_FAILURE -> ImportedPdfResult.Error(
                context.getString(R.string.error_import_network)
            )
        }
    }

    private fun validateHttpResponse(response: okhttp3.Response): ImportedPdfResult.Error? {
        if (!response.isSuccessful) {
            return ImportedPdfResult.Error(context.getString(R.string.error_import_http_code, response.code))
        }
        if (!response.request.url.isHttps) {
            return ImportedPdfResult.Error(context.getString(R.string.error_import_redirect_http))
        }
        val body = response.body
            ?: return ImportedPdfResult.Error(context.getString(R.string.error_import_empty_web_body))
        if (body.contentLength() > MAX_IMPORT_PDF_BYTES) {
            return ImportedPdfResult.Error(context.getString(R.string.error_import_size_limit, MAX_IMPORT_PDF_MB))
        }
        return null
    }

    private enum class HostSafetyResult {
        SAFE,
        BLOCKED,
        DNS_FAILURE
    }

    private fun finalizeStagedImport(
        stagedFile: File,
        targetFile: File,
        docTitle: String,
        folderLabel: String,
        saveFailedRes: Int
    ): ImportedPdfResult {
        return when (val validation = PdfValidator.validateFile(stagedFile, context)) {
            is PdfValidationResult.Invalid -> {
                stagedFile.delete()
                ImportedPdfResult.Error(validation.message)
            }
            is PdfValidationResult.Valid -> {
                if (!commitTempFile(stagedFile, targetFile)) {
                    stagedFile.delete()
                    return ImportedPdfResult.Error(context.getString(saveFailedRes))
                }
                ImportedPdfResult.Success(
                    PdfDocumentItem(
                        docKey = "saved_${targetFile.name}",
                        title = docTitle,
                        uriString = Uri.fromFile(targetFile).toString(),
                        localPath = targetFile.absolutePath,
                        sizeBytes = targetFile.length(),
                        lastModifiedMs = System.currentTimeMillis(),
                        folderLabel = folderLabel
                    )
                )
            }
        }
    }

    private fun commitTempFile(tempFile: File, targetFile: File): Boolean {
        if (targetFile.exists() && !targetFile.delete()) {
            return false
        }
        if (tempFile.renameTo(targetFile)) {
            return true
        }
        return try {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "content") {
            queryDisplayNameFromContentResolver(uri)?.let { return it }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Dokumen_Masuk.pdf"
    }

    private fun queryDisplayNameFromContentResolver(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()

    private class FileSizeLimitExceededException(message: String) : IOException(message)

    companion object {
        const val SAVED_DIR_NAME = "saved_pdfs"
        const val LEGACY_IMPORTED_DIR_NAME = "imported_pdfs"
        const val SAMPLE_DIR_NAME = "sample"
        const val MAX_IMPORT_PDF_MB = 100
        const val MAX_IMPORT_PDF_BYTES = 100L * 1024L * 1024L
        const val FOLDER_SAVED = "Tersimpan"
        const val FOLDER_WEB_LINK = "Dari Tautan Web"
        private const val TEMP_IMPORT_PREFIX = ".tmp_import_"
        private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
        private const val MAX_REDIRECT_HOPS = 5

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .dns(
                object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        val addresses = Dns.SYSTEM.lookup(hostname)
                        if (addresses.isEmpty() || addresses.any { !isPublicUnicastAddress(it) }) {
                            throw UnknownHostException("Blocked non-public host: $hostname")
                        }
                        return addresses
                    }
                }
            )
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()

        internal fun isPublicUnicastAddress(address: InetAddress): Boolean {
            val isLocalOrMulticast = when {
                address.isLoopbackAddress -> true
                address.isSiteLocalAddress -> true
                address.isLinkLocalAddress -> true
                address.isAnyLocalAddress -> true
                address.isMulticastAddress -> true
                else -> false
            }
            if (isLocalOrMulticast) return false
            val bytes = address.address
            val isUniqueLocalV6 = bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC
            return !isUniqueLocalV6
        }

        private fun checkRemoteHostSafety(host: String): HostSafetyResult {
            if (host.isBlank()) return HostSafetyResult.BLOCKED
            return try {
                val addresses = InetAddress.getAllByName(host)
                if (addresses.isEmpty() || addresses.any { !isPublicUnicastAddress(it) }) {
                    HostSafetyResult.BLOCKED
                } else {
                    HostSafetyResult.SAFE
                }
            } catch (_: UnknownHostException) {
                HostSafetyResult.DNS_FAILURE
            } catch (_: Exception) {
                HostSafetyResult.BLOCKED
            }
        }

        fun sanitizePdfName(raw: String): String {
            val noControl = raw.replace(Regex("""[\p{Cntrl}]"""), "_")
            val noSlashes = noControl.replace(Regex("""[\\/:*?"<>|]"""), "_")
            val noTraversal = noSlashes.replace("..", "_").trim().trimStart('.')
            val bounded = noTraversal.take(120).ifBlank { "Dokumen.pdf" }
            return if (bounded.endsWith(".pdf", ignoreCase = true)) bounded else "$bounded.pdf"
        }

        fun resolveConfinedTargetFile(baseDir: File, fileName: String): File? = try {
            baseDir.mkdirs()
            val baseCanonical = baseDir.canonicalPath
            val candidate = File(baseDir, fileName)
            val candidateCanonical = candidate.canonicalPath
            if (candidateCanonical.startsWith(baseCanonical + File.separator)) {
                candidate
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }

        fun shortSha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return digest.joinToString("") { "%02x".format(Locale.ROOT, it) }.take(16)
        }

        @Throws(IOException::class)
        fun copyWithSizeLimit(input: InputStream, targetFile: File, maxBytes: Long) {
            var totalBytes = 0L
            val buffer = ByteArray(16 * 1024)
            FileOutputStream(targetFile).use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    totalBytes += read
                    if (totalBytes > maxBytes) {
                        val maxMb = maxBytes / (1024L * 1024L)
                        throw FileSizeLimitExceededException(
                            "PDF size exceeded limit of $maxMb MB."
                        )
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
    }
}

package com.example.data.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.pdf.PdfValidationResult
import com.example.pdf.PdfValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class IntentPdfImporter(private val context: Context) {

    private val savedDir = File(context.filesDir, SAVED_DIR_NAME).apply { mkdirs() }
    private val legacyImportedDir = File(context.cacheDir, LEGACY_IMPORTED_DIR_NAME)
    private val sharedDir = File(context.cacheDir, SharePdfHelper.SHARED_DIR_NAME).apply { mkdirs() }
    private val sampleDir = File(context.cacheDir, SAMPLE_DIR_NAME)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build()

    /**
     * Migrates any legacy imported PDFs from cacheDir/imported_pdfs into permanent filesDir/saved_pdfs,
     * and cleans only temporary share copies (never deleting user PDFs in saved_pdfs).
     * Returns true if at least one legacy PDF was migrated.
     */
    suspend fun migrateAndCleanTemporaryCaches(): Boolean = withContext(Dispatchers.IO) {
        var migratedAny = false
        if (legacyImportedDir.exists()) {
            savedDir.mkdirs()
            legacyImportedDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && it.name.endsWith(".pdf", ignoreCase = true) }
                ?.forEach { legacyFile ->
                    val dest = resolveConfinedTargetFile(savedDir, legacyFile.name)
                    if (dest != null && !dest.exists()) {
                        try {
                            legacyFile.copyTo(dest, overwrite = false)
                            dest.setLastModified(legacyFile.lastModified())
                            legacyFile.delete()
                            migratedAny = true
                        } catch (_: Exception) {
                        }
                    } else if (dest != null && dest.exists()) {
                        legacyFile.delete()
                    }
                }
        }

        // Remove leftover incomplete temp files from interrupted imports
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

    suspend fun importFromIntentUri(uri: Uri): ImportedPdfResult = withContext(Dispatchers.IO) {
        val scheme = uri.scheme?.lowercase().orEmpty()
        return@withContext when (scheme) {
            "https" -> downloadHttpsPdf(uri)
            "http" -> ImportedPdfResult.Error(
                "Tautan HTTP tidak terenkripsi tidak didukung demi keamanan. Gunakan tautan HTTPS."
            )
            "content", "file" -> copyLocalOrContentPdf(uri)
            else -> ImportedPdfResult.Error(
                "Tautan atau sumber file tidak dikenali oleh Mass PDF."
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
                ?: return ImportedPdfResult.Error("Nama file tidak valid atau tidak aman.")
            val stagedFile = resolveConfinedTargetFile(
                savedDir,
                "${TEMP_IMPORT_PREFIX}${uniquePrefix}_${System.currentTimeMillis()}.pdf"
            ) ?: return ImportedPdfResult.Error("Nama file tidak valid atau tidak aman.")
            tempFile = stagedFile

            context.contentResolver.openInputStream(uri)?.use { input ->
                copyWithSizeLimit(input, stagedFile, MAX_IMPORT_PDF_BYTES)
            } ?: run {
                stagedFile.delete()
                return ImportedPdfResult.Error("Tidak dapat membaca file PDF dari aplikasi pengirim.")
            }

            when (val validation = PdfValidator.validateFile(stagedFile)) {
                is PdfValidationResult.Invalid -> {
                    stagedFile.delete()
                    ImportedPdfResult.Error(validation.message)
                }
                is PdfValidationResult.Valid -> {
                    if (!commitTempFile(stagedFile, resolvedFile)) {
                        stagedFile.delete()
                        return ImportedPdfResult.Error("Gagal menyimpan file PDF ke penyimpanan aplikasi.")
                    }
                    ImportedPdfResult.Success(
                        PdfDocumentItem(
                            docKey = "saved_${resolvedFile.name}",
                            title = originalName,
                            uriString = Uri.fromFile(resolvedFile).toString(),
                            localPath = resolvedFile.absolutePath,
                            sizeBytes = resolvedFile.length(),
                            lastModifiedMs = System.currentTimeMillis(),
                            folderLabel = "Tersimpan"
                        )
                    )
                }
            }
        } catch (e: FileSizeLimitExceededException) {
            tempFile?.delete()
            ImportedPdfResult.Error(e.message ?: "Ukuran file PDF melebihi batas maksimal 100 MB.")
        } catch (_: SecurityException) {
            tempFile?.delete()
            ImportedPdfResult.Error("Izin akses file dari aplikasi pengirim ditolak.")
        } catch (_: Exception) {
            tempFile?.delete()
            ImportedPdfResult.Error("Gagal menyalin file PDF. Pastikan file belum terhapus.")
        }
    }

    private fun downloadHttpsPdf(uri: Uri): ImportedPdfResult {
        val urlName = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "Dokumen_Web.pdf"
        val displayName = sanitizePdfName(urlName)
        val uniquePrefix = shortSha256(uri.toString())
        val targetFile = resolveConfinedTargetFile(savedDir, "${uniquePrefix}__$displayName")
            ?: return ImportedPdfResult.Error("Nama tautan file PDF tidak valid.")
        val stagedFile = resolveConfinedTargetFile(
            savedDir,
            "${TEMP_IMPORT_PREFIX}${uniquePrefix}_${System.currentTimeMillis()}.pdf"
        ) ?: return ImportedPdfResult.Error("Nama tautan file PDF tidak valid.")

        return try {
            val request = Request.Builder().url(uri.toString()).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    stagedFile.delete()
                    return ImportedPdfResult.Error(
                        "Gagal mengunduh PDF dari tautan web (kode ${response.code})."
                    )
                }
                if (!response.request.url.isHttps) {
                    stagedFile.delete()
                    return ImportedPdfResult.Error(
                        "Pengalihan ke tautan HTTP tidak terenkripsi diblokir demi keamanan."
                    )
                }
                val body = response.body ?: run {
                    stagedFile.delete()
                    return ImportedPdfResult.Error("Tautan web tidak mengirimkan isi file PDF.")
                }
                val declaredLength = body.contentLength()
                if (declaredLength > MAX_IMPORT_PDF_BYTES) {
                    stagedFile.delete()
                    return ImportedPdfResult.Error(
                        "Ukuran file PDF melebihi batas maksimal 100 MB."
                    )
                }
                body.byteStream().use { input ->
                    copyWithSizeLimit(input, stagedFile, MAX_IMPORT_PDF_BYTES)
                }
            }

            when (val validation = PdfValidator.validateFile(stagedFile)) {
                is PdfValidationResult.Invalid -> {
                    stagedFile.delete()
                    ImportedPdfResult.Error(validation.message)
                }
                is PdfValidationResult.Valid -> {
                    if (!commitTempFile(stagedFile, targetFile)) {
                        stagedFile.delete()
                        return ImportedPdfResult.Error("Gagal menyimpan file PDF yang diunduh.")
                    }
                    ImportedPdfResult.Success(
                        PdfDocumentItem(
                            docKey = "saved_${targetFile.name}",
                            title = displayName,
                            uriString = Uri.fromFile(targetFile).toString(),
                            localPath = targetFile.absolutePath,
                            sizeBytes = targetFile.length(),
                            lastModifiedMs = System.currentTimeMillis(),
                            folderLabel = "Dari Tautan Web"
                        )
                    )
                }
            }
        } catch (e: FileSizeLimitExceededException) {
            stagedFile.delete()
            ImportedPdfResult.Error(e.message ?: "Ukuran file PDF melebihi batas maksimal 100 MB.")
        } catch (_: Exception) {
            stagedFile.delete()
            ImportedPdfResult.Error(
                "Tidak bisa mengunduh PDF. Periksa koneksi internet Anda lalu coba lagi."
            )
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
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Dokumen_Masuk.pdf"
    }

    private class FileSizeLimitExceededException(message: String) : IOException(message)

    companion object {
        const val SAVED_DIR_NAME = "saved_pdfs"
        const val LEGACY_IMPORTED_DIR_NAME = "imported_pdfs"
        const val SAMPLE_DIR_NAME = "sample"
        const val MAX_IMPORT_PDF_BYTES = 100L * 1024L * 1024L
        private const val TEMP_IMPORT_PREFIX = ".tmp_import_"
        private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

        fun sanitizePdfName(raw: String): String {
            val noControl = raw.replace(Regex("[\\p{Cntrl}]"), "_")
            val noSlashes = noControl.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val noTraversal = noSlashes.replace("..", "_").trim().trimStart('.')
            val bounded = noTraversal.take(120).ifBlank { "Dokumen.pdf" }
            return if (bounded.endsWith(".pdf", ignoreCase = true)) bounded else "$bounded.pdf"
        }

        fun resolveConfinedTargetFile(baseDir: File, fileName: String): File? {
            return try {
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
        }

        fun shortSha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }.take(16)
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
                        throw FileSizeLimitExceededException(
                            "Ukuran file PDF melebihi batas maksimal ${maxBytes / (1024L * 1024L)} MB."
                        )
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
    }
}

object SharePdfHelper {
    const val SHARED_DIR_NAME = "shared_pdfs"

    suspend fun shareOriginalPdf(
        context: Context,
        title: String,
        uriString: String,
        localPath: String?
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val shareDir = File(context.cacheDir, SHARED_DIR_NAME).apply { mkdirs() }
            val safeName = IntentPdfImporter.sanitizePdfName(title)
            val directFile = localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }

            val contentUri = if (directFile != null) {
                try {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        directFile
                    )
                } catch (_: IllegalArgumentException) {
                    val copyFile = IntentPdfImporter.resolveConfinedTargetFile(
                        shareDir,
                        "share_${IntentPdfImporter.shortSha256(uriString)}_$safeName"
                    ) ?: return@withContext false
                    directFile.inputStream().use { input ->
                        IntentPdfImporter.copyWithSizeLimit(
                            input,
                            copyFile,
                            IntentPdfImporter.MAX_IMPORT_PDF_BYTES
                        )
                    }
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        copyFile
                    )
                }
            } else {
                val outFile = IntentPdfImporter.resolveConfinedTargetFile(
                    shareDir,
                    "share_${IntentPdfImporter.shortSha256(uriString)}_$safeName"
                ) ?: return@withContext false
                context.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
                    IntentPdfImporter.copyWithSizeLimit(
                        input,
                        outFile,
                        IntentPdfImporter.MAX_IMPORT_PDF_BYTES
                    )
                } ?: return@withContext false
                if (!outFile.exists() || outFile.length() <= 0L) return@withContext false
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
            }

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Bagikan PDF").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}

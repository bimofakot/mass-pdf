package com.example.data.files

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import java.util.concurrent.TimeUnit

data class PdfDocumentItem(
    val docKey: String,
    val title: String,
    val uriString: String,
    val localPath: String?,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val folderLabel: String
)

enum class PdfSortOption(val label: String) {
    NEWEST("Terbaru"),
    NAME_ASC("Nama A-Z"),
    SIZE_DESC("Ukuran Terbesar")
}

sealed class ImportedPdfResult {
    data class Success(val item: PdfDocumentItem) : ImportedPdfResult()
    data class Error(val message: String) : ImportedPdfResult()
}

class PdfFileScanner(private val context: Context) {

    suspend fun scanDevicePdfs(): List<PdfDocumentItem> = withContext(Dispatchers.IO) {
        val results = LinkedHashMap<String, PdfDocumentItem>()

        // 1. Scan MediaStore.Files for Downloads and Documents folders
        try {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = buildList {
                add(MediaStore.Files.FileColumns._ID)
                add(MediaStore.Files.FileColumns.DISPLAY_NAME)
                add(MediaStore.Files.FileColumns.SIZE)
                add(MediaStore.Files.FileColumns.DATE_MODIFIED)
                add(MediaStore.Files.FileColumns.MIME_TYPE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    add(MediaStore.Files.FileColumns.DATA)
                }
            }.toTypedArray()

            val selection = "(${MediaStore.Files.FileColumns.MIME_TYPE} = ? OR " +
                "LOWER(${MediaStore.Files.FileColumns.DISPLAY_NAME}) LIKE ?)"
            val selectionArgs = arrayOf("application/pdf", "%.pdf")
            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    val modifiedSec = cursor.getLong(dateCol)

                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val absPath = if (dataCol >= 0) cursor.getString(dataCol) else null

                    val folderLabel = when {
                        relPath.contains(Environment.DIRECTORY_DOWNLOADS, ignoreCase = true) ||
                            absPath?.contains("/Download", ignoreCase = true) == true -> "Unduhan"
                        relPath.contains(Environment.DIRECTORY_DOCUMENTS, ignoreCase = true) ||
                            absPath?.contains("/Documents", ignoreCase = true) == true -> "Dokumen"
                        else -> continue
                    }

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val docKey = "media_$id"
                    results[docKey] = PdfDocumentItem(
                        docKey = docKey,
                        title = name,
                        uriString = contentUri.toString(),
                        localPath = absPath,
                        sizeBytes = size,
                        lastModifiedMs = modifiedSec * 1000L,
                        folderLabel = folderLabel
                    )
                }
            }
        } catch (_: Exception) {
        }

        // 2. Include imported PDFs (e.g. from WhatsApp / external ACTION_VIEW)
        val importedDir = File(context.cacheDir, IntentPdfImporter.IMPORTED_DIR_NAME)
        if (importedDir.exists()) {
            importedDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && it.name.endsWith(".pdf", ignoreCase = true) }
                ?.sortedByDescending { it.lastModified() }
                ?.forEach { file ->
                    val docKey = "imported_${file.name}"
                    val displayName = file.name.substringAfter("__", file.name)
                    results[docKey] = PdfDocumentItem(
                        docKey = docKey,
                        title = displayName,
                        uriString = Uri.fromFile(file).toString(),
                        localPath = file.absolutePath,
                        sizeBytes = file.length(),
                        lastModifiedMs = file.lastModified(),
                        folderLabel = "Dari Luar / WhatsApp"
                    )
                }
        }

        results.values.sortedByDescending { it.lastModifiedMs }
    }

    fun resolvePickedUri(uri: Uri): PdfDocumentItem? {
        return try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }

            var displayName = "Dokumen.pdf"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx) ?: displayName
                    }
                    if (sizeIdx >= 0) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
            if (sizeBytes <= 0L) {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) sizeBytes = afd.length
                }
            }
            PdfDocumentItem(
                docKey = "uri_${uri.toString().hashCode()}",
                title = displayName,
                uriString = uri.toString(),
                localPath = null,
                sizeBytes = sizeBytes,
                lastModifiedMs = System.currentTimeMillis(),
                folderLabel = "Dipilih"
            )
        } catch (_: Exception) {
            null
        }
    }
}

class IntentPdfImporter(private val context: Context) {

    private val importedDir = File(context.cacheDir, IMPORTED_DIR_NAME).apply { mkdirs() }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun cleanupOldImportedPdfs() = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - SEVEN_DAYS_MS
        importedDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    fun getImportedCacheSizeBytes(): Long {
        return importedDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearImportedCache() {
        importedDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun importFromIntentUri(uri: Uri): ImportedPdfResult = withContext(Dispatchers.IO) {
        val scheme = uri.scheme?.lowercase().orEmpty()
        return@withContext when (scheme) {
            "http", "https" -> downloadHttpPdf(uri)
            "content", "file" -> copyLocalOrContentPdf(uri)
            else -> ImportedPdfResult.Error(
                "Tautan atau sumber file tidak dikenali oleh Mass PDF."
            )
        }
    }

    private fun copyLocalOrContentPdf(uri: Uri): ImportedPdfResult {
        return try {
            val originalName = resolveDisplayName(uri)
            val safeFileName = sanitizePdfName(originalName)
            val uniquePrefix = (uri.toString().hashCode().toUInt()).toString(16)
            val targetFile = File(importedDir, "${uniquePrefix}__$safeFileName")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            } ?: return ImportedPdfResult.Error(
                "Tidak dapat membaca file PDF dari aplikasi pengirim."
            )

            when (val validation = PdfValidator.validateFile(targetFile)) {
                is PdfValidationResult.Invalid -> {
                    targetFile.delete()
                    ImportedPdfResult.Error(validation.message)
                }
                is PdfValidationResult.Valid -> {
                    ImportedPdfResult.Success(
                        PdfDocumentItem(
                            docKey = "imported_${targetFile.name}",
                            title = originalName,
                            uriString = Uri.fromFile(targetFile).toString(),
                            localPath = targetFile.absolutePath,
                            sizeBytes = targetFile.length(),
                            lastModifiedMs = System.currentTimeMillis(),
                            folderLabel = "Dari Luar / WhatsApp"
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            ImportedPdfResult.Error("Izin akses file dari aplikasi pengirim ditolak.")
        } catch (e: Exception) {
            ImportedPdfResult.Error("Gagal menyalin file PDF. Pastikan file belum terhapus.")
        }
    }

    private fun downloadHttpPdf(uri: Uri): ImportedPdfResult {
        val urlName = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "Dokumen_Web.pdf"
        val displayName = sanitizePdfName(urlName)
        val uniquePrefix = (uri.toString().hashCode().toUInt()).toString(16)
        val targetFile = File(importedDir, "${uniquePrefix}__$displayName")

        return try {
            val request = Request.Builder().url(uri.toString()).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return ImportedPdfResult.Error(
                        "Gagal mengunduh PDF dari tautan web (kode ${response.code})."
                    )
                }
                val body = response.body ?: return ImportedPdfResult.Error(
                    "Tautan web tidak mengirimkan isi file PDF."
                )
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                }
            }

            when (val validation = PdfValidator.validateFile(targetFile)) {
                is PdfValidationResult.Invalid -> {
                    targetFile.delete()
                    ImportedPdfResult.Error(validation.message)
                }
                is PdfValidationResult.Valid -> {
                    ImportedPdfResult.Success(
                        PdfDocumentItem(
                            docKey = "imported_${targetFile.name}",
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
        } catch (e: Exception) {
            targetFile.delete()
            ImportedPdfResult.Error(
                "Tidak bisa mengunduh PDF. Periksa koneksi internet Anda lalu coba lagi."
            )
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

    private fun sanitizePdfName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        val nonEmpty = cleaned.ifBlank { "Dokumen.pdf" }
        return if (nonEmpty.endsWith(".pdf", ignoreCase = true)) nonEmpty else "$nonEmpty.pdf"
    }

    companion object {
        const val IMPORTED_DIR_NAME = "imported_pdfs"
        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    }
}

object SharePdfHelper {
    suspend fun shareOriginalPdf(
        context: Context,
        title: String,
        uriString: String,
        localPath: String?
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val fileToShare: File? = localPath?.let { File(it) }?.takeIf { it.exists() }
                ?: run {
                    // Copy raw bytes unmodified into cacheDir/imported_pdfs so FileProvider always has a file
                    val shareDir = File(context.cacheDir, IntentPdfImporter.IMPORTED_DIR_NAME).apply {
                        mkdirs()
                    }
                    val safeName = if (title.endsWith(".pdf", ignoreCase = true)) title else "$title.pdf"
                    val outFile = File(shareDir, "share_${safeName.replace(Regex("[\\\\/:*?\"<>|]"), "_")}")
                    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output, bufferSize = 16 * 1024)
                        }
                    }
                    outFile.takeIf { it.exists() && it.length() > 0L }
                }

            val finalFile = fileToShare ?: return@withContext false
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                finalFile
            )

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

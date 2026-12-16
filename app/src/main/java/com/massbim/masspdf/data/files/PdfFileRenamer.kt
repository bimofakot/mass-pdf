package com.massbim.masspdf.data.files

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.net.toUri
import com.massbim.masspdf.R
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import java.io.File
import java.util.Locale
import kotlinx.coroutines.withContext

object PdfFileRenamer {

    suspend fun renamePhysicalFile(
        context: Context,
        document: PdfDocumentItem,
        requestedName: String,
        dispatchers: DispatcherProvider = DefaultDispatcherProvider()
    ): RenamePdfResult = withContext(dispatchers.io) {
        val trimmed = requestedName.trim()
        if (trimmed.isBlank()) {
            return@withContext RenamePdfResult.Error(context.getString(R.string.error_rename_empty))
        }

        val sanitizedTitle = IntentPdfImporter.sanitizePdfName(trimmed)
        if (sanitizedTitle.removeSuffix(".pdf").isBlank()) {
            return@withContext RenamePdfResult.Error(context.getString(R.string.error_rename_invalid))
        }

        val uri = document.uriString.toUri()
        val hasContentUri = uri.scheme.equals("content", ignoreCase = true)
        val sourceFile = resolveSourceFile(document, uri)

        var localRenameAttemptedFailed = false
        var sawMissingSourceFile = false

        if (sourceFile != null) {
            if (!sourceFile.exists() || !sourceFile.isFile) {
                sawMissingSourceFile = true
                if (!hasContentUri) {
                    return@withContext RenamePdfResult.Error(context.getString(R.string.error_rename_source_missing))
                }
            } else {
                val localResult = tryLocalRename(context, document, sourceFile, sanitizedTitle)
                if (localResult != null) {
                    return@withContext localResult
                }
                if (isSavedInternalFile(context, sourceFile) || !hasContentUri) {
                    return@withContext RenamePdfResult.Error(context.getString(R.string.error_rename_permission))
                }
                localRenameAttemptedFailed = true
            }
        }

        if (hasContentUri) {
            val contentResult = renameViaContentUri(
                context = context,
                document = document,
                uri = uri,
                sanitizedTitle = sanitizedTitle,
                sawMissingSourceFile = sawMissingSourceFile,
                localRenameAttemptedFailed = localRenameAttemptedFailed
            )
            if (contentResult != null) {
                return@withContext contentResult
            }
        }

        when {
            sawMissingSourceFile -> RenamePdfResult.Error(context.getString(R.string.error_rename_source_missing))
            localRenameAttemptedFailed -> RenamePdfResult.Error(context.getString(R.string.error_rename_permission))
            else -> RenamePdfResult.Error(context.getString(R.string.error_rename_inaccessible))
        }
    }

    private fun resolveSourceFile(document: PdfDocumentItem, uri: Uri): File? = document.localPath?.takeIf {
        it.isNotBlank()
    }?.let { File(it) }
        ?: if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let { File(it) }
        } else {
            null
        }

    private fun isSavedInternalFile(context: Context, sourceFile: File): Boolean {
        val parentCanonical =
            sourceFile.parentFile?.let { runCatching { it.canonicalPath }.getOrNull() } ?: return false
        val savedDirCanonical = runCatching {
            File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME).canonicalPath
        }.getOrNull()
        return savedDirCanonical != null && parentCanonical == savedDirCanonical
    }

    private fun tryLocalRename(
        context: Context,
        document: PdfDocumentItem,
        sourceFile: File,
        sanitizedTitle: String
    ): RenamePdfResult? {
        val parentDir = sourceFile.parentFile
            ?: return RenamePdfResult.Error(context.getString(R.string.error_rename_invalid_parent))
        val isSavedInternal = isSavedInternalFile(context, sourceFile)
        val targetDiskFileName = if (isSavedInternal && sourceFile.name.contains("__")) {
            val prefix = sourceFile.name.substringBefore("__")
            "${prefix}__$sanitizedTitle"
        } else {
            sanitizedTitle
        }

        val destFile = IntentPdfImporter.resolveConfinedTargetFile(parentDir, targetDiskFileName)
            ?: return RenamePdfResult.Error(context.getString(R.string.error_rename_unsafe_chars))

        if (destFile.absolutePath == sourceFile.absolutePath) {
            return RenamePdfResult.Success(
                newDocKey = document.docKey,
                newTitle = sanitizedTitle,
                newUriString = document.uriString,
                newLocalPath = sourceFile.absolutePath
            )
        }

        val sameCaseOnly = destFile.absolutePath.equals(sourceFile.absolutePath, ignoreCase = true)
        if (destFile.exists() && !sameCaseOnly) {
            return RenamePdfResult.Error(context.getString(R.string.error_rename_exists, sanitizedTitle))
        }

        val renamed = performFileRename(parentDir, sourceFile, destFile, targetDiskFileName, sameCaseOnly)
        if (!renamed) return null

        val destCanonical = runCatching { destFile.canonicalPath }.getOrDefault(destFile.absolutePath)
        val newDocKey = if (isSavedInternal) {
            "saved_${destFile.name}"
        } else {
            "file_${IntentPdfImporter.shortSha256(destCanonical.lowercase(Locale.ROOT))}"
        }
        if (!isSavedInternal) {
            refreshMediaStoreAfterLocalRename(context, sourceFile.absolutePath, destCanonical)
        }

        return RenamePdfResult.Success(
            newDocKey = newDocKey,
            newTitle = sanitizedTitle,
            newUriString = Uri.fromFile(destFile).toString(),
            newLocalPath = destCanonical
        )
    }

    private fun performFileRename(
        parentDir: File,
        sourceFile: File,
        destFile: File,
        targetDiskFileName: String,
        sameCaseOnly: Boolean
    ): Boolean = try {
        if (sameCaseOnly) {
            val tempFile = IntentPdfImporter.resolveConfinedTargetFile(
                parentDir,
                ".tmp_rename_${System.currentTimeMillis()}_$targetDiskFileName"
            )
            tempFile != null && sourceFile.renameTo(tempFile) && tempFile.renameTo(destFile)
        } else {
            sourceFile.renameTo(destFile)
        }
    } catch (_: Exception) {
        false
    }

    private fun refreshMediaStoreAfterLocalRename(context: Context, oldPath: String, newCanonicalPath: String) {
        runCatching {
            context.contentResolver.delete(
                MediaStore.Files.getContentUri("external"),
                "${MediaStore.MediaColumns.DATA} = ?",
                arrayOf(oldPath)
            )
        }
        runCatching {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(oldPath, newCanonicalPath),
                arrayOf(null, "application/pdf"),
                null
            )
        }
    }

    private fun renameViaContentUri(
        context: Context,
        document: PdfDocumentItem,
        uri: Uri,
        sanitizedTitle: String,
        sawMissingSourceFile: Boolean,
        localRenameAttemptedFailed: Boolean
    ): RenamePdfResult? {
        if (DocumentsContract.isDocumentUri(context, uri)) {
            return renameViaDocumentsContract(context, uri, sanitizedTitle)
        }
        if (uri.authority == MediaStore.AUTHORITY || uri.host == MediaStore.AUTHORITY) {
            return renameViaMediaStore(
                context = context,
                document = document,
                uri = uri,
                sanitizedTitle = sanitizedTitle,
                sawMissingSourceFile = sawMissingSourceFile,
                localRenameAttemptedFailed = localRenameAttemptedFailed
            )
        }
        return null
    }

    private fun renameViaDocumentsContract(context: Context, uri: Uri, sanitizedTitle: String): RenamePdfResult = try {
        val renamedUri = DocumentsContract.renameDocument(context.contentResolver, uri, sanitizedTitle)
        if (renamedUri != null) {
            RenamePdfResult.Success(
                newDocKey = "uri_${IntentPdfImporter.shortSha256(renamedUri.toString())}",
                newTitle = sanitizedTitle,
                newUriString = renamedUri.toString(),
                newLocalPath = null
            )
        } else {
            RenamePdfResult.Error(context.getString(R.string.error_rename_provider_unsupported))
        }
    } catch (_: SecurityException) {
        RenamePdfResult.Error(context.getString(R.string.error_rename_provider_denied))
    } catch (_: Exception) {
        RenamePdfResult.Error(context.getString(R.string.error_rename_provider_failed))
    }

    private fun renameViaMediaStore(
        context: Context,
        document: PdfDocumentItem,
        uri: Uri,
        sanitizedTitle: String,
        sawMissingSourceFile: Boolean,
        localRenameAttemptedFailed: Boolean
    ): RenamePdfResult = try {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, sanitizedTitle)
        }
        val updatedRows = context.contentResolver.update(uri, values, null, null)
        if (updatedRows > 0) {
            val (resolvedTitle, resolvedPath) = queryMediaStoreUpdatedMetadata(
                context = context,
                uri = uri,
                fallbackTitle = sanitizedTitle,
                fallbackPath = document.localPath
            )
            val preservedKey = if (document.docKey.startsWith("media_")) {
                document.docKey
            } else {
                "uri_${IntentPdfImporter.shortSha256(uri.toString())}"
            }
            RenamePdfResult.Success(
                newDocKey = preservedKey,
                newTitle = resolvedTitle,
                newUriString = uri.toString(),
                newLocalPath = resolvedPath
            )
        } else if (sawMissingSourceFile && !localRenameAttemptedFailed) {
            RenamePdfResult.Error(context.getString(R.string.error_rename_source_missing))
        } else {
            RenamePdfResult.Error(context.getString(R.string.error_rename_permission))
        }
    } catch (_: SecurityException) {
        RenamePdfResult.Error(context.getString(R.string.error_rename_scoped_storage))
    } catch (_: Exception) {
        RenamePdfResult.Error(context.getString(R.string.error_rename_mediastore_failed))
    }

    private fun queryMediaStoreUpdatedMetadata(
        context: Context,
        uri: Uri,
        fallbackTitle: String,
        fallbackPath: String?
    ): Pair<String, String?> {
        var resolvedTitle = fallbackTitle
        var resolvedPath = fallbackPath
        runCatching {
            @Suppress("DEPRECATION")
            val projection = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATA
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { resolvedTitle = it }
                    }
                    if (dataIdx >= 0) {
                        cursor.getString(dataIdx)?.takeIf { it.isNotBlank() }?.let { resolvedPath = it }
                    }
                }
            }
        }
        return resolvedTitle to resolvedPath
    }
}

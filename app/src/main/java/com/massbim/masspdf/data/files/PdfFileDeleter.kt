package com.massbim.masspdf.data.files

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.net.toUri
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import java.io.File
import kotlinx.coroutines.withContext

object PdfFileDeleter {

    suspend fun deletePhysicalFile(
        context: Context,
        uriString: String,
        localPath: String?,
        dispatchers: DispatcherProvider = DefaultDispatcherProvider()
    ): Boolean = withContext(dispatchers.io) {
        val targetFile = localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        var deleted = if (targetFile != null) {
            deleteTargetFileAndMediaStore(context, targetFile, uriString)
        } else {
            false
        }

        if (!deleted && uriString.isNotBlank()) {
            deleted = deleteByUriFallback(context, uriString.toUri())
            if (deleted && targetFile != null && targetFile.exists()) {
                deleted = runCatching { targetFile.delete() && !targetFile.exists() }.getOrDefault(false)
            }
            if (deleted && targetFile != null) {
                try {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        null,
                        null
                    )
                } catch (_: Exception) {
                    // Best-effort media store notification
                }
            }
        }
        deleted
    }

    private fun deleteTargetFileAndMediaStore(context: Context, targetFile: File, uriString: String): Boolean {
        var deleted = if (targetFile.exists()) {
            runCatching { targetFile.delete() && !targetFile.exists() }.getOrDefault(false)
        } else {
            false
        }

        val mediaRowsDeleted = runCatching {
            context.contentResolver.delete(
                MediaStore.Files.getContentUri("external"),
                "${MediaStore.MediaColumns.DATA} = ?",
                arrayOf(targetFile.absolutePath)
            )
        }.getOrDefault(0)

        if (!deleted && mediaRowsDeleted > 0 && !targetFile.exists()) {
            deleted = true
        }

        if (deleted && uriString.startsWith("content://", ignoreCase = true)) {
            runCatching {
                context.contentResolver.delete(uriString.toUri(), null, null)
            }
        }

        if (deleted) {
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(targetFile.absolutePath),
                    null,
                    null
                )
            }
        }
        return deleted
    }

    private fun deleteByUriFallback(context: Context, uri: Uri): Boolean {
        return when {
            uri.scheme.equals("file", ignoreCase = true) -> {
                val f = uri.path?.let { File(it) } ?: return false
                f.exists() && runCatching { f.delete() && !f.exists() }.getOrDefault(false)
            }
            uri.scheme.equals("content", ignoreCase = true) -> {
                val directDeleted = runCatching {
                    context.contentResolver.delete(uri, null, null) > 0
                }.getOrDefault(false)
                if (directDeleted) {
                    true
                } else {
                    runCatching {
                        DocumentsContract.isDocumentUri(context, uri) &&
                            DocumentsContract.deleteDocument(context.contentResolver, uri)
                    }.getOrDefault(false)
                }
            }
            else -> false
        }
    }
}

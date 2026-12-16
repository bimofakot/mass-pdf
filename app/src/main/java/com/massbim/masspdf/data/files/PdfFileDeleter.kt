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
        }
        deleted
    }

    private fun deleteTargetFileAndMediaStore(context: Context, targetFile: File, uriString: String): Boolean {
        var deleted = when {
            targetFile.exists() -> runCatching { targetFile.delete() }.getOrDefault(false)
            targetFile.parentFile?.canRead() == true -> true
            else -> false
        }

        val mediaRowsDeleted = runCatching {
            context.contentResolver.delete(
                MediaStore.Files.getContentUri("external"),
                "${MediaStore.MediaColumns.DATA} = ?",
                arrayOf(targetFile.absolutePath)
            )
        }.getOrDefault(0)

        if (!deleted && mediaRowsDeleted > 0 && uriString.isBlank()) {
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
                when {
                    f.exists() -> runCatching { f.delete() }.getOrDefault(false)
                    f.parentFile?.canRead() == true -> true
                    else -> false
                }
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

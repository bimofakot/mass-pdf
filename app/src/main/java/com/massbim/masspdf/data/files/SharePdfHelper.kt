package com.massbim.masspdf.data.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.massbim.masspdf.R
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

object SharePdfHelper {
    const val SHARED_DIR_NAME = "shared_pdfs"

    suspend fun shareOriginalPdf(
        context: Context,
        title: String,
        uriString: String,
        localPath: String?,
        dispatchers: DispatcherProvider = DefaultDispatcherProvider()
    ): Boolean = withContext(dispatchers.io) {
        try {
            val shareDir = File(context.cacheDir, SHARED_DIR_NAME).apply { mkdirs() }
            val safeName = IntentPdfImporter.sanitizePdfName(title)
            val directFile = localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            val contentUri = resolveShareUri(
                context = context,
                shareDir = shareDir,
                safeName = safeName,
                uriString = uriString,
                directFile = directFile
            ) ?: return@withContext false

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(
                shareIntent,
                context.getString(R.string.share_pdf)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(dispatchers.main) {
                context.startActivity(chooser)
            }
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveShareUri(
        context: Context,
        shareDir: File,
        safeName: String,
        uriString: String,
        directFile: File?
    ): Uri? {
        if (directFile != null) {
            return try {
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    directFile
                )
            } catch (_: IllegalArgumentException) {
                val copyFile = IntentPdfImporter.resolveConfinedTargetFile(
                    shareDir,
                    "share_${IntentPdfImporter.shortSha256(uriString)}_$safeName"
                ) ?: return null
                directFile.inputStream().use { input ->
                    IntentPdfImporter.copyWithSizeLimit(
                        input = input,
                        targetFile = copyFile,
                        maxBytes = IntentPdfImporter.MAX_IMPORT_PDF_BYTES
                    )
                }
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    copyFile
                )
            }
        }

        val outFile = IntentPdfImporter.resolveConfinedTargetFile(
            shareDir,
            "share_${IntentPdfImporter.shortSha256(uriString)}_$safeName"
        ) ?: return null
        context.contentResolver.openInputStream(uriString.toUri())?.use { input ->
            IntentPdfImporter.copyWithSizeLimit(
                input = input,
                targetFile = outFile,
                maxBytes = IntentPdfImporter.MAX_IMPORT_PDF_BYTES
            )
        } ?: return null
        if (!outFile.exists() || outFile.length() <= 0L) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }
}

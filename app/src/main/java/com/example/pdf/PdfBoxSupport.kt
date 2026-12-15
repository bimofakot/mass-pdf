package com.example.pdf

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean

sealed class PdfDecryptResult {
    data class Decrypted(val tempFile: File) : PdfDecryptResult()
    data object IncorrectPassword : PdfDecryptResult()
    data class Failed(val message: String) : PdfDecryptResult()
}

object PdfBoxSupport {
    private const val DECRYPTED_DIR_NAME = "decrypted_session"
    private val initialized = AtomicBoolean(false)

    fun ensureInitialized(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            try {
                PDFBoxResourceLoader.init(context.applicationContext)
            } catch (_: Throwable) {
                initialized.set(false)
            }
        }
    }

    fun getDecryptedSessionDir(context: Context): File {
        return File(context.cacheDir, DECRYPTED_DIR_NAME).apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    fun clearDecryptedSessionFiles(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, DECRYPTED_DIR_NAME)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    runCatching { file.delete() }
                }
            }
        }
    }

    fun openDocumentStream(context: Context, localFile: File?, uri: Uri?): InputStream? {
        val readableLocal = localFile?.takeIf { it.exists() && it.isFile && it.canRead() }
        if (readableLocal != null) {
            runCatching { return readableLocal.inputStream().buffered() }
        }
        val targetUri = uri?.takeIf { it.toString().isNotBlank() } ?: return null
        return runCatching { context.contentResolver.openInputStream(targetUri)?.buffered() }.getOrNull()
    }

    fun loadPdDocument(
        context: Context,
        localFile: File?,
        uri: Uri?,
        password: String?
    ): PDDocument {
        ensureInitialized(context)
        val readableLocal = localFile?.takeIf { it.exists() && it.isFile && it.canRead() }
        if (readableLocal != null) {
            return if (password.isNullOrEmpty()) {
                PDDocument.load(readableLocal)
            } else {
                PDDocument.load(readableLocal, password)
            }
        }

        val stream = openDocumentStream(context, null, uri)
            ?: throw IllegalStateException("Sumber dokumen PDF tidak dapat diakses.")
        return stream.use { input ->
            if (password.isNullOrEmpty()) {
                PDDocument.load(input)
            } else {
                PDDocument.load(input, password)
            }
        }
    }

    /**
     * Decrypts a password-protected PDF into a private session-only cache file so Android 8–14
     * devices without LoadParams/PdfRendererPreV can still render pages natively via PdfRenderer.
     */
    fun decryptToSessionFile(
        context: Context,
        localFile: File?,
        uri: Uri?,
        password: String
    ): PdfDecryptResult {
        ensureInitialized(context)
        val sessionDir = getDecryptedSessionDir(context)
        val outFile = File(sessionDir, "session_${System.nanoTime()}.pdf")

        return try {
            loadPdDocument(context, localFile, uri, password).use { pdDoc ->
                pdDoc.isAllSecurityToBeRemoved = true
                pdDoc.save(outFile)
            }
            if (!outFile.exists() || outFile.length() <= 0L) {
                runCatching { outFile.delete() }
                PdfDecryptResult.Failed("Gagal membuka PDF terenkripsi dengan kata sandi tersebut.")
            } else {
                PdfDecryptResult.Decrypted(outFile)
            }
        } catch (_: InvalidPasswordException) {
            runCatching { outFile.delete() }
            PdfDecryptResult.IncorrectPassword
        } catch (_: OutOfMemoryError) {
            runCatching { outFile.delete() }
            PdfDecryptResult.Failed("Memori perangkat tidak cukup untuk mendekripsi PDF ini.")
        } catch (_: Throwable) {
            runCatching { outFile.delete() }
            PdfDecryptResult.Failed("Dokumen PDF terenkripsi ini tidak dapat didekripsi.")
        }
    }
}

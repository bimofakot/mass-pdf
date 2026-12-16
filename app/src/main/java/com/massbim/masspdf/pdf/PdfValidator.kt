package com.massbim.masspdf.pdf

import android.content.Context
import android.net.Uri
import com.massbim.masspdf.R
import java.io.File
import java.io.InputStream

sealed class PdfValidationResult {
    data object Valid : PdfValidationResult()
    data class Invalid(val message: String) : PdfValidationResult()
}

object PdfValidator {
    private val PDF_MAGIC = "%PDF-".toByteArray(Charsets.US_ASCII)

    internal fun hasPdfMagicHeader(stream: InputStream): Boolean {
        val header = ByteArray(PDF_MAGIC.size)
        var totalRead = 0
        var zeroReads = 0
        var reachedEnd = false
        while (totalRead < header.size && !reachedEnd) {
            val read = stream.read(header, totalRead, header.size - totalRead)
            when {
                read == -1 -> reachedEnd = true
                read == 0 -> {
                    zeroReads++
                    if (zeroReads > 3) reachedEnd = true
                }
                else -> {
                    zeroReads = 0
                    totalRead += read
                }
            }
        }
        return totalRead == header.size && header.contentEquals(PDF_MAGIC)
    }

    fun validateFile(file: File, context: Context? = null): PdfValidationResult {
        if (!file.exists()) {
            return PdfValidationResult.Invalid(
                context?.getString(R.string.error_pdf_not_found)
                    ?: "File PDF tidak ditemukan atau sudah dipindahkan."
            )
        }
        if (file.length() <= 0L) {
            return PdfValidationResult.Invalid(
                context?.getString(R.string.error_pdf_empty)
                    ?: "File PDF ini kosong (0 byte) sehingga tidak bisa dibuka."
            )
        }
        return try {
            file.inputStream().use { stream ->
                if (!hasPdfMagicHeader(stream)) {
                    PdfValidationResult.Invalid(
                        context?.getString(R.string.error_pdf_invalid_format)
                            ?: "Format file tidak valid. Pastikan file ini benar-benar dokumen PDF."
                    )
                } else {
                    PdfValidationResult.Valid
                }
            }
        } catch (_: Exception) {
            PdfValidationResult.Invalid(
                context?.getString(R.string.error_pdf_read_failed)
                    ?: "Gagal membaca file PDF. File mungkin rusak atau tidak dapat diakses."
            )
        }
    }

    fun validateUriHeader(context: Context, uri: Uri): PdfValidationResult {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length == 0L) {
                    return PdfValidationResult.Invalid(context.getString(R.string.error_pdf_empty))
                }
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (!hasPdfMagicHeader(stream)) {
                    PdfValidationResult.Invalid(context.getString(R.string.error_pdf_invalid_or_corrupt))
                } else {
                    PdfValidationResult.Valid
                }
            } ?: PdfValidationResult.Invalid(context.getString(R.string.error_pdf_no_read_permission))
        } catch (_: SecurityException) {
            PdfValidationResult.Invalid(context.getString(R.string.error_pdf_security_denied))
        } catch (_: Exception) {
            PdfValidationResult.Invalid(context.getString(R.string.error_pdf_cannot_open_reselect))
        }
    }
}

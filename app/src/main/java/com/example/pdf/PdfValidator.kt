package com.example.pdf

import android.content.Context
import android.net.Uri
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
        while (totalRead < header.size) {
            val read = stream.read(header, totalRead, header.size - totalRead)
            if (read == -1) break
            if (read == 0) {
                if (++zeroReads > 3) break
                continue
            }
            zeroReads = 0
            totalRead += read
        }
        return totalRead == header.size && header.contentEquals(PDF_MAGIC)
    }

    fun validateFile(file: File): PdfValidationResult {
        if (!file.exists()) {
            return PdfValidationResult.Invalid("File PDF tidak ditemukan atau sudah dipindahkan.")
        }
        if (file.length() <= 0L) {
            return PdfValidationResult.Invalid("File PDF ini kosong (0 byte) sehingga tidak bisa dibuka.")
        }
        return try {
            file.inputStream().use { stream ->
                if (!hasPdfMagicHeader(stream)) {
                    PdfValidationResult.Invalid(
                        "Format file tidak valid. Pastikan file ini benar-benar dokumen PDF yang tidak rusak."
                    )
                } else {
                    PdfValidationResult.Valid
                }
            }
        } catch (e: Exception) {
            PdfValidationResult.Invalid("Gagal membaca file PDF. File mungkin rusak atau tidak dapat diakses.")
        }
    }

    fun validateUriHeader(context: Context, uri: Uri): PdfValidationResult {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length == 0L) {
                    return PdfValidationResult.Invalid("File PDF ini kosong (0 byte) sehingga tidak bisa dibuka.")
                }
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (!hasPdfMagicHeader(stream)) {
                    PdfValidationResult.Invalid(
                        "File ini bukan dokumen PDF yang valid atau isinya rusak."
                    )
                } else {
                    PdfValidationResult.Valid
                }
            } ?: PdfValidationResult.Invalid("Aplikasi tidak mendapat izin membaca file ini.")
        } catch (e: SecurityException) {
            PdfValidationResult.Invalid("Izin akses ke file PDF ditolak oleh sistem.")
        } catch (e: Exception) {
            PdfValidationResult.Invalid("Tidak dapat membuka file PDF ini. Coba pilih ulang file-nya.")
        }
    }
}

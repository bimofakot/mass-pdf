package com.massbim.masspdf.pdf

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.massbim.masspdf.R
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.Executors

sealed class PdfPrintLaunchResult {
    data object Launched : PdfPrintLaunchResult()
    data class Error(val message: String) : PdfPrintLaunchResult()
}

object PdfPrintHelper {
    private val printExecutor = Executors.newSingleThreadExecutor()

    fun printDocument(activity: Activity?, documentTitle: String, source: ActivePdfSource?): PdfPrintLaunchResult {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            val msg = activity?.getString(R.string.error_print_reader_not_ready)
                ?: "Layar pembaca belum siap untuk mencetak."
            return PdfPrintLaunchResult.Error(msg)
        }
        if (source == null) {
            return PdfPrintLaunchResult.Error(activity.getString(R.string.error_print_doc_not_ready))
        }

        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return PdfPrintLaunchResult.Error(
                activity.getString(R.string.error_print_service_unavailable)
            )

        val safeTitle = sanitizeJobName(
            title = documentTitle,
            fallbackTitle = activity.getString(R.string.print_default_job_name)
        )
        val adapter = PdfStreamPrintAdapter(
            appContext = activity.applicationContext,
            jobName = safeTitle,
            source = source
        )

        return try {
            printManager.print(safeTitle, adapter, PrintAttributes.Builder().build())
            PdfPrintLaunchResult.Launched
        } catch (_: Throwable) {
            PdfPrintLaunchResult.Error(activity.getString(R.string.error_print_dialog_failed))
        }
    }

    internal fun sanitizeJobName(title: String, fallbackTitle: String = "Dokumen PDF"): String {
        val cleaned = title.replace(Regex("""[\r\n\t]+"""), " ").trim()
        return if (cleaned.isNotEmpty()) cleaned.take(80) else fallbackTitle
    }

    private class PdfStreamPrintAdapter(
        private val appContext: Context,
        private val jobName: String,
        private val source: ActivePdfSource
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }

            val pageCount = if (source.pageCount > 0) {
                source.pageCount
            } else {
                PrintDocumentInfo.PAGE_COUNT_UNKNOWN
            }

            val info = PrintDocumentInfo.Builder(jobName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount)
                .build()

            callback?.onLayoutFinished(info, true)
        }

        private sealed interface WriteOutcome {
            data object Finished : WriteOutcome
            data object Cancelled : WriteOutcome
            data class Failed(val reason: String) : WriteOutcome
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            if (destination == null) {
                callback?.onWriteFailed(appContext.getString(R.string.error_print_destination_missing))
                return
            }

            if (cancellationSignal?.isCanceled == true) {
                runCatching { destination.close() }
                callback?.onWriteCancelled()
                return
            }

            printExecutor.execute {
                var inputStream: InputStream? = null
                var tempDecryptedFile: File? = null

                val outcome: WriteOutcome = try {
                    destination.use { pfd ->
                        if (cancellationSignal?.isCanceled == true) {
                            return@use WriteOutcome.Cancelled
                        }

                        inputStream = openPrintableStream(
                            onTempFileCreated = { tempDecryptedFile = it }
                        )
                        val input = inputStream ?: return@use WriteOutcome.Failed(
                            appContext.getString(R.string.error_print_doc_unreadable)
                        )

                        FileOutputStream(pfd.fileDescriptor).use { output ->
                            val buffer = ByteArray(COPY_BUFFER_BYTES)
                            while (true) {
                                if (cancellationSignal?.isCanceled == true) {
                                    return@use WriteOutcome.Cancelled
                                }
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                            }
                            output.flush()
                        }

                        if (cancellationSignal?.isCanceled == true) {
                            WriteOutcome.Cancelled
                        } else {
                            WriteOutcome.Finished
                        }
                    }
                } catch (_: OutOfMemoryError) {
                    WriteOutcome.Failed(appContext.getString(R.string.error_print_oom))
                } catch (_: Throwable) {
                    if (cancellationSignal?.isCanceled == true) {
                        WriteOutcome.Cancelled
                    } else {
                        WriteOutcome.Failed(appContext.getString(R.string.error_print_write_failed))
                    }
                } finally {
                    runCatching { inputStream?.close() }
                    tempDecryptedFile?.let { file ->
                        runCatching { file.delete() }
                    }
                }

                when (outcome) {
                    WriteOutcome.Finished -> callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    WriteOutcome.Cancelled -> callback?.onWriteCancelled()
                    is WriteOutcome.Failed -> callback?.onWriteFailed(outcome.reason)
                }
            }
        }

        private fun openPrintableStream(onTempFileCreated: (File) -> Unit): InputStream? {
            val password = source.password
            if (!password.isNullOrEmpty()) {
                val decrypted = PdfBoxSupport.decryptToSessionFile(
                    context = appContext,
                    localFile = source.localFile,
                    uri = source.uri,
                    password = password
                )
                if (decrypted is PdfDecryptResult.Decrypted) {
                    onTempFileCreated(decrypted.tempFile)
                    return decrypted.tempFile.inputStream().buffered()
                }
            }
            return PdfBoxSupport.openDocumentStream(
                context = appContext,
                localFile = source.localFile,
                uri = source.uri
            )
        }
    }

    private const val COPY_BUFFER_BYTES = 16 * 1024
}

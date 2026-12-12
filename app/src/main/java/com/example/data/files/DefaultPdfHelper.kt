package com.example.data.files

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

sealed class DefaultPdfStatus {
    data object IsDefault : DefaultPdfStatus()
    data object NotSet : DefaultPdfStatus()
    data class LockedToOther(
        val packageName: String,
        val appLabel: String
    ) : DefaultPdfStatus()
}

object DefaultPdfHelper {

    fun checkDefaultPdfHandler(context: Context): DefaultPdfStatus {
        return try {
            val sampleFile = ensureSamplePdfFile(context)
            val sampleUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                sampleFile
            )
            val probeIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(sampleUri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(
                    probeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(
                    probeIntent,
                    PackageManager.MATCH_DEFAULT_ONLY
                )
            }

            val resolvedPkg = resolveInfo?.activityInfo?.packageName
            when {
                resolvedPkg == null ||
                    resolvedPkg == "android" ||
                    resolvedPkg.contains("resolver", ignoreCase = true) ||
                    resolvedPkg.contains("intentresolver", ignoreCase = true) -> {
                    DefaultPdfStatus.NotSet
                }
                resolvedPkg == context.packageName -> DefaultPdfStatus.IsDefault
                else -> {
                    val label = try {
                        val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            context.packageManager.getApplicationInfo(
                                resolvedPkg,
                                PackageManager.ApplicationInfoFlags.of(0L)
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            context.packageManager.getApplicationInfo(resolvedPkg, 0)
                        }
                        context.packageManager.getApplicationLabel(appInfo).toString()
                    } catch (_: Exception) {
                        resolvedPkg
                    }
                    DefaultPdfStatus.LockedToOther(
                        packageName = resolvedPkg,
                        appLabel = label
                    )
                }
            }
        } catch (_: Exception) {
            DefaultPdfStatus.NotSet
        }
    }

    fun openSamplePdfForDefaultChooser(context: Context): Boolean {
        return try {
            val sampleFile = ensureSamplePdfFile(context)
            val sampleUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                sampleFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(sampleUri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openAppDetailsSettings(context: Context, packageName: String): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun ensureSamplePdfFile(context: Context): File {
        val sampleDir = File(context.cacheDir, "sample").apply { mkdirs() }
        val file = File(sampleDir, "Contoh_Mass_PDF.pdf")
        if (file.exists() && file.length() > 0L) return file

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4ED8")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 15f
        }

        canvas.drawText("Mass PDF — Dokumen Contoh", 56f, 110f, titlePaint)
        canvas.drawText(
            "Jika jendela pilihan aplikasi muncul, pilih Mass PDF lalu ketuk 'Selalu'.",
            56f,
            165f,
            bodyPaint
        )
        canvas.drawText(
            "Setelah itu, file PDF dari WhatsApp atau Unduhan otomatis terbuka di sini.",
            56f,
            195f,
            bodyPaint
        )

        pdf.finishPage(page)
        FileOutputStream(file).use { out ->
            pdf.writeTo(out)
        }
        pdf.close()
        return file
    }
}

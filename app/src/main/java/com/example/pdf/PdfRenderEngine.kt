package com.example.pdf

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class PdfPageDimension(
    val width: Int,
    val height: Int
) {
    val aspectRatio: Float
        get() = if (height > 0) width.toFloat() / height.toFloat() else 0.707f
}

sealed class PdfOpenResult {
    data class Success(
        val docKey: String,
        val pageCount: Int
    ) : PdfOpenResult()

    data class Error(val message: String) : PdfOpenResult()
}

class PdfRenderEngine(private val context: Context) {

    private val renderMutex = Mutex()
    private var parcelFileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var currentDocKey: String = ""
    private val pageDimensions = ConcurrentHashMap<Int, PdfPageDimension>()

    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val isLowRamDevice: Boolean =
        activityManager?.isLowRamDevice == true || maxMemoryKb <= LOW_RAM_HEAP_THRESHOLD_KB
    val maxAllowedRenderWidthPx: Int =
        if (isLowRamDevice) LOW_RAM_MAX_RENDER_WIDTH_PX else MAX_RENDER_WIDTH_PX

    private val cacheSizeKb = if (isLowRamDevice) {
        minOf(maxMemoryKb / 8, 24 * 1024)
    } else {
        minOf(maxMemoryKb / 6, 48 * 1024)
    }

    private val bitmapCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return (bitmap.byteCount / 1024).coerceAtLeast(1)
        }
    }

    suspend fun openDocument(
        docKey: String,
        localFile: File?,
        uri: Uri?
    ): PdfOpenResult = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            closeInternal()

            val readableLocal = localFile?.takeIf { it.exists() && it.isFile && it.canRead() }
            val fallbackUri = uri?.takeIf {
                it.toString().isNotBlank() && !it.scheme.equals("file", ignoreCase = true)
            }

            if (readableLocal != null) {
                val localAttempt = openValidatedDescriptor(
                    docKey = docKey,
                    validate = { PdfValidator.validateFile(readableLocal) },
                    openPfd = {
                        ParcelFileDescriptor.open(
                            readableLocal,
                            ParcelFileDescriptor.MODE_READ_ONLY
                        )
                    }
                )
                if (localAttempt is PdfOpenResult.Success || fallbackUri == null) {
                    return@withLock localAttempt
                }
            }

            val targetUri = uri?.takeIf { it.toString().isNotBlank() }
                ?: return@withLock PdfOpenResult.Error("Sumber dokumen PDF tidak ditemukan.")

            openValidatedDescriptor(
                docKey = docKey,
                validate = { PdfValidator.validateUriHeader(context, targetUri) },
                openPfd = { context.contentResolver.openFileDescriptor(targetUri, "r") }
            )
        }
    }

    private fun openValidatedDescriptor(
        docKey: String,
        validate: () -> PdfValidationResult,
        openPfd: () -> ParcelFileDescriptor?
    ): PdfOpenResult {
        val validation = try {
            validate()
        } catch (_: Throwable) {
            PdfValidationResult.Invalid("Gagal membaca dokumen PDF.")
        }
        if (validation is PdfValidationResult.Invalid) {
            return PdfOpenResult.Error(validation.message)
        }

        return try {
            val pfd = openPfd() ?: return PdfOpenResult.Error(
                "Tidak dapat mengakses file PDF. Pastikan file masih tersedia."
            )

            val renderer = PdfRenderer(pfd)
            if (renderer.pageCount <= 0) {
                renderer.close()
                pfd.close()
                return PdfOpenResult.Error("Dokumen PDF ini tidak memiliki halaman.")
            }

            parcelFileDescriptor = pfd
            pdfRenderer = renderer
            currentDocKey = docKey
            pageDimensions.clear()

            // Pre-measure first page synchronously so initial viewport ratio is exact
            renderer.openPage(0).use { firstPage ->
                pageDimensions[0] = PdfPageDimension(firstPage.width, firstPage.height)
            }

            PdfOpenResult.Success(
                docKey = docKey,
                pageCount = renderer.pageCount
            )
        } catch (e: SecurityException) {
            closeInternal()
            PdfOpenResult.Error(
                "PDF ini dikunci kata sandi atau terenkripsi. Mass PDF belum bisa membuka PDF berpassword."
            )
        } catch (e: IOException) {
            closeInternal()
            PdfOpenResult.Error(
                "File PDF tidak dapat dibuka karena rusak atau formatnya tidak didukung."
            )
        } catch (_: OutOfMemoryError) {
            closeInternal()
            PdfOpenResult.Error(
                "Memori perangkat tidak cukup untuk membuka dokumen PDF ini."
            )
        } catch (_: Throwable) {
            closeInternal()
            PdfOpenResult.Error(
                "Terjadi kendala saat membuka dokumen PDF ini."
            )
        }
    }

    suspend fun getPageDimension(pageIndex: Int): PdfPageDimension = withContext(Dispatchers.IO) {
        pageDimensions[pageIndex]?.let { return@withContext it }
        renderMutex.withLock {
            pageDimensions[pageIndex]?.let { return@withLock it }
            val renderer = pdfRenderer ?: return@withLock PdfPageDimension(595, 842)
            if (pageIndex !in 0 until renderer.pageCount) {
                return@withLock PdfPageDimension(595, 842)
            }
            try {
                renderer.openPage(pageIndex).use { page ->
                    val dim = PdfPageDimension(page.width, page.height)
                    pageDimensions[pageIndex] = dim
                    dim
                }
            } catch (_: Exception) {
                PdfPageDimension(595, 842)
            }
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        autoCropMargins: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        val clampedWidth = targetWidthPx.coerceIn(240, maxAllowedRenderWidthPx)
        val cacheKey = "$currentDocKey:$pageIndex:$clampedWidth:${if (autoCropMargins) 1 else 0}"

        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { cached ->
            return@withContext cached
        }

        renderMutex.withLock {
            bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { cached ->
                return@withLock cached
            }

            val renderer = pdfRenderer ?: return@withLock null
            if (pageIndex !in 0 until renderer.pageCount) return@withLock null

            var page: PdfRenderer.Page? = null
            var rawBitmap: Bitmap? = null
            try {
                page = renderer.openPage(pageIndex)
                val pWidth = page.width.coerceAtLeast(1)
                val pHeight = page.height.coerceAtLeast(1)
                pageDimensions[pageIndex] = PdfPageDimension(pWidth, pHeight)

                val outWidth = clampedWidth
                val outHeight = ((outWidth.toFloat() / pWidth.toFloat()) * pHeight)
                    .roundToInt()
                    .coerceIn(1, MAX_RENDER_HEIGHT_PX)

                val rendered = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
                rawBitmap = rendered
                val canvas = Canvas(rendered)
                // Always fill solid white before rendering so transparent PDFs remain readable in dark mode
                canvas.drawColor(Color.WHITE)
                page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                val finalBitmap = if (autoCropMargins) {
                    cropWhiteMargins(rendered)
                } else {
                    rendered
                }
                if (finalBitmap !== rendered && !rendered.isRecycled) {
                    rendered.recycle()
                }
                rawBitmap = null

                bitmapCache.put(cacheKey, finalBitmap)
                finalBitmap
            } catch (_: OutOfMemoryError) {
                if (rawBitmap != null && !rawBitmap.isRecycled) {
                    rawBitmap.recycle()
                }
                bitmapCache.evictAll()
                null
            } catch (_: Throwable) {
                if (rawBitmap != null && !rawBitmap.isRecycled) {
                    rawBitmap.recycle()
                }
                null
            } finally {
                try {
                    page?.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun clearMemoryCache() {
        bitmapCache.evictAll()
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            closeInternal()
        }
    }

    private fun closeInternal() {
        try {
            pdfRenderer?.close()
        } catch (_: Exception) {
        }
        try {
            parcelFileDescriptor?.close()
        } catch (_: Exception) {
        }
        pdfRenderer = null
        parcelFileDescriptor = null
        currentDocKey = ""
        pageDimensions.clear()
        bitmapCache.evictAll()
    }

    companion object {
        const val MAX_RENDER_WIDTH_PX = 2048
        const val LOW_RAM_MAX_RENDER_WIDTH_PX = 1440
        const val MAX_RENDER_HEIGHT_PX = 4096
        const val LOW_RAM_HEAP_THRESHOLD_KB = 256 * 1024

        fun extractPageCount(context: Context, uriString: String, localPath: String?): Int {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            return try {
                val file = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile && it.canRead() }
                pfd = if (file != null && PdfValidator.validateFile(file) is PdfValidationResult.Valid) {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    val uri = Uri.parse(uriString)
                    if (PdfValidator.validateUriHeader(context, uri) !is PdfValidationResult.Valid) {
                        return -1
                    }
                    context.contentResolver.openFileDescriptor(uri, "r")
                } ?: return -1

                renderer = PdfRenderer(pfd)
                renderer.pageCount.takeIf { it > 0 } ?: -1
            } catch (_: Throwable) {
                -1
            } finally {
                try {
                    renderer?.close()
                } catch (_: Exception) {
                }
                try {
                    pfd?.close()
                } catch (_: Exception) {
                }
            }
        }

        /**
         * ColorMatrix inverter mapping #FFFFFF paper -> #121212 deep dark background
         * and #000000 ink -> #E4E4E4 soft light text to eliminate eye strain.
         */
        val NightModeColorFilter: ColorFilter by lazy {
            val scale = -210f / 255f
            val offset = 228f
            val matrix = ColorMatrix(
                floatArrayOf(
                    scale, 0f, 0f, 0f, offset,
                    0f, scale, 0f, 0f, offset,
                    0f, 0f, scale, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorFilter.colorMatrix(matrix)
        }

        /**
         * Warm Sepia ColorMatrix mapping #FFFFFF paper -> #FBF0D9 cream book page
         * and #000000 ink -> #451A03 rich espresso brown for comfortable long reading.
         */
        val SepiaModeColorFilter: ColorFilter by lazy {
            val matrix = ColorMatrix(
                floatArrayOf(
                    182f / 255f, 0f, 0f, 0f, 69f,
                    0f, 214f / 255f, 0f, 0f, 26f,
                    0f, 0f, 214f / 255f, 0f, 3f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorFilter.colorMatrix(matrix)
        }

        internal fun computeContentCropRect(bitmap: Bitmap): android.graphics.Rect? {
            val w = bitmap.width
            val h = bitmap.height
            if (w < 64 || h < 64) return null

            val stepX = (w / 320).coerceIn(1, 4)
            val stepY = (h / 420).coerceIn(1, 4)
            val rowBuffer = IntArray(w)

            var minX = w
            var minY = h
            var maxX = -1
            var maxY = -1

            var y = 0
            while (y < h) {
                bitmap.getPixels(rowBuffer, 0, w, 0, y, w, 1)
                var x = 0
                while (x < w) {
                    val pixel = rowBuffer[x]
                    val r = (pixel shr 16) and 0xFF
                    val g = (pixel shr 8) and 0xFF
                    val b = pixel and 0xFF
                    // Non-near-white content pixel
                    if (r < 244 || g < 244 || b < 244) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                    x += stepX
                }
                y += stepY
            }

            if (maxX < minX || maxY < minY) return null

            val padX = (w * 0.025f).roundToInt().coerceAtLeast(8)
            val padY = (h * 0.025f).roundToInt().coerceAtLeast(8)
            val left = (minX - padX).coerceAtLeast(0)
            val top = (minY - padY).coerceAtLeast(0)
            val right = (maxX + padX + 1).coerceAtMost(w)
            val bottom = (maxY + padY + 1).coerceAtMost(h)

            val cropW = right - left
            val cropH = bottom - top
            if (cropW < (w * 0.25f) || cropH < (h * 0.20f)) return null
            if (cropW >= (w * 0.96f) && cropH >= (h * 0.96f)) return null

            return android.graphics.Rect(left, top, right, bottom)
        }

        internal fun cropWhiteMargins(source: Bitmap): Bitmap {
            val rect = computeContentCropRect(source) ?: return source
            return try {
                Bitmap.createBitmap(source, rect.left, rect.top, rect.width(), rect.height())
            } catch (_: OutOfMemoryError) {
                source
            } catch (_: Throwable) {
                source
            }
        }
    }
}

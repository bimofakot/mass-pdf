package com.example.pdf

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.PdfRendererPreV
import android.graphics.pdf.RenderParams
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresExtension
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

data class ActivePdfSource(
    val docKey: String,
    val localFile: File?,
    val uri: Uri?,
    val password: String?,
    val pageCount: Int,
    val supportsNativeSearch: Boolean
)

data class NativePageSearchHit(
    val matchCount: Int,
    val pageText: String
)

sealed class PdfOpenResult {
    data class Success(
        val docKey: String,
        val pageCount: Int
    ) : PdfOpenResult()

    data class PasswordRequired(
        val isIncorrectRetry: Boolean = false
    ) : PdfOpenResult()

    data class Error(val message: String) : PdfOpenResult()
}

private interface PdfRendererBackend {
    val pageCount: Int
    val supportsNativeSearch: Boolean
    fun getPageDimension(pageIndex: Int): PdfPageDimension
    fun renderPage(pageIndex: Int, bitmap: Bitmap)
    fun searchPageNative(pageIndex: Int, query: String): NativePageSearchHit?
    fun close()
}

private class LegacyPdfRendererBackend(
    private val renderer: PdfRenderer
) : PdfRendererBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override val supportsNativeSearch: Boolean = false

    override fun getPageDimension(pageIndex: Int): PdfPageDimension {
        return renderer.openPage(pageIndex).use { page ->
            PdfPageDimension(page.width, page.height)
        }
    }

    override fun renderPage(pageIndex: Int, bitmap: Bitmap) {
        renderer.openPage(pageIndex).use { page ->
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    override fun searchPageNative(pageIndex: Int, query: String): NativePageSearchHit? = null

    override fun close() {
        renderer.close()
    }
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private class ModernPdfRendererBackend(
    private val renderer: PdfRenderer
) : PdfRendererBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override val supportsNativeSearch: Boolean = true

    override fun getPageDimension(pageIndex: Int): PdfPageDimension {
        return renderer.openPage(pageIndex).use { page ->
            PdfPageDimension(page.width, page.height)
        }
    }

    override fun renderPage(pageIndex: Int, bitmap: Bitmap) {
        renderer.openPage(pageIndex).use { page ->
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    override fun searchPageNative(pageIndex: Int, query: String): NativePageSearchHit? {
        if (pageIndex !in 0 until renderer.pageCount) return null
        return renderer.openPage(pageIndex).use { page ->
            val matches = page.searchText(query)
            val text = if (matches.isNotEmpty()) {
                page.textContents.joinToString(" ") { it.text }
            } else {
                ""
            }
            NativePageSearchHit(matchCount = matches.size, pageText = text)
        }
    }

    override fun close() {
        renderer.close()
    }
}

@RequiresApi(Build.VERSION_CODES.R)
@RequiresExtension(extension = Build.VERSION_CODES.S, version = 13)
private class PreVExtensionPdfRendererBackend(
    private val renderer: PdfRendererPreV
) : PdfRendererBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override val supportsNativeSearch: Boolean = true

    override fun getPageDimension(pageIndex: Int): PdfPageDimension {
        return renderer.openPage(pageIndex).use { page ->
            PdfPageDimension(page.width, page.height)
        }
    }

    override fun renderPage(pageIndex: Int, bitmap: Bitmap) {
        renderer.openPage(pageIndex).use { page ->
            val params = RenderParams.Builder(RenderParams.RENDER_MODE_FOR_DISPLAY).build()
            page.render(bitmap, null, null, params)
        }
    }

    override fun searchPageNative(pageIndex: Int, query: String): NativePageSearchHit? {
        if (pageIndex !in 0 until renderer.pageCount) return null
        return renderer.openPage(pageIndex).use { page ->
            val matches = page.searchText(query)
            val text = if (matches.isNotEmpty()) {
                page.textContents.joinToString(" ") { it.text }
            } else {
                ""
            }
            NativePageSearchHit(matchCount = matches.size, pageText = text)
        }
    }

    override fun close() {
        renderer.close()
    }
}

class PdfRenderEngine(private val context: Context) {

    private val renderMutex = Mutex()
    private var parcelFileDescriptor: ParcelFileDescriptor? = null
    private var rendererBackend: PdfRendererBackend? = null
    private var decryptedSessionFile: File? = null
    private var currentDocKey: String = ""
    private var currentSourceFile: File? = null
    private var currentSourceUri: Uri? = null
    private var currentPassword: String? = null
    private val pageDimensions = ConcurrentHashMap<Int, PdfPageDimension>()

    init {
        // Ensure no leftover decrypted temp file survives a previous abrupt process kill
        PdfBoxSupport.clearDecryptedSessionFiles(context)
    }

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
        uri: Uri?,
        password: String? = null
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
                    sourceFile = readableLocal,
                    sourceUri = uri,
                    password = password,
                    validate = { PdfValidator.validateFile(readableLocal) },
                    openPfd = {
                        ParcelFileDescriptor.open(
                            readableLocal,
                            ParcelFileDescriptor.MODE_READ_ONLY
                        )
                    }
                )
                if (localAttempt is PdfOpenResult.Success ||
                    localAttempt is PdfOpenResult.PasswordRequired ||
                    fallbackUri == null
                ) {
                    return@withLock localAttempt
                }
            }

            val targetUri = uri?.takeIf { it.toString().isNotBlank() }
                ?: return@withLock PdfOpenResult.Error("Sumber dokumen PDF tidak ditemukan.")

            openValidatedDescriptor(
                docKey = docKey,
                sourceFile = readableLocal,
                sourceUri = targetUri,
                password = password,
                validate = { PdfValidator.validateUriHeader(context, targetUri) },
                openPfd = { context.contentResolver.openFileDescriptor(targetUri, "r") }
            )
        }
    }

    private fun openValidatedDescriptor(
        docKey: String,
        sourceFile: File?,
        sourceUri: Uri?,
        password: String?,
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

        var pfd: ParcelFileDescriptor? = null
        var backend: PdfRendererBackend? = null
        var tempDecrypted: File? = null

        return try {
            pfd = openPfd() ?: return PdfOpenResult.Error(
                "Tidak dapat mengakses file PDF. Pastikan file masih tersedia."
            )

            backend = try {
                createBackend(pfd, password)
            } catch (_: SecurityException) {
                runCatching { pfd.close() }
                pfd = null

                if (password == null) {
                    return PdfOpenResult.PasswordRequired(isIncorrectRetry = false)
                }

                if (supportsNativePasswordLoadParams()) {
                    return PdfOpenResult.PasswordRequired(isIncorrectRetry = true)
                }

                when (val decrypted = PdfBoxSupport.decryptToSessionFile(context, sourceFile, sourceUri, password)) {
                    is PdfDecryptResult.IncorrectPassword -> {
                        return PdfOpenResult.PasswordRequired(isIncorrectRetry = true)
                    }
                    is PdfDecryptResult.Failed -> {
                        return PdfOpenResult.Error(decrypted.message)
                    }
                    is PdfDecryptResult.Decrypted -> {
                        tempDecrypted = decrypted.tempFile
                        val decryptedPfd = ParcelFileDescriptor.open(
                            decrypted.tempFile,
                            ParcelFileDescriptor.MODE_READ_ONLY
                        )
                        pfd = decryptedPfd
                        LegacyPdfRendererBackend(PdfRenderer(decryptedPfd))
                    }
                }
            }

            if (backend.pageCount <= 0) {
                backend.close()
                pfd?.close()
                tempDecrypted?.let { runCatching { it.delete() } }
                return PdfOpenResult.Error("Dokumen PDF ini tidak memiliki halaman.")
            }

            parcelFileDescriptor = pfd
            rendererBackend = backend
            decryptedSessionFile = tempDecrypted
            currentDocKey = docKey
            currentSourceFile = sourceFile
            currentSourceUri = sourceUri
            currentPassword = password
            pageDimensions.clear()

            // Pre-measure first page synchronously so initial viewport ratio is exact
            pageDimensions[0] = backend.getPageDimension(0)

            PdfOpenResult.Success(
                docKey = docKey,
                pageCount = backend.pageCount
            )
        } catch (_: SecurityException) {
            runCatching { backend?.close() }
            runCatching { pfd?.close() }
            tempDecrypted?.let { runCatching { it.delete() } }
            closeInternal()
            PdfOpenResult.PasswordRequired(isIncorrectRetry = !password.isNullOrEmpty())
        } catch (_: IOException) {
            runCatching { backend?.close() }
            runCatching { pfd?.close() }
            tempDecrypted?.let { runCatching { it.delete() } }
            closeInternal()
            PdfOpenResult.Error(
                "File PDF tidak dapat dibuka karena rusak atau formatnya tidak didukung."
            )
        } catch (_: OutOfMemoryError) {
            runCatching { backend?.close() }
            runCatching { pfd?.close() }
            tempDecrypted?.let { runCatching { it.delete() } }
            closeInternal()
            PdfOpenResult.Error(
                "Memori perangkat tidak cukup untuk membuka dokumen PDF ini."
            )
        } catch (_: Throwable) {
            runCatching { backend?.close() }
            runCatching { pfd?.close() }
            tempDecrypted?.let { runCatching { it.delete() } }
            closeInternal()
            PdfOpenResult.Error(
                "Terjadi kendala saat membuka dokumen PDF ini."
            )
        }
    }

    private fun createBackend(
        pfd: ParcelFileDescriptor,
        password: String?
    ): PdfRendererBackend {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val renderer = if (!password.isNullOrEmpty()) {
                val loadParams = LoadParams.Builder().setPassword(password).build()
                PdfRenderer(pfd, loadParams)
            } else {
                PdfRenderer(pfd)
            }
            return ModernPdfRendererBackend(renderer)
        }

        if (isPreVExtensionAvailable()) {
            val loadParams = LoadParams.Builder().apply {
                if (!password.isNullOrEmpty()) {
                    setPassword(password)
                }
            }.build()
            val renderer = PdfRendererPreV(pfd, loadParams)
            return PreVExtensionPdfRendererBackend(renderer)
        }

        return LegacyPdfRendererBackend(PdfRenderer(pfd))
    }

    private fun supportsNativePasswordLoadParams(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ||
            isPreVExtensionAvailable()
    }

    private fun isPreVExtensionAvailable(): Boolean {
        return Build.VERSION.SDK_INT in Build.VERSION_CODES.R..Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13
    }

    fun getActiveDocumentSource(): ActivePdfSource? {
        val backend = rendererBackend ?: return null
        if (currentDocKey.isBlank()) return null
        return ActivePdfSource(
            docKey = currentDocKey,
            localFile = currentSourceFile,
            uri = currentSourceUri,
            password = currentPassword,
            pageCount = backend.pageCount,
            supportsNativeSearch = backend.supportsNativeSearch
        )
    }

    suspend fun searchPageNative(pageIndex: Int, query: String): NativePageSearchHit? =
        withContext(Dispatchers.IO) {
            renderMutex.withLock {
                val backend = rendererBackend ?: return@withLock null
                if (!backend.supportsNativeSearch) return@withLock null
                runCatching { backend.searchPageNative(pageIndex, query) }.getOrNull()
            }
        }

    suspend fun getPageDimension(pageIndex: Int): PdfPageDimension = withContext(Dispatchers.IO) {
        pageDimensions[pageIndex]?.let { return@withContext it }
        renderMutex.withLock {
            pageDimensions[pageIndex]?.let { return@withLock it }
            val backend = rendererBackend ?: return@withLock PdfPageDimension(595, 842)
            if (pageIndex !in 0 until backend.pageCount) {
                return@withLock PdfPageDimension(595, 842)
            }
            try {
                val dim = backend.getPageDimension(pageIndex)
                pageDimensions[pageIndex] = dim
                dim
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

            val backend = rendererBackend ?: return@withLock null
            if (pageIndex !in 0 until backend.pageCount) return@withLock null

            var rawBitmap: Bitmap? = null
            try {
                val dim = pageDimensions[pageIndex] ?: backend.getPageDimension(pageIndex).also {
                    pageDimensions[pageIndex] = it
                }
                val pWidth = dim.width.coerceAtLeast(1)
                val pHeight = dim.height.coerceAtLeast(1)

                val outWidth = clampedWidth
                val outHeight = ((outWidth.toFloat() / pWidth.toFloat()) * pHeight)
                    .roundToInt()
                    .coerceIn(1, MAX_RENDER_HEIGHT_PX)

                val rendered = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
                rawBitmap = rendered
                val canvas = Canvas(rendered)
                // Always fill solid white before rendering so transparent PDFs remain readable in dark mode
                canvas.drawColor(Color.WHITE)
                backend.renderPage(pageIndex, rendered)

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
            rendererBackend?.close()
        } catch (_: Exception) {
        }
        try {
            parcelFileDescriptor?.close()
        } catch (_: Exception) {
        }
        try {
            decryptedSessionFile?.delete()
        } catch (_: Exception) {
        }
        rendererBackend = null
        parcelFileDescriptor = null
        decryptedSessionFile = null
        currentDocKey = ""
        currentSourceFile = null
        currentSourceUri = null
        currentPassword = null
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

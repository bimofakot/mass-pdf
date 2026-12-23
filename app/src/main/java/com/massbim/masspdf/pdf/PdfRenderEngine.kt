package com.massbim.masspdf.pdf

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.PdfRendererPreV
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.ext.SdkExtensions
import android.util.LruCache
import androidx.compose.ui.graphics.ColorFilter
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.massbim.masspdf.R
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PdfRenderEngine(
    private val context: Context,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) {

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
        override fun sizeOf(key: String, bitmap: Bitmap): Int = (bitmap.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun openDocument(docKey: String, localFile: File?, uri: Uri?, password: String? = null): PdfOpenResult =
        withContext(dispatchers.io) {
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
                        validate = { PdfValidator.validateFile(readableLocal, context) },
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
                    ?: return@withLock PdfOpenResult.Error(
                        context.getString(R.string.error_open_source_missing)
                    )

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
            PdfValidationResult.Invalid(context.getString(R.string.error_open_read_failed))
        }
        if (validation is PdfValidationResult.Invalid) {
            return PdfOpenResult.Error(validation.message)
        }

        var pfd: ParcelFileDescriptor? = null
        var backend: PdfRendererBackend? = null
        var tempDecrypted: File? = null

        return try {
            pfd = openPfd() ?: return PdfOpenResult.Error(
                context.getString(R.string.error_open_access_unavailable)
            )

            val backendOutcome = openBackendWithPasswordFallback(pfd, sourceFile, sourceUri, password)
            when (backendOutcome) {
                is BackendOpenOutcome.Ready -> {
                    backend = backendOutcome.backend
                    pfd = backendOutcome.pfd
                    tempDecrypted = backendOutcome.tempDecryptedFile
                }
                is BackendOpenOutcome.PasswordNeeded -> {
                    return PdfOpenResult.PasswordRequired(isIncorrectRetry = backendOutcome.isIncorrectRetry)
                }
                is BackendOpenOutcome.Failed -> {
                    return PdfOpenResult.Error(backendOutcome.message)
                }
            }

            if (backend.pageCount <= 0) {
                backend.close()
                pfd.close()
                tempDecrypted?.let { runCatching { it.delete() } }
                return PdfOpenResult.Error(context.getString(R.string.error_open_empty_pages))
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
            cleanupFailedOpen(backend, pfd, tempDecrypted)
            PdfOpenResult.PasswordRequired(isIncorrectRetry = !password.isNullOrEmpty())
        } catch (_: IOException) {
            cleanupFailedOpen(backend, pfd, tempDecrypted)
            PdfOpenResult.Error(context.getString(R.string.error_open_corrupt_or_unsupported))
        } catch (_: OutOfMemoryError) {
            cleanupFailedOpen(backend, pfd, tempDecrypted)
            PdfOpenResult.Error(context.getString(R.string.error_open_oom))
        } catch (_: Throwable) {
            cleanupFailedOpen(backend, pfd, tempDecrypted)
            PdfOpenResult.Error(context.getString(R.string.error_open_generic))
        }
    }

    private sealed interface BackendOpenOutcome {
        data class Ready(val backend: PdfRendererBackend, val pfd: ParcelFileDescriptor, val tempDecryptedFile: File?) :
            BackendOpenOutcome

        data class PasswordNeeded(val isIncorrectRetry: Boolean) : BackendOpenOutcome
        data class Failed(val message: String) : BackendOpenOutcome
    }

    private fun openBackendWithPasswordFallback(
        initialPfd: ParcelFileDescriptor,
        sourceFile: File?,
        sourceUri: Uri?,
        password: String?
    ): BackendOpenOutcome {
        return try {
            BackendOpenOutcome.Ready(
                backend = createBackend(initialPfd, password),
                pfd = initialPfd,
                tempDecryptedFile = null
            )
        } catch (_: SecurityException) {
            runCatching { initialPfd.close() }
            if (password == null) {
                return BackendOpenOutcome.PasswordNeeded(isIncorrectRetry = false)
            }
            if (supportsNativePasswordLoadParams()) {
                return BackendOpenOutcome.PasswordNeeded(isIncorrectRetry = true)
            }
            when (val decrypted = PdfBoxSupport.decryptToSessionFile(context, sourceFile, sourceUri, password)) {
                is PdfDecryptResult.IncorrectPassword -> {
                    BackendOpenOutcome.PasswordNeeded(isIncorrectRetry = true)
                }
                is PdfDecryptResult.Failed -> {
                    BackendOpenOutcome.Failed(decrypted.message)
                }
                is PdfDecryptResult.Decrypted -> {
                    var decryptedPfd: ParcelFileDescriptor? = null
                    var handedOff = false
                    try {
                        decryptedPfd = ParcelFileDescriptor.open(
                            decrypted.tempFile,
                            ParcelFileDescriptor.MODE_READ_ONLY
                        )
                        val outcome = BackendOpenOutcome.Ready(
                            backend = LegacyPdfRendererBackend(PdfRenderer(decryptedPfd)),
                            pfd = decryptedPfd,
                            tempDecryptedFile = decrypted.tempFile
                        )
                        handedOff = true
                        outcome
                    } finally {
                        if (!handedOff) {
                            try {
                                decryptedPfd?.close()
                            } catch (_: IOException) {
                                // Best-effort descriptor cleanup
                            }
                            try {
                                decrypted.tempFile.delete()
                            } catch (_: SecurityException) {
                                // Best-effort temp file cleanup
                            }
                        }
                    }
                }
            }
        }
    }

    private fun cleanupFailedOpen(backend: PdfRendererBackend?, pfd: ParcelFileDescriptor?, tempDecrypted: File?) {
        runCatching { backend?.close() }
        runCatching { pfd?.close() }
        tempDecrypted?.let { runCatching { it.delete() } }
        closeInternal()
    }

    private fun createBackend(pfd: ParcelFileDescriptor, password: String?): PdfRendererBackend {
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

    private fun supportsNativePasswordLoadParams(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ||
            isPreVExtensionAvailable()

    private fun isPreVExtensionAvailable(): Boolean =
        Build.VERSION.SDK_INT in Build.VERSION_CODES.R..Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13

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

    suspend fun searchPageNative(pageIndex: Int, query: String): NativePageSearchHit? = withContext(dispatchers.io) {
        renderMutex.withLock {
            val backend = rendererBackend ?: return@withLock null
            if (!backend.supportsNativeSearch) return@withLock null
            runCatching { backend.searchPageNative(pageIndex, query) }.getOrNull()
        }
    }

    suspend fun getPageDimension(pageIndex: Int): PdfPageDimension = withContext(dispatchers.io) {
        pageDimensions[pageIndex]?.let { return@withContext it }
        renderMutex.withLock {
            pageDimensions[pageIndex]?.let { return@withContext it }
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

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int, autoCropMargins: Boolean = false): Bitmap? =
        withContext(dispatchers.io) {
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

                    val rendered = createBitmap(outWidth, outHeight)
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

    suspend fun close() = withContext(dispatchers.io) {
        renderMutex.withLock {
            closeInternal()
        }
    }

    private fun closeInternal() {
        runCatching { rendererBackend?.close() }
        runCatching { parcelFileDescriptor?.close() }
        runCatching { decryptedSessionFile?.delete() }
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

        val NightModeColorFilter: ColorFilter
            get() = PdfPageBitmapProcessor.NightModeColorFilter

        val SepiaModeColorFilter: ColorFilter
            get() = PdfPageBitmapProcessor.SepiaModeColorFilter

        fun extractPageCount(context: Context, uriString: String, localPath: String?): Int {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            return try {
                val file = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile && it.canRead() }
                pfd = if (file != null && PdfValidator.validateFile(file, context) is PdfValidationResult.Valid) {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    val uri = uriString.toUri()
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
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
        }

        internal fun computeContentCropRect(bitmap: Bitmap): android.graphics.Rect? =
            PdfPageBitmapProcessor.computeContentCropRect(bitmap)

        internal fun cropWhiteMargins(source: Bitmap): Bitmap = PdfPageBitmapProcessor.cropWhiteMargins(source)
    }
}

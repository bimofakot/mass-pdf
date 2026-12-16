package com.massbim.masspdf.pdf

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ThumbnailCacheManager(
    private val context: Context,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
    private val decodeDiskBitmap: (File, BitmapFactory.Options) -> Bitmap? = { file, opts ->
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }
) {

    private val thumbMutex = Mutex()
    private val thumbDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    private val isLowRam = activityManager?.isLowRamDevice == true

    private val memoryCache = object : LruCache<String, ImageBitmap>(if (isLowRam) 60 else 120) {}

    suspend fun getThumbnail(docKey: String, uriString: String, localPath: String?): ImageBitmap? =
        withContext(dispatchers.io) {
            val hashed = sha256(docKey)
            memoryCache.get(hashed)?.let { return@withContext it }

            val diskFile = File(thumbDir, "thumb_$hashed.jpg")
            val decodeOptions = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            if (diskFile.exists() && diskFile.length() > 0L) {
                decodeDiskBitmap(diskFile, decodeOptions)?.asImageBitmap()?.let { img ->
                    memoryCache.put(hashed, img)
                    return@withContext img
                }
            }

            thumbMutex.withLock {
                memoryCache.get(hashed)?.let { return@withLock it }
                if (diskFile.exists()) {
                    if (diskFile.length() > 0L) {
                        decodeDiskBitmap(diskFile, decodeOptions)?.asImageBitmap()?.let { img ->
                            memoryCache.put(hashed, img)
                            return@withLock img
                        }
                    }
                    // Self-heal corrupt or empty cached thumbnail files
                    diskFile.delete()
                }

                val bitmap = renderFirstPageThumbnail(uriString, localPath) ?: return@withLock null
                saveBitmapAtomically(bitmap, diskFile)

                val imageBitmap = bitmap.asImageBitmap()
                memoryCache.put(hashed, imageBitmap)
                imageBitmap
            }
        }

    private fun saveBitmapAtomically(bitmap: Bitmap, diskFile: File) {
        val tempFile = File(diskFile.parentFile, "${diskFile.name}.tmp")
        try {
            if (tempFile.exists()) tempFile.delete()
            val compressed = FileOutputStream(tempFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            if (compressed && tempFile.length() > 0L) {
                if (diskFile.exists()) diskFile.delete()
                if (!tempFile.renameTo(diskFile)) {
                    tempFile.copyTo(diskFile, overwrite = true)
                    tempFile.delete()
                }
            } else {
                tempFile.delete()
            }
        } catch (_: Exception) {
            tempFile.delete()
        }
    }

    private fun renderFirstPageThumbnail(uriString: String, localPath: String?): Bitmap? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        return try {
            val file = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile && it.canRead() }
            if (file != null && PdfValidator.validateFile(file, context) is PdfValidationResult.Valid) {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                val uri = uriString.toUri()
                if (PdfValidator.validateUriHeader(context, uri) !is PdfValidationResult.Valid) {
                    return null
                }
                pfd = context.contentResolver.openFileDescriptor(uri, "r")
            }

            val descriptor = pfd ?: return null
            renderer = PdfRenderer(descriptor)
            if (renderer.pageCount <= 0) return null

            page = renderer.openPage(0)
            val bitmap = createBitmap(THUMB_WIDTH, THUMB_HEIGHT, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)

            // Center-crop / fit proportionally inside 120x160px
            val pageRatio = page.width.toFloat() / page.height.coerceAtLeast(1).toFloat()
            val targetRatio = THUMB_WIDTH.toFloat() / THUMB_HEIGHT.toFloat()
            val renderRect = if (pageRatio > targetRatio) {
                val scaledH = (THUMB_WIDTH / pageRatio).roundToInt().coerceAtLeast(1)
                val top = (THUMB_HEIGHT - scaledH) / 2
                android.graphics.Rect(0, top, THUMB_WIDTH, top + scaledH)
            } else {
                val scaledW = (THUMB_HEIGHT * pageRatio).roundToInt().coerceAtLeast(1)
                val left = (THUMB_WIDTH - scaledW) / 2
                android.graphics.Rect(left, 0, left + scaledW, THUMB_HEIGHT)
            }

            page.render(bitmap, renderRect, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        } catch (_: OutOfMemoryError) {
            memoryCache.evictAll()
            null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { page?.close() }
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    fun removeThumbnail(docKey: String) {
        val hashed = sha256(docKey)
        memoryCache.remove(hashed)
        File(thumbDir, "thumb_$hashed.jpg").delete()
        File(thumbDir, "thumb_$hashed.jpg.tmp").delete()
        File(thumbDir, "thumb_$hashed.png").delete()
    }

    fun moveThumbnail(oldDocKey: String, newDocKey: String) {
        if (oldDocKey == newDocKey) return
        val oldHash = sha256(oldDocKey)
        val newHash = sha256(newDocKey)
        memoryCache.remove(oldHash)?.let { cachedBitmap ->
            memoryCache.put(newHash, cachedBitmap)
        }
        val oldFile = File(thumbDir, "thumb_$oldHash.jpg")
        val newFile = File(thumbDir, "thumb_$newHash.jpg")
        if (oldFile.exists()) {
            runCatching {
                if (newFile.exists()) newFile.delete()
                if (!oldFile.renameTo(newFile)) {
                    oldFile.copyTo(newFile, overwrite = true)
                    oldFile.delete()
                }
            }
        }
    }

    fun getCacheSizeBytes(): Long = thumbDir.listFiles()?.sumOf { it.length() } ?: 0L

    fun clearCache() {
        memoryCache.evictAll()
        thumbDir.listFiles()?.forEach { it.delete() }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(Locale.ROOT, it) }.take(32)
    }

    companion object {
        const val THUMB_WIDTH = 120
        const val THUMB_HEIGHT = 160
    }
}

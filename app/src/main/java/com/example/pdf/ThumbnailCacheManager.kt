package com.example.pdf

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.roundToInt

class ThumbnailCacheManager(
    private val context: Context,
    private val decodeDiskBitmap: (File, BitmapFactory.Options) -> Bitmap? = { file, opts ->
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }
) {

    private val thumbMutex = Mutex()
    private val thumbDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    private val isLowRam = activityManager?.isLowRamDevice == true

    private val memoryCache = object : LruCache<String, ImageBitmap>(if (isLowRam) 60 else 120) {}

    suspend fun getThumbnail(
        docKey: String,
        uriString: String,
        localPath: String?
    ): ImageBitmap? = withContext(Dispatchers.IO) {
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
            val tempFile = File(thumbDir, "thumb_$hashed.jpg.tmp")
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

            val imageBitmap = bitmap.asImageBitmap()
            memoryCache.put(hashed, imageBitmap)
            imageBitmap
        }
    }

    private fun renderFirstPageThumbnail(uriString: String, localPath: String?): Bitmap? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        return try {
            val file = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile && it.canRead() }
            if (file != null && PdfValidator.validateFile(file) is PdfValidationResult.Valid) {
                pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                val uri = Uri.parse(uriString)
                if (PdfValidator.validateUriHeader(context, uri) !is PdfValidationResult.Valid) {
                    return null
                }
                pfd = context.contentResolver.openFileDescriptor(uri, "r")
            }

            val descriptor = pfd ?: return null
            renderer = PdfRenderer(descriptor)
            if (renderer.pageCount <= 0) return null

            page = renderer.openPage(0)
            val bitmap = Bitmap.createBitmap(THUMB_WIDTH, THUMB_HEIGHT, Bitmap.Config.RGB_565)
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
            try {
                page?.close()
            } catch (_: Exception) {
            }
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
            try {
                if (newFile.exists()) newFile.delete()
                if (!oldFile.renameTo(newFile)) {
                    oldFile.copyTo(newFile, overwrite = true)
                    oldFile.delete()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun getCacheSizeBytes(): Long {
        return thumbDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearCache() {
        memoryCache.evictAll()
        thumbDir.listFiles()?.forEach { it.delete() }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }

    companion object {
        const val THUMB_WIDTH = 120
        const val THUMB_HEIGHT = 160
    }
}

package com.massbim.masspdf.pdf

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import kotlin.math.roundToInt

object PdfPageBitmapProcessor {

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

    internal fun computeContentCropRect(bitmap: Bitmap): Rect? {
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

        return Rect(left, top, right, bottom)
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

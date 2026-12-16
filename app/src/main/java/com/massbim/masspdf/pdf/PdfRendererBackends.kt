package com.massbim.masspdf.pdf

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.PdfRendererPreV
import android.graphics.pdf.RenderParams
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresExtension
import java.io.File

data class PdfPageDimension(val width: Int, val height: Int) {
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

data class NativePageSearchHit(val matchCount: Int, val pageText: String)

sealed class PdfOpenResult {
    data class Success(val docKey: String, val pageCount: Int) : PdfOpenResult()

    data class PasswordRequired(val isIncorrectRetry: Boolean = false) : PdfOpenResult()

    data class Error(val message: String) : PdfOpenResult()
}

internal interface PdfRendererBackend {
    val pageCount: Int
    val supportsNativeSearch: Boolean
    fun getPageDimension(pageIndex: Int): PdfPageDimension
    fun renderPage(pageIndex: Int, bitmap: Bitmap)
    fun searchPageNative(pageIndex: Int, query: String): NativePageSearchHit?
    fun close()
}

internal class LegacyPdfRendererBackend(private val renderer: PdfRenderer) : PdfRendererBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override val supportsNativeSearch: Boolean = false

    override fun getPageDimension(pageIndex: Int): PdfPageDimension = renderer.openPage(pageIndex).use { page ->
        PdfPageDimension(page.width, page.height)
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
internal class ModernPdfRendererBackend(private val renderer: PdfRenderer) : PdfRendererBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override val supportsNativeSearch: Boolean = true

    override fun getPageDimension(pageIndex: Int): PdfPageDimension = renderer.openPage(pageIndex).use { page ->
        PdfPageDimension(page.width, page.height)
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
internal class PreVExtensionPdfRendererBackend(private val renderer: PdfRendererPreV) : PdfRendererBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override val supportsNativeSearch: Boolean = true

    override fun getPageDimension(pageIndex: Int): PdfPageDimension = renderer.openPage(pageIndex).use { page ->
        PdfPageDimension(page.width, page.height)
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

package com.example

import com.example.pdf.PdfPrintHelper
import com.example.pdf.PdfTextSearchEngine
import com.example.ui.components.ReaderZoomMath
import com.example.ui.screens.AppChangelogCatalog
import com.example.update.AppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM unit tests for core math, formatting, version comparison, and search matching helpers.
 */
class ExampleUnitTest {

    @Test
    fun `version comparison handles semantic versions consistently`() {
        assertTrue(AppUpdateManager.isVersionNewer("v1.3.0", "1.2.1"))
        assertTrue(AppUpdateManager.isVersionNewer("1.10.0", "1.3.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.3.0", "1.3.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.2.1", "1.3.0"))
    }

    @Test
    fun `changelog catalog lists 1_3_1 first with unique versions`() {
        val entries = AppChangelogCatalog.entries
        assertTrue(entries.isNotEmpty())
        assertEquals("1.3.1", entries.first().version)
        assertEquals(entries.size, entries.map { it.version }.distinct().size)
    }

    @Test
    fun `text search helpers normalize whitespace and build snippets`() {
        assertEquals("Mass PDF v1.3.0", PdfTextSearchEngine.normalizeWhitespace("  Mass \n PDF\t v1.3.0  "))
        val hits = PdfTextSearchEngine.findMatchesInPageText(
            pageIndex = 0,
            normalizedPageText = "Panduan Mass PDF versi terbaru untuk Android.",
            query = "mass pdf"
        )
        assertEquals(1, hits.size)
        assertTrue(hits.first().snippet.contains("Mass PDF"))
    }

    @Test
    fun `print job name sanitizer cleans whitespace and bounds length`() {
        assertEquals("Dokumen_Saya.pdf", PdfPrintHelper.sanitizeJobName("  Dokumen_Saya.pdf\n "))
        assertEquals("Dokumen PDF", PdfPrintHelper.sanitizeJobName(" \t\n "))
        assertEquals(80, PdfPrintHelper.sanitizeJobName("X".repeat(150)).length)
    }

    @Test
    fun `zoom math resets pan cleanly at minimum scale`() {
        val result = ReaderZoomMath.computeHorizontalZoomAndPan(
            oldScale = 2f,
            newScale = 1f,
            oldPanX = -120f,
            oldPanY = 80f,
            focalX = 500f,
            focalY = 800f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1600f,
            contentWidthPx = 1000f,
            contentHeightPx = 1400f
        )
        assertEquals(0f, result.panX, 0.01f)
        assertEquals(0f, result.panY, 0.01f)
    }
}

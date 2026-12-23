package com.massbim.masspdf

import com.massbim.masspdf.pdf.PdfPrintHelper
import com.massbim.masspdf.pdf.PdfTextSearchEngine
import com.massbim.masspdf.ui.components.ReaderZoomMath
import com.massbim.masspdf.ui.screens.AppChangelogCatalog
import com.massbim.masspdf.update.AppUpdateManager
import com.massbim.masspdf.update.ReleaseNotesParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfCoreUnitTest {

    @Test
    fun versionComparison_handlesSemanticVersions() {
        assertTrue(AppUpdateManager.isVersionNewer("v1.4.1", "1.4.0"))
        assertTrue(AppUpdateManager.isVersionNewer("1.10.0", "1.4.0"))
        assertTrue(AppUpdateManager.isVersionNewer("2.0.0", "1.99.99"))
        assertFalse(AppUpdateManager.isVersionNewer("v1.4.0", "1.4.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.3.2", "1.4.0"))
    }

    @Test
    fun changelogCatalog_listsCurrentVersionFirstWithHighlights() {
        val entries = AppChangelogCatalog.entries
        assertTrue(entries.isNotEmpty())
        assertEquals(BuildConfig.VERSION_NAME, entries.first().version)
        assertEquals(entries.size, entries.map { it.version }.distinct().size)
        entries.forEach { entry ->
            assertTrue("Missing highlights for ${entry.version}", entry.highlightResIds.isNotEmpty())
        }
    }

    @Test
    fun textSearchEngine_findsMatchesAndBuildsSnippets() {
        val normalized = PdfTextSearchEngine.normalizeWhitespace("Laporan   Keuangan\n\tTahun   2026")
        assertEquals("Laporan Keuangan Tahun 2026", normalized)

        val text = "Ini adalah ringkasan dokumen kontrak sewa ruko untuk periode tahun 2026 di Bandung."
        val matches = PdfTextSearchEngine.findMatchesInPageText(
            pageIndex = 2,
            normalizedPageText = text,
            query = "kontrak"
        )
        assertEquals(1, matches.size)
        assertEquals(2, matches[0].pageIndex)
        assertTrue(matches[0].snippet.contains("kontrak", ignoreCase = true))

        val multi = PdfTextSearchEngine.findMatchesInPageText(
            pageIndex = 0,
            normalizedPageText = "pdf pertama dan PDF kedua serta pdf ketiga",
            query = "pdf"
        )
        assertEquals(3, multi.size)
        assertEquals(listOf(0, 1, 2), multi.map { it.matchIndexInPage })
    }

    @Test
    fun printHelper_sanitizesJobNamesSafely() {
        assertEquals("Laporan Keuangan.pdf", PdfPrintHelper.sanitizeJobName("Laporan\n\tKeuangan.pdf"))
        assertEquals("Dokumen PDF", PdfPrintHelper.sanitizeJobName("   \n\t "))
        assertEquals(80, PdfPrintHelper.sanitizeJobName("A".repeat(150)).length)
    }

    @Test
    fun readerZoomMath_keepsFocalPointAndBounds() {
        val resetResult = ReaderZoomMath.computeHorizontalZoomAndPan(
            oldScale = 2f,
            newScale = 1f,
            oldPanX = 120f,
            oldPanY = -80f,
            focalX = 500f,
            focalY = 700f,
            panDeltaX = 10f,
            panDeltaY = 10f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1600f,
            contentWidthPx = 1000f,
            contentHeightPx = 1400f
        )
        assertEquals(0f, resetResult.panX, 0.01f)
        assertEquals(0f, resetResult.panY, 0.01f)

        val zoomed = ReaderZoomMath.computeHorizontalZoomAndPan(
            oldScale = 1f,
            newScale = 2f,
            oldPanX = 0f,
            oldPanY = 0f,
            focalX = 800f,
            focalY = 800f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 1600f,
            contentWidthPx = 1000f,
            contentHeightPx = 1400f
        )
        assertEquals(-300f, zoomed.panX, 0.01f)
        assertEquals(0f, zoomed.panY, 0.01f)

        val vertical = ReaderZoomMath.computeVerticalZoomAndScroll(
            oldScale = 1f,
            newScale = 2f,
            oldPanX = 0f,
            focalX = 800f,
            focalY = 600f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            viewportWidthPx = 1000f
        )
        assertEquals(-300f, vertical.panX, 0.01f)
        assertEquals(300f, vertical.scrollDeltaPx, 0.01f)
    }

    @Test
    fun releaseNotesParser_stripsTechnicalBoilerplateAndValidatesTags() {
        val raw = """
            ### Ditambahkan
            - [Cari Teks](https://github.com/bimofakot/mass-pdf/pull/10) untuk semua Android
            
            <details>
            <summary>Verifikasi Keamanan (SHA-256)</summary>
            `Mass-PDF-Terbaru.apk`:
            ```
            0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef
            ```
            </details>
        """.trimIndent()
        val formatted = ReleaseNotesParser.formatReleaseNotes(raw)
        assertNotNull(formatted)
        assertTrue(formatted!!.contains("Ditambahkan:"))
        assertTrue(formatted.contains("• Cari Teks untuk semua Android"))
        assertFalse(formatted.contains("SHA-256"))
        assertFalse(formatted.contains("https://"))

        assertTrue(ReleaseNotesParser.isSafeReleaseTag("v1.4.0"))
        assertFalse(ReleaseNotesParser.isSafeReleaseTag("../main"))
        assertEquals(
            "v1.4.0",
            ReleaseNotesParser.extractTagFromReleaseUrl("https://github.com/bimofakot/mass-pdf/releases/tag/v1.4.0")
        )
        assertNull(
            ReleaseNotesParser.extractTagFromReleaseUrl("https://github.com/bimofakot/mass-pdf/releases/tag/../bad")
        )
    }
}

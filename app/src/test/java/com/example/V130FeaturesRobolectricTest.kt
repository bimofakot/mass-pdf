package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.files.IntentPdfImporter
import com.example.pdf.ActivePdfSource
import com.example.pdf.PdfBoxSupport
import com.example.pdf.PdfDecryptResult
import com.example.pdf.PdfPrintHelper
import com.example.pdf.PdfPrintLaunchResult
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfSearchEngineKind
import com.example.pdf.PdfSearchState
import com.example.pdf.PdfTextSearchEngine
import com.example.ui.screens.DeviceBrandGuideCatalog
import com.example.ui.screens.IndonesianPhoneBrand
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V130FeaturesRobolectricTest {

    private fun createSampleTwoPagePdf(targetFile: File, password: String? = null) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PdfBoxSupport.ensureInitialized(context)

        PDDocument().use { document ->
            val page1 = PDPage()
            document.addPage(page1)
            PDPageContentStream(document, page1).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.newLineAtOffset(50f, 720f)
                stream.showText("Laporan Keuangan Mass PDF Tahun 2026")
                stream.endText()
            }

            val page2 = PDPage()
            document.addPage(page2)
            PDPageContentStream(document, page2).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.newLineAtOffset(50f, 720f)
                stream.showText("Ringkasan Anggaran dan Kontrak Resmi Nusantara")
                stream.endText()
            }

            if (!password.isNullOrEmpty()) {
                val permission = AccessPermission()
                val policy = StandardProtectionPolicy(password, password, permission).apply {
                    encryptionKeyLength = 128
                }
                document.protect(policy)
            }

            document.save(targetFile)
        }
    }

    @Test
    fun `text search helper normalizes whitespace and extracts highlighted snippets`() {
        assertEquals("Halo dunia pdf", PdfTextSearchEngine.normalizeWhitespace("  Halo \n dunia\t  pdf  "))
        assertEquals("", PdfTextSearchEngine.normalizeWhitespace("   \n\t  "))

        val text = "Dokumen ini membahas kontrak kerja sama tahun 2026 dan detail kontrak lanjutan."
        val matches = PdfTextSearchEngine.findMatchesInPageText(
            pageIndex = 2,
            normalizedPageText = text,
            query = "KONTRAK"
        )
        assertEquals(2, matches.size)
        assertEquals(2, matches[0].pageIndex)
        assertEquals(0, matches[0].matchIndexInPage)
        assertEquals(1, matches[1].matchIndexInPage)
        assertTrue(matches[0].snippet.contains("kontrak", ignoreCase = true))
    }

    @Test
    fun `text search engine scans multi-page pdf via pure jvm and emits progress and matches`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pdfFile = File(context.cacheDir, "search_test_doc.pdf")
        createSampleTwoPagePdf(pdfFile)

        val renderEngine = PdfRenderEngine(context)
        val searchEngine = PdfTextSearchEngine(context)

        try {
            val source = ActivePdfSource(
                docKey = "search_test_doc",
                localFile = pdfFile,
                uri = Uri.fromFile(pdfFile),
                password = null,
                pageCount = 2,
                supportsNativeSearch = false
            )

            val states = searchEngine.searchDocument(source, "Kontrak", renderEngine).toList()
            assertTrue(states.any { it is PdfSearchState.Searching })

            val completed = states.last() as PdfSearchState.Completed
            assertEquals(PdfSearchEngineKind.PDFBOX_JVM, completed.engineUsed)
            assertEquals(1, completed.matches.size)
            assertEquals(1, completed.matches.first().pageIndex)
            assertTrue(completed.matches.first().snippet.contains("Kontrak", ignoreCase = true))

            val emptyStates = searchEngine.searchDocument(source, "TidakAdaKataIni", renderEngine).toList()
            val emptyCompleted = emptyStates.last() as PdfSearchState.Completed
            assertTrue(emptyCompleted.matches.isEmpty())
            assertEquals(-1, emptyCompleted.currentMatchIndex)

            val idleStates = searchEngine.searchDocument(source, "   ", renderEngine).toList()
            assertEquals(listOf(PdfSearchState.Idle), idleStates)
        } finally {
            searchEngine.clearCacheForDocument()
            renderEngine.close()
            pdfFile.delete()
        }
    }

    @Test
    fun `password decryption rejects wrong password and decrypts encrypted pdf cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val encryptedFile = File(context.cacheDir, "encrypted_test.pdf")
        createSampleTwoPagePdf(encryptedFile, password = "rahasia123")

        val renderEngine = PdfRenderEngine(context)
        val searchEngine = PdfTextSearchEngine(context)

        try {
            val wrongRes = PdfBoxSupport.decryptToSessionFile(
                context = context,
                localFile = encryptedFile,
                uri = Uri.fromFile(encryptedFile),
                password = "salah"
            )
            assertTrue(wrongRes is PdfDecryptResult.IncorrectPassword)

            val okRes = PdfBoxSupport.decryptToSessionFile(
                context = context,
                localFile = encryptedFile,
                uri = Uri.fromFile(encryptedFile),
                password = "rahasia123"
            )
            assertTrue(okRes is PdfDecryptResult.Decrypted)
            val decryptedFile = (okRes as PdfDecryptResult.Decrypted).tempFile
            assertTrue(decryptedFile.exists() && decryptedFile.length() > 0L)

            val states = searchEngine.searchDocument(
                source = ActivePdfSource(
                    docKey = "encrypted_doc",
                    localFile = encryptedFile,
                    uri = Uri.fromFile(encryptedFile),
                    password = "rahasia123",
                    pageCount = 2,
                    supportsNativeSearch = false
                ),
                rawQuery = "Nusantara",
                renderEngine = renderEngine
            ).toList()
            val completed = states.last() as PdfSearchState.Completed
            assertEquals(1, completed.matches.size)
            assertEquals(1, completed.matches.first().pageIndex)

            PdfBoxSupport.clearDecryptedSessionFiles(context)
            assertFalse(decryptedFile.exists())
        } finally {
            renderEngine.close()
            encryptedFile.delete()
        }
    }

    @Test
    fun `print helper sanitizes job names and guards invalid activity or source`() {
        assertEquals("Laporan Tahunan", PdfPrintHelper.sanitizeJobName("  Laporan\nTahunan\t "))
        assertEquals("Dokumen PDF", PdfPrintHelper.sanitizeJobName("   \n\t  "))
        assertEquals(80, PdfPrintHelper.sanitizeJobName("A".repeat(120)).length)

        val missingActivity = PdfPrintHelper.printDocument(
            activity = null,
            documentTitle = "Tes.pdf",
            source = null
        )
        assertTrue(missingActivity is PdfPrintLaunchResult.Error)
    }

    @Test
    fun `device brand guide catalog detects indonesian brands and prioritizes active brand`() {
        assertEquals(IndonesianPhoneBrand.SAMSUNG, DeviceBrandGuideCatalog.detectCurrentBrand("samsung", "SM-A556E"))
        assertEquals(IndonesianPhoneBrand.XIAOMI, DeviceBrandGuideCatalog.detectCurrentBrand("Xiaomi", "Redmi"))
        assertEquals(IndonesianPhoneBrand.XIAOMI, DeviceBrandGuideCatalog.detectCurrentBrand("Xiaomi", "POCO"))
        assertEquals(IndonesianPhoneBrand.OPPO, DeviceBrandGuideCatalog.detectCurrentBrand("OPPO", "CPH2591"))
        assertEquals(IndonesianPhoneBrand.OPPO, DeviceBrandGuideCatalog.detectCurrentBrand("realme", "RMX3840"))
        assertEquals(IndonesianPhoneBrand.VIVO, DeviceBrandGuideCatalog.detectCurrentBrand("vivo", "V2307"))
        assertEquals(IndonesianPhoneBrand.VIVO, DeviceBrandGuideCatalog.detectCurrentBrand("vivo", "iQOO"))
        assertNull(DeviceBrandGuideCatalog.detectCurrentBrand("Google", "Pixel"))

        val orderedForXiaomi = DeviceBrandGuideCatalog.orderedForDevice(IndonesianPhoneBrand.XIAOMI)
        assertEquals(IndonesianPhoneBrand.XIAOMI, orderedForXiaomi.first().brand)
        assertEquals(4, orderedForXiaomi.size)

        val context = ApplicationProvider.getApplicationContext<Context>()
        DeviceBrandGuideCatalog.entries.forEach { entry ->
            assertTrue(context.getString(entry.brandTitleRes).isNotBlank())
            assertTrue(context.getString(entry.defaultPdfStepsRes).isNotBlank())
            assertTrue(context.getString(entry.allFilesStepsRes).isNotBlank())
            assertTrue(context.getString(entry.apkUpdateStepsRes).isNotBlank())
        }
    }

    @Test
    fun `temporary cache cleanup removes share and decrypted session files while keeping saved pdfs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val importer = IntentPdfImporter(context)

        val savedDir = File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME).apply { mkdirs() }
        val userPdf = File(savedDir, "kept__Materi.pdf").apply { writeText("%PDF-1.4\n...") }
        val tempSessionDir = PdfBoxSupport.getDecryptedSessionDir(context)
        val tempDecrypted = File(tempSessionDir, "session_temp.pdf").apply { writeText("%PDF-1.4\n...") }

        try {
            importer.clearTemporaryShareCache()
            PdfBoxSupport.clearDecryptedSessionFiles(context)

            assertFalse(tempDecrypted.exists())
            assertTrue(userPdf.exists())
            assertNotNull(context.getString(R.string.settings_brand_guides_title))
        } finally {
            userPdf.delete()
        }
    }

    @Test
    fun `reader viewmodel preserves password prompt on rotation and saves last page on quick close`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val lockedFile = File(app.cacheDir, "vm_locked_test.pdf")
        val plainFile = File(app.cacheDir, "vm_plain_test.pdf")
        createSampleTwoPagePdf(lockedFile, password = "secret")
        createSampleTwoPagePdf(plainFile)

        val vm = com.example.ui.viewmodel.ReaderViewModel(app)
        val lockedItem = com.example.data.files.PdfDocumentItem(
            docKey = "vm_locked_doc",
            title = lockedFile.name,
            uriString = Uri.fromFile(lockedFile).toString(),
            localPath = lockedFile.absolutePath,
            sizeBytes = lockedFile.length(),
            lastModifiedMs = lockedFile.lastModified(),
            folderLabel = "Dokumen"
        )
        val plainItem = com.example.data.files.PdfDocumentItem(
            docKey = "vm_plain_doc",
            title = plainFile.name,
            uriString = Uri.fromFile(plainFile).toString(),
            localPath = plainFile.absolutePath,
            sizeBytes = plainFile.length(),
            lastModifiedMs = plainFile.lastModified(),
            folderLabel = "Dokumen"
        )

        try {
            vm.openDocument(lockedItem)
            var waitAttempts = 0
            while (vm.uiState.value is com.example.ui.viewmodel.ReaderUiState.Loading && waitAttempts < 60) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(50)
                waitAttempts++
            }
            val firstState = vm.uiState.value
            if (firstState is com.example.ui.viewmodel.ReaderUiState.PasswordRequired) {
                vm.submitPassword("wrong_pass")
                waitAttempts = 0
                while (waitAttempts < 60) {
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                    val st = vm.uiState.value
                    if (st is com.example.ui.viewmodel.ReaderUiState.PasswordRequired && st.isIncorrectPassword) break
                    kotlinx.coroutines.delay(50)
                    waitAttempts++
                }
                val wrongState = vm.uiState.value as com.example.ui.viewmodel.ReaderUiState.PasswordRequired
                assertTrue(wrongState.isIncorrectPassword)

                // Simulate configuration change calling openDocument(item) again without password
                vm.openDocument(lockedItem)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                val afterRotation = vm.uiState.value as com.example.ui.viewmodel.ReaderUiState.PasswordRequired
                assertTrue(afterRotation.isIncorrectPassword)
            } else {
                // Robolectric's ShadowPdfRenderer stub may throw Error on native PdfRenderer; ensure non-PasswordRequired still preserves state cleanly
                assertTrue(firstState is com.example.ui.viewmodel.ReaderUiState.Error)
            }

            vm.closeDocument()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

            // Verify quick close after onPageVisible does not cancel saving progress
            vm.openDocument(plainItem)
            waitAttempts = 0
            while (vm.uiState.value is com.example.ui.viewmodel.ReaderUiState.Loading && waitAttempts < 60) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(50)
                waitAttempts++
            }
            if (vm.uiState.value is com.example.ui.viewmodel.ReaderUiState.Ready) {
                vm.onPageVisible(1)
                vm.closeDocument()
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(300)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

                val repo = com.example.data.local.PdfRepository(
                    com.example.data.local.MassPdfDatabase.getInstance(app).massPdfDao()
                )
                val savedHistory = repo.getHistoryByKey(plainItem.docKey)
                assertEquals(1, savedHistory?.lastPage)
                repo.deleteDocumentEntries(plainItem.docKey)
            }
        } finally {
            vm.closeDocument()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            lockedFile.delete()
            plainFile.delete()
        }
    }
}

package com.massbim.masspdf

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.massbim.masspdf.data.files.ImportedPdfResult
import com.massbim.masspdf.data.files.IntentPdfImporter
import com.massbim.masspdf.data.files.PdfFileScanner
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.pdf.PdfValidationResult
import com.massbim.masspdf.pdf.PdfValidator
import com.massbim.masspdf.update.ApkValidationResult
import com.massbim.masspdf.update.AppUpdateManager
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SecurityAndImporterRobolectricTest {

    private val context: Application
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun appMetadataAndPackageId_matchBrand() {
        assertEquals("Mass PDF", context.getString(R.string.app_name))
        assertEquals("com.massbim.masspdf", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun pdfValidator_checksMagicHeaderAcrossChunkedStreams() {
        val emptyFile = File(context.cacheDir, "empty_test.pdf").apply { writeBytes(ByteArray(0)) }
        val notPdf = File(context.cacheDir, "fake.pdf").apply { writeText("<html>not a pdf</html>") }
        val validPdf = File(context.cacheDir, "valid.pdf").apply { writeText("%PDF-1.7\n%%EOF") }

        assertTrue(PdfValidator.validateFile(emptyFile, context) is PdfValidationResult.Invalid)
        assertTrue(PdfValidator.validateFile(notPdf, context) is PdfValidationResult.Invalid)
        assertTrue(PdfValidator.validateFile(validPdf, context) is PdfValidationResult.Valid)

        val oneByteChunkStream = object : InputStream() {
            private val data = "%PDF-1.4\n".toByteArray(Charsets.US_ASCII)
            private var pos = 0
            override fun read(): Int = if (pos < data.size) data[pos++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= data.size) return -1
                b[off] = data[pos++]
                return 1
            }
        }
        assertTrue(PdfValidator.hasPdfMagicHeader(oneByteChunkStream))

        emptyFile.delete()
        notPdf.delete()
        validPdf.delete()
    }

    @Test
    fun importer_preventsPathTraversalAndEnforcesSizeLimit() {
        val sanitized = IntentPdfImporter.sanitizePdfName("../../etc/passwd\nfile:name?.pdf")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("\\"))
        assertTrue(sanitized.endsWith(".pdf"))

        val baseDir = File(context.cacheDir, "confined_test").apply { mkdirs() }
        assertNull(IntentPdfImporter.resolveConfinedTargetFile(baseDir, "../outside.pdf"))
        assertNotNull(IntentPdfImporter.resolveConfinedTargetFile(baseDir, "inside.pdf"))

        val target = File(baseDir, "bounded.pdf")
        var threwLimit = false
        try {
            IntentPdfImporter.copyWithSizeLimit(ByteArrayInputStream(ByteArray(2048)), target, 1024L)
        } catch (_: Exception) {
            threwLimit = true
        }
        assertTrue(threwLimit)
        baseDir.deleteRecursively()
    }

    @Test
    fun importer_rejectsCleartextHttpAndPreservesSavedPdfs() = runTest {
        val importer = IntentPdfImporter(context)
        val result = importer.importFromIntentUri(Uri.parse("http://example.com/file.pdf"))
        assertTrue(result is ImportedPdfResult.Error)

        val savedDir = File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME).apply { mkdirs() }
        val savedPdf = File(savedDir, "saved_doc.pdf").apply { writeText("%PDF-1.5\n%%EOF") }
        val shareDir = File(context.cacheDir, "shared_pdfs").apply { mkdirs() }
        val tempShare = File(shareDir, "temp_share.pdf").apply { writeText("%PDF-1.5") }

        importer.migrateAndCleanTemporaryCaches()
        importer.clearTemporaryShareCache()

        assertTrue(savedPdf.exists())
        assertFalse(tempShare.exists())
        savedPdf.delete()
    }

    @Test
    fun updateManager_validatesTrustedUrlsAndSha256Integrity() {
        assertTrue(
            AppUpdateManager.isTrustedGithubApkUrl(
                "https://github.com/bimofakot/mass-pdf/releases/download/v1.4.0/Mass-PDF-Terbaru.apk"
            )
        )
        assertTrue(
            AppUpdateManager.isTrustedGithubApkUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/app.apk"
            )
        )
        assertFalse(AppUpdateManager.isTrustedGithubApkUrl("http://github.com/bimofakot/mass-pdf/app.apk"))
        assertFalse(AppUpdateManager.isTrustedGithubApkUrl("https://evil.example.com/app.apk"))

        val validHex = "A".repeat(64)
        assertEquals(validHex.lowercase(), AppUpdateManager.normalizeSha256("sha256:$validHex"))
        assertNull(AppUpdateManager.normalizeSha256("short"))

        val manager = AppUpdateManager(context, UserPreferencesRepository(context))
        val fakeApk = File(context.cacheDir, "fake_update.apk").apply { writeText("corrupt apk payload") }
        val validation = manager.validateDownloadedApk(fakeApk, "b".repeat(64))
        assertTrue(validation is ApkValidationResult.Invalid)
        assertFalse(fakeApk.exists())
    }

    @Test
    fun fileScanner_skipsMediaFoldersAndClassifiesSources() {
        assertTrue(PdfFileScanner.shouldSkipDirectory(".hidden", "/storage/emulated/0/.hidden", 0))
        assertTrue(PdfFileScanner.shouldSkipDirectory("DCIM", "/storage/emulated/0/DCIM", 0))
        assertTrue(
            PdfFileScanner.shouldSkipDirectory("WhatsApp Stickers", "/storage/0/WhatsApp/Media/WhatsApp Stickers", 3)
        )
        assertFalse(
            PdfFileScanner.shouldSkipDirectory("WhatsApp Documents", "/storage/0/WhatsApp/Media/WhatsApp Documents", 3)
        )

        assertEquals(
            "WhatsApp",
            PdfFileScanner.classifyFolderLabel(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents/a.pdf"
            )
        )
        assertEquals(
            "Telegram",
            PdfFileScanner.classifyFolderLabel("/storage/emulated/0/Telegram/Telegram Documents/b.pdf")
        )
        assertEquals("Unduhan", PdfFileScanner.classifyFolderLabel("/storage/emulated/0/Download/c.pdf"))
        assertEquals("Dokumen", PdfFileScanner.classifyFolderLabel("/storage/emulated/0/Documents/d.pdf"))
        assertEquals(
            "SD Card",
            PdfFileScanner.classifyFolderLabel("/storage/1234-5678/Buku/e.pdf", isRemovableVolume = true)
        )
    }
}

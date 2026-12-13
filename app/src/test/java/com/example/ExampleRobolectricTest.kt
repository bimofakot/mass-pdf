package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.files.ImportedPdfResult
import com.example.data.files.IntentPdfImporter
import com.example.data.files.PdfDocumentItem
import com.example.data.files.PdfFileDeleter
import com.example.data.files.PdfFileScanner
import com.example.data.files.SharePdfHelper
import com.example.data.local.MassPdfDatabase
import com.example.data.local.PdfRepository
import com.example.data.prefs.UserPreferencesRepository
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfValidationResult
import com.example.pdf.PdfValidator
import com.example.update.ApkValidationResult
import com.example.update.AppUpdateManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Mass PDF`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Mass PDF", appName)
    }

    @Test
    fun `semantic version comparison handles 1_10_0 greater than 1_2_0`() {
        assertTrue(AppUpdateManager.isVersionNewer("v1.10.0", "1.2.0"))
        assertTrue(AppUpdateManager.isVersionNewer("1.10.0", "1.2.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.2.0", "1.10.0"))
        assertFalse(AppUpdateManager.isVersionNewer("1.0.0", "1.0.0"))
    }

    @Test
    fun `pdf validator rejects empty and non-pdf files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emptyFile = File(context.cacheDir, "empty.pdf").apply { writeBytes(ByteArray(0)) }
        assertTrue(PdfValidator.validateFile(emptyFile) is PdfValidationResult.Invalid)

        val badHeader = File(context.cacheDir, "bad.pdf").apply { writeText("HELLO_WORLD") }
        assertTrue(PdfValidator.validateFile(badHeader) is PdfValidationResult.Invalid)

        val validHeader = File(context.cacheDir, "good.pdf").apply { writeText("%PDF-1.4\n...") }
        assertTrue(PdfValidator.validateFile(validHeader) is PdfValidationResult.Valid)

        emptyFile.delete()
        badHeader.delete()
        validHeader.delete()
    }

    @Test
    fun `sanitizePdfName and resolveConfinedTargetFile block path traversal`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val baseDir = File(context.cacheDir, "test_confined").apply { mkdirs() }

        val sanitized = IntentPdfImporter.sanitizePdfName("../../etc/passwd")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertTrue(sanitized.endsWith(".pdf"))

        assertNull(IntentPdfImporter.resolveConfinedTargetFile(baseDir, "../../escape.pdf"))
        val safeFile = IntentPdfImporter.resolveConfinedTargetFile(baseDir, "abc__$sanitized")
        assertTrue(safeFile != null && safeFile.canonicalPath.startsWith(baseDir.canonicalPath))
        baseDir.deleteRecursively()
    }

    @Test
    fun `copyWithSizeLimit aborts when stream exceeds maxBytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val target = File(context.cacheDir, "oversize.pdf")
        val payload = ByteArray(2048) { 0x25 }
        var threw = false
        try {
            IntentPdfImporter.copyWithSizeLimit(ByteArrayInputStream(payload), target, 1024L)
        } catch (_: IOException) {
            threw = true
        }
        assertTrue(threw)
        target.delete()
    }

    @Test
    fun `intent importer rejects cleartext http links`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val importer = IntentPdfImporter(context)
            val result = importer.importFromIntentUri(Uri.parse("http://example.com/doc.pdf"))
            assertTrue(result is ImportedPdfResult.Error)
        }
    }

    @Test
    fun `update manager enforces trusted github https urls and mandatory sha256`() {
        assertTrue(
            AppUpdateManager.isTrustedGithubApkUrl(
                "https://github.com/bimofakot/mass-pdf/releases/download/v1.0.1/Mass-PDF-Terbaru.apk"
            )
        )
        assertTrue(
            AppUpdateManager.isTrustedGithubApkUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/123.apk"
            )
        )
        assertFalse(AppUpdateManager.isTrustedGithubApkUrl("http://github.com/evil.apk"))
        assertFalse(AppUpdateManager.isTrustedGithubApkUrl("https://evil.example.com/Mass-PDF.apk"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AppUpdateManager(context, UserPreferencesRepository(context))
        val fakeApk = File(context.cacheDir, "fake_update.apk").apply { writeText("not_an_apk") }
        val validation = manager.validateDownloadedApk(fakeApk, null)
        assertTrue(validation is ApkValidationResult.Invalid)
        assertFalse(fakeApk.exists())
    }

    @Test
    fun `scanner excludes shared_pdfs directory from library scan`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val shareDir = File(context.cacheDir, SharePdfHelper.SHARED_DIR_NAME).apply { mkdirs() }
            val sharedFile = File(shareDir, "share_test.pdf").apply { writeText("%PDF-1.4\n...") }
            val scanner = PdfFileScanner(context)
            val scanned = scanner.scanDevicePdfs()
            assertFalse(scanned.any { it.localPath == sharedFile.absolutePath })
            sharedFile.delete()
        }
    }

    @Test
    fun `clearing temporary cache preserves saved_pdfs and migrates legacy imported_pdfs`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val legacyDir = File(context.cacheDir, IntentPdfImporter.LEGACY_IMPORTED_DIR_NAME).apply { mkdirs() }
            val legacyPdf = File(legacyDir, "abc__Doc.pdf").apply { writeText("%PDF-1.4\n...") }

            val shareDir = File(context.cacheDir, SharePdfHelper.SHARED_DIR_NAME).apply { mkdirs() }
            val tempShareFile = File(shareDir, "share_temp.pdf").apply { writeText("%PDF-1.4\n...") }

            val importer = IntentPdfImporter(context)
            importer.migrateAndCleanTemporaryCaches()

            val migratedFile = File(File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME), "abc__Doc.pdf")
            assertTrue(migratedFile.exists())
            assertFalse(legacyPdf.exists())

            importer.clearTemporaryShareCache()
            assertFalse(tempShareFile.exists())
            assertTrue(migratedFile.exists())

            migratedFile.delete()
        }
    }

    @Test
    fun `folder classifier detects WhatsApp, Telegram, Download, Documents, and SD Card`() {
        assertEquals(
            "WhatsApp",
            PdfFileScanner.classifyFolderLabel("/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents/nota.pdf")
        )
        assertEquals(
            "Telegram",
            PdfFileScanner.classifyFolderLabel("/storage/emulated/0/Telegram/Telegram Documents/ebook.pdf")
        )
        assertEquals(
            "Unduhan",
            PdfFileScanner.classifyFolderLabel("/storage/emulated/0/Download/file.pdf")
        )
        assertEquals(
            "Dokumen",
            PdfFileScanner.classifyFolderLabel("/storage/emulated/0/Documents/surat.pdf")
        )
        assertEquals(
            "SD Card",
            PdfFileScanner.classifyFolderLabel("/storage/1234-5678/Buku/materi.pdf", isRemovableVolume = true)
        )
    }

    @Test
    fun `cached_pdfs sync preserves pageCount and deleter removes physical file and entries`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = MassPdfDatabase.getInstance(context)
            val repo = PdfRepository(db.massPdfDao())

            val tempPdf = File(context.filesDir, "test_sync_delete.pdf").apply { writeText("%PDF-1.4\n...") }
            val item = PdfDocumentItem(
                docKey = "file_test_sync",
                title = "test_sync_delete.pdf",
                uriString = Uri.fromFile(tempPdf).toString(),
                localPath = tempPdf.absolutePath,
                sizeBytes = tempPdf.length(),
                lastModifiedMs = tempPdf.lastModified(),
                folderLabel = "Tersimpan"
            )

            repo.syncScannedPdfs(listOf(item), pruneExternallyDeleted = false)
            repo.updateCachedPageCount(item.docKey, 12)

            val resynced = repo.syncScannedPdfs(listOf(item), pruneExternallyDeleted = false)
            assertEquals(12, resynced.first().pageCount)

            val deleted = PdfFileDeleter.deletePhysicalFile(context, item.uriString, item.localPath)
            assertTrue(deleted)
            assertFalse(tempPdf.exists())

            repo.deleteDocumentEntries(item.docKey)
            assertTrue(repo.getCachedPdfsOnce().none { it.docKey == item.docKey })
        }
    }

    @Test
    fun `render engine sets valid max width constant for Low-RAM devices`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = PdfRenderEngine(context)
        assertTrue(
            engine.maxAllowedRenderWidthPx == PdfRenderEngine.MAX_RENDER_WIDTH_PX ||
                engine.maxAllowedRenderWidthPx == PdfRenderEngine.LOW_RAM_MAX_RENDER_WIDTH_PX
        )
    }

    @Test
    fun `update manager parses release tag from redirect url and caches update metadata`() {
        assertEquals(
            "v1.0.1",
            AppUpdateManager.extractTagFromReleaseUrl(
                "https://github.com/bimofakot/mass-pdf/releases/tag/v1.0.1"
            )
        )
        assertNull(
            AppUpdateManager.extractTagFromReleaseUrl(
                "https://github.com/bimofakot/mass-pdf/releases"
            )
        )

        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val prefs = UserPreferencesRepository(context)
            val sample = com.example.data.prefs.CachedUpdateData(
                versionTag = "v1.0.1",
                releaseTitle = "Mass PDF v1.0.1",
                releaseNotes = "Perbaikan fondasi",
                apkUrl = "https://github.com/bimofakot/mass-pdf/releases/download/v1.0.1/Mass-PDF-Terbaru.apk",
                apkName = "Mass-PDF-Terbaru.apk",
                apkSizeBytes = 3_000_000L,
                sha256Digest = "a".repeat(64)
            )
            prefs.saveUpdateCheckMetadata("W/\"etag123\"", 12345L, sample)
            val loaded = prefs.getCachedUpdate()
            assertEquals("v1.0.1", loaded?.versionTag)
            assertEquals("a".repeat(64), loaded?.sha256Digest)
            prefs.clearCachedUpdate()
            assertNull(prefs.getCachedUpdate())
        }
    }

    @Test
    fun `update manager extracts clean changelog bullets and strips sha256 noise`() {
        val sampleChangelog = """
            ## [1.0.2] — Perbaikan Pembaruan Otomatis
            
            ### Diperbaiki & Ditingkatkan
            - Menyimpan metadata rilis terbaru agar popup update selalu muncul.
            - Fallback otomatis saat terkena batas permintaan GitHub.
            
            ---
            
            ## [1.0.1] — Fondasi
            - Fitur lama
        """.trimIndent()

        val extracted = AppUpdateManager.extractChangelogSection(sampleChangelog, "v1.0.2")
        val cleanFromChangelog = AppUpdateManager.formatReleaseNotes(extracted)
        assertTrue(cleanFromChangelog != null && cleanFromChangelog.contains("• Menyimpan metadata rilis terbaru"))
        assertFalse(cleanFromChangelog!!.contains("Fitur lama"))

        val noisyBody = """
            Rilis resmi **Mass PDF v1.0.2**.

            ### Verifikasi Keamanan (SHA-256)
            `Mass-PDF-Terbaru.apk`:
            ```
            ${"a".repeat(64)}
            ```
            ## What's Changed
            * release: v1.0.2 fix auto-update by @bimofakot in https://github.com/bimofakot/mass-pdf/pull/1
            **Full Changelog**: https://github.com/bimofakot/mass-pdf/compare/v1.0.1...v1.0.2
        """.trimIndent()

        val cleanedNoisy = AppUpdateManager.formatReleaseNotes(noisyBody)
        assertTrue(cleanedNoisy != null && cleanedNoisy.contains("• release: v1.0.2 fix auto-update"))
        assertFalse(cleanedNoisy!!.contains("a".repeat(64)))
        assertFalse(cleanedNoisy.contains("Full Changelog"))
        assertFalse(cleanedNoisy.contains("https://github.com"))

        val boilerplateOnly = """
            Rilis resmi **Mass PDF v1.0.2**.

            ### Verifikasi Keamanan (SHA-256)
            `Mass-PDF-Terbaru.apk`:
            ```
            ${"b".repeat(64)}
            ```
        """.trimIndent()
        assertNull(AppUpdateManager.formatReleaseNotes(boilerplateOnly))

        val htmlAndLinkNoise = """
            <!-- comment -->
            ### Diperbaiki & Ditingkatkan
            - Lihat [peta jalan](https://example.com) untuk detail.
            ---
            <details open>
            <summary>Verifikasi Keamanan (SHA-256)</summary>
            Mass-PDF-Terbaru.apk:
            ${"c".repeat(64)}
            </details>
        """.trimIndent()
        val sanitized = AppUpdateManager.formatReleaseNotes(htmlAndLinkNoise)
        assertTrue(sanitized != null && sanitized.contains("• Lihat peta jalan untuk detail."))
        assertFalse(sanitized!!.contains("https://example.com"))
        assertFalse(sanitized.contains("<details"))
        assertFalse(sanitized.contains("<summary"))
        assertFalse(sanitized.contains("---"))
        assertFalse(sanitized.contains("c".repeat(64)))
    }
}

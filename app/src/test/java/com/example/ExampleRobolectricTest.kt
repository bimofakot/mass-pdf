package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.files.ImportedPdfResult
import com.example.data.files.IntentPdfImporter
import com.example.data.files.PdfDocumentItem
import com.example.data.files.PdfFileDeleter
import com.example.data.files.PdfFileRenamer
import com.example.data.files.PdfFileScanner
import com.example.data.files.PdfLibraryViewMode
import com.example.data.files.PdfSourceFilter
import com.example.data.files.RenamePdfResult
import com.example.data.files.SharePdfHelper
import com.example.data.local.MassPdfDatabase
import com.example.data.local.PdfRepository
import com.example.data.prefs.UserPreferencesRepository
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfValidationResult
import com.example.pdf.PdfValidator
import com.example.ui.screens.AppChangelogCatalog
import com.example.ui.viewmodel.MainViewModel
import com.example.update.ApkValidationResult
import com.example.update.AppUpdateManager
import kotlinx.coroutines.flow.first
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

    @Test
    fun `renamer renames physical file safely, blocks collisions, and preserves history and bookmarks`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = MassPdfDatabase.getInstance(context)
            val repo = PdfRepository(db.massPdfDao())

            val testDir = File(context.filesDir, "rename_test_dir").apply {
                deleteRecursively()
                mkdirs()
            }
            val originalFile = File(testDir, "Laporan_Awal.pdf").apply { writeText("%PDF-1.4\n...") }
            val conflictFile = File(testDir, "Sudah_Ada.pdf").apply { writeText("%PDF-1.4\n...") }

            val doc = PdfDocumentItem(
                docKey = "file_rename_orig",
                title = originalFile.name,
                uriString = Uri.fromFile(originalFile).toString(),
                localPath = originalFile.absolutePath,
                sizeBytes = originalFile.length(),
                lastModifiedMs = originalFile.lastModified(),
                folderLabel = "Dokumen",
                pageCount = 15
            )

            repo.syncScannedPdfs(listOf(doc), pruneExternallyDeleted = false)
            repo.saveReadingProgress(
                docKey = doc.docKey,
                title = doc.title,
                uriString = doc.uriString,
                localPath = doc.localPath,
                lastPage = 4,
                totalPages = 15,
                fileSizeBytes = doc.sizeBytes,
                sourceLabel = doc.folderLabel
            )
            repo.toggleBookmark(
                docKey = doc.docKey,
                docTitle = doc.title,
                uriString = doc.uriString,
                localPath = doc.localPath,
                pageIndex = 4,
                totalPages = 15
            )

            // Reject collision
            val collisionRes = PdfFileRenamer.renamePhysicalFile(context, doc, "Sudah_Ada")
            assertTrue(collisionRes is RenamePdfResult.Error)
            assertTrue(originalFile.exists())

            // Reject blank
            val blankRes = PdfFileRenamer.renamePhysicalFile(context, doc, "   ")
            assertTrue(blankRes is RenamePdfResult.Error)

            // Sanitize & rename cleanly
            val successRes = PdfFileRenamer.renamePhysicalFile(context, doc, "../Laporan_Final_2026")
            assertTrue(successRes is RenamePdfResult.Success)
            val renamed = successRes as RenamePdfResult.Success
            assertEquals(".._Laporan_Final_2026.pdf".replace("..", "_"), renamed.newTitle)
            assertFalse(originalFile.exists())
            assertTrue(File(renamed.newLocalPath!!).exists())

            repo.renameDocumentEntries(
                oldDocKey = doc.docKey,
                newDocKey = renamed.newDocKey,
                newTitle = renamed.newTitle,
                newUriString = renamed.newUriString,
                newLocalPath = renamed.newLocalPath
            )

            val updatedHistory = repo.getHistoryByKey(renamed.newDocKey)
            assertEquals(4, updatedHistory?.lastPage)
            assertEquals(renamed.newTitle, updatedHistory?.title)
            val updatedBookmarks = repo.bookmarksForDocument(renamed.newDocKey).first()
            assertEquals(1, updatedBookmarks.size)
            assertEquals(renamed.newTitle, updatedBookmarks.first().docTitle)

            // Clear history preserves cached PDFs & physical file
            repo.clearAllHistory()
            assertTrue(repo.readingHistory.first().isEmpty())
            assertTrue(File(renamed.newLocalPath).exists())
            assertTrue(repo.getCachedPdfsOnce().any { it.docKey == renamed.newDocKey })

            repo.deleteDocumentEntries(renamed.newDocKey)
            conflictFile.delete()
            testDir.deleteRecursively()
        }
    }

    @Test
    fun `preferences store library view mode and deduplicated recent searches`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val prefs = UserPreferencesRepository(context)

            prefs.setLibraryViewMode(PdfLibraryViewMode.GRID)
            assertEquals(PdfLibraryViewMode.GRID, prefs.libraryViewMode.first())

            prefs.clearSearchQueries()
            prefs.addSearchQuery("KTP")
            prefs.addSearchQuery("a") // ignored (< 2 chars)
            prefs.addSearchQuery("Makalah")
            prefs.addSearchQuery("ktp") // moves to front deduplicated
            val queries = prefs.recentSearchQueries.first()
            assertEquals(listOf("ktp", "Makalah"), queries)

            prefs.removeSearchQuery("Makalah")
            assertEquals(listOf("ktp"), prefs.recentSearchQueries.first())
            prefs.clearSearchQueries()
            assertTrue(prefs.recentSearchQueries.first().isEmpty())
        }
    }

    @Test
    fun `source filter classification matches expected document labels`() {
        val waDoc = PdfDocumentItem("1", "a.pdf", "file:///a.pdf", null, 100L, 1L, "WhatsApp")
        val otherDoc = PdfDocumentItem("2", "b.pdf", "file:///b.pdf", null, 100L, 1L, "SD Card")

        assertTrue(MainViewModel.matchesSourceFilter(waDoc, PdfSourceFilter.ALL))
        assertTrue(MainViewModel.matchesSourceFilter(waDoc, PdfSourceFilter.WHATSAPP))
        assertFalse(MainViewModel.matchesSourceFilter(waDoc, PdfSourceFilter.DOWNLOADS))
        assertTrue(MainViewModel.matchesSourceFilter(otherDoc, PdfSourceFilter.OTHER))
        assertFalse(MainViewModel.matchesSourceFilter(waDoc, PdfSourceFilter.OTHER))
    }

    @Test
    fun `scanner skips non-PDF media folders while preserving WhatsApp Documents and Telegram`() {
        assertTrue(PdfFileScanner.shouldSkipDirectory("WhatsApp Stickers", "/storage/emulated/0/WhatsApp/Media/WhatsApp Stickers", depth = 3))
        assertTrue(PdfFileScanner.shouldSkipDirectory("WhatsApp Images", "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images", depth = 5))
        assertTrue(PdfFileScanner.shouldSkipDirectory("DCIM", "/storage/emulated/0/DCIM", depth = 0))
        assertTrue(PdfFileScanner.shouldSkipDirectory("data", "/storage/emulated/0/Android/data", depth = 1))

        assertFalse(PdfFileScanner.shouldSkipDirectory("WhatsApp Documents", "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents", depth = 5))
        assertFalse(PdfFileScanner.shouldSkipDirectory("Telegram Documents", "/storage/emulated/0/Telegram/Telegram Documents", depth = 1))
        assertFalse(PdfFileScanner.shouldSkipDirectory("Download", "/storage/emulated/0/Download", depth = 0))
        assertFalse(PdfFileScanner.shouldSkipDirectory("Documents", "/storage/emulated/0/Documents", depth = 0))
        assertFalse(PdfFileScanner.shouldSkipDirectory("media", "/storage/emulated/0/Android/media", depth = 1))
    }

    @Test
    fun `syncScannedPdfs reconciles history and bookmarks when docKey transitions to media index`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = MassPdfDatabase.getInstance(context)
            val repo = PdfRepository(db.massPdfDao())

            val pdfFile = File(context.filesDir, "Reindex_Check.pdf").apply { writeText("%PDF-1.4\n...") }
            val oldKey = "file_old_hash_123"
            val newMediaKey = "media_9991"

            repo.saveReadingProgress(
                docKey = oldKey,
                title = pdfFile.name,
                uriString = Uri.fromFile(pdfFile).toString(),
                localPath = pdfFile.absolutePath,
                lastPage = 7,
                totalPages = 20,
                fileSizeBytes = pdfFile.length(),
                sourceLabel = "Dokumen"
            )
            repo.toggleBookmark(
                docKey = oldKey,
                docTitle = pdfFile.name,
                uriString = Uri.fromFile(pdfFile).toString(),
                localPath = pdfFile.absolutePath,
                pageIndex = 7,
                totalPages = 20
            )

            val scannedAsMedia = PdfDocumentItem(
                docKey = newMediaKey,
                title = pdfFile.name,
                uriString = "content://media/external/file/9991",
                localPath = pdfFile.absolutePath,
                sizeBytes = pdfFile.length(),
                lastModifiedMs = pdfFile.lastModified(),
                folderLabel = "Dokumen"
            )
            repo.syncScannedPdfs(listOf(scannedAsMedia), pruneExternallyDeleted = true)

            val migratedHistory = repo.getHistoryByKey(newMediaKey)
            assertEquals(7, migratedHistory?.lastPage)
            assertNull(repo.getHistoryByKey(oldKey))

            val migratedBookmarks = repo.bookmarksForDocument(newMediaKey).first()
            assertEquals(1, migratedBookmarks.size)
            assertEquals(7, migratedBookmarks.first().pageIndex)

            repo.deleteDocumentEntries(newMediaKey)
            pdfFile.delete()
        }
    }

    @Test
    fun `render engine returns Error cleanly instead of hanging when source file is missing or invalid`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val engine = PdfRenderEngine(context)
            val missing = File(context.cacheDir, "does_not_exist.pdf")
            val result = engine.openDocument("missing_doc", missing, null)
            assertTrue(result is com.example.pdf.PdfOpenResult.Error)
            engine.close()
        }
    }

    @Test
    fun `version bump and offline changelog catalog reflect 1_3_2`() {
        assertEquals("1.3.2", BuildConfig.VERSION_NAME)
        assertEquals(12, BuildConfig.VERSION_CODE)

        val entries = AppChangelogCatalog.entries
        assertTrue(entries.isNotEmpty())
        assertEquals("1.3.2", entries.first().version)
        assertTrue(entries.all { it.highlights.isNotEmpty() })
        assertEquals(entries.size, entries.map { it.version }.distinct().size)
    }

    @Test
    fun `reader preferences store color theme, scroll mode, auto crop, and brightness`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val prefs = UserPreferencesRepository(context)

            prefs.setReaderColorTheme(com.example.data.prefs.ReaderColorTheme.SEPIA)
            assertEquals(com.example.data.prefs.ReaderColorTheme.SEPIA, prefs.readerColorTheme.first())
            assertFalse(prefs.nightReadingMode.first())

            prefs.setReaderColorTheme(com.example.data.prefs.ReaderColorTheme.NIGHT)
            assertTrue(prefs.nightReadingMode.first())

            prefs.setReaderScrollMode(com.example.data.prefs.ReaderScrollMode.HORIZONTAL)
            assertEquals(com.example.data.prefs.ReaderScrollMode.HORIZONTAL, prefs.readerScrollMode.first())

            prefs.setReaderAutoCropMargins(true)
            assertTrue(prefs.readerAutoCropMargins.first())

            prefs.setReaderBrightness(0.65f)
            assertEquals(0.65f, prefs.readerBrightness.first(), 0.001f)

            prefs.setReaderBrightness(UserPreferencesRepository.SYSTEM_BRIGHTNESS)
            assertEquals(UserPreferencesRepository.SYSTEM_BRIGHTNESS, prefs.readerBrightness.first(), 0.001f)
        }
    }

    @Test
    fun `bookmark repository upserts and updates bookmark notes`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = MassPdfDatabase.getInstance(context)
            val repo = PdfRepository(db.massPdfDao())

            val key = "note_test_doc"
            repo.upsertBookmarkWithNote(
                docKey = key,
                docTitle = "Catatan_Ujian.pdf",
                uriString = "file:///Catatan_Ujian.pdf",
                localPath = null,
                pageIndex = 3,
                totalPages = 20,
                note = "  Rumus integral bab 3  "
            )

            val saved = repo.getBookmark(key, 3)
            assertEquals("Rumus integral bab 3", saved?.note)

            repo.updateBookmarkNoteById(saved!!.id, "Revisi catatan")
            val updated = repo.getBookmark(key, 3)
            assertEquals("Revisi catatan", updated?.note)

            repo.deleteDocumentEntries(key)
        }
    }

    @Test
    fun `auto crop computes content bounds and ignores blank white pages`() {
        val blank = android.graphics.Bitmap.createBitmap(200, 300, android.graphics.Bitmap.Config.ARGB_8888)
        blank.eraseColor(android.graphics.Color.WHITE)
        assertNull(PdfRenderEngine.computeContentCropRect(blank))
        blank.recycle()

        val withContent = android.graphics.Bitmap.createBitmap(400, 600, android.graphics.Bitmap.Config.ARGB_8888)
        withContent.eraseColor(android.graphics.Color.WHITE)
        val canvas = android.graphics.Canvas(withContent)
        val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
        canvas.drawRect(80f, 120f, 320f, 480f, paint)

        val rect = PdfRenderEngine.computeContentCropRect(withContent)
        assertTrue(rect != null)
        assertTrue(rect!!.left in 60..85)
        assertTrue(rect.top in 95..125)
        assertTrue(rect.right in 315..345)
        assertTrue(rect.bottom in 475..505)
        withContent.recycle()
    }

    @Test
    fun `reader zoom math keeps focal point anchored and clamps pan cleanly`() {
        // Horizontal: double-tap on right edge (x = 1000 on 1000px viewport) at 2x zoom
        val hZoomRight = com.example.ui.components.ReaderZoomMath.computeHorizontalZoomAndPan(
            oldScale = 1f,
            newScale = 2f,
            oldPanX = 0f,
            oldPanY = 0f,
            focalX = 1000f,
            focalY = 1000f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 2000f,
            contentWidthPx = 1000f,
            contentHeightPx = 1400f
        )
        assertEquals(-500f, hZoomRight.panX, 0.01f)
        assertEquals(0f, hZoomRight.panY, 0.01f)

        // Vertical: pinch at y = 400 from 1x to 2x scrolls forward by 200px so y=400 stays under finger
        val vZoom = com.example.ui.components.ReaderZoomMath.computeVerticalZoomAndScroll(
            oldScale = 1f,
            newScale = 2f,
            oldPanX = 0f,
            focalX = 750f,
            focalY = 400f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            viewportWidthPx = 1000f
        )
        assertEquals(-250f, vZoom.panX, 0.01f)
        assertEquals(200f, vZoom.scrollDeltaPx, 0.01f)

        // Reset to 1x zeroes pan offsets
        val hReset = com.example.ui.components.ReaderZoomMath.computeHorizontalZoomAndPan(
            oldScale = 2f,
            newScale = 1f,
            oldPanX = -300f,
            oldPanY = 200f,
            focalX = 500f,
            focalY = 1000f,
            panDeltaX = 0f,
            panDeltaY = 0f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 2000f,
            contentWidthPx = 1000f,
            contentHeightPx = 1400f
        )
        assertEquals(0f, hReset.panX, 0.01f)
        assertEquals(0f, hReset.panY, 0.01f)
    }

    @Test
    fun `deleter returns false instead of false positive when localPath parent is unreadable and content uri fails`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val deleted = PdfFileDeleter.deletePhysicalFile(
                context = context,
                uriString = "content://media/external/file/999999",
                localPath = "/nonexistent_restricted_root_xyz/Download/missing.pdf"
            )
            assertFalse(deleted)
        }
    }

    @Test
    fun `syncScannedPdfs preserves newer history and avoids duplicate bookmarks on key reconciliation`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = MassPdfDatabase.getInstance(context)
            val repo = PdfRepository(db.massPdfDao())

            val pdfFile = File(context.filesDir, "Reconcile_Dedupe.pdf").apply { writeText("%PDF-1.4\n...") }
            val oldKey = "file_old_reconcile_key"
            val mediaKey = "media_8881"
            val canonicalPath = pdfFile.canonicalPath

            // Insert older file_ history and newer media_ history directly
            db.massPdfDao().upsertHistory(
                com.example.data.local.ReadingHistoryEntity(
                    docKey = oldKey,
                    title = pdfFile.name,
                    uriString = Uri.fromFile(pdfFile).toString(),
                    localPath = canonicalPath,
                    lastPage = 2,
                    totalPages = 20,
                    fileSizeBytes = pdfFile.length(),
                    sourceLabel = "Dokumen",
                    lastOpenedAt = 1_000L
                )
            )
            db.massPdfDao().upsertHistory(
                com.example.data.local.ReadingHistoryEntity(
                    docKey = mediaKey,
                    title = pdfFile.name,
                    uriString = "content://media/external/file/8881",
                    localPath = canonicalPath,
                    lastPage = 14,
                    totalPages = 20,
                    fileSizeBytes = pdfFile.length(),
                    sourceLabel = "Dokumen",
                    lastOpenedAt = 5_000L
                )
            )

            // Same page bookmarked under both keys (old has note, new has blank note)
            repo.upsertBookmarkWithNote(
                docKey = oldKey,
                docTitle = pdfFile.name,
                uriString = Uri.fromFile(pdfFile).toString(),
                localPath = canonicalPath,
                pageIndex = 5,
                totalPages = 20,
                note = "Catatan penting"
            )
            repo.upsertBookmarkWithNote(
                docKey = mediaKey,
                docTitle = pdfFile.name,
                uriString = "content://media/external/file/8881",
                localPath = canonicalPath,
                pageIndex = 5,
                totalPages = 20,
                note = ""
            )

            val scanned = PdfDocumentItem(
                docKey = mediaKey,
                title = pdfFile.name,
                uriString = "content://media/external/file/8881",
                localPath = canonicalPath,
                sizeBytes = pdfFile.length(),
                lastModifiedMs = pdfFile.lastModified(),
                folderLabel = "Dokumen"
            )
            repo.syncScannedPdfs(listOf(scanned), pruneExternallyDeleted = false)

            val finalHistory = repo.getHistoryByKey(mediaKey)
            assertEquals(14, finalHistory?.lastPage)
            assertNull(repo.getHistoryByKey(oldKey))

            val finalBookmarks = repo.bookmarksForDocument(mediaKey).first()
            assertEquals(1, finalBookmarks.size)
            assertEquals("Catatan penting", finalBookmarks.first().note)

            repo.deleteDocumentEntries(mediaKey)
            pdfFile.delete()
        }
    }

    @Test
    fun `brightness min and max labels render single percent sign`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val minLabel = context.getString(R.string.brightness_min_label)
        val maxLabel = context.getString(R.string.brightness_max_label)
        assertFalse(minLabel.contains("%%"))
        assertFalse(maxLabel.contains("%%"))
        assertTrue(minLabel.contains("5%"))
        assertTrue(maxLabel.contains("100%"))
    }

    @Test
    fun `pdf validator handles chunked InputStream returning 1 byte per read`() {
        fun singleByteStream(bytes: ByteArray): java.io.InputStream = object : java.io.InputStream() {
            private var pos = 0
            override fun read(): Int = if (pos < bytes.size) bytes[pos++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= bytes.size) return -1
                if (len <= 0) return 0
                b[off] = bytes[pos++]
                return 1
            }
        }

        assertTrue(PdfValidator.hasPdfMagicHeader(singleByteStream("%PDF-1.7\n...".toByteArray(Charsets.US_ASCII))))
        assertFalse(PdfValidator.hasPdfMagicHeader(singleByteStream("%PNG-1.0".toByteArray(Charsets.US_ASCII))))
        assertFalse(PdfValidator.hasPdfMagicHeader(singleByteStream("%PDF".toByteArray(Charsets.US_ASCII))))
    }

    @Test
    fun `thumbnail cache deletes corrupt cached file instead of leaving permanently broken thumbnail`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val manager = com.example.pdf.ThumbnailCacheManager(context) { _, _ -> null }
            val docKey = "corrupt_thumb_doc_131"
            val hashBytes = java.security.MessageDigest.getInstance("SHA-256").digest(docKey.toByteArray())
            val hashed = hashBytes.joinToString("") { "%02x".format(it) }.take(32)
            val thumbDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
            val corruptFile = File(thumbDir, "thumb_$hashed.jpg").apply {
                writeText("not-a-valid-jpeg-payload")
            }
            assertTrue(corruptFile.exists())

            val result = manager.getThumbnail(
                docKey = docKey,
                uriString = "file:///nonexistent_thumb_doc_131.pdf",
                localPath = "/nonexistent_thumb_doc_131.pdf"
            )
            assertNull(result)
            assertFalse(corruptFile.exists())
        }
    }

    @Test
    fun `renameDocumentEntries deduplicates colliding page bookmarks and updates metadata`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = MassPdfDatabase.getInstance(context)
            val repo = PdfRepository(db.massPdfDao())

            val oldKey = "rename_dedupe_old"
            val newKey = "rename_dedupe_new"

            repo.upsertBookmarkWithNote(
                docKey = oldKey,
                docTitle = "Draft.pdf",
                uriString = "file:///Draft.pdf",
                localPath = null,
                pageIndex = 2,
                totalPages = 10,
                note = "Catatan lama"
            )
            repo.upsertBookmarkWithNote(
                docKey = oldKey,
                docTitle = "Draft.pdf",
                uriString = "file:///Draft.pdf",
                localPath = null,
                pageIndex = 5,
                totalPages = 10,
                note = "Halaman unik"
            )
            repo.upsertBookmarkWithNote(
                docKey = newKey,
                docTitle = "OldTarget.pdf",
                uriString = "file:///OldTarget.pdf",
                localPath = null,
                pageIndex = 2,
                totalPages = 10,
                note = ""
            )

            repo.renameDocumentEntries(
                oldDocKey = oldKey,
                newDocKey = newKey,
                newTitle = "Final.pdf",
                newUriString = "file:///Final.pdf",
                newLocalPath = null
            )

            assertTrue(repo.bookmarksForDocument(oldKey).first().isEmpty())
            val merged = repo.bookmarksForDocument(newKey).first().sortedBy { it.pageIndex }
            assertEquals(2, merged.size)
            assertEquals(2, merged[0].pageIndex)
            assertEquals("Catatan lama", merged[0].note)
            assertEquals("Final.pdf", merged[0].docTitle)
            assertEquals(5, merged[1].pageIndex)
            assertEquals("Halaman unik", merged[1].note)
            assertEquals("Final.pdf", merged[1].docTitle)

            repo.deleteDocumentEntries(newKey)
        }
    }

    @Test
    fun `update manager validates release tags against path traversal and unsafe characters`() {
        assertTrue(AppUpdateManager.isSafeReleaseTag("v1.3.2"))
        assertTrue(AppUpdateManager.isSafeReleaseTag("v1.3.2-rc.1"))
        assertFalse(AppUpdateManager.isSafeReleaseTag(".."))
        assertFalse(AppUpdateManager.isSafeReleaseTag("v1.0/../main"))
        assertFalse(AppUpdateManager.isSafeReleaseTag("v1.0?foo=bar"))
        assertNull(
            AppUpdateManager.extractTagFromReleaseUrl(
                "https://github.com/bimofakot/mass-pdf/releases/tag/v1.0/extra"
            )
        )
    }
}

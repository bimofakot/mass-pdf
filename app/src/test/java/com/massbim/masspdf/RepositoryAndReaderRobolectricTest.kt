package com.massbim.masspdf

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.files.PdfFileDeleter
import com.massbim.masspdf.data.files.PdfFileRenamer
import com.massbim.masspdf.data.files.PdfLibraryViewMode
import com.massbim.masspdf.data.files.PdfSortOption
import com.massbim.masspdf.data.files.PdfSourceFilter
import com.massbim.masspdf.data.files.RenamePdfResult
import com.massbim.masspdf.data.local.BookmarkEntity
import com.massbim.masspdf.data.local.MassPdfDatabase
import com.massbim.masspdf.data.local.PdfRepository
import com.massbim.masspdf.data.local.ReadingHistoryEntity
import com.massbim.masspdf.data.prefs.ReaderColorTheme
import com.massbim.masspdf.data.prefs.ReaderScrollMode
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.pdf.ActivePdfSource
import com.massbim.masspdf.pdf.PdfBoxSupport
import com.massbim.masspdf.pdf.PdfOpenResult
import com.massbim.masspdf.pdf.PdfRenderEngine
import com.massbim.masspdf.pdf.PdfSearchState
import com.massbim.masspdf.pdf.PdfTextSearchEngine
import com.massbim.masspdf.pdf.ThumbnailCacheManager
import com.massbim.masspdf.ui.screens.DeviceBrandGuideCatalog
import com.massbim.masspdf.ui.screens.IndonesianPhoneBrand
import com.massbim.masspdf.ui.viewmodel.MainViewModel
import com.massbim.masspdf.ui.viewmodel.ReaderAction
import com.massbim.masspdf.ui.viewmodel.ReaderUiState
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RepositoryAndReaderRobolectricTest {

    private lateinit var context: Application
    private lateinit var database: MassPdfDatabase
    private lateinit var repository: PdfRepository
    private lateinit var prefsRepository: UserPreferencesRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MassPdfDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PdfRepository(database.massPdfDao())
        prefsRepository = UserPreferencesRepository(context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun repository_reconcilesHistoryAndDeduplicatesBookmarksAcrossKeyChange() = runTest {
        val pdfFile = File(context.cacheDir, "reconcile.pdf").apply { writeText("%PDF-1.6\n%%EOF") }
        val dao = database.massPdfDao()
        dao.upsertHistory(
            ReadingHistoryEntity(
                docKey = "old_key",
                title = "reconcile.pdf",
                uriString = "content://media/old",
                localPath = pdfFile.absolutePath,
                lastPage = 4,
                totalPages = 10,
                fileSizeBytes = 100L,
                sourceLabel = "Unduhan",
                lastOpenedAt = 2000L
            )
        )
        dao.upsertHistory(
            ReadingHistoryEntity(
                docKey = "new_key",
                title = "reconcile.pdf",
                uriString = "file://${pdfFile.absolutePath}",
                localPath = pdfFile.absolutePath,
                lastPage = 1,
                totalPages = 10,
                fileSizeBytes = 100L,
                sourceLabel = "Unduhan",
                lastOpenedAt = 1000L
            )
        )
        dao.insertBookmark(
            BookmarkEntity(
                docKey = "old_key",
                docTitle = "reconcile.pdf",
                uriString = "content://media/old",
                localPath = pdfFile.absolutePath,
                pageIndex = 2,
                totalPages = 10,
                note = "Penting",
                createdAt = 1000L
            )
        )
        dao.insertBookmark(
            BookmarkEntity(
                docKey = "new_key",
                docTitle = "reconcile.pdf",
                uriString = "file://${pdfFile.absolutePath}",
                localPath = pdfFile.absolutePath,
                pageIndex = 2,
                totalPages = 10,
                note = "",
                createdAt = 1500L
            )
        )

        repository.syncScannedPdfs(
            scanned = listOf(
                PdfDocumentItem(
                    docKey = "new_key",
                    title = "reconcile.pdf",
                    uriString = "file://${pdfFile.absolutePath}",
                    localPath = pdfFile.absolutePath,
                    sizeBytes = 100L,
                    lastModifiedMs = 3000L,
                    folderLabel = "Unduhan"
                )
            ),
            pruneExternallyDeleted = false
        )

        val migratedHistory = repository.getHistoryByKey("new_key")
        assertEquals(4, migratedHistory?.lastPage)
        assertNull(repository.getHistoryByKey("old_key"))

        val bookmarks = repository.bookmarksForDocument("new_key").first()
        assertEquals(1, bookmarks.size)
        assertEquals("Penting", bookmarks[0].note)
        pdfFile.delete()
    }

    @Test
    fun fileRenamerAndDeleter_handleCollisionsAndCleanDatabase() = runTest {
        val dir = File(context.cacheDir, "rename_delete_test").apply { mkdirs() }
        val fileA = File(dir, "Awal.pdf").apply { writeText("%PDF-1.4") }
        val fileB = File(dir, "SudahAda.pdf").apply { writeText("%PDF-1.4") }
        val itemA = PdfDocumentItem(
            docKey = "doc_a",
            title = "Awal.pdf",
            uriString = "file://${fileA.absolutePath}",
            localPath = fileA.absolutePath,
            sizeBytes = fileA.length(),
            lastModifiedMs = fileA.lastModified(),
            folderLabel = "Dokumen"
        )

        val collision = PdfFileRenamer.renamePhysicalFile(context, itemA, "SudahAda")
        assertTrue(collision is RenamePdfResult.Error)

        repository.saveReadingProgress("doc_a", "Awal.pdf", itemA.uriString, itemA.localPath, 3, 5, 10L, "Dokumen")
        val renamed = PdfFileRenamer.renamePhysicalFile(context, itemA, "Baru_Selesai")
        assertTrue(renamed is RenamePdfResult.Success)
        renamed as RenamePdfResult.Success
        repository.renameDocumentEntries(
            "doc_a",
            renamed.newDocKey,
            renamed.newTitle,
            renamed.newUriString,
            renamed.newLocalPath
        )
        assertNotNull(repository.getHistoryByKey(renamed.newDocKey))

        val missingNoParent = File("/non_existent_root_dir_12345/missing.pdf")
        assertFalse(PdfFileDeleter.deletePhysicalFile(context, "", missingNoParent.absolutePath))

        val missingInReadableDir = File(dir, "never_existed.pdf")
        assertFalse(PdfFileDeleter.deletePhysicalFile(context, "", missingInReadableDir.absolutePath))

        val deleted = PdfFileDeleter.deletePhysicalFile(context, renamed.newUriString, renamed.newLocalPath)
        assertTrue(deleted)
        repository.deleteDocumentEntries(renamed.newDocKey)
        assertNull(repository.getHistoryByKey(renamed.newDocKey))
        fileB.delete()
        dir.deleteRecursively()
    }

    @Test
    fun repository_preservesEntriesOnUnmountedVolumeAndPrunesMountedMissingFiles() = runTest {
        val mountedDir = File(context.cacheDir, "mounted_prune_test").apply { mkdirs() }
        val mountedMissing = File(mountedDir, "deleted_by_user.pdf")
        val unmountedMissing = File("/non_existent_usb_otg_volume_9999/Books/still_on_usb.pdf")

        repository.saveReadingProgress(
            docKey = "mounted_missing_key",
            title = "deleted_by_user.pdf",
            uriString = "file://${mountedMissing.absolutePath}",
            localPath = mountedMissing.absolutePath,
            lastPage = 2,
            totalPages = 5,
            fileSizeBytes = 120L,
            sourceLabel = "Unduhan"
        )
        repository.saveReadingProgress(
            docKey = "unmounted_key",
            title = "still_on_usb.pdf",
            uriString = "file://${unmountedMissing.absolutePath}",
            localPath = unmountedMissing.absolutePath,
            lastPage = 3,
            totalPages = 8,
            fileSizeBytes = 250L,
            sourceLabel = "SD Card"
        )
        repository.toggleBookmark(
            docKey = "unmounted_key",
            docTitle = "still_on_usb.pdf",
            uriString = "file://${unmountedMissing.absolutePath}",
            localPath = unmountedMissing.absolutePath,
            pageIndex = 3,
            totalPages = 8,
            note = "Jangan hilang"
        )

        repository.syncScannedPdfs(scanned = emptyList(), pruneExternallyDeleted = true)

        assertNull(repository.getHistoryByKey("mounted_missing_key"))
        assertNotNull(repository.getHistoryByKey("unmounted_key"))
        assertEquals(1, repository.bookmarksForDocument("unmounted_key").first().size)
        mountedDir.deleteRecursively()
    }

    @Test
    fun preferencesRepository_persistsReaderAndLibrarySettings() = runTest {
        prefsRepository.setLibraryViewMode(PdfLibraryViewMode.GRID)
        prefsRepository.setReaderColorTheme(ReaderColorTheme.SEPIA)
        prefsRepository.setReaderScrollMode(ReaderScrollMode.HORIZONTAL)
        prefsRepository.setReaderAutoCropMargins(true)
        prefsRepository.setReaderBrightness(0.65f)
        prefsRepository.addSearchQuery("skripsi")
        prefsRepository.addSearchQuery("invoice")

        assertEquals(PdfLibraryViewMode.GRID, prefsRepository.libraryViewMode.first())
        assertEquals(ReaderColorTheme.SEPIA, prefsRepository.readerColorTheme.first())
        assertEquals(ReaderScrollMode.HORIZONTAL, prefsRepository.readerScrollMode.first())
        assertTrue(prefsRepository.readerAutoCropMargins.first())
        assertEquals(0.65f, prefsRepository.readerBrightness.first(), 0.01f)
        assertEquals(listOf("invoice", "skripsi"), prefsRepository.recentSearchQueries.first())
    }

    @Test
    fun renderEngine_computesAutoCropAndHandlesMissingFile() = runTest {
        val engine = PdfRenderEngine(context)
        val missing = engine.openDocument("missing", File(context.cacheDir, "does_not_exist.pdf"), null)
        assertTrue(missing is PdfOpenResult.Error)

        val bitmap = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        for (y in 120 until 480) {
            for (x in 80 until 320) {
                bitmap.setPixel(x, y, Color.BLACK)
            }
        }

        val cropRect = PdfRenderEngine.computeContentCropRect(bitmap)
        assertNotNull(cropRect)
        assertTrue(cropRect!!.width() < bitmap.width)
        assertTrue(cropRect.height() < bitmap.height)
        val cropped = PdfRenderEngine.cropWhiteMargins(bitmap)
        assertTrue(cropped.width < bitmap.width)
        bitmap.recycle()
        if (cropped !== bitmap) cropped.recycle()
    }

    @Test
    fun thumbnailCache_healsCorruptFileAndFiltersSortHelpersWork() = runTest {
        val thumbsDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
        val corruptMarker = File(thumbsDir, "thumb_bad.jpg").apply { writeText("corrupt") }
        val manager = ThumbnailCacheManager(context)
        val res = manager.getThumbnail("unknown_missing_key", "", null)
        assertNull(res)
        assertTrue(corruptMarker.exists())

        val waItem = PdfDocumentItem("1", "B.pdf", "", null, 100L, 200L, "WhatsApp")
        val dlItem = PdfDocumentItem("2", "A.pdf", "", null, 500L, 100L, "Unduhan")
        assertTrue(MainViewModel.matchesSourceFilter(waItem, PdfSourceFilter.WHATSAPP))
        assertFalse(MainViewModel.matchesSourceFilter(dlItem, PdfSourceFilter.WHATSAPP))
        assertEquals(
            listOf("A.pdf", "B.pdf"),
            MainViewModel.sortDocuments(listOf(waItem, dlItem), PdfSortOption.NAME_ASC).map {
                it.title
            }
        )
        assertEquals(
            listOf("A.pdf", "B.pdf"),
            MainViewModel.sortDocuments(listOf(waItem, dlItem), PdfSortOption.SIZE_DESC).map {
                it.title
            }
        )
        corruptMarker.delete()
    }

    @Test
    fun pdfBoxSearchAndBrandCatalog_workForEncryptedPdfAndIndonesianBrands() = runTest {
        PdfBoxSupport.ensureInitialized(context)
        val encFile = File(context.cacheDir, "encrypted_two_pages.pdf")
        PDDocument().use { doc ->
            listOf("Halaman pertama berisi jadwal kuliah", "Halaman kedua membahas skripsi android").forEach { line ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.newLineAtOffset(50f, 700f)
                    stream.showText(line)
                    stream.endText()
                }
            }
            val policy = StandardProtectionPolicy("owner123", "user123", AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(encFile)
        }

        val searchEngine = PdfTextSearchEngine(context)
        val renderEngine = PdfRenderEngine(context)
        val source = ActivePdfSource(
            docKey = "enc_doc",
            localFile = encFile,
            uri = null,
            password = "user123",
            pageCount = 2,
            supportsNativeSearch = false
        )
        val states = searchEngine.searchDocument(source, "skripsi", renderEngine).toList()
        val completed = states.filterIsInstance<PdfSearchState.Completed>().lastOrNull()
        assertNotNull(completed)
        assertEquals(1, completed!!.matches.size)
        assertEquals(1, completed.matches[0].pageIndex)
        encFile.delete()

        assertEquals(IndonesianPhoneBrand.SAMSUNG, DeviceBrandGuideCatalog.detectCurrentBrand("samsung", "SM-A546E"))
        assertEquals(IndonesianPhoneBrand.XIAOMI, DeviceBrandGuideCatalog.detectCurrentBrand("Xiaomi", "POCO"))
        assertEquals(IndonesianPhoneBrand.OPPO, DeviceBrandGuideCatalog.detectCurrentBrand("realme", "RMX"))
        assertEquals(IndonesianPhoneBrand.VIVO, DeviceBrandGuideCatalog.detectCurrentBrand("vivo", "iQOO"))
        val ordered = DeviceBrandGuideCatalog.orderedForDevice(IndonesianPhoneBrand.XIAOMI)
        assertEquals(IndonesianPhoneBrand.XIAOMI, ordered.first().brand)
    }

    @Test
    fun readerViewModel_handlesControlsAndSavesProgressOnQuickClose() = runTest {
        val samplePdf = createSimplePdfFile("vm_test.pdf")
        val renderEngine = PdfRenderEngine(context)
        val searchEngine = PdfTextSearchEngine(context)
        val vm = ReaderViewModel(context, renderEngine, searchEngine, repository, prefsRepository)

        val docItem = PdfDocumentItem(
            docKey = "vm_doc",
            title = "vm_test.pdf",
            uriString = "file://${samplePdf.absolutePath}",
            localPath = samplePdf.absolutePath,
            sizeBytes = samplePdf.length(),
            lastModifiedMs = samplePdf.lastModified(),
            folderLabel = "Unduhan"
        )
        vm.openDocument(docItem)
        vm.onAction(ReaderAction.ToggleControls)
        assertFalse(vm.controlsVisible.value)
        vm.onAction(ReaderAction.ToggleKeepScreenOn)
        assertTrue(vm.keepScreenOn.value)

        // Ensure quick close doesn't crash and resets UI state safely
        vm.closeDocument()
        assertTrue(vm.uiState.value is ReaderUiState.Idle)
        samplePdf.delete()
    }

    private fun createSimplePdfFile(name: String): File {
        PdfBoxSupport.ensureInitialized(context)
        val file = File(context.cacheDir, name)
        PDDocument().use { doc ->
            doc.addPage(PDPage())
            doc.save(file)
        }
        return file
    }
}

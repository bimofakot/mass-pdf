package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.files.DefaultPdfHelper
import com.example.data.files.DefaultPdfStatus
import com.example.data.files.ImportedPdfResult
import com.example.data.files.IntentPdfImporter
import com.example.data.files.PdfDocumentItem
import com.example.data.files.PdfFileDeleter
import com.example.data.files.PdfFileRenamer
import com.example.data.files.PdfFileScanner
import com.example.data.files.PdfLibraryViewMode
import com.example.data.files.PdfSortOption
import com.example.data.files.PdfSourceFilter
import com.example.data.files.RenamePdfResult
import com.example.data.files.SearchQuickFilter
import com.example.data.files.SharePdfHelper
import com.example.data.files.StoragePermissionHelper
import com.example.data.local.BookmarkEntity
import com.example.data.local.MassPdfDatabase
import com.example.data.local.PdfRepository
import com.example.data.local.ReadingHistoryEntity
import com.example.data.prefs.AppThemeMode
import com.example.data.prefs.UserPreferencesRepository
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfValidationResult
import com.example.pdf.PdfValidator
import com.example.pdf.ThumbnailCacheManager
import com.example.update.ApkValidationResult
import com.example.update.AppUpdateManager
import com.example.update.AvailableUpdateInfo
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class CacheStats(
    val thumbnailsBytes: Long = 0L,
    val temporaryShareBytes: Long = 0L,
    val updatesBytes: Long = 0L
) {
    val totalBytes: Long get() = thumbnailsBytes + temporaryShareBytes + updatesBytes
}

data class ReaderLaunchRequest(
    val document: PdfDocumentItem,
    val initialPage: Int? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = MassPdfDatabase.getInstance(appContext)
    val pdfRepository = PdfRepository(database.massPdfDao())
    val prefsRepository = UserPreferencesRepository(appContext)
    val thumbnailCache = ThumbnailCacheManager(appContext)
    private val fileScanner = PdfFileScanner(appContext)
    private val intentImporter = IntentPdfImporter(appContext)
    private val updateManager = AppUpdateManager(appContext, prefsRepository)

    val themeMode: StateFlow<AppThemeMode> = prefsRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppThemeMode.SYSTEM)

    val libraryViewMode: StateFlow<PdfLibraryViewMode> = prefsRepository.libraryViewMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PdfLibraryViewMode.LIST)

    val recentSearchQueries: StateFlow<List<String>> = prefsRepository.recentSearchQueries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readingHistory: StateFlow<List<ReadingHistoryEntity>> = pdfRepository.readingHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = pdfRepository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _scannedPdfs = MutableStateFlow<List<PdfDocumentItem>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(PdfSortOption.NEWEST)
    val sortOption: StateFlow<PdfSortOption> = _sortOption.asStateFlow()

    private val _sourceFilter = MutableStateFlow(PdfSourceFilter.ALL)
    val sourceFilter: StateFlow<PdfSourceFilter> = _sourceFilter.asStateFlow()

    private val _searchQuickFilters = MutableStateFlow<Set<SearchQuickFilter>>(emptySet())
    val searchQuickFilters: StateFlow<Set<SearchQuickFilter>> = _searchQuickFilters.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val filteredPdfs: StateFlow<List<PdfDocumentItem>> = combine(
        _scannedPdfs,
        _sourceFilter,
        _sortOption
    ) { items, sourceFilter, sort ->
        val bySource = items.filter { matchesSourceFilter(it, sourceFilter) }
        sortDocuments(bySource, sort)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchTabResults: StateFlow<List<PdfDocumentItem>> = combine(
        _scannedPdfs,
        _searchQuery,
        _searchQuickFilters,
        _sortOption
    ) { items, query, quickFilters, sort ->
        val startOfTodayMs = startOfTodayTimestampMs()
        val filtered = items.filter { item ->
            val matchesQuery = if (query.isBlank()) {
                true
            } else {
                val q = query.trim().lowercase()
                item.title.lowercase().contains(q) ||
                    item.folderLabel.lowercase().contains(q) ||
                    (item.localPath?.lowercase()?.contains(q) == true)
            }
            val matchesQuick = quickFilters.all { filter ->
                when (filter) {
                    SearchQuickFilter.WHATSAPP -> item.folderLabel.equals("WhatsApp", ignoreCase = true)
                    SearchQuickFilter.TODAY -> item.lastModifiedMs >= startOfTodayMs
                    SearchQuickFilter.LARGE_FILES -> item.sizeBytes >= FIVE_MB_BYTES
                }
            }
            matchesQuery && matchesQuick
        }
        sortDocuments(filtered, sort)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _defaultPdfStatus = MutableStateFlow<DefaultPdfStatus>(DefaultPdfStatus.NotSet)
    val defaultPdfStatus: StateFlow<DefaultPdfStatus> = _defaultPdfStatus.asStateFlow()

    private val _cacheStats = MutableStateFlow(CacheStats())
    val cacheStats: StateFlow<CacheStats> = _cacheStats.asStateFlow()

    private val _readerLaunchRequest = MutableStateFlow<ReaderLaunchRequest?>(null)
    val readerLaunchRequest: StateFlow<ReaderLaunchRequest?> = _readerLaunchRequest.asStateFlow()

    private val _isImportingExternal = MutableStateFlow(false)
    val isImportingExternal: StateFlow<Boolean> = _isImportingExternal.asStateFlow()

    private val _importingLabel = MutableStateFlow("Menyiapkan dokumen PDF...")
    val importingLabel: StateFlow<String> = _importingLabel.asStateFlow()

    private val _updateSheetInfo = MutableStateFlow<AvailableUpdateInfo?>(null)
    val updateSheetInfo: StateFlow<AvailableUpdateInfo?> = _updateSheetInfo.asStateFlow()

    private val _unknownSourcesGuideInfo = MutableStateFlow<AvailableUpdateInfo?>(null)
    val unknownSourcesGuideInfo: StateFlow<AvailableUpdateInfo?> =
        _unknownSourcesGuideInfo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _errorDialogMessage = MutableStateFlow<String?>(null)
    val errorDialogMessage: StateFlow<String?> = _errorDialogMessage.asStateFlow()

    private var scanJob: Job? = null
    private var activeScanToken: Any? = null
    private var lastScanCompletedAtMs: Long = 0L
    private var pageCountJob: Job? = null
    private var importJob: Job? = null

    init {
        onAppLaunched()
    }

    private fun onAppLaunched() {
        viewModelScope.launch {
            val migratedLegacy = runCatching {
                intentImporter.migrateAndCleanTemporaryCaches()
            }.getOrDefault(false)
            runCatching { updateManager.cleanupOldApkCaches() }
            val cached = runCatching {
                withContext(Dispatchers.IO) {
                    pdfRepository.getCachedPdfsOnce().map { it.toDocumentItem() }
                }
            }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                _scannedPdfs.update { existing -> if (existing.isEmpty()) cached else existing }
            }
            refreshAll(forceScan = migratedLegacy)
            runCatching { checkUpdatesSilently() }
        }
    }

    fun onAppResumed() {
        refreshDefaultPdfStatus()
        refreshCacheStats()
        refreshScannedPdfs(force = false)
        resumePendingUpdateIfAllowed()
    }

    fun refreshAll(forceScan: Boolean = true) {
        refreshScannedPdfs(force = forceScan)
        refreshDefaultPdfStatus()
        refreshCacheStats()
    }

    fun refreshScannedPdfs(force: Boolean = true) {
        if (!force) {
            if (scanJob?.isActive == true) return
            val elapsed = System.currentTimeMillis() - lastScanCompletedAtMs
            if (lastScanCompletedAtMs > 0L && elapsed in 0 until RESUME_SCAN_COOLDOWN_MS) {
                return
            }
        } else {
            scanJob?.cancel()
        }

        val token = Any()
        activeScanToken = token
        _isScanning.value = true

        scanJob = viewModelScope.launch {
            try {
                val scanned = fileScanner.scanDevicePdfs()
                val hasFullAccess = StoragePermissionHelper.hasAllFilesAccess(appContext)
                val synced = withContext(Dispatchers.IO) {
                    pdfRepository.syncScannedPdfs(
                        scanned = scanned,
                        pruneExternallyDeleted = hasFullAccess
                    )
                }
                _scannedPdfs.value = synced.distinctBy { it.docKey }
                lastScanCompletedAtMs = System.currentTimeMillis()
                refreshCacheStats()
                extractMissingPageCounts(synced)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep existing cached list intact and stop loading state safely
            } finally {
                if (activeScanToken === token) {
                    _isScanning.value = false
                }
            }
        }
    }

    private fun extractMissingPageCounts(items: List<PdfDocumentItem>) {
        val pending = items.filter { it.pageCount <= 0 }
        if (pending.isEmpty()) return

        pageCountJob?.cancel()
        pageCountJob = viewModelScope.launch(Dispatchers.IO) {
            val updates = HashMap<String, Int>()
            pending.forEachIndexed { index, item ->
                currentCoroutineContext().ensureActive()
                val count = PdfRenderEngine.extractPageCount(
                    context = appContext,
                    uriString = item.uriString,
                    localPath = item.localPath
                )
                if (count > 0) {
                    pdfRepository.updateCachedPageCount(item.docKey, count)
                    updates[item.docKey] = count
                }
                if (updates.isNotEmpty() && ((index + 1) % 8 == 0 || index == pending.lastIndex)) {
                    val snapshot = updates.toMap()
                    _scannedPdfs.update { list ->
                        list.map { current ->
                            val resolved = snapshot[current.docKey]
                            if (resolved != null && current.pageCount <= 0) {
                                current.copy(pageCount = resolved)
                            } else {
                                current
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshDefaultPdfStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            _defaultPdfStatus.value = DefaultPdfHelper.checkDefaultPdfHandler(appContext)
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheStats.value = CacheStats(
                thumbnailsBytes = thumbnailCache.getCacheSizeBytes(),
                temporaryShareBytes = intentImporter.getTemporaryShareCacheSizeBytes(),
                updatesBytes = updateManager.getUpdateCacheSizeBytes()
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSortOption(option: PdfSortOption) {
        _sortOption.value = option
    }

    fun updateSourceFilter(filter: PdfSourceFilter) {
        _sourceFilter.value = filter
    }

    fun toggleSearchQuickFilter(filter: SearchQuickFilter) {
        val current = _searchQuickFilters.value
        _searchQuickFilters.value = if (filter in current) current - filter else current + filter
    }

    fun clearSearchFilters() {
        _searchQuickFilters.value = emptySet()
    }

    fun recordSearchQuery(query: String) {
        viewModelScope.launch {
            prefsRepository.addSearchQuery(query)
        }
    }

    fun removeSearchQuery(query: String) {
        viewModelScope.launch {
            prefsRepository.removeSearchQuery(query)
        }
    }

    fun clearSearchQueries() {
        viewModelScope.launch {
            prefsRepository.clearSearchQueries()
        }
    }

    fun setLibraryViewMode(mode: PdfLibraryViewMode) {
        viewModelScope.launch {
            prefsRepository.setLibraryViewMode(mode)
        }
    }

    fun toggleLibraryViewMode() {
        val next = if (libraryViewMode.value == PdfLibraryViewMode.LIST) {
            PdfLibraryViewMode.GRID
        } else {
            PdfLibraryViewMode.LIST
        }
        setLibraryViewMode(next)
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            prefsRepository.setThemeMode(mode)
        }
    }

    fun openDocument(item: PdfDocumentItem, initialPage: Int? = null) {
        _readerLaunchRequest.value = ReaderLaunchRequest(document = item, initialPage = initialPage)
    }

    fun closeReader() {
        _readerLaunchRequest.value = null
        refreshCacheStats()
    }

    fun openPickedDocument(uri: Uri) {
        viewModelScope.launch {
            val validation = PdfValidator.validateUriHeader(appContext, uri)
            if (validation is PdfValidationResult.Invalid) {
                _errorDialogMessage.value = validation.message
                return@launch
            }
            val resolved = fileScanner.resolvePickedUri(uri)
            if (resolved == null) {
                _errorDialogMessage.value = "Gagal membaca file PDF yang dipilih."
                return@launch
            }
            openDocument(resolved)
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val dataUri = intent.data ?: return

        // Avoid copying our own sample PDF into imported_pdfs if user tapped "Just once"
        val isOwnSamplePdf = dataUri.authority == "${appContext.packageName}.fileprovider" &&
            dataUri.path?.contains("Contoh_Mass_PDF.pdf") == true
        if (isOwnSamplePdf) {
            val sampleFile = DefaultPdfHelper.ensureSamplePdfFile(appContext)
            openDocument(
                PdfDocumentItem(
                    docKey = "sample_intro",
                    title = "Contoh_Mass_PDF.pdf",
                    uriString = dataUri.toString(),
                    localPath = sampleFile.absolutePath,
                    sizeBytes = sampleFile.length(),
                    lastModifiedMs = sampleFile.lastModified(),
                    folderLabel = "Contoh"
                )
            )
            return
        }

        importJob?.cancel()
        importJob = viewModelScope.launch {
            val isWeb = dataUri.scheme.equals("http", ignoreCase = true) ||
                dataUri.scheme.equals("https", ignoreCase = true)
            _importingLabel.value = if (isWeb) {
                "Mengunduh dokumen PDF dari tautan..."
            } else {
                "Membuka dokumen PDF..."
            }
            _isImportingExternal.value = true

            try {
                when (val result = intentImporter.importFromIntentUri(dataUri)) {
                    is ImportedPdfResult.Success -> {
                        _isImportingExternal.value = false
                        refreshScannedPdfs(force = true)
                        openDocument(result.item)
                    }
                    is ImportedPdfResult.Error -> {
                        _isImportingExternal.value = false
                        _errorDialogMessage.value = result.message
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _errorDialogMessage.value = "Terjadi kendala saat menyiapkan dokumen PDF."
            } finally {
                _isImportingExternal.value = false
            }
        }
    }

    fun sharePdf(title: String, uriString: String, localPath: String?) {
        viewModelScope.launch {
            val ok = SharePdfHelper.shareOriginalPdf(appContext, title, uriString, localPath)
            if (!ok) {
                _snackbarMessage.value = "Gagal menyiapkan file PDF untuk dibagikan."
            }
        }
    }

    private fun resolveMigratedPath(localPath: String?): Pair<String?, String?> {
        if (localPath.isNullOrBlank()) return null to null
        val file = File(localPath)
        if (file.exists()) return file.absolutePath to Uri.fromFile(file).toString()

        val legacySegment = "/${IntentPdfImporter.LEGACY_IMPORTED_DIR_NAME}/"
        if (localPath.contains(legacySegment)) {
            val migrated = File(
                File(appContext.filesDir, IntentPdfImporter.SAVED_DIR_NAME),
                file.name
            )
            if (migrated.exists()) {
                return migrated.absolutePath to Uri.fromFile(migrated).toString()
            }
        }
        return localPath to null
    }

    fun openHistoryItem(entry: ReadingHistoryEntity) {
        val (resolvedPath, resolvedUri) = resolveMigratedPath(entry.localPath)
        openDocument(
            PdfDocumentItem(
                docKey = entry.docKey,
                title = entry.title,
                uriString = resolvedUri ?: entry.uriString,
                localPath = resolvedPath,
                sizeBytes = entry.fileSizeBytes,
                lastModifiedMs = entry.lastOpenedAt,
                folderLabel = entry.sourceLabel,
                pageCount = entry.totalPages
            ),
            initialPage = entry.lastPage
        )
    }

    fun openBookmarkItem(bookmark: BookmarkEntity) {
        viewModelScope.launch {
            val matchedScanned = _scannedPdfs.value.firstOrNull { it.docKey == bookmark.docKey }
            val matchedHistory = if (matchedScanned == null) {
                runCatching { pdfRepository.getHistoryByKey(bookmark.docKey) }.getOrNull()
            } else null
            val (resolvedPath, resolvedUri) = resolveMigratedPath(
                matchedScanned?.localPath ?: matchedHistory?.localPath ?: bookmark.localPath
            )
            openDocument(
                PdfDocumentItem(
                    docKey = bookmark.docKey,
                    title = matchedScanned?.title ?: matchedHistory?.title ?: bookmark.docTitle,
                    uriString = resolvedUri ?: matchedScanned?.uriString ?: bookmark.uriString,
                    localPath = resolvedPath,
                    sizeBytes = matchedScanned?.sizeBytes ?: matchedHistory?.fileSizeBytes ?: 0L,
                    lastModifiedMs = matchedScanned?.lastModifiedMs ?: matchedHistory?.lastOpenedAt ?: bookmark.createdAt,
                    folderLabel = matchedScanned?.folderLabel ?: matchedHistory?.sourceLabel ?: "Bookmark",
                    pageCount = maxOf(
                        bookmark.totalPages,
                        matchedScanned?.pageCount ?: 0,
                        matchedHistory?.totalPages ?: 0
                    )
                ),
                initialPage = bookmark.pageIndex
            )
        }
    }

    fun removeHistoryItem(docKey: String) {
        viewModelScope.launch {
            pdfRepository.removeHistory(docKey)
        }
    }

    fun clearAllReadingHistory() {
        viewModelScope.launch {
            pdfRepository.clearAllHistory()
            _snackbarMessage.value = "Riwayat terakhir dibaca berhasil dibersihkan."
        }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch {
            pdfRepository.deleteBookmarkById(id)
        }
    }

    fun updateBookmarkNote(id: Long, note: String) {
        viewModelScope.launch {
            pdfRepository.updateBookmarkNoteById(id, note)
            _snackbarMessage.value = if (note.isNotBlank()) {
                "Catatan bookmark diperbarui."
            } else {
                "Catatan bookmark dihapus."
            }
        }
    }

    fun renameDocument(
        doc: PdfDocumentItem,
        newName: String,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (
                val result = PdfFileRenamer.renamePhysicalFile(
                    context = appContext,
                    document = doc,
                    requestedName = newName
                )
            ) {
                is RenamePdfResult.Success -> {
                    withContext(Dispatchers.IO) {
                        pdfRepository.renameDocumentEntries(
                            oldDocKey = doc.docKey,
                            newDocKey = result.newDocKey,
                            newTitle = result.newTitle,
                            newUriString = result.newUriString,
                            newLocalPath = result.newLocalPath
                        )
                        thumbnailCache.moveThumbnail(doc.docKey, result.newDocKey)
                    }
                    _scannedPdfs.update { list ->
                        list.map { current ->
                            if (current.docKey == doc.docKey) {
                                current.copy(
                                    docKey = result.newDocKey,
                                    title = result.newTitle,
                                    uriString = result.newUriString,
                                    localPath = result.newLocalPath
                                )
                            } else {
                                current
                            }
                        }
                    }
                    _snackbarMessage.value = "File berhasil diubah namanya menjadi '${result.newTitle}'."
                    onResult?.invoke(true)
                }

                is RenamePdfResult.Error -> {
                    _snackbarMessage.value = result.message
                    onResult?.invoke(false)
                }
            }
        }
    }

    fun deleteDocumentPermanently(doc: PdfDocumentItem, onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val deleted = PdfFileDeleter.deletePhysicalFile(
                context = appContext,
                uriString = doc.uriString,
                localPath = doc.localPath
            )
            if (deleted) {
                withContext(Dispatchers.IO) {
                    pdfRepository.deleteDocumentEntries(doc.docKey)
                    thumbnailCache.removeThumbnail(doc.docKey)
                }
                _scannedPdfs.update { list -> list.filterNot { it.docKey == doc.docKey } }
                refreshCacheStats()
                _snackbarMessage.value = "File '${doc.title}' berhasil dihapus permanen."
            } else {
                _snackbarMessage.value = "Gagal menghapus file '${doc.title}'. Periksa izin penyimpanan."
            }
            onResult?.invoke(deleted)
        }
    }

    fun clearAllCache() {
        viewModelScope.launch(Dispatchers.IO) {
            thumbnailCache.clearCache()
            intentImporter.clearTemporaryShareCache()
            updateManager.cleanupOldApkCaches()
            refreshCacheStats()
            _snackbarMessage.value = "Cache sementara berhasil dibersihkan. File PDF Anda tetap aman."
        }
    }

    fun triggerSetAsDefaultPdf() {
        when (val status = _defaultPdfStatus.value) {
            is DefaultPdfStatus.IsDefault -> {
                _snackbarMessage.value = "Mass PDF sudah menjadi pembuka PDF utama Anda."
            }
            is DefaultPdfStatus.NotSet -> {
                val ok = DefaultPdfHelper.openSamplePdfForDefaultChooser(appContext)
                if (!ok) {
                    _snackbarMessage.value = "Tidak dapat membuka jendela pilihan aplikasi."
                }
            }
            is DefaultPdfStatus.LockedToOther -> {
                val ok = DefaultPdfHelper.openAppDetailsSettings(appContext, status.packageName)
                if (!ok) {
                    _snackbarMessage.value = "Gagal membuka info aplikasi ${status.appLabel}."
                }
            }
        }
    }

    private fun checkUpdatesSilently() {
        viewModelScope.launch {
            when (val res = updateManager.checkForUpdates(forceManual = false)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateSheetInfo.value = res.info
                }
                else -> Unit
            }
        }
    }

    fun checkUpdatesManually() {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            try {
                when (val res = updateManager.checkForUpdates(forceManual = true)) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        _updateSheetInfo.value = res.info
                    }
                    is UpdateCheckResult.UpToDate -> {
                        _snackbarMessage.value = "Mass PDF Anda sudah menggunakan versi terbaru."
                    }
                    is UpdateCheckResult.Error -> {
                        _snackbarMessage.value = res.message
                    }
                    is UpdateCheckResult.Throttled -> Unit
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _snackbarMessage.value = "Gagal memeriksa pembaruan. Coba lagi nanti."
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun dismissUpdateSheet() {
        _updateSheetInfo.value = null
    }

    fun beginUpdateInstallation(info: AvailableUpdateInfo) {
        _updateSheetInfo.value = null
        if (!updateManager.canRequestPackageInstalls()) {
            viewModelScope.launch {
                updateManager.savePendingUpdateForPermission(info)
                _unknownSourcesGuideInfo.value = info
            }
            return
        }
        downloadAndInstallApk(info)
    }

    fun confirmOpenUnknownSourcesSettings() {
        _unknownSourcesGuideInfo.value = null
        val opened = updateManager.openInstallUnknownAppsSettings()
        if (!opened) {
            _snackbarMessage.value = "Gagal membuka pengaturan izin pasang aplikasi."
        }
    }

    fun cancelUnknownSourcesGuide() {
        _unknownSourcesGuideInfo.value = null
        viewModelScope.launch {
            updateManager.clearPendingUpdate()
        }
    }

    private fun resumePendingUpdateIfAllowed() {
        viewModelScope.launch {
            val pending = prefsRepository.pendingUpdate.first() ?: return@launch
            if (!AppUpdateManager.isVersionNewer(pending.versionTag, BuildConfig.VERSION_NAME)) {
                updateManager.clearPendingUpdate()
                _unknownSourcesGuideInfo.value = null
                return@launch
            }
            val sha256 = AppUpdateManager.normalizeSha256(pending.sha256)
            if (sha256 == null) {
                updateManager.clearPendingUpdate()
                return@launch
            }
            if (updateManager.canRequestPackageInstalls()) {
                updateManager.clearPendingUpdate()
                _unknownSourcesGuideInfo.value = null
                downloadAndInstallApk(
                    AvailableUpdateInfo(
                        versionTag = pending.versionTag,
                        releaseTitle = "Mass PDF ${pending.versionTag}",
                        releaseNotes = pending.releaseNotes,
                        apkUrl = pending.apkUrl,
                        apkName = pending.apkName,
                        apkSizeBytes = 0L,
                        sha256Digest = sha256
                    )
                )
            }
        }
    }

    private fun downloadAndInstallApk(info: AvailableUpdateInfo) {
        if (_isDownloadingUpdate.value) return
        _isDownloadingUpdate.value = true
        _snackbarMessage.value = "Mengunduh pembaruan ${info.versionTag}..."

        viewModelScope.launch {
            try {
                val validation = updateManager.downloadAndValidateApk(
                    apkUrl = info.apkUrl,
                    apkName = info.apkName,
                    expectedSha256 = info.sha256Digest
                )
                _isDownloadingUpdate.value = false
                when (validation) {
                    is ApkValidationResult.Valid -> {
                        val launched = updateManager.launchApkInstaller(validation.file)
                        if (!launched) {
                            _errorDialogMessage.value =
                                "File pembaruan siap, tetapi gagal membuka pemasang aplikasi Android."
                        }
                    }
                    is ApkValidationResult.Invalid -> {
                        _errorDialogMessage.value = validation.message
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _errorDialogMessage.value = "Terjadi kendala saat mengunduh pembaruan APK."
            } finally {
                _isDownloadingUpdate.value = false
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissErrorDialog() {
        _errorDialogMessage.value = null
    }

    companion object {
        private const val FIVE_MB_BYTES = 5L * 1024L * 1024L
        private const val RESUME_SCAN_COOLDOWN_MS = 5_000L

        fun matchesSourceFilter(item: PdfDocumentItem, filter: PdfSourceFilter): Boolean {
            return when (filter) {
                PdfSourceFilter.ALL -> true
                PdfSourceFilter.WHATSAPP -> item.folderLabel.equals("WhatsApp", ignoreCase = true)
                PdfSourceFilter.TELEGRAM -> item.folderLabel.equals("Telegram", ignoreCase = true)
                PdfSourceFilter.DOWNLOADS -> item.folderLabel.equals("Unduhan", ignoreCase = true)
                PdfSourceFilter.DOCUMENTS -> item.folderLabel.equals("Dokumen", ignoreCase = true)
                PdfSourceFilter.OTHER -> {
                    !item.folderLabel.equals("WhatsApp", ignoreCase = true) &&
                        !item.folderLabel.equals("Telegram", ignoreCase = true) &&
                        !item.folderLabel.equals("Unduhan", ignoreCase = true) &&
                        !item.folderLabel.equals("Dokumen", ignoreCase = true)
                }
            }
        }

        fun sortDocuments(items: List<PdfDocumentItem>, sort: PdfSortOption): List<PdfDocumentItem> {
            return when (sort) {
                PdfSortOption.NEWEST -> items.sortedByDescending { it.lastModifiedMs }
                PdfSortOption.NAME_ASC -> items.sortedBy { it.title.lowercase() }
                PdfSortOption.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
            }
        }

        private fun startOfTodayTimestampMs(): Long {
            val calendar = java.util.Calendar.getInstance()
            calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
            calendar.set(java.util.Calendar.MINUTE, 0)
            calendar.set(java.util.Calendar.SECOND, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            return calendar.timeInMillis
        }
    }
}

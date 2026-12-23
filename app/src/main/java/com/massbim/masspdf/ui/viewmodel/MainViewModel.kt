package com.massbim.masspdf.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.massbim.masspdf.R
import com.massbim.masspdf.data.files.DefaultPdfHelper
import com.massbim.masspdf.data.files.DefaultPdfStatus
import com.massbim.masspdf.data.files.ImportedPdfResult
import com.massbim.masspdf.data.files.IntentPdfImporter
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.files.PdfFileDeleter
import com.massbim.masspdf.data.files.PdfFileRenamer
import com.massbim.masspdf.data.files.PdfFileScanner
import com.massbim.masspdf.data.files.PdfLibraryViewMode
import com.massbim.masspdf.data.files.PdfSortOption
import com.massbim.masspdf.data.files.PdfSourceFilter
import com.massbim.masspdf.data.files.RenamePdfResult
import com.massbim.masspdf.data.files.SearchQuickFilter
import com.massbim.masspdf.data.files.SharePdfHelper
import com.massbim.masspdf.data.files.StoragePermissionHelper
import com.massbim.masspdf.data.local.BookmarkEntity
import com.massbim.masspdf.data.local.PdfRepository
import com.massbim.masspdf.data.local.ReadingHistoryEntity
import com.massbim.masspdf.data.prefs.AppThemeMode
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import com.massbim.masspdf.pdf.PdfRenderEngine
import com.massbim.masspdf.pdf.ThumbnailCacheManager
import com.massbim.masspdf.update.AppUpdateManager
import com.massbim.masspdf.update.AvailableUpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(
    private val appContext: Context,
    val pdfRepository: PdfRepository,
    val prefsRepository: UserPreferencesRepository,
    val thumbnailCache: ThumbnailCacheManager,
    private val fileScanner: PdfFileScanner,
    private val intentImporter: IntentPdfImporter,
    updateManager: AppUpdateManager,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : ViewModel() {

    private val updateCoordinator = AppUpdateCoordinator(
        appContext = appContext,
        prefsRepository = prefsRepository,
        updateManager = updateManager,
        scope = viewModelScope,
        onSnackbar = { _snackbarMessage.value = it },
        onErrorDialog = { _errorDialogMessage.value = it }
    )

    val themeMode: StateFlow<AppThemeMode> = prefsRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppThemeMode.SYSTEM)

    val libraryViewMode: StateFlow<PdfLibraryViewMode> = prefsRepository.libraryViewMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PdfLibraryViewMode.LIST)

    val recentSearchQueries: StateFlow<List<String>> = prefsRepository.recentSearchQueries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val readingHistory: StateFlow<List<ReadingHistoryEntity>> = pdfRepository.readingHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = pdfRepository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val scannedPdfsState = MutableStateFlow<List<PdfDocumentItem>>(emptyList())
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
        scannedPdfsState,
        _sourceFilter,
        _sortOption
    ) { items, sourceFilter, sort ->
        val matching = items.filter { MainDocumentQuery.matchesSourceFilter(it, sourceFilter) }
        MainDocumentQuery.sortDocuments(matching, sort)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val searchTabResults: StateFlow<List<PdfDocumentItem>> = combine(
        scannedPdfsState,
        _searchQuery,
        _searchQuickFilters,
        _sortOption
    ) { items, query, quickFilters, sort ->
        val startOfTodayMs = MainDocumentQuery.startOfTodayTimestampMs()
        val filtered = items.filter { item ->
            MainDocumentQuery.matchesSearchQuery(item, query) &&
                quickFilters.all { MainDocumentQuery.matchesQuickFilter(item, it, startOfTodayMs) }
        }
        MainDocumentQuery.sortDocuments(filtered, sort)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _defaultPdfStatus = MutableStateFlow<DefaultPdfStatus>(DefaultPdfStatus.NotSet)
    val defaultPdfStatus: StateFlow<DefaultPdfStatus> = _defaultPdfStatus.asStateFlow()

    private val _cacheStats = MutableStateFlow(CacheStats())
    val cacheStats: StateFlow<CacheStats> = _cacheStats.asStateFlow()

    private val _readerLaunchRequest = MutableStateFlow<ReaderLaunchRequest?>(null)
    val readerLaunchRequest: StateFlow<ReaderLaunchRequest?> = _readerLaunchRequest.asStateFlow()

    private val _isImportingExternal = MutableStateFlow(false)
    val isImportingExternal: StateFlow<Boolean> = _isImportingExternal.asStateFlow()

    private val _importingLabel = MutableStateFlow(appContext.getString(R.string.importing_preparing_pdf))
    val importingLabel: StateFlow<String> = _importingLabel.asStateFlow()

    val updateSheetInfo: StateFlow<AvailableUpdateInfo?> = updateCoordinator.updateSheetInfo
    val unknownSourcesGuideInfo: StateFlow<AvailableUpdateInfo?> = updateCoordinator.unknownSourcesGuideInfo
    val isCheckingUpdate: StateFlow<Boolean> = updateCoordinator.isCheckingUpdate
    val isDownloadingUpdate: StateFlow<Boolean> = updateCoordinator.isDownloadingUpdate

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
            runCatching { updateCoordinator.cleanupOldApkCaches() }
            val cached = runCatching {
                withContext(dispatchers.io) {
                    pdfRepository.getCachedPdfsOnce().map { it.toDocumentItem() }
                }
            }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                scannedPdfsState.update { existing -> if (existing.isEmpty()) cached else existing }
            }
            refreshAll(forceScan = migratedLegacy)
            runCatching { updateCoordinator.checkSilently() }
        }
    }

    fun onAppResumed() {
        refreshDefaultPdfStatus()
        refreshCacheStats()
        refreshScannedPdfs(force = false)
        updateCoordinator.resumePendingUpdateIfAllowed()
    }

    private fun refreshAll(forceScan: Boolean) {
        refreshScannedPdfs(force = forceScan)
        refreshDefaultPdfStatus()
        refreshCacheStats()
    }

    fun refreshScannedPdfs(force: Boolean = true) {
        if (!force) {
            if (scanJob?.isActive == true) return
            val elapsed = System.currentTimeMillis() - lastScanCompletedAtMs
            if (lastScanCompletedAtMs > 0L && elapsed in 0 until RESUME_SCAN_COOLDOWN_MS) return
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
                val synced = withContext(dispatchers.io) {
                    pdfRepository.syncScannedPdfs(
                        scanned = scanned,
                        pruneExternallyDeleted = hasFullAccess
                    )
                }
                scannedPdfsState.value = synced.distinctBy { it.docKey }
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
        pageCountJob = viewModelScope.launch(dispatchers.io) {
            val updates = HashMap<String, Int>()
            pending.forEachIndexed { index, item ->
                currentCoroutineContext().ensureActive()
                val count = PdfRenderEngine.extractPageCount(appContext, item.uriString, item.localPath)
                if (count > 0) {
                    pdfRepository.updateCachedPageCount(item.docKey, count)
                    updates[item.docKey] = count
                }
                if (updates.isNotEmpty() && ((index + 1) % PAGE_BATCH_SIZE == 0 || index == pending.lastIndex)) {
                    val snapshot = updates.toMap()
                    scannedPdfsState.update { list ->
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

    private fun refreshDefaultPdfStatus() {
        viewModelScope.launch(dispatchers.io) {
            _defaultPdfStatus.value = DefaultPdfHelper.checkDefaultPdfHandler(appContext)
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch(dispatchers.io) {
            _cacheStats.value = CacheStats(
                thumbnailsBytes = thumbnailCache.getCacheSizeBytes(),
                temporaryShareBytes = intentImporter.getTemporaryShareCacheSizeBytes(),
                updatesBytes = updateCoordinator.getUpdateCacheSizeBytes()
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun onAction(action: MainAction) {
        if (handleFilterOrPreferenceAction(action)) return
        if (handleDocumentOrCacheAction(action)) return
        handleUpdateAction(action)
    }

    private fun handleFilterOrPreferenceAction(action: MainAction): Boolean {
        when (action) {
            is MainAction.SetSortOption -> _sortOption.value = action.option
            is MainAction.SetSourceFilter -> _sourceFilter.value = action.filter
            is MainAction.ToggleQuickFilter -> toggleSearchQuickFilter(action.filter)
            is MainAction.ClearQuickFilters -> _searchQuickFilters.value = emptySet()
            is MainAction.RecordSearchQuery -> viewModelScope.launch { prefsRepository.addSearchQuery(action.query) }
            is MainAction.RemoveSearchQuery -> viewModelScope.launch { prefsRepository.removeSearchQuery(action.query) }
            is MainAction.ClearSearchQueries -> viewModelScope.launch { prefsRepository.clearSearchQueries() }
            is MainAction.ToggleLibraryViewMode -> toggleLibraryViewMode()
            is MainAction.SetThemeMode -> viewModelScope.launch { prefsRepository.setThemeMode(action.mode) }
            else -> return false
        }
        return true
    }

    private fun handleDocumentOrCacheAction(action: MainAction): Boolean {
        when (action) {
            is MainAction.SharePdf -> sharePdf(action.title, action.uriString, action.localPath)
            is MainAction.RenameDocument -> renameDocument(action.document, action.newName, action.onResult)
            is MainAction.DeleteDocument -> deleteDocumentPermanently(action.document, action.onResult)
            is MainAction.RemoveHistory -> viewModelScope.launch { pdfRepository.removeHistory(action.docKey) }
            is MainAction.ClearAllHistory -> clearAllReadingHistory()
            is MainAction.RemoveBookmark -> viewModelScope.launch { pdfRepository.deleteBookmarkById(action.id) }
            is MainAction.UpdateBookmarkNote -> updateBookmarkNote(action.id, action.note)
            is MainAction.ClearAllCache -> clearAllCache()
            is MainAction.TriggerSetAsDefaultPdf -> triggerSetAsDefaultPdf()
            else -> return false
        }
        return true
    }

    private fun handleUpdateAction(action: MainAction) {
        when (action) {
            is MainAction.CheckUpdatesManually -> updateCoordinator.checkManually()
            is MainAction.DismissUpdateSheet -> updateCoordinator.dismissUpdateSheet()
            is MainAction.BeginUpdateInstallation -> updateCoordinator.beginUpdateInstallation(action.info)
            is MainAction.ConfirmOpenUnknownSourcesSettings -> updateCoordinator.confirmOpenUnknownSourcesSettings()
            is MainAction.CancelUnknownSourcesGuide -> updateCoordinator.cancelUnknownSourcesGuide()
            else -> Unit
        }
    }

    fun openDocument(item: PdfDocumentItem, initialPage: Int? = null) {
        _readerLaunchRequest.value = ReaderLaunchRequest(document = item, initialPage = initialPage)
    }

    fun closeReader(expectedDocKey: String? = null) {
        if (expectedDocKey == null || _readerLaunchRequest.value?.document?.docKey == expectedDocKey) {
            _readerLaunchRequest.value = null
            refreshCacheStats()
        }
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val dataUri = intent.data ?: return

        val isOwnSamplePdf = dataUri.authority == "${appContext.packageName}.fileprovider" &&
            dataUri.path?.contains(DefaultPdfHelper.SAMPLE_FILE_NAME) == true
        if (isOwnSamplePdf) {
            val sampleFile = DefaultPdfHelper.ensureSamplePdfFile(appContext)
            openDocument(
                PdfDocumentItem(
                    docKey = "sample_intro",
                    title = DefaultPdfHelper.SAMPLE_FILE_NAME,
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
            _importingLabel.value = appContext.getString(
                if (isWeb) R.string.importing_downloading_link else R.string.importing_opening_pdf
            )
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
                _errorDialogMessage.value = appContext.getString(R.string.error_preparing_pdf)
            } finally {
                _isImportingExternal.value = false
            }
        }
    }

    fun openHistoryItem(entry: ReadingHistoryEntity) {
        openDocument(
            item = MainDocumentQuery.documentFromHistory(appContext, entry),
            initialPage = entry.lastPage
        )
    }

    fun openBookmarkItem(bookmark: BookmarkEntity) {
        viewModelScope.launch {
            val matchedScanned = scannedPdfsState.value.firstOrNull { it.docKey == bookmark.docKey }
            val matchedHistory = if (matchedScanned == null) {
                runCatching { pdfRepository.getHistoryByKey(bookmark.docKey) }.getOrNull()
            } else {
                null
            }
            val item = MainDocumentQuery.documentFromBookmark(
                context = appContext,
                bookmark = bookmark,
                matchedScanned = matchedScanned,
                matchedHistory = matchedHistory
            )
            openDocument(item, initialPage = bookmark.pageIndex)
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissErrorDialog() {
        _errorDialogMessage.value = null
    }

    private fun toggleSearchQuickFilter(filter: SearchQuickFilter) {
        val current = _searchQuickFilters.value
        _searchQuickFilters.value = if (filter in current) current - filter else current + filter
    }

    private fun toggleLibraryViewMode() {
        val next = if (libraryViewMode.value == PdfLibraryViewMode.LIST) {
            PdfLibraryViewMode.GRID
        } else {
            PdfLibraryViewMode.LIST
        }
        viewModelScope.launch { prefsRepository.setLibraryViewMode(next) }
    }

    private fun sharePdf(title: String, uriString: String, localPath: String?) {
        viewModelScope.launch {
            if (!SharePdfHelper.shareOriginalPdf(appContext, title, uriString, localPath, dispatchers)) {
                _snackbarMessage.value = appContext.getString(R.string.error_share_prepare_failed)
            }
        }
    }

    private fun clearAllReadingHistory() {
        viewModelScope.launch {
            pdfRepository.clearAllHistory()
            _snackbarMessage.value = appContext.getString(R.string.msg_history_cleared)
        }
    }

    private fun updateBookmarkNote(id: Long, note: String) {
        viewModelScope.launch {
            pdfRepository.updateBookmarkNoteById(id, note)
            _snackbarMessage.value = appContext.getString(
                if (note.isNotBlank()) R.string.msg_bookmark_note_updated else R.string.msg_bookmark_note_deleted
            )
        }
    }

    private fun renameDocument(doc: PdfDocumentItem, newName: String, onResult: ((Boolean) -> Unit)?) {
        viewModelScope.launch {
            when (val result = PdfFileRenamer.renamePhysicalFile(appContext, doc, newName, dispatchers)) {
                is RenamePdfResult.Success -> {
                    withContext(dispatchers.io) {
                        pdfRepository.renameDocumentEntries(
                            oldDocKey = doc.docKey,
                            newDocKey = result.newDocKey,
                            newTitle = result.newTitle,
                            newUriString = result.newUriString,
                            newLocalPath = result.newLocalPath
                        )
                        thumbnailCache.moveThumbnail(doc.docKey, result.newDocKey)
                    }
                    scannedPdfsState.update { list ->
                        MainDocumentQuery.applyRenameToDocumentList(
                            list = list,
                            oldDocKey = doc.docKey,
                            newDocKey = result.newDocKey,
                            newTitle = result.newTitle,
                            newUriString = result.newUriString,
                            newLocalPath = result.newLocalPath
                        )
                    }
                    _snackbarMessage.value = appContext.getString(R.string.msg_rename_success, result.newTitle)
                    onResult?.invoke(true)
                }
                is RenamePdfResult.Error -> {
                    _snackbarMessage.value = result.message
                    onResult?.invoke(false)
                }
            }
        }
    }

    private fun deleteDocumentPermanently(doc: PdfDocumentItem, onResult: ((Boolean) -> Unit)?) {
        viewModelScope.launch {
            val deleted = PdfFileDeleter.deletePhysicalFile(appContext, doc.uriString, doc.localPath, dispatchers)
            if (deleted) {
                withContext(dispatchers.io) {
                    pdfRepository.deleteDocumentEntries(doc.docKey)
                    thumbnailCache.removeThumbnail(doc.docKey)
                }
                scannedPdfsState.update { list -> list.filterNot { it.docKey == doc.docKey } }
                refreshCacheStats()
                _snackbarMessage.value = appContext.getString(R.string.msg_delete_success, doc.title)
            } else {
                _snackbarMessage.value = appContext.getString(R.string.msg_delete_failed, doc.title)
            }
            onResult?.invoke(deleted)
        }
    }

    private fun clearAllCache() {
        viewModelScope.launch(dispatchers.io) {
            thumbnailCache.clearCache()
            intentImporter.clearTemporaryShareCache()
            updateCoordinator.cleanupOldApkCaches()
            refreshCacheStats()
            _snackbarMessage.value = appContext.getString(R.string.msg_cache_cleared)
        }
    }

    private fun triggerSetAsDefaultPdf() {
        val status = _defaultPdfStatus.value
        val msg = when (status) {
            is DefaultPdfStatus.IsDefault -> appContext.getString(R.string.msg_already_default_pdf)
            is DefaultPdfStatus.NotSet -> if (DefaultPdfHelper.openSamplePdfForDefaultChooser(appContext)) {
                null
            } else {
                appContext.getString(R.string.msg_chooser_open_failed)
            }
            is DefaultPdfStatus.LockedToOther ->
                if (DefaultPdfHelper.openAppDetailsSettings(appContext, status.packageName)) {
                    null
                } else {
                    appContext.getString(R.string.msg_app_info_open_failed, status.appLabel)
                }
        }
        if (msg != null) _snackbarMessage.value = msg
    }

    companion object {
        private const val RESUME_SCAN_COOLDOWN_MS = 5_000L
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val PAGE_BATCH_SIZE = 8

        fun matchesSourceFilter(item: PdfDocumentItem, filter: PdfSourceFilter): Boolean =
            MainDocumentQuery.matchesSourceFilter(item, filter)

        fun sortDocuments(items: List<PdfDocumentItem>, sort: PdfSortOption): List<PdfDocumentItem> =
            MainDocumentQuery.sortDocuments(items, sort)
    }
}

package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.files.DefaultPdfHelper
import com.example.data.files.DefaultPdfStatus
import com.example.data.files.ImportedPdfResult
import com.example.data.files.IntentPdfImporter
import com.example.data.files.PdfDocumentItem
import com.example.data.files.PdfFileScanner
import com.example.data.files.PdfSortOption
import com.example.data.files.SharePdfHelper
import com.example.data.local.BookmarkEntity
import com.example.data.local.MassPdfDatabase
import com.example.data.local.PdfRepository
import com.example.data.local.ReadingHistoryEntity
import com.example.data.prefs.AppThemeMode
import com.example.data.prefs.UserPreferencesRepository
import com.example.pdf.PdfValidationResult
import com.example.pdf.PdfValidator
import com.example.pdf.ThumbnailCacheManager
import com.example.update.ApkValidationResult
import com.example.update.AppUpdateManager
import com.example.update.AvailableUpdateInfo
import com.example.update.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CacheStats(
    val thumbnailsBytes: Long = 0L,
    val importedBytes: Long = 0L,
    val updatesBytes: Long = 0L
) {
    val totalBytes: Long get() = thumbnailsBytes + importedBytes + updatesBytes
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

    val readingHistory: StateFlow<List<ReadingHistoryEntity>> = pdfRepository.readingHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = pdfRepository.allBookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _scannedPdfs = MutableStateFlow<List<PdfDocumentItem>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(PdfSortOption.NEWEST)
    val sortOption: StateFlow<PdfSortOption> = _sortOption.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val filteredPdfs: StateFlow<List<PdfDocumentItem>> = combine(
        _scannedPdfs,
        _searchQuery,
        _sortOption
    ) { items, query, sort ->
        val filtered = if (query.isBlank()) {
            items
        } else {
            val q = query.trim().lowercase()
            items.filter {
                it.title.lowercase().contains(q) || it.folderLabel.lowercase().contains(q)
            }
        }
        when (sort) {
            PdfSortOption.NEWEST -> filtered.sortedByDescending { it.lastModifiedMs }
            PdfSortOption.NAME_ASC -> filtered.sortedBy { it.title.lowercase() }
            PdfSortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
        }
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

    init {
        onAppLaunched()
    }

    private fun onAppLaunched() {
        viewModelScope.launch {
            intentImporter.cleanupOldImportedPdfs()
            updateManager.cleanupOldApkCaches()
            refreshAll()
            checkUpdatesSilently()
        }
    }

    fun onAppResumed() {
        refreshDefaultPdfStatus()
        refreshCacheStats()
        refreshScannedPdfs()
        resumePendingUpdateIfAllowed()
    }

    fun refreshAll() {
        refreshScannedPdfs()
        refreshDefaultPdfStatus()
        refreshCacheStats()
    }

    fun refreshScannedPdfs() {
        viewModelScope.launch {
            _isScanning.value = true
            _scannedPdfs.value = fileScanner.scanDevicePdfs()
            _isScanning.value = false
            refreshCacheStats()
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
                importedBytes = intentImporter.getImportedCacheSizeBytes(),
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

        viewModelScope.launch {
            val isWeb = dataUri.scheme.equals("http", ignoreCase = true) ||
                dataUri.scheme.equals("https", ignoreCase = true)
            _importingLabel.value = if (isWeb) {
                "Mengunduh dokumen PDF dari tautan..."
            } else {
                "Membuka dokumen PDF..."
            }
            _isImportingExternal.value = true

            when (val result = intentImporter.importFromIntentUri(dataUri)) {
                is ImportedPdfResult.Success -> {
                    _isImportingExternal.value = false
                    refreshScannedPdfs()
                    openDocument(result.item)
                }
                is ImportedPdfResult.Error -> {
                    _isImportingExternal.value = false
                    _errorDialogMessage.value = result.message
                }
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

    fun openHistoryItem(entry: ReadingHistoryEntity) {
        openDocument(
            PdfDocumentItem(
                docKey = entry.docKey,
                title = entry.title,
                uriString = entry.uriString,
                localPath = entry.localPath,
                sizeBytes = entry.fileSizeBytes,
                lastModifiedMs = entry.lastOpenedAt,
                folderLabel = entry.sourceLabel
            ),
            initialPage = entry.lastPage
        )
    }

    fun openBookmarkItem(bookmark: BookmarkEntity) {
        openDocument(
            PdfDocumentItem(
                docKey = bookmark.docKey,
                title = bookmark.docTitle,
                uriString = bookmark.uriString,
                localPath = bookmark.localPath,
                sizeBytes = 0L,
                lastModifiedMs = bookmark.createdAt,
                folderLabel = "Bookmark"
            ),
            initialPage = bookmark.pageIndex
        )
    }

    fun removeHistoryItem(docKey: String) {
        viewModelScope.launch {
            pdfRepository.removeHistory(docKey)
        }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch {
            pdfRepository.deleteBookmarkById(id)
        }
    }

    fun clearAllCache() {
        viewModelScope.launch(Dispatchers.IO) {
            thumbnailCache.clearCache()
            intentImporter.clearImportedCache()
            updateManager.cleanupOldApkCaches()
            refreshCacheStats()
            refreshScannedPdfs()
            _snackbarMessage.value = "Cache thumbnail & file sementara berhasil dibersihkan."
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
            _isCheckingUpdate.value = false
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
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissErrorDialog() {
        _errorDialogMessage.value = null
    }
}

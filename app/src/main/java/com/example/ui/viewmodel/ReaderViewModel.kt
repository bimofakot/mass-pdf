package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.files.PdfDocumentItem
import com.example.data.files.SharePdfHelper
import com.example.data.local.MassPdfDatabase
import com.example.data.local.PdfRepository
import com.example.data.prefs.ReaderColorTheme
import com.example.data.prefs.ReaderScrollMode
import com.example.data.prefs.UserPreferencesRepository
import com.example.pdf.PdfOpenResult
import com.example.pdf.PdfPageDimension
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfSearchState
import com.example.pdf.PdfTextSearchEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed class ReaderUiState {
    data object Idle : ReaderUiState()
    data class Loading(val title: String) : ReaderUiState()
    data class PasswordRequired(
        val document: PdfDocumentItem,
        val isIncorrectPassword: Boolean
    ) : ReaderUiState()
    data class Ready(
        val document: PdfDocumentItem,
        val totalPages: Int,
        val initialScrollPage: Int
    ) : ReaderUiState()
    data class Error(val message: String) : ReaderUiState()
}

class ReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val renderEngine = PdfRenderEngine(appContext)
    private val textSearchEngine = PdfTextSearchEngine(appContext)
    private val pdfRepository = PdfRepository(MassPdfDatabase.getInstance(appContext).massPdfDao())
    private val prefsRepository = UserPreferencesRepository(appContext)

    private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Idle)
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _controlsVisible = MutableStateFlow(true)
    val controlsVisible: StateFlow<Boolean> = _controlsVisible.asStateFlow()

    val readerColorTheme: StateFlow<ReaderColorTheme> = prefsRepository.readerColorTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderColorTheme.LIGHT)

    val nightMode: StateFlow<Boolean> = readerColorTheme
        .map { it == ReaderColorTheme.NIGHT }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val scrollMode: StateFlow<ReaderScrollMode> = prefsRepository.readerScrollMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderScrollMode.VERTICAL)

    val autoCropMargins: StateFlow<Boolean> = prefsRepository.readerAutoCropMargins
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val readerBrightness: StateFlow<Float> = prefsRepository.readerBrightness
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            UserPreferencesRepository.SYSTEM_BRIGHTNESS
        )

    private val _zoomScale = MutableStateFlow(MIN_ZOOM_SCALE)
    val zoomScale: StateFlow<Float> = _zoomScale.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(false)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _orientationLocked = MutableStateFlow(false)
    val orientationLocked: StateFlow<Boolean> = _orientationLocked.asStateFlow()

    private val _bookmarkedPages = MutableStateFlow<Set<Int>>(emptySet())
    val bookmarkedPages: StateFlow<Set<Int>> = _bookmarkedPages.asStateFlow()

    private val _bookmarkedNotes = MutableStateFlow<Map<Int, String>>(emptyMap())
    val bookmarkedNotes: StateFlow<Map<Int, String>> = _bookmarkedNotes.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<PdfSearchState>(PdfSearchState.Idle)
    val searchState: StateFlow<PdfSearchState> = _searchState.asStateFlow()

    private val _navigateToPageEvent = MutableStateFlow<Int?>(null)
    val navigateToPageEvent: StateFlow<Int?> = _navigateToPageEvent.asStateFlow()

    private val _readerFeedback = MutableStateFlow<String?>(null)
    val readerFeedback: StateFlow<String?> = _readerFeedback.asStateFlow()

    private var activeDocument: PdfDocumentItem? = null
    private var pendingPasswordDocument: PdfDocumentItem? = null
    private var activeInitialPageOverride: Int? = null
    private var totalPagesCount: Int = 0
    private var openJob: Job? = null
    private var closeJob: Job? = null
    private var bookmarkObserverJob: Job? = null
    private var saveProgressJob: Job? = null
    private var searchJob: Job? = null

    private var savingDocKey: String? = null

    fun openDocument(
        item: PdfDocumentItem,
        initialPageOverride: Int? = null,
        password: String? = null
    ) {
        val currentState = _uiState.value
        val alreadyShowingSameRequest = password == null &&
            activeInitialPageOverride == initialPageOverride &&
            when (currentState) {
                is ReaderUiState.Ready -> activeDocument?.docKey == item.docKey
                is ReaderUiState.Loading -> pendingPasswordDocument?.docKey == item.docKey
                is ReaderUiState.PasswordRequired -> currentState.document.docKey == item.docKey
                else -> false
            }
        if (alreadyShowingSameRequest) {
            return
        }

        openJob?.cancel()
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchState.value = PdfSearchState.Idle
        _navigateToPageEvent.value = null

        val pendingClose = closeJob
        _uiState.value = ReaderUiState.Loading(item.title)
        _controlsVisible.value = true
        _zoomScale.value = MIN_ZOOM_SCALE
        activeInitialPageOverride = initialPageOverride
        pendingPasswordDocument = item

        openJob = viewModelScope.launch {
            try {
                pendingClose?.join()

                val localFile = item.localPath?.let { File(it) }?.takeIf {
                    it.exists() && it.isFile && it.canRead()
                }
                val uri = item.uriString.takeIf { it.isNotBlank() }?.let {
                    runCatching { Uri.parse(it) }.getOrNull()
                }

                when (val result = renderEngine.openDocument(item.docKey, localFile, uri, password)) {
                    is PdfOpenResult.PasswordRequired -> {
                        activeDocument = null
                        pendingPasswordDocument = item
                        _uiState.value = ReaderUiState.PasswordRequired(
                            document = item,
                            isIncorrectPassword = result.isIncorrectRetry
                        )
                    }
                    is PdfOpenResult.Error -> {
                        activeDocument = null
                        pendingPasswordDocument = null
                        _uiState.value = ReaderUiState.Error(result.message)
                    }
                    is PdfOpenResult.Success -> {
                        activeDocument = item
                        pendingPasswordDocument = null
                        totalPagesCount = result.pageCount

                        val savedPage = initialPageOverride
                            ?: runCatching { pdfRepository.getHistoryByKey(item.docKey)?.lastPage }.getOrNull()
                            ?: 0

                        val startPage = savedPage.coerceIn(0, (result.pageCount - 1).coerceAtLeast(0))
                        _currentPage.value = startPage

                        observeBookmarks(item.docKey)
                        persistProgress(item, startPage, result.pageCount)

                        _uiState.value = ReaderUiState.Ready(
                            document = item,
                            totalPages = result.pageCount,
                            initialScrollPage = startPage
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                activeDocument = null
                pendingPasswordDocument = null
                _uiState.value = ReaderUiState.Error("Terjadi kendala saat membuka dokumen PDF ini.")
            }
        }
    }

    fun submitPassword(password: String) {
        val doc = pendingPasswordDocument ?: return
        openDocument(
            item = doc,
            initialPageOverride = activeInitialPageOverride,
            password = password
        )
    }

    private fun observeBookmarks(docKey: String) {
        bookmarkObserverJob?.cancel()
        bookmarkObserverJob = viewModelScope.launch {
            pdfRepository.bookmarksForDocument(docKey).collectLatest { list ->
                _bookmarkedPages.value = list.map { it.pageIndex }.toSet()
                _bookmarkedNotes.value = list.associate { it.pageIndex to it.note }
            }
        }
    }

    fun onPageVisible(pageIndex: Int) {
        val doc = activeDocument ?: return
        val clamped = pageIndex.coerceIn(0, (totalPagesCount - 1).coerceAtLeast(0))
        if (_currentPage.value == clamped) return
        _currentPage.value = clamped
        persistProgress(doc, clamped, totalPagesCount)
    }

    private fun persistProgress(doc: PdfDocumentItem, pageIndex: Int, totalPages: Int) {
        if (savingDocKey == doc.docKey) {
            saveProgressJob?.cancel()
        }
        val previousJob = saveProgressJob
        savingDocKey = doc.docKey
        saveProgressJob = viewModelScope.launch {
            if (previousJob != null && previousJob.isActive) {
                previousJob.join()
            }
            pdfRepository.saveReadingProgress(
                docKey = doc.docKey,
                title = doc.title,
                uriString = doc.uriString,
                localPath = doc.localPath,
                lastPage = pageIndex,
                totalPages = totalPages,
                fileSizeBytes = doc.sizeBytes,
                sourceLabel = doc.folderLabel
            )
        }
    }

    suspend fun getPageDimension(pageIndex: Int): PdfPageDimension {
        return renderEngine.getPageDimension(pageIndex)
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        cropMargins: Boolean = autoCropMargins.value
    ): Bitmap? {
        return renderEngine.renderPage(pageIndex, targetWidthPx, cropMargins)
    }

    fun toggleControls() {
        _controlsVisible.value = !_controlsVisible.value
    }

    fun setReaderColorTheme(theme: ReaderColorTheme) {
        viewModelScope.launch {
            prefsRepository.setReaderColorTheme(theme)
        }
    }

    fun cycleReaderColorTheme() {
        val next = when (readerColorTheme.value) {
            ReaderColorTheme.LIGHT -> ReaderColorTheme.SEPIA
            ReaderColorTheme.SEPIA -> ReaderColorTheme.NIGHT
            ReaderColorTheme.NIGHT -> ReaderColorTheme.LIGHT
        }
        setReaderColorTheme(next)
    }

    fun toggleNightMode() {
        viewModelScope.launch {
            val next = if (readerColorTheme.value == ReaderColorTheme.NIGHT) {
                ReaderColorTheme.LIGHT
            } else {
                ReaderColorTheme.NIGHT
            }
            prefsRepository.setReaderColorTheme(next)
        }
    }

    fun setScrollMode(mode: ReaderScrollMode) {
        viewModelScope.launch {
            prefsRepository.setReaderScrollMode(mode)
        }
    }

    fun toggleScrollMode() {
        val next = if (scrollMode.value == ReaderScrollMode.VERTICAL) {
            ReaderScrollMode.HORIZONTAL
        } else {
            ReaderScrollMode.VERTICAL
        }
        setScrollMode(next)
        _readerFeedback.value = "Mode baca: ${next.label}"
    }

    fun toggleAutoCropMargins() {
        val next = !autoCropMargins.value
        viewModelScope.launch {
            prefsRepository.setReaderAutoCropMargins(next)
        }
        _readerFeedback.value = if (next) {
            "Potong margin putih diaktifkan"
        } else {
            "Potong margin putih dimatikan"
        }
    }

    fun setReaderBrightness(brightness: Float) {
        viewModelScope.launch {
            prefsRepository.setReaderBrightness(brightness)
        }
    }

    fun resetReaderBrightness() {
        setReaderBrightness(UserPreferencesRepository.SYSTEM_BRIGHTNESS)
    }

    fun setZoomScale(scale: Float) {
        _zoomScale.value = scale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
    }

    fun zoomIn() {
        setZoomScale(_zoomScale.value + ZOOM_STEP)
    }

    fun zoomOut() {
        setZoomScale(_zoomScale.value - ZOOM_STEP)
    }

    fun resetZoom() {
        _zoomScale.value = MIN_ZOOM_SCALE
    }

    fun toggleKeepScreenOn() {
        val next = !_keepScreenOn.value
        _keepScreenOn.value = next
        _readerFeedback.value = if (next) {
            "Layar tetap menyala diaktifkan"
        } else {
            "Layar tetap menyala dimatikan"
        }
    }

    fun toggleOrientationLock() {
        val next = !_orientationLocked.value
        _orientationLocked.value = next
        _readerFeedback.value = if (next) {
            "Rotasi layar dikunci"
        } else {
            "Kunci rotasi dilepas"
        }
    }

    fun toggleBookmarkCurrentPage() {
        val doc = activeDocument ?: return
        val page = _currentPage.value
        viewModelScope.launch {
            val added = pdfRepository.toggleBookmark(
                docKey = doc.docKey,
                docTitle = doc.title,
                uriString = doc.uriString,
                localPath = doc.localPath,
                pageIndex = page,
                totalPages = totalPagesCount
            )
            _readerFeedback.value = if (added) {
                "Halaman ${page + 1} ditambahkan ke Bookmark"
            } else {
                "Bookmark halaman ${page + 1} dihapus"
            }
        }
    }

    fun saveBookmarkWithNote(pageIndex: Int = _currentPage.value, note: String) {
        val doc = activeDocument ?: return
        val clampedPage = pageIndex.coerceIn(0, (totalPagesCount - 1).coerceAtLeast(0))
        viewModelScope.launch {
            pdfRepository.upsertBookmarkWithNote(
                docKey = doc.docKey,
                docTitle = doc.title,
                uriString = doc.uriString,
                localPath = doc.localPath,
                pageIndex = clampedPage,
                totalPages = totalPagesCount,
                note = note
            )
            _readerFeedback.value = if (note.isNotBlank()) {
                "Bookmark & catatan halaman ${clampedPage + 1} disimpan"
            } else {
                "Bookmark halaman ${clampedPage + 1} disimpan"
            }
        }
    }

    fun removeBookmark(pageIndex: Int = _currentPage.value) {
        val doc = activeDocument ?: return
        viewModelScope.launch {
            pdfRepository.deleteBookmark(doc.docKey, pageIndex)
            _readerFeedback.value = "Bookmark halaman ${pageIndex + 1} dihapus"
        }
    }

    fun shareCurrentDocument() {
        val doc = activeDocument ?: return
        viewModelScope.launch {
            val ok = SharePdfHelper.shareOriginalPdf(
                context = appContext,
                title = doc.title,
                uriString = doc.uriString,
                localPath = doc.localPath
            )
            if (!ok) {
                _readerFeedback.value = "Gagal membagikan file PDF ini."
            }
        }
    }

    fun updateSearchDraft(query: String) {
        _searchQuery.value = query
        if (query.trim().isEmpty()) {
            searchJob?.cancel()
            _searchState.value = PdfSearchState.Idle
            _navigateToPageEvent.value = null
        }
    }

    fun searchInDocument(query: String) {
        _searchQuery.value = query
        val trimmed = query.trim()
        searchJob?.cancel()
        if (trimmed.isEmpty()) {
            _searchState.value = PdfSearchState.Idle
            return
        }

        val source = renderEngine.getActiveDocumentSource()
        if (source == null) {
            _searchState.value = PdfSearchState.Error(
                query = trimmed,
                message = "Dokumen belum siap untuk dicari."
            )
            return
        }

        searchJob = viewModelScope.launch {
            textSearchEngine.searchDocument(
                source = source,
                rawQuery = trimmed,
                renderEngine = renderEngine
            ).collect { state ->
                _searchState.value = state
                if (state is PdfSearchState.Completed && state.matches.isNotEmpty()) {
                    val idx = state.currentMatchIndex.coerceIn(0, state.matches.lastIndex)
                    _navigateToPageEvent.value = state.matches[idx].pageIndex
                }
            }
        }
    }

    fun nextSearchMatch() {
        val current = _searchState.value as? PdfSearchState.Completed ?: return
        if (current.matches.isEmpty()) return
        val nextIdx = (current.currentMatchIndex + 1) % current.matches.size
        _searchState.value = current.copy(currentMatchIndex = nextIdx)
        _navigateToPageEvent.value = current.matches[nextIdx].pageIndex
    }

    fun previousSearchMatch() {
        val current = _searchState.value as? PdfSearchState.Completed ?: return
        if (current.matches.isEmpty()) return
        val prevIdx = if (current.currentMatchIndex <= 0) {
            current.matches.lastIndex
        } else {
            current.currentMatchIndex - 1
        }
        _searchState.value = current.copy(currentMatchIndex = prevIdx)
        _navigateToPageEvent.value = current.matches[prevIdx].pageIndex
    }

    fun selectSearchMatch(index: Int) {
        val current = _searchState.value as? PdfSearchState.Completed ?: return
        if (index !in current.matches.indices) return
        _searchState.value = current.copy(currentMatchIndex = index)
        _navigateToPageEvent.value = current.matches[index].pageIndex
    }

    fun clearDocumentSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchState.value = PdfSearchState.Idle
        _navigateToPageEvent.value = null
    }

    fun consumeNavigateToPageEvent() {
        _navigateToPageEvent.value = null
    }

    fun getActivePrintSource() = renderEngine.getActiveDocumentSource()

    fun reportFeedback(message: String) {
        _readerFeedback.value = message
    }

    fun consumeFeedback() {
        _readerFeedback.value = null
    }

    fun closeDocument() {
        val pendingOpen = openJob
        pendingOpen?.cancel()
        openJob = null
        searchJob?.cancel()
        searchJob = null
        bookmarkObserverJob?.cancel()
        val closingDocKey = activeDocument?.docKey
        activeDocument = null
        pendingPasswordDocument = null
        activeInitialPageOverride = null
        totalPagesCount = 0
        _zoomScale.value = MIN_ZOOM_SCALE
        _searchQuery.value = ""
        _searchState.value = PdfSearchState.Idle
        _navigateToPageEvent.value = null
        _uiState.value = ReaderUiState.Idle
        textSearchEngine.clearCacheForDocument(closingDocKey)
        val previousClose = closeJob
        closeJob = viewModelScope.launch {
            previousClose?.join()
            pendingOpen?.join()
            renderEngine.close()
        }
    }

    override fun onCleared() {
        super.onCleared()
        searchJob?.cancel()
        textSearchEngine.clearCacheForDocument()
        renderEngine.clearMemoryCache()
    }

    companion object {
        const val MIN_ZOOM_SCALE = 1f
        const val MAX_ZOOM_SCALE = 3.5f
        const val ZOOM_STEP = 0.25f
    }
}

package com.massbim.masspdf.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.massbim.masspdf.R
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.files.SharePdfHelper
import com.massbim.masspdf.data.local.PdfRepository
import com.massbim.masspdf.data.prefs.ReaderColorTheme
import com.massbim.masspdf.data.prefs.ReaderScrollMode
import com.massbim.masspdf.data.prefs.UserPreferencesRepository
import com.massbim.masspdf.di.DefaultDispatcherProvider
import com.massbim.masspdf.di.DispatcherProvider
import com.massbim.masspdf.pdf.ActivePdfSource
import com.massbim.masspdf.pdf.PdfOpenResult
import com.massbim.masspdf.pdf.PdfPageDimension
import com.massbim.masspdf.pdf.PdfRenderEngine
import com.massbim.masspdf.pdf.PdfSearchState
import com.massbim.masspdf.pdf.PdfTextSearchEngine
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class ReaderUiState {
    data object Idle : ReaderUiState()
    data class Loading(val title: String) : ReaderUiState()
    data class PasswordRequired(val document: PdfDocumentItem, val isIncorrectPassword: Boolean) : ReaderUiState()
    data class Ready(val document: PdfDocumentItem, val totalPages: Int, val initialScrollPage: Int) : ReaderUiState()
    data class Error(val message: String) : ReaderUiState()
}

sealed interface ReaderAction {
    data object ToggleControls : ReaderAction
    data class SetColorTheme(val theme: ReaderColorTheme) : ReaderAction
    data object ToggleScrollMode : ReaderAction
    data object ToggleAutoCropMargins : ReaderAction
    data class SetBrightness(val brightness: Float) : ReaderAction
    data object ResetBrightness : ReaderAction
    data object ToggleKeepScreenOn : ReaderAction
    data object ToggleOrientationLock : ReaderAction
    data class SaveBookmarkWithNote(val pageIndex: Int, val note: String) : ReaderAction
    data class RemoveBookmark(val pageIndex: Int) : ReaderAction
    data object ShareDocument : ReaderAction
    data object NextSearchMatch : ReaderAction
    data object PreviousSearchMatch : ReaderAction
    data class SelectSearchMatch(val index: Int) : ReaderAction
    data object ClearSearch : ReaderAction
}

class ReaderViewModel(
    private val appContext: Context,
    private val renderEngine: PdfRenderEngine,
    private val textSearchEngine: PdfTextSearchEngine,
    private val pdfRepository: PdfRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider = DefaultDispatcherProvider()
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Idle)
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _controlsVisible = MutableStateFlow(true)
    val controlsVisible: StateFlow<Boolean> = _controlsVisible.asStateFlow()

    val readerColorTheme: StateFlow<ReaderColorTheme> = prefsRepository.readerColorTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ReaderColorTheme.LIGHT)

    val nightMode: StateFlow<Boolean> = readerColorTheme
        .map { it == ReaderColorTheme.NIGHT }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val scrollMode: StateFlow<ReaderScrollMode> = prefsRepository.readerScrollMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ReaderScrollMode.VERTICAL)

    val autoCropMargins: StateFlow<Boolean> = prefsRepository.readerAutoCropMargins
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val readerBrightness: StateFlow<Float> = prefsRepository.readerBrightness
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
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
    private var lastRequestedDocKey: String? = null
    private var activeInitialPageOverride: Int? = null
    private var totalPagesCount: Int = 0
    private var openJob: Job? = null
    private var closeJob: Job? = null
    private var bookmarkObserverJob: Job? = null
    private var saveProgressJob: Job? = null
    private var searchJob: Job? = null
    private var savingDocKey: String? = null
    private var latestProgressSnapshot: ProgressSnapshot? = null

    private data class ProgressSnapshot(val doc: PdfDocumentItem, val pageIndex: Int, val totalPages: Int)

    fun openDocument(item: PdfDocumentItem, initialPageOverride: Int? = null, password: String? = null) {
        val currentState = _uiState.value
        val alreadyShowingSameRequest = password == null &&
            activeInitialPageOverride == initialPageOverride &&
            when (currentState) {
                is ReaderUiState.Ready -> activeDocument?.docKey == item.docKey
                is ReaderUiState.Loading -> pendingPasswordDocument?.docKey == item.docKey
                is ReaderUiState.PasswordRequired -> currentState.document.docKey == item.docKey
                is ReaderUiState.Error -> lastRequestedDocKey == item.docKey
                else -> false
            }
        if (alreadyShowingSameRequest) return

        openJob?.cancel()
        searchJob?.cancel()
        bookmarkObserverJob?.cancel()
        activeDocument = null
        totalPagesCount = 0
        _bookmarkedPages.value = emptySet()
        _bookmarkedNotes.value = emptyMap()
        _searchQuery.value = ""
        _searchState.value = PdfSearchState.Idle
        _navigateToPageEvent.value = null

        val pendingClose = closeJob
        _uiState.value = ReaderUiState.Loading(item.title)
        _controlsVisible.value = true
        _zoomScale.value = MIN_ZOOM_SCALE
        lastRequestedDocKey = item.docKey
        activeInitialPageOverride = initialPageOverride
        pendingPasswordDocument = item

        openJob = viewModelScope.launch {
            try {
                pendingClose?.join()
                val localFile = item.localPath?.let { File(it) }?.takeIf {
                    it.exists() && it.isFile && it.canRead()
                }
                val uri = item.uriString.takeIf { it.isNotBlank() }?.let {
                    runCatching { it.toUri() }.getOrNull()
                }

                when (val result = renderEngine.openDocument(item.docKey, localFile, uri, password)) {
                    is PdfOpenResult.PasswordRequired -> {
                        activeDocument = null
                        pendingPasswordDocument = item
                        _uiState.value = ReaderUiState.PasswordRequired(item, result.isIncorrectRetry)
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
                        _uiState.value = ReaderUiState.Ready(item, result.pageCount, startPage)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                activeDocument = null
                pendingPasswordDocument = null
                _uiState.value = ReaderUiState.Error(appContext.getString(R.string.error_open_generic))
            }
        }
    }

    fun submitPassword(password: String) {
        val doc = pendingPasswordDocument ?: return
        openDocument(item = doc, initialPageOverride = activeInitialPageOverride, password = password)
    }

    fun onPageVisible(pageIndex: Int) {
        val doc = activeDocument ?: return
        val clamped = pageIndex.coerceIn(0, (totalPagesCount - 1).coerceAtLeast(0))
        if (_currentPage.value == clamped) return
        _currentPage.value = clamped
        persistProgress(doc, clamped, totalPagesCount)
    }

    suspend fun getPageDimension(pageIndex: Int): PdfPageDimension = renderEngine.getPageDimension(pageIndex)

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int, cropMargins: Boolean = autoCropMargins.value): Bitmap? =
        renderEngine.renderPage(pageIndex, targetWidthPx, cropMargins)

    fun setZoomScale(scale: Float) {
        _zoomScale.value = scale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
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
                message = appContext.getString(R.string.reader_feedback_search_not_ready)
            )
            return
        }

        searchJob = viewModelScope.launch {
            textSearchEngine.searchDocument(source, trimmed, renderEngine).collect { state ->
                _searchState.value = state
                if (state is PdfSearchState.Completed && state.matches.isNotEmpty()) {
                    val idx = state.currentMatchIndex.coerceIn(0, state.matches.lastIndex)
                    _navigateToPageEvent.value = state.matches[idx].pageIndex
                }
            }
        }
    }

    fun onAction(action: ReaderAction) {
        when (action) {
            is ReaderAction.ToggleControls -> _controlsVisible.value = !_controlsVisible.value
            is ReaderAction.SetColorTheme -> viewModelScope.launch {
                prefsRepository.setReaderColorTheme(action.theme)
            }
            is ReaderAction.ToggleScrollMode -> toggleScrollMode()
            is ReaderAction.ToggleAutoCropMargins -> toggleAutoCropMargins()
            is ReaderAction.SetBrightness -> viewModelScope.launch {
                prefsRepository.setReaderBrightness(action.brightness)
            }
            is ReaderAction.ResetBrightness -> viewModelScope.launch {
                prefsRepository.setReaderBrightness(UserPreferencesRepository.SYSTEM_BRIGHTNESS)
            }
            is ReaderAction.ToggleKeepScreenOn -> toggleKeepScreenOn()
            is ReaderAction.ToggleOrientationLock -> toggleOrientationLock()
            is ReaderAction.SaveBookmarkWithNote -> saveBookmarkWithNote(action.pageIndex, action.note)
            is ReaderAction.RemoveBookmark -> removeBookmark(action.pageIndex)
            is ReaderAction.ShareDocument -> shareCurrentDocument()
            is ReaderAction.NextSearchMatch -> moveSearchMatch(delta = 1)
            is ReaderAction.PreviousSearchMatch -> moveSearchMatch(delta = -1)
            is ReaderAction.SelectSearchMatch -> selectSearchMatch(action.index)
            is ReaderAction.ClearSearch -> clearDocumentSearch()
        }
    }

    fun consumeNavigateToPageEvent() {
        _navigateToPageEvent.value = null
    }

    fun getActivePrintSource(): ActivePdfSource? = renderEngine.getActiveDocumentSource()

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

        val closingDoc = activeDocument
        val closingTotal = totalPagesCount
        val closingPage = _currentPage.value
        if (closingDoc != null && closingTotal > 0) {
            persistProgress(closingDoc, closingPage, closingTotal)
        }
        val pendingSave = saveProgressJob

        val closingDocKey = closingDoc?.docKey
        activeDocument = null
        pendingPasswordDocument = null
        lastRequestedDocKey = null
        activeInitialPageOverride = null
        totalPagesCount = 0
        _bookmarkedPages.value = emptySet()
        _bookmarkedNotes.value = emptyMap()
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
            pendingSave?.join()
            renderEngine.close()
        }
    }

    override fun onCleared() {
        searchJob?.cancel()
        val closingDoc = activeDocument
        val closingTotal = totalPagesCount
        val closingPage = _currentPage.value
        if (closingDoc != null && closingTotal > 0) {
            CoroutineScope(SupervisorJob() + dispatchers.io).launch {
                withContext(NonCancellable) {
                    try {
                        pdfRepository.saveReadingProgress(
                            docKey = closingDoc.docKey,
                            title = closingDoc.title,
                            uriString = closingDoc.uriString,
                            localPath = closingDoc.localPath,
                            lastPage = closingPage,
                            totalPages = closingTotal,
                            fileSizeBytes = closingDoc.sizeBytes,
                            sourceLabel = closingDoc.folderLabel
                        )
                    } catch (_: Exception) {
                        // Best-effort final progress flush on ViewModel clear
                    }
                    try {
                        renderEngine.close()
                    } catch (_: Exception) {
                        // Best-effort renderer cleanup on ViewModel clear
                    }
                }
            }
        }
        textSearchEngine.clearCacheForDocument()
        renderEngine.clearMemoryCache()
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

    private fun persistProgress(doc: PdfDocumentItem, pageIndex: Int, totalPages: Int) {
        val snapshot = ProgressSnapshot(doc, pageIndex, totalPages)
        latestProgressSnapshot = snapshot
        if (savingDocKey == doc.docKey) {
            saveProgressJob?.cancel()
        }
        val previousJob = saveProgressJob
        savingDocKey = doc.docKey
        saveProgressJob = viewModelScope.launch {
            try {
                if (previousJob != null && previousJob.isActive) {
                    previousJob.join()
                }
            } finally {
                if (latestProgressSnapshot === snapshot) {
                    withContext(NonCancellable) {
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
            }
        }
    }

    private fun toggleScrollMode() {
        val next = if (scrollMode.value == ReaderScrollMode.VERTICAL) {
            ReaderScrollMode.HORIZONTAL
        } else {
            ReaderScrollMode.VERTICAL
        }
        viewModelScope.launch { prefsRepository.setReaderScrollMode(next) }
        _readerFeedback.value = appContext.getString(
            R.string.reader_feedback_scroll_mode,
            appContext.getString(next.labelRes)
        )
    }

    private fun toggleAutoCropMargins() {
        val next = !autoCropMargins.value
        viewModelScope.launch { prefsRepository.setReaderAutoCropMargins(next) }
        _readerFeedback.value = appContext.getString(
            if (next) R.string.reader_feedback_autocrop_on else R.string.reader_feedback_autocrop_off
        )
    }

    private fun toggleKeepScreenOn() {
        val next = !_keepScreenOn.value
        _keepScreenOn.value = next
        _readerFeedback.value = appContext.getString(
            if (next) R.string.reader_feedback_keep_screen_on else R.string.reader_feedback_keep_screen_off
        )
    }

    private fun toggleOrientationLock() {
        val next = !_orientationLocked.value
        _orientationLocked.value = next
        _readerFeedback.value = appContext.getString(
            if (next) R.string.reader_feedback_rotation_locked else R.string.reader_feedback_rotation_unlocked
        )
    }

    private fun saveBookmarkWithNote(pageIndex: Int, note: String) {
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
            _readerFeedback.value = appContext.getString(
                if (note.isNotBlank()) {
                    R.string.reader_feedback_bookmark_note_saved
                } else {
                    R.string.reader_feedback_bookmark_saved
                },
                clampedPage + 1
            )
        }
    }

    private fun removeBookmark(pageIndex: Int) {
        val doc = activeDocument ?: return
        viewModelScope.launch {
            pdfRepository.deleteBookmark(doc.docKey, pageIndex)
            _readerFeedback.value = appContext.getString(
                R.string.reader_feedback_bookmark_removed,
                pageIndex + 1
            )
        }
    }

    private fun shareCurrentDocument() {
        val doc = activeDocument ?: return
        viewModelScope.launch {
            val ok = SharePdfHelper.shareOriginalPdf(
                context = appContext,
                title = doc.title,
                uriString = doc.uriString,
                localPath = doc.localPath,
                dispatchers = dispatchers
            )
            if (!ok) {
                _readerFeedback.value = appContext.getString(R.string.reader_feedback_share_failed)
            }
        }
    }

    private fun moveSearchMatch(delta: Int) {
        val current = _searchState.value as? PdfSearchState.Completed ?: return
        if (current.matches.isEmpty()) return
        val size = current.matches.size
        val nextIdx = ((current.currentMatchIndex + delta) % size + size) % size
        _searchState.value = current.copy(currentMatchIndex = nextIdx)
        _navigateToPageEvent.value = current.matches[nextIdx].pageIndex
    }

    private fun selectSearchMatch(index: Int) {
        val current = _searchState.value as? PdfSearchState.Completed ?: return
        if (index !in current.matches.indices) return
        _searchState.value = current.copy(currentMatchIndex = index)
        _navigateToPageEvent.value = current.matches[index].pageIndex
    }

    private fun clearDocumentSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchState.value = PdfSearchState.Idle
        _navigateToPageEvent.value = null
    }

    companion object {
        const val MIN_ZOOM_SCALE = 1f
        const val MAX_ZOOM_SCALE = 3.5f
        const val ZOOM_STEP = 0.25f
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}

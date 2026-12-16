package com.massbim.masspdf.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.prefs.ReaderColorTheme
import com.massbim.masspdf.data.prefs.ReaderScrollMode
import com.massbim.masspdf.pdf.PdfRenderEngine
import com.massbim.masspdf.ui.components.PdfPasswordDialog
import com.massbim.masspdf.ui.components.ReaderZoomMath
import com.massbim.masspdf.ui.viewmodel.ReaderAction
import com.massbim.masspdf.ui.viewmodel.ReaderUiState
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(document: PdfDocumentItem, initialPage: Int?, viewModel: ReaderViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentPage by viewModel.currentPage.collectAsStateWithLifecycle()
    val controlsVisible by viewModel.controlsVisible.collectAsStateWithLifecycle()
    val readerColorTheme by viewModel.readerColorTheme.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val orientationLocked by viewModel.orientationLocked.collectAsStateWithLifecycle()
    val readerBrightness by viewModel.readerBrightness.collectAsStateWithLifecycle()
    val feedback by viewModel.readerFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var isSearchMode by rememberSaveable(document.docKey) { mutableStateOf(false) }

    BackHandler(enabled = isSearchMode) {
        isSearchMode = false
        viewModel.onAction(ReaderAction.ClearSearch)
    }

    LaunchedEffect(document.docKey, initialPage) {
        viewModel.openDocument(document, initialPage)
    }

    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeFeedback()
    }

    ReaderWindowEffects(
        activity = activity,
        keepScreenOn = keepScreenOn,
        orientationLocked = orientationLocked,
        readerBrightness = readerBrightness
    )

    val palette = readerThemePalette(readerColorTheme)

    Box(modifier = Modifier.fillMaxSize().background(palette.canvasBackground)) {
        when (val state = uiState) {
            is ReaderUiState.Idle,
            is ReaderUiState.Loading -> ReaderLoadingStatus(
                documentTitle = document.title,
                palette = palette,
                modifier = Modifier.align(Alignment.Center)
            )

            is ReaderUiState.PasswordRequired -> {
                ReaderPasswordStatus(
                    documentTitle = state.document.title,
                    palette = palette,
                    modifier = Modifier.align(Alignment.Center)
                )
                PdfPasswordDialog(
                    docTitle = state.document.title,
                    isIncorrectPassword = state.isIncorrectPassword,
                    onSubmit = viewModel::submitPassword,
                    onCancel = {
                        viewModel.closeDocument()
                        onClose()
                    }
                )
            }

            is ReaderUiState.Error -> ReaderErrorStatus(
                message = state.message,
                palette = palette,
                onClose = {
                    viewModel.closeDocument()
                    onClose()
                },
                modifier = Modifier.align(Alignment.Center)
            )

            is ReaderUiState.Ready -> key(state.document.docKey) {
                ReaderReadyContent(
                    state = state,
                    currentPage = currentPage,
                    controlsVisible = controlsVisible,
                    readerColorTheme = readerColorTheme,
                    keepScreenOn = keepScreenOn,
                    orientationLocked = orientationLocked,
                    readerBrightness = readerBrightness,
                    isSearchMode = isSearchMode,
                    onSearchModeChange = { isSearchMode = it },
                    viewModel = viewModel,
                    activity = activity,
                    onClose = onClose
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (controlsVisible) 152.dp else 20.dp)
        )
    }
}

@Composable
private fun ReaderReadyContent(
    state: ReaderUiState.Ready,
    currentPage: Int,
    controlsVisible: Boolean,
    readerColorTheme: ReaderColorTheme,
    keepScreenOn: Boolean,
    orientationLocked: Boolean,
    readerBrightness: Float,
    isSearchMode: Boolean,
    onSearchModeChange: (Boolean) -> Unit,
    viewModel: ReaderViewModel,
    activity: Activity?,
    onClose: () -> Unit
) {
    val scrollMode by viewModel.scrollMode.collectAsStateWithLifecycle()
    val autoCropMargins by viewModel.autoCropMargins.collectAsStateWithLifecycle()
    val zoomScale by viewModel.zoomScale.collectAsStateWithLifecycle()
    val bookmarkedPages by viewModel.bookmarkedPages.collectAsStateWithLifecycle()
    val bookmarkedNotes by viewModel.bookmarkedNotes.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val navigateToPageEvent by viewModel.navigateToPageEvent.collectAsStateWithLifecycle()

    var showJumpDialog by rememberSaveable(state.document.docKey) { mutableStateOf(false) }
    var showBrightnessDialog by rememberSaveable(state.document.docKey) { mutableStateOf(false) }
    var showBookmarkNoteDialog by rememberSaveable(state.document.docKey) { mutableStateOf(false) }
    var showDocumentInfoDialog by rememberSaveable(state.document.docKey) { mutableStateOf(false) }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.initialScrollPage)
    val pagerState = rememberPagerState(initialPage = state.initialScrollPage, pageCount = { state.totalPages })
    val scope = rememberCoroutineScope()

    var panOffsetX by remember(state.document.docKey) { mutableFloatStateOf(0f) }
    var panOffsetY by remember(state.document.docKey) { mutableFloatStateOf(0f) }
    var viewportWidthPxState by remember { mutableFloatStateOf(1080f) }
    var viewportHeightPxState by remember { mutableFloatStateOf(1920f) }
    var activePageAspectRatio by remember(state.document.docKey) { mutableFloatStateOf(0.707f) }
    var syncedScrollMode by remember(state.document.docKey) { mutableStateOf<ReaderScrollMode?>(null) }

    val latestZoomScale by rememberUpdatedState(zoomScale)
    val latestScrollMode by rememberUpdatedState(scrollMode)

    LaunchedEffect(currentPage, autoCropMargins) {
        activePageAspectRatio = viewModel.getPageDimension(currentPage).aspectRatio.coerceIn(0.35f, 3f)
    }
    LaunchedEffect(zoomScale) {
        if (zoomScale <= 1.01f) {
            panOffsetX = 0f
            panOffsetY = 0f
        }
    }

    val firstVisiblePage by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    LaunchedEffect(firstVisiblePage, scrollMode, syncedScrollMode) {
        if (scrollMode == ReaderScrollMode.VERTICAL && syncedScrollMode == ReaderScrollMode.VERTICAL) {
            viewModel.onPageVisible(firstVisiblePage)
        }
    }
    LaunchedEffect(pagerState.currentPage, scrollMode, syncedScrollMode) {
        if (scrollMode == ReaderScrollMode.HORIZONTAL && syncedScrollMode == ReaderScrollMode.HORIZONTAL) {
            viewModel.onPageVisible(pagerState.currentPage)
        }
    }
    LaunchedEffect(state.document.docKey, scrollMode) {
        panOffsetX = 0f
        panOffsetY = 0f
        if (scrollMode == ReaderScrollMode.VERTICAL) {
            listState.scrollToItem(currentPage)
        } else {
            pagerState.scrollToPage(currentPage)
        }
        syncedScrollMode = scrollMode
    }

    fun jumpToPage(targetZeroBased: Int) {
        val target = targetZeroBased.coerceIn(0, (state.totalPages - 1).coerceAtLeast(0))
        scope.launch {
            if (scrollMode == ReaderScrollMode.VERTICAL) {
                listState.scrollToItem(target)
            } else {
                pagerState.scrollToPage(target)
            }
            viewModel.onPageVisible(target)
        }
    }

    LaunchedEffect(navigateToPageEvent) {
        val targetPage = navigateToPageEvent ?: return@LaunchedEffect
        jumpToPage(targetPage)
        viewModel.consumeNavigateToPageEvent()
    }

    fun applyZoomAndPan(targetScale: Float, focalPoint: Offset, panDelta: Offset) {
        val oldScale = latestZoomScale
        val newScale = targetScale.coerceIn(ReaderViewModel.MIN_ZOOM_SCALE, ReaderViewModel.MAX_ZOOM_SCALE)
        val vw = viewportWidthPxState.coerceAtLeast(1f)
        val vh = viewportHeightPxState.coerceAtLeast(1f)

        if (latestScrollMode == ReaderScrollMode.VERTICAL) {
            val res = ReaderZoomMath.computeVerticalZoomAndScroll(
                oldScale = oldScale,
                newScale = newScale,
                oldPanX = panOffsetX,
                focalX = focalPoint.x,
                focalY = focalPoint.y,
                panDeltaX = panDelta.x,
                panDeltaY = panDelta.y,
                viewportWidthPx = vw
            )
            panOffsetX = res.panX
            panOffsetY = 0f
            viewModel.setZoomScale(newScale)
            if (abs(res.scrollDeltaPx) > 0.05f) listState.dispatchRawDelta(res.scrollDeltaPx)
        } else {
            val maxPageH = (vh - 48f).coerceAtLeast(240f)
            val fitW = minOf((vw - 24f).coerceAtLeast(200f), maxPageH * activePageAspectRatio)
            val res = ReaderZoomMath.computeHorizontalZoomAndPan(
                oldScale = oldScale,
                newScale = newScale,
                oldPanX = panOffsetX,
                oldPanY = panOffsetY,
                focalX = focalPoint.x,
                focalY = focalPoint.y,
                panDeltaX = panDelta.x,
                panDeltaY = panDelta.y,
                viewportWidthPx = vw,
                viewportHeightPx = vh,
                contentWidthPx = fitW,
                contentHeightPx = fitW / activePageAspectRatio
            )
            panOffsetX = res.panX
            panOffsetY = res.panY
            viewModel.setZoomScale(newScale)
        }
    }

    val latestApplyZoom by rememberUpdatedState(::applyZoomAndPan)

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .clipToBounds()
                .readerTapAndDoubleTap(
                    getZoomScale = { latestZoomScale },
                    onSingleTap = { viewModel.onAction(ReaderAction.ToggleControls) },
                    onDoubleTapZoom = { target, offset -> latestApplyZoom(target, offset, Offset.Zero) }
                )
                .readerPinchAndPanGestures(
                    scope = scope,
                    listState = listState,
                    getZoomScale = { latestZoomScale },
                    getScrollMode = { latestScrollMode },
                    onApplyZoomAndPan = { scale, focus, pan -> latestApplyZoom(scale, focus, pan) }
                )
        ) {
            val density = LocalDensity.current
            val containerMaxWidth = maxWidth
            val containerMaxHeight = maxHeight
            val viewportWidthPx = with(density) { containerMaxWidth.toPx() }.coerceAtLeast(360f)
            val viewportHeightPx = with(density) { containerMaxHeight.toPx() }.coerceAtLeast(360f)

            LaunchedEffect(viewportWidthPx, viewportHeightPx) {
                viewportWidthPxState = viewportWidthPx
                viewportHeightPxState = viewportHeightPx
            }

            val renderBucketScale = when {
                zoomScale >= 2.2f -> 2.5f
                zoomScale >= 1.4f -> 1.75f
                else -> 1f
            }
            val targetRenderWidthPx = (viewportWidthPx * renderBucketScale)
                .roundToInt()
                .coerceIn(360, PdfRenderEngine.MAX_RENDER_WIDTH_PX)

            if (scrollMode == ReaderScrollMode.VERTICAL) {
                val extraBottomPadDp = if (zoomScale > 1.01f) {
                    containerMaxHeight * (1f - 1f / zoomScale)
                } else {
                    0.dp
                }
                LazyColumn(
                    state = listState,
                    userScrollEnabled = zoomScale <= 1.02f,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffsetX
                        },
                    contentPadding = PaddingValues(top = 16.dp, bottom = 148.dp + extraBottomPadDp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(count = state.totalPages, key = { "${state.document.docKey}_$it" }) { pageIdx ->
                        PdfPageItem(
                            pageIndex = pageIdx,
                            maxWidthDp = (containerMaxWidth - 12.dp).coerceAtLeast(160.dp),
                            maxHeightDp = null,
                            targetRenderWidthPx = targetRenderWidthPx,
                            readerColorTheme = readerColorTheme,
                            autoCropMargins = autoCropMargins,
                            viewModel = viewModel
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    key = { "${state.document.docKey}_$it" },
                    userScrollEnabled = zoomScale <= 1.02f,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { pageIdx ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin.Center
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panOffsetX
                                translationY = panOffsetY
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PdfPageItem(
                            pageIndex = pageIdx,
                            maxWidthDp = (containerMaxWidth - 12.dp).coerceAtLeast(160.dp),
                            maxHeightDp = (containerMaxHeight - 24.dp).coerceAtLeast(180.dp),
                            targetRenderWidthPx = targetRenderWidthPx,
                            readerColorTheme = readerColorTheme,
                            autoCropMargins = autoCropMargins,
                            viewModel = viewModel,
                            isCurrentPage = pageIdx == currentPage,
                            onAspectRatioResolved = { activePageAspectRatio = it }
                        )
                    }
                }
            }
        }

        ReaderControlsOverlays(
            state = state,
            currentPage = currentPage,
            controlsVisible = controlsVisible,
            isSearchMode = isSearchMode,
            searchQuery = searchQuery,
            searchState = searchState,
            bookmarkedPages = bookmarkedPages,
            bookmarkedNotes = bookmarkedNotes,
            keepScreenOn = keepScreenOn,
            orientationLocked = orientationLocked,
            autoCropMargins = autoCropMargins,
            readerBrightness = readerBrightness,
            zoomScale = zoomScale,
            readerColorTheme = readerColorTheme,
            scrollMode = scrollMode,
            viewportWidthPx = viewportWidthPxState,
            viewportHeightPx = viewportHeightPxState,
            viewModel = viewModel,
            activity = activity,
            onSearchModeChange = onSearchModeChange,
            onShowJumpDialog = { showJumpDialog = true },
            onShowBookmarkNoteDialog = { showBookmarkNoteDialog = true },
            onShowBrightnessDialog = { showBrightnessDialog = true },
            onShowDocumentInfoDialog = { showDocumentInfoDialog = true },
            onJumpToPage = ::jumpToPage,
            onApplyZoomAndPan = ::applyZoomAndPan,
            onClose = onClose
        )
    }

    ReaderReadyDialogs(
        document = state.document,
        currentPage = currentPage,
        totalPages = state.totalPages,
        readerBrightness = readerBrightness,
        bookmarkedPages = bookmarkedPages,
        bookmarkedNotes = bookmarkedNotes,
        showJumpDialog = showJumpDialog,
        showBrightnessDialog = showBrightnessDialog,
        showBookmarkNoteDialog = showBookmarkNoteDialog,
        showDocumentInfoDialog = showDocumentInfoDialog,
        onDismissJump = { showJumpDialog = false },
        onJumpToPage = {
            showJumpDialog = false
            jumpToPage(it)
        },
        onDismissBrightness = { showBrightnessDialog = false },
        onBrightnessChange = { viewModel.onAction(ReaderAction.SetBrightness(it)) },
        onResetBrightness = { viewModel.onAction(ReaderAction.ResetBrightness) },
        onDismissBookmarkNote = { showBookmarkNoteDialog = false },
        onSaveBookmarkNote = { note ->
            showBookmarkNoteDialog = false
            viewModel.onAction(ReaderAction.SaveBookmarkWithNote(currentPage, note))
        },
        onDeleteBookmark = {
            showBookmarkNoteDialog = false
            viewModel.onAction(ReaderAction.RemoveBookmark(currentPage))
        },
        onDismissDocumentInfo = { showDocumentInfoDialog = false }
    )
}

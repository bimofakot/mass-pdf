package com.example.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.files.PdfDocumentItem
import com.example.data.prefs.ReaderColorTheme
import com.example.data.prefs.ReaderScrollMode
import com.example.pdf.PdfPageDimension
import com.example.pdf.PdfPrintHelper
import com.example.pdf.PdfPrintLaunchResult
import com.example.pdf.PdfRenderEngine
import com.example.ui.components.BookmarkNoteDialog
import com.example.ui.components.JumpToPageDialog
import com.example.ui.components.PdfDetailInfoDialog
import com.example.ui.components.PdfPasswordDialog
import com.example.ui.components.ReaderBottomThumbBar
import com.example.ui.components.ReaderBrightnessDialog
import com.example.ui.components.ReaderSearchBar
import com.example.ui.components.ReaderTopBar
import com.example.ui.components.ReaderZoomMath
import com.example.ui.viewmodel.ReaderUiState
import com.example.ui.viewmodel.ReaderViewModel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(
    document: PdfDocumentItem,
    initialPage: Int?,
    viewModel: ReaderViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentPage by viewModel.currentPage.collectAsStateWithLifecycle()
    val controlsVisible by viewModel.controlsVisible.collectAsStateWithLifecycle()
    val readerColorTheme by viewModel.readerColorTheme.collectAsStateWithLifecycle()
    val scrollMode by viewModel.scrollMode.collectAsStateWithLifecycle()
    val autoCropMargins by viewModel.autoCropMargins.collectAsStateWithLifecycle()
    val readerBrightness by viewModel.readerBrightness.collectAsStateWithLifecycle()
    val zoomScale by viewModel.zoomScale.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val orientationLocked by viewModel.orientationLocked.collectAsStateWithLifecycle()
    val bookmarkedPages by viewModel.bookmarkedPages.collectAsStateWithLifecycle()
    val bookmarkedNotes by viewModel.bookmarkedNotes.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val feedback by viewModel.readerFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var isSearchMode by rememberSaveable(document.docKey) { mutableStateOf(false) }
    var showJumpDialog by rememberSaveable(document.docKey) { mutableStateOf(false) }
    var showBrightnessDialog by rememberSaveable(document.docKey) { mutableStateOf(false) }
    var showBookmarkNoteDialog by rememberSaveable(document.docKey) { mutableStateOf(false) }
    var showDocumentInfoDialog by rememberSaveable(document.docKey) { mutableStateOf(false) }

    BackHandler {
        if (isSearchMode) {
            isSearchMode = false
            viewModel.clearDocumentSearch()
        } else {
            viewModel.closeDocument()
            onClose()
        }
    }

    LaunchedEffect(document.docKey, initialPage) {
        viewModel.openDocument(document, initialPage)
    }

    LaunchedEffect(feedback) {
        val msg = feedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeFeedback()
    }

    DisposableEffect(keepScreenOn, activity) {
        if (activity != null) {
            if (keepScreenOn) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(orientationLocked, activity) {
        if (activity != null) {
            activity.requestedOrientation = if (orientationLocked) {
                ActivityInfo.SCREEN_ORIENTATION_LOCKED
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(readerBrightness, activity) {
        if (activity != null) {
            val attrs = activity.window.attributes
            attrs.screenBrightness = if (readerBrightness < 0f) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                readerBrightness.coerceIn(0.05f, 1f)
            }
            activity.window.attributes = attrs
        }
        onDispose {
            if (activity != null) {
                val attrs = activity.window.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                activity.window.attributes = attrs
            }
        }
    }

    val canvasBackground = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> Color(0xFFE2E8F0)
        ReaderColorTheme.SEPIA -> Color(0xFFEADBC0)
        ReaderColorTheme.NIGHT -> Color(0xFF121212)
    }
    val statusTextColor = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> Color(0xFF0F172A)
        ReaderColorTheme.SEPIA -> Color(0xFF451A03)
        ReaderColorTheme.NIGHT -> Color(0xFFE2E8F0)
    }
    val statusMutedColor = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> Color(0xFF475569)
        ReaderColorTheme.SEPIA -> Color(0xFF78350F)
        ReaderColorTheme.NIGHT -> Color(0xFF94A3B8)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBackground)
    ) {
        when (val state = uiState) {
            is ReaderUiState.Idle,
            is ReaderUiState.Loading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.reader_opening_title, document.title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusTextColor
                    )
                }
            }

            is ReaderUiState.PasswordRequired -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = stringResource(R.string.reader_locked_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = statusTextColor
                    )
                    Text(
                        text = stringResource(R.string.reader_locked_desc, state.document.title),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = statusMutedColor
                    )
                }

                PdfPasswordDialog(
                    docTitle = state.document.title,
                    isIncorrectPassword = state.isIncorrectPassword,
                    onSubmit = { enteredPassword ->
                        viewModel.submitPassword(enteredPassword)
                    },
                    onCancel = {
                        viewModel.closeDocument()
                        onClose()
                    }
                )
            }

            is ReaderUiState.Error -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = stringResource(R.string.reader_error_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = statusTextColor
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = statusMutedColor
                    )
                    Button(
                        onClick = {
                            viewModel.closeDocument()
                            onClose()
                        }
                    ) {
                        Text(stringResource(R.string.reader_back_home))
                    }
                }
            }

            is ReaderUiState.Ready -> key(state.document.docKey) {
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = state.initialScrollPage
                )
                val pagerState = rememberPagerState(
                    initialPage = state.initialScrollPage,
                    pageCount = { state.totalPages }
                )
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
                    val dim = viewModel.getPageDimension(currentPage)
                    activePageAspectRatio = dim.aspectRatio.coerceIn(0.35f, 3f)
                }

                LaunchedEffect(zoomScale) {
                    if (zoomScale <= 1.01f) {
                        panOffsetX = 0f
                        panOffsetY = 0f
                    }
                }

                val firstVisiblePage by remember {
                    derivedStateOf { listState.firstVisibleItemIndex }
                }
                LaunchedEffect(firstVisiblePage, scrollMode, syncedScrollMode) {
                    if (scrollMode == ReaderScrollMode.VERTICAL &&
                        syncedScrollMode == ReaderScrollMode.VERTICAL
                    ) {
                        viewModel.onPageVisible(firstVisiblePage)
                    }
                }

                LaunchedEffect(pagerState.currentPage, scrollMode, syncedScrollMode) {
                    if (scrollMode == ReaderScrollMode.HORIZONTAL &&
                        syncedScrollMode == ReaderScrollMode.HORIZONTAL
                    ) {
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

                val navigateToPageEvent by viewModel.navigateToPageEvent.collectAsStateWithLifecycle()
                LaunchedEffect(navigateToPageEvent) {
                    val targetPage = navigateToPageEvent ?: return@LaunchedEffect
                    jumpToPage(targetPage)
                    viewModel.consumeNavigateToPageEvent()
                }

                fun applyZoomAndPan(
                    targetScale: Float,
                    focalPoint: Offset,
                    panDelta: Offset
                ) {
                    val oldScale = latestZoomScale
                    val newScale = targetScale.coerceIn(
                        ReaderViewModel.MIN_ZOOM_SCALE,
                        ReaderViewModel.MAX_ZOOM_SCALE
                    )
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
                        if (abs(res.scrollDeltaPx) > 0.05f) {
                            listState.dispatchRawDelta(res.scrollDeltaPx)
                        }
                    } else {
                        val maxPageH = (vh - 48f).coerceAtLeast(240f)
                        val fitW = minOf((vw - 24f).coerceAtLeast(200f), maxPageH * activePageAspectRatio)
                        val fitH = fitW / activePageAspectRatio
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
                            contentHeightPx = fitH
                        )
                        panOffsetX = res.panX
                        panOffsetY = res.panY
                        viewModel.setZoomScale(newScale)
                    }
                }

                val latestApplyZoom by rememberUpdatedState(::applyZoomAndPan)

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .clipToBounds()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { viewModel.toggleControls() },
                                onDoubleTap = { tapOffset ->
                                    val target = if (latestZoomScale > 1.1f) {
                                        ReaderViewModel.MIN_ZOOM_SCALE
                                    } else {
                                        2f
                                    }
                                    latestApplyZoom(target, tapOffset, Offset.Zero)
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var pastTouchSlop = false
                                var totalPan = Offset.Zero
                                var isMultiTouch = false
                                val velocityTracker = VelocityTracker()

                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        if (pastTouchSlop && !isMultiTouch &&
                                            latestScrollMode == ReaderScrollMode.VERTICAL &&
                                            latestZoomScale > 1.02f
                                        ) {
                                            val vel = velocityTracker.calculateVelocity()
                                            if (abs(vel.y) > 80f) {
                                                scope.launch {
                                                    listState.animateScrollBy(-vel.y / latestZoomScale * 0.25f)
                                                }
                                            }
                                        }
                                        break
                                    }

                                    if (pressed.size >= 2) {
                                        isMultiTouch = true
                                        pastTouchSlop = true
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        if (zoomChange != 1f || panChange != Offset.Zero) {
                                            latestApplyZoom(
                                                (latestZoomScale * zoomChange).coerceIn(
                                                    ReaderViewModel.MIN_ZOOM_SCALE,
                                                    ReaderViewModel.MAX_ZOOM_SCALE
                                                ),
                                                centroid,
                                                panChange
                                            )
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (latestZoomScale > 1.02f) {
                                        val change = pressed.first()
                                        val panChange = event.calculatePan()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        if (!pastTouchSlop) {
                                            totalPan += panChange
                                            if (totalPan.getDistance() > touchSlop) {
                                                pastTouchSlop = true
                                                latestApplyZoom(latestZoomScale, change.position, totalPan)
                                                event.changes.forEach { it.consume() }
                                            }
                                        } else {
                                            if (panChange != Offset.Zero) {
                                                latestApplyZoom(latestZoomScale, change.position, panChange)
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            }
                        }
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
                            contentPadding = PaddingValues(
                                top = 16.dp,
                                bottom = 148.dp + extraBottomPadDp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            items(
                                count = state.totalPages,
                                key = { pageIdx -> "${state.document.docKey}_$pageIdx" }
                            ) { pageIdx ->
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
                        val maxPageWidthDp = (containerMaxWidth - 12.dp).coerceAtLeast(160.dp)
                        val maxPageHeightDp = (containerMaxHeight - 24.dp).coerceAtLeast(180.dp)
                        HorizontalPager(
                            state = pagerState,
                            key = { pageIdx -> "${state.document.docKey}_$pageIdx" },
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
                                    maxWidthDp = maxPageWidthDp,
                                    maxHeightDp = maxPageHeightDp,
                                    targetRenderWidthPx = targetRenderWidthPx,
                                    readerColorTheme = readerColorTheme,
                                    autoCropMargins = autoCropMargins,
                                    viewModel = viewModel,
                                    isCurrentPage = pageIdx == currentPage,
                                    onAspectRatioResolved = { ratio ->
                                        activePageAspectRatio = ratio
                                    }
                                )
                            }
                        }
                    }
                }

                // Top Overlay Bar (or In-PDF Search Bar)
                AnimatedVisibility(
                    visible = isSearchMode,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    ReaderSearchBar(
                        query = searchQuery,
                        searchState = searchState,
                        onQueryChange = viewModel::updateSearchDraft,
                        onSubmitSearch = viewModel::searchInDocument,
                        onPreviousMatch = viewModel::previousSearchMatch,
                        onNextMatch = viewModel::nextSearchMatch,
                        onSelectMatch = viewModel::selectSearchMatch,
                        onCloseSearch = {
                            isSearchMode = false
                            viewModel.clearDocumentSearch()
                        }
                    )
                }

                AnimatedVisibility(
                    visible = controlsVisible && !isSearchMode,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    val isBookmarked = bookmarkedPages.contains(currentPage)
                    val currentNote = bookmarkedNotes[currentPage].orEmpty()
                    ReaderTopBar(
                        documentTitle = state.document.title,
                        currentPage = currentPage,
                        totalPages = state.totalPages,
                        isBookmarked = isBookmarked,
                        hasBookmarkNote = currentNote.isNotBlank(),
                        keepScreenOn = keepScreenOn,
                        orientationLocked = orientationLocked,
                        autoCropMargins = autoCropMargins,
                        hasCustomBrightness = readerBrightness >= 0f,
                        onBack = {
                            viewModel.closeDocument()
                            onClose()
                        },
                        onOpenSearch = { isSearchMode = true },
                        onOpenJumpDialog = { showJumpDialog = true },
                        onOpenBookmarkNoteDialog = { showBookmarkNoteDialog = true },
                        onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
                        onToggleOrientationLock = viewModel::toggleOrientationLock,
                        onToggleAutoCropMargins = viewModel::toggleAutoCropMargins,
                        onOpenBrightnessDialog = { showBrightnessDialog = true },
                        onPrintDocument = {
                            val printRes = PdfPrintHelper.printDocument(
                                activity = activity,
                                documentTitle = state.document.title,
                                source = viewModel.getActivePrintSource()
                            )
                            if (printRes is PdfPrintLaunchResult.Error) {
                                viewModel.reportFeedback(printRes.message)
                            }
                        },
                        onShareDocument = viewModel::shareCurrentDocument,
                        onShowDocumentInfo = { showDocumentInfoDialog = true }
                    )
                }

                // Floating Thumb-Friendly Bottom Bar
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    val viewportCenter = Offset(viewportWidthPxState / 2f, viewportHeightPxState / 2f)
                    ReaderBottomThumbBar(
                        currentPage = currentPage,
                        totalPages = state.totalPages,
                        zoomScale = zoomScale,
                        minZoom = ReaderViewModel.MIN_ZOOM_SCALE,
                        maxZoom = ReaderViewModel.MAX_ZOOM_SCALE,
                        readerColorTheme = readerColorTheme,
                        scrollMode = scrollMode,
                        onScrubToPage = { target -> jumpToPage(target) },
                        onZoomOut = {
                            applyZoomAndPan(
                                targetScale = zoomScale - ReaderViewModel.ZOOM_STEP,
                                focalPoint = viewportCenter,
                                panDelta = Offset.Zero
                            )
                        },
                        onResetZoom = {
                            applyZoomAndPan(
                                targetScale = ReaderViewModel.MIN_ZOOM_SCALE,
                                focalPoint = viewportCenter,
                                panDelta = Offset.Zero
                            )
                        },
                        onZoomIn = {
                            applyZoomAndPan(
                                targetScale = zoomScale + ReaderViewModel.ZOOM_STEP,
                                focalPoint = viewportCenter,
                                panDelta = Offset.Zero
                            )
                        },
                        onSelectColorTheme = viewModel::setReaderColorTheme,
                        onToggleScrollMode = viewModel::toggleScrollMode
                    )
                }

                if (showJumpDialog) {
                    JumpToPageDialog(
                        currentPageOneBased = currentPage + 1,
                        totalPages = state.totalPages,
                        onDismiss = { showJumpDialog = false },
                        onJump = { targetZeroBased ->
                            showJumpDialog = false
                            jumpToPage(targetZeroBased)
                        }
                    )
                }

                if (showBrightnessDialog) {
                    ReaderBrightnessDialog(
                        currentBrightness = readerBrightness,
                        onBrightnessChange = viewModel::setReaderBrightness,
                        onResetToSystem = viewModel::resetReaderBrightness,
                        onDismiss = { showBrightnessDialog = false }
                    )
                }

                if (showBookmarkNoteDialog) {
                    val isExisting = bookmarkedPages.contains(currentPage)
                    BookmarkNoteDialog(
                        docTitle = state.document.title,
                        pageOneBased = currentPage + 1,
                        totalPages = state.totalPages,
                        initialNote = bookmarkedNotes[currentPage].orEmpty(),
                        isExistingBookmark = isExisting,
                        onDismiss = { showBookmarkNoteDialog = false },
                        onSave = { note ->
                            showBookmarkNoteDialog = false
                            viewModel.saveBookmarkWithNote(currentPage, note)
                        },
                        onDeleteBookmark = {
                            showBookmarkNoteDialog = false
                            viewModel.removeBookmark(currentPage)
                        }
                    )
                }

                if (showDocumentInfoDialog) {
                    PdfDetailInfoDialog(
                        document = state.document.copy(
                            pageCount = maxOf(state.document.pageCount, state.totalPages)
                        ),
                        historyEntry = null,
                        onDismiss = { showDocumentInfoDialog = false }
                    )
                }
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
private fun PdfPageItem(
    pageIndex: Int,
    maxWidthDp: Dp,
    maxHeightDp: Dp?,
    targetRenderWidthPx: Int,
    readerColorTheme: ReaderColorTheme,
    autoCropMargins: Boolean,
    viewModel: ReaderViewModel,
    isCurrentPage: Boolean = false,
    onAspectRatioResolved: ((Float) -> Unit)? = null
) {
    var dimension by remember(pageIndex) { mutableStateOf(PdfPageDimension(595, 842)) }
    var bitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(pageIndex) { mutableStateOf(false) }
    var retryTrigger by remember(pageIndex) { mutableIntStateOf(0) }

    LaunchedEffect(pageIndex) {
        dimension = viewModel.getPageDimension(pageIndex)
    }

    LaunchedEffect(pageIndex, targetRenderWidthPx, autoCropMargins, retryTrigger) {
        renderFailed = false
        val rendered = viewModel.renderPage(pageIndex, targetRenderWidthPx, autoCropMargins)
        if (rendered != null) {
            bitmap = rendered
            renderFailed = false
        } else if (bitmap == null || bitmap?.isRecycled == true) {
            renderFailed = true
        }
    }

    val currentBitmap = bitmap
    val activeAspectRatio = if (currentBitmap != null && !currentBitmap.isRecycled && currentBitmap.height > 0) {
        (currentBitmap.width.toFloat() / currentBitmap.height.toFloat()).coerceIn(0.35f, 3f)
    } else {
        dimension.aspectRatio.coerceIn(0.35f, 3f)
    }

    LaunchedEffect(activeAspectRatio, isCurrentPage) {
        if (isCurrentPage) {
            onAspectRatioResolved?.invoke(activeAspectRatio)
        }
    }

    val (pageWidthDp, pageHeightDp) = if (maxHeightDp != null) {
        val candidateHeight = maxWidthDp / activeAspectRatio
        if (candidateHeight <= maxHeightDp) {
            maxWidthDp to candidateHeight
        } else {
            (maxHeightDp * activeAspectRatio).coerceAtMost(maxWidthDp) to maxHeightDp
        }
    } else {
        maxWidthDp to (maxWidthDp / activeAspectRatio)
    }

    val pageBg = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> Color.White
        ReaderColorTheme.SEPIA -> Color(0xFFFBF0D9)
        ReaderColorTheme.NIGHT -> Color(0xFF121212)
    }
    val activeColorFilter = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> null
        ReaderColorTheme.SEPIA -> PdfRenderEngine.SepiaModeColorFilter
        ReaderColorTheme.NIGHT -> PdfRenderEngine.NightModeColorFilter
    }
    val placeholderTextColor = when (readerColorTheme) {
        ReaderColorTheme.LIGHT -> Color(0xFF64748B)
        ReaderColorTheme.SEPIA -> Color(0xFF78350F)
        ReaderColorTheme.NIGHT -> Color(0xFF94A3B8)
    }

    Surface(
        modifier = Modifier
            .width(pageWidthDp)
            .height(pageHeightDp),
        color = pageBg,
        shadowElevation = 2.dp
    ) {
        if (currentBitmap != null && !currentBitmap.isRecycled) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.reader_page_cd, pageIndex + 1),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = activeColorFilter
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (renderFailed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.reader_page_load_failed, pageIndex + 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = placeholderTextColor
                        )
                        TextButton(onClick = { retryTrigger++ }) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.reader_page_loading, pageIndex + 1),
                        style = MaterialTheme.typography.bodySmall,
                        color = placeholderTextColor
                    )
                }
            }
        }
    }
}

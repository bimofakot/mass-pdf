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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.files.PdfDocumentItem
import com.example.pdf.PdfPageDimension
import com.example.pdf.PdfRenderEngine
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
    val nightMode by viewModel.nightMode.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val orientationLocked by viewModel.orientationLocked.collectAsStateWithLifecycle()
    val bookmarkedPages by viewModel.bookmarkedPages.collectAsStateWithLifecycle()
    val feedback by viewModel.readerFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showJumpDialog by remember { mutableStateOf(false) }

    BackHandler {
        viewModel.closeDocument()
        onClose()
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

    val canvasBackground = if (nightMode) Color(0xFF121212) else Color(0xFFE2E8F0)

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
                        text = "Membuka ${document.title}...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (nightMode) Color(0xFFE2E8F0) else Color(0xFF0F172A)
                    )
                }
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
                        text = "Dokumen Tidak Dapat Dibuka",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (nightMode) Color(0xFFE2E8F0) else Color(0xFF0F172A)
                    )
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = if (nightMode) Color(0xFF94A3B8) else Color(0xFF475569)
                    )
                    Button(
                        onClick = {
                            viewModel.closeDocument()
                            onClose()
                        }
                    ) {
                        Text("Kembali ke Beranda")
                    }
                }
            }

            is ReaderUiState.Ready -> {
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = state.initialScrollPage
                )
                val scope = rememberCoroutineScope()

                var zoomScale by remember { mutableFloatStateOf(1f) }
                var panOffsetX by remember { mutableFloatStateOf(0f) }

                val firstVisiblePage by remember {
                    derivedStateOf { listState.firstVisibleItemIndex }
                }
                LaunchedEffect(firstVisiblePage) {
                    viewModel.onPageVisible(firstVisiblePage)
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { viewModel.toggleControls() },
                                onDoubleTap = {
                                    if (zoomScale > 1.1f) {
                                        zoomScale = 1f
                                        panOffsetX = 0f
                                    } else {
                                        zoomScale = 2f
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                var gestureActive = true
                                while (gestureActive) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount == 0) {
                                        gestureActive = false
                                    } else if (pressedCount >= 2) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val nextScale = (zoomScale * zoomChange).coerceIn(1f, 3.5f)
                                        zoomScale = nextScale
                                        val maxPanX = (size.width * (nextScale - 1f)) / 2f
                                        panOffsetX = if (nextScale <= 1.01f) {
                                            0f
                                        } else {
                                            (panOffsetX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (zoomScale > 1.02f) {
                                        val panChange = event.calculatePan()
                                        // Only consume dominant horizontal pan so vertical scroll stays fluid
                                        if (abs(panChange.x) > abs(panChange.y) * 1.1f && abs(panChange.x) > 0.5f) {
                                            val maxPanX = (size.width * (zoomScale - 1f)) / 2f
                                            panOffsetX = (panOffsetX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    val density = LocalDensity.current
                    val viewportWidthPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(360)
                    val renderBucketScale = when {
                        zoomScale >= 2.2f -> 2.5f
                        zoomScale >= 1.4f -> 1.75f
                        else -> 1f
                    }
                    val targetRenderWidthPx = (viewportWidthPx * renderBucketScale)
                        .roundToInt()
                        .coerceIn(360, PdfRenderEngine.MAX_RENDER_WIDTH_PX)

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = panOffsetX
                            },
                        contentPadding = PaddingValues(
                            top = 12.dp,
                            bottom = 96.dp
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
                                baseWidthDp = maxWidth * zoomScale,
                                targetRenderWidthPx = targetRenderWidthPx,
                                nightMode = nightMode,
                                viewModel = viewModel
                            )
                        }
                    }
                }

                // Top Overlay Bar
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        tonalElevation = 4.dp,
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    viewModel.closeDocument()
                                    onClose()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Tutup pembaca PDF"
                                )
                            }

                            Text(
                                text = state.document.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { showJumpDialog = true }
                                    .testTag("page_indicator_pill")
                            ) {
                                Text(
                                    text = "Hal ${currentPage + 1} / ${state.totalPages}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }

                            val isBookmarked = bookmarkedPages.contains(currentPage)
                            IconButton(
                                onClick = { viewModel.toggleBookmarkCurrentPage() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reader_bookmark_button")
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) {
                                        Icons.Filled.Bookmark
                                    } else {
                                        Icons.Outlined.BookmarkBorder
                                    },
                                    contentDescription = if (isBookmarked) "Hapus bookmark" else "Tandai bookmark",
                                    tint = if (isBookmarked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }

                // Floating Thumb-Friendly Bottom Toolbar
                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        tonalElevation = 8.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.testTag("reader_bottom_toolbar")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ToolbarActionButton(
                                icon = if (nightMode) Icons.Filled.DarkMode else Icons.Outlined.DarkMode,
                                label = "Malam",
                                active = nightMode,
                                testTag = "btn_night_mode",
                                onClick = { viewModel.toggleNightMode() }
                            )
                            ToolbarActionButton(
                                icon = Icons.Outlined.FindInPage,
                                label = "Lompat",
                                active = false,
                                testTag = "btn_jump_page",
                                onClick = { showJumpDialog = true }
                            )
                            ToolbarActionButton(
                                icon = if (keepScreenOn) Icons.Filled.WbSunny else Icons.Outlined.WbSunny,
                                label = "Nyala",
                                active = keepScreenOn,
                                testTag = "btn_keep_screen_on",
                                onClick = { viewModel.toggleKeepScreenOn() }
                            )
                            ToolbarActionButton(
                                icon = if (orientationLocked) {
                                    Icons.Filled.ScreenLockRotation
                                } else {
                                    Icons.Outlined.ScreenRotation
                                },
                                label = "Rotasi",
                                active = orientationLocked,
                                testTag = "btn_lock_rotation",
                                onClick = { viewModel.toggleOrientationLock() }
                            )
                            ToolbarActionButton(
                                icon = Icons.Outlined.Share,
                                label = "Bagikan",
                                active = false,
                                testTag = "btn_share_pdf",
                                onClick = { viewModel.shareCurrentDocument() }
                            )
                        }
                    }
                }

                // Jump to Page Dialog
                if (showJumpDialog) {
                    JumpToPageDialog(
                        currentPageOneBased = currentPage + 1,
                        totalPages = state.totalPages,
                        onDismiss = { showJumpDialog = false },
                        onJump = { targetZeroBased ->
                            showJumpDialog = false
                            scope.launch {
                                listState.scrollToItem(targetZeroBased)
                            }
                        }
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp)
        )
    }
}

@Composable
private fun PdfPageItem(
    pageIndex: Int,
    baseWidthDp: androidx.compose.ui.unit.Dp,
    targetRenderWidthPx: Int,
    nightMode: Boolean,
    viewModel: ReaderViewModel
) {
    var dimension by remember(pageIndex) { mutableStateOf(PdfPageDimension(595, 842)) }
    var bitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(pageIndex) { mutableStateOf(false) }
    var retryTrigger by remember(pageIndex) { mutableIntStateOf(0) }

    LaunchedEffect(pageIndex) {
        dimension = viewModel.getPageDimension(pageIndex)
    }

    LaunchedEffect(pageIndex, targetRenderWidthPx, retryTrigger) {
        renderFailed = false
        val rendered = viewModel.renderPage(pageIndex, targetRenderWidthPx)
        if (rendered != null) {
            bitmap = rendered
            renderFailed = false
        } else if (bitmap == null || bitmap?.isRecycled == true) {
            renderFailed = true
        }
    }

    val pageHeightDp = baseWidthDp / dimension.aspectRatio.coerceIn(0.35f, 3f)
    val pageBg = if (nightMode) Color(0xFF121212) else Color.White

    Surface(
        modifier = Modifier
            .requiredWidth(baseWidthDp)
            .height(pageHeightDp)
            .padding(horizontal = 6.dp),
        color = pageBg,
        shadowElevation = 2.dp
    ) {
        val currentBitmap = bitmap
        if (currentBitmap != null && !currentBitmap.isRecycled) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = "Halaman ${pageIndex + 1}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillWidth,
                colorFilter = if (nightMode) PdfRenderEngine.NightModeColorFilter else null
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
                            text = "Gagal memuat halaman ${pageIndex + 1}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (nightMode) Color(0xFF94A3B8) else Color(0xFF64748B)
                        )
                        TextButton(onClick = { retryTrigger++ }) {
                            Text("Coba Lagi")
                        }
                    }
                } else {
                    Text(
                        text = "Memuat halaman ${pageIndex + 1}...",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (nightMode) Color(0xFF94A3B8) else Color(0xFF64748B)
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bgColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun JumpToPageDialog(
    currentPageOneBased: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit
) {
    var inputText by remember { mutableStateOf(currentPageOneBased.toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val parsed = inputText.trim().toIntOrNull()
        if (parsed == null || parsed !in 1..totalPages) {
            errorMsg = "Masukkan angka antara 1 sampai $totalPages"
        } else {
            onJump(parsed - 1)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lompat ke Halaman") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Total dokumen ini $totalPages halaman.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { value ->
                        inputText = value.filter { it.isDigit() }
                        errorMsg = null
                    },
                    label = { Text("Nomor halaman") },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jump_page_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { submit() },
                modifier = Modifier.testTag("confirm_jump_button")
            ) {
                Text("Buka")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

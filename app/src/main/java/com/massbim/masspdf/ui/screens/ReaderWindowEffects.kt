package com.massbim.masspdf.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.prefs.ReaderColorTheme
import com.massbim.masspdf.data.prefs.ReaderScrollMode
import com.massbim.masspdf.pdf.PdfPrintHelper
import com.massbim.masspdf.pdf.PdfPrintLaunchResult
import com.massbim.masspdf.pdf.PdfSearchState
import com.massbim.masspdf.ui.components.BookmarkNoteDialog
import com.massbim.masspdf.ui.components.JumpToPageDialog
import com.massbim.masspdf.ui.components.PdfDetailInfoDialog
import com.massbim.masspdf.ui.components.ReaderBottomThumbBar
import com.massbim.masspdf.ui.components.ReaderBrightnessDialog
import com.massbim.masspdf.ui.components.ReaderSearchBar
import com.massbim.masspdf.ui.components.ReaderTopBar
import com.massbim.masspdf.ui.viewmodel.ReaderAction
import com.massbim.masspdf.ui.viewmodel.ReaderUiState
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel

@Composable
internal fun ReaderWindowEffects(
    activity: Activity?,
    keepScreenOn: Boolean,
    orientationLocked: Boolean,
    readerBrightness: Float
) {
    DisposableEffect(keepScreenOn, activity) {
        if (activity != null) {
            if (keepScreenOn) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            if (activity != null && !activity.isChangingConfigurations) {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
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
            if (activity != null && !activity.isChangingConfigurations) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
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
            if (activity != null && !activity.isChangingConfigurations) {
                val attrs = activity.window.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                activity.window.attributes = attrs
            }
        }
    }
}

@Composable
internal fun BoxScope.ReaderControlsOverlays(
    state: ReaderUiState.Ready,
    currentPage: Int,
    controlsVisible: Boolean,
    isSearchMode: Boolean,
    searchQuery: String,
    searchState: PdfSearchState,
    bookmarkedPages: Set<Int>,
    bookmarkedNotes: Map<Int, String>,
    keepScreenOn: Boolean,
    orientationLocked: Boolean,
    autoCropMargins: Boolean,
    readerBrightness: Float,
    zoomScale: Float,
    readerColorTheme: ReaderColorTheme,
    scrollMode: ReaderScrollMode,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    viewModel: ReaderViewModel,
    activity: Activity?,
    onSearchModeChange: (Boolean) -> Unit,
    onShowJumpDialog: () -> Unit,
    onShowBookmarkNoteDialog: () -> Unit,
    onShowBrightnessDialog: () -> Unit,
    onShowDocumentInfoDialog: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    onApplyZoomAndPan: (Float, Offset, Offset) -> Unit,
    onClose: () -> Unit
) {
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
            onPreviousMatch = { viewModel.onAction(ReaderAction.PreviousSearchMatch) },
            onNextMatch = { viewModel.onAction(ReaderAction.NextSearchMatch) },
            onSelectMatch = { viewModel.onAction(ReaderAction.SelectSearchMatch(it)) },
            onCloseSearch = {
                onSearchModeChange(false)
                viewModel.onAction(ReaderAction.ClearSearch)
            }
        )
    }

    AnimatedVisibility(
        visible = controlsVisible && !isSearchMode,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = Modifier.align(Alignment.TopCenter)
    ) {
        ReaderTopBar(
            documentTitle = state.document.title,
            currentPage = currentPage,
            totalPages = state.totalPages,
            isBookmarked = bookmarkedPages.contains(currentPage),
            hasBookmarkNote = bookmarkedNotes[currentPage].orEmpty().isNotBlank(),
            keepScreenOn = keepScreenOn,
            orientationLocked = orientationLocked,
            autoCropMargins = autoCropMargins,
            hasCustomBrightness = readerBrightness >= 0f,
            onBack = {
                viewModel.closeDocument()
                onClose()
            },
            onOpenSearch = { onSearchModeChange(true) },
            onOpenJumpDialog = onShowJumpDialog,
            onOpenBookmarkNoteDialog = onShowBookmarkNoteDialog,
            onToggleKeepScreenOn = { viewModel.onAction(ReaderAction.ToggleKeepScreenOn) },
            onToggleOrientationLock = { viewModel.onAction(ReaderAction.ToggleOrientationLock) },
            onToggleAutoCropMargins = { viewModel.onAction(ReaderAction.ToggleAutoCropMargins) },
            onOpenBrightnessDialog = onShowBrightnessDialog,
            onPrintDocument = {
                val printRes = PdfPrintHelper.printDocument(
                    activity = activity,
                    documentTitle = state.document.title,
                    source = viewModel.getActivePrintSource()
                )
                if (printRes is PdfPrintLaunchResult.Error) viewModel.reportFeedback(printRes.message)
            },
            onShareDocument = { viewModel.onAction(ReaderAction.ShareDocument) },
            onShowDocumentInfo = onShowDocumentInfoDialog
        )
    }

    AnimatedVisibility(
        visible = controlsVisible,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        val viewportCenter = Offset(viewportWidthPx / 2f, viewportHeightPx / 2f)
        ReaderBottomThumbBar(
            currentPage = currentPage,
            totalPages = state.totalPages,
            zoomScale = zoomScale,
            minZoom = ReaderViewModel.MIN_ZOOM_SCALE,
            maxZoom = ReaderViewModel.MAX_ZOOM_SCALE,
            readerColorTheme = readerColorTheme,
            scrollMode = scrollMode,
            onScrubToPage = onJumpToPage,
            onZoomOut = { onApplyZoomAndPan(zoomScale - ReaderViewModel.ZOOM_STEP, viewportCenter, Offset.Zero) },
            onResetZoom = { onApplyZoomAndPan(ReaderViewModel.MIN_ZOOM_SCALE, viewportCenter, Offset.Zero) },
            onZoomIn = { onApplyZoomAndPan(zoomScale + ReaderViewModel.ZOOM_STEP, viewportCenter, Offset.Zero) },
            onSelectColorTheme = { viewModel.onAction(ReaderAction.SetColorTheme(it)) },
            onToggleScrollMode = { viewModel.onAction(ReaderAction.ToggleScrollMode) }
        )
    }
}

@Composable
internal fun ReaderReadyDialogs(
    document: PdfDocumentItem,
    currentPage: Int,
    totalPages: Int,
    readerBrightness: Float,
    bookmarkedPages: Set<Int>,
    bookmarkedNotes: Map<Int, String>,
    showJumpDialog: Boolean,
    showBrightnessDialog: Boolean,
    showBookmarkNoteDialog: Boolean,
    showDocumentInfoDialog: Boolean,
    onDismissJump: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    onDismissBrightness: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onResetBrightness: () -> Unit,
    onDismissBookmarkNote: () -> Unit,
    onSaveBookmarkNote: (String) -> Unit,
    onDeleteBookmark: () -> Unit,
    onDismissDocumentInfo: () -> Unit
) {
    if (showJumpDialog) {
        JumpToPageDialog(
            currentPageOneBased = currentPage + 1,
            totalPages = totalPages,
            onDismiss = onDismissJump,
            onJump = onJumpToPage
        )
    }

    if (showBrightnessDialog) {
        ReaderBrightnessDialog(
            currentBrightness = readerBrightness,
            onBrightnessChange = onBrightnessChange,
            onResetToSystem = onResetBrightness,
            onDismiss = onDismissBrightness
        )
    }

    if (showBookmarkNoteDialog) {
        BookmarkNoteDialog(
            docTitle = document.title,
            pageOneBased = currentPage + 1,
            totalPages = totalPages,
            initialNote = bookmarkedNotes[currentPage].orEmpty(),
            isExistingBookmark = bookmarkedPages.contains(currentPage),
            onDismiss = onDismissBookmarkNote,
            onSave = onSaveBookmarkNote,
            onDeleteBookmark = onDeleteBookmark
        )
    }

    if (showDocumentInfoDialog) {
        PdfDetailInfoDialog(
            document = document.copy(pageCount = maxOf(document.pageCount, totalPages)),
            historyEntry = null,
            onDismiss = onDismissDocumentInfo
        )
    }
}

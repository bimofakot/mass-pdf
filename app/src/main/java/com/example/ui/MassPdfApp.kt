package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.formatFileSize
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.RecentScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ReaderViewModel

enum class HomeTab(
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    LIBRARY(R.string.tab_library, Icons.Filled.Folder, Icons.Outlined.Folder, "tab_library"),
    SEARCH(R.string.tab_search, Icons.Filled.Search, Icons.Outlined.Search, "tab_search"),
    BOOKMARKS(R.string.tab_bookmarks, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "tab_bookmarks")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MassPdfApp(
    mainViewModel: MainViewModel,
    readerViewModel: ReaderViewModel = viewModel()
) {
    val filteredPdfs by mainViewModel.filteredPdfs.collectAsStateWithLifecycle()
    val searchTabResults by mainViewModel.searchTabResults.collectAsStateWithLifecycle()
    val searchQuery by mainViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchQuickFilters by mainViewModel.searchQuickFilters.collectAsStateWithLifecycle()
    val recentSearchQueries by mainViewModel.recentSearchQueries.collectAsStateWithLifecycle()
    val sourceFilter by mainViewModel.sourceFilter.collectAsStateWithLifecycle()
    val sortOption by mainViewModel.sortOption.collectAsStateWithLifecycle()
    val libraryViewMode by mainViewModel.libraryViewMode.collectAsStateWithLifecycle()
    val isScanning by mainViewModel.isScanning.collectAsStateWithLifecycle()
    val defaultPdfStatus by mainViewModel.defaultPdfStatus.collectAsStateWithLifecycle()
    val readingHistory by mainViewModel.readingHistory.collectAsStateWithLifecycle()
    val bookmarks by mainViewModel.bookmarks.collectAsStateWithLifecycle()
    val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
    val cacheStats by mainViewModel.cacheStats.collectAsStateWithLifecycle()

    val historyByKey = remember(readingHistory) {
        readingHistory.associateBy { it.docKey }
    }

    val readerRequest by mainViewModel.readerLaunchRequest.collectAsStateWithLifecycle()
    val isImportingExternal by mainViewModel.isImportingExternal.collectAsStateWithLifecycle()
    val importingLabel by mainViewModel.importingLabel.collectAsStateWithLifecycle()

    val updateSheetInfo by mainViewModel.updateSheetInfo.collectAsStateWithLifecycle()
    val unknownSourcesGuide by mainViewModel.unknownSourcesGuideInfo.collectAsStateWithLifecycle()
    val isCheckingUpdate by mainViewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val isDownloadingUpdate by mainViewModel.isDownloadingUpdate.collectAsStateWithLifecycle()

    val snackbarMessage by mainViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val errorDialogMessage by mainViewModel.errorDialogMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(HomeTab.LIBRARY) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showRecentScreen by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.consumeSnackbar()
    }

    val activeReader = readerRequest
    if (activeReader != null) {
        ReaderScreen(
            document = activeReader.document,
            initialPage = activeReader.initialPage,
            viewModel = readerViewModel,
            onClose = { mainViewModel.closeReader() }
        )
    } else if (showSettings) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            SettingsScreen(
                themeMode = themeMode,
                defaultPdfStatus = defaultPdfStatus,
                cacheStats = cacheStats,
                isCheckingUpdate = isCheckingUpdate,
                isDownloadingUpdate = isDownloadingUpdate,
                onThemeModeChange = mainViewModel::setThemeMode,
                onSetDefaultPdf = mainViewModel::triggerSetAsDefaultPdf,
                onClearCache = mainViewModel::clearAllCache,
                onCheckUpdates = mainViewModel::checkUpdatesManually,
                onBack = { showSettings = false },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        }
    } else if (showRecentScreen) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            RecentScreen(
                history = readingHistory,
                thumbnailCache = mainViewModel.thumbnailCache,
                onOpenHistory = mainViewModel::openHistoryItem,
                onRemoveHistory = mainViewModel::removeHistoryItem,
                onClearAllHistory = mainViewModel::clearAllReadingHistory,
                onBack = { showRecentScreen = false },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            HomeTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                val tabLabel = stringResource(tab.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tabLabel
                                        )
                                    },
                                    label = { Text(tabLabel) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HomeTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                val tabLabel = stringResource(tab.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tabLabel
                                        )
                                    },
                                    label = { Text(tabLabel) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            NavigationRailItem(
                                selected = false,
                                onClick = { showSettings = true },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = stringResource(R.string.tab_settings)
                                    )
                                },
                                label = { Text(stringResource(R.string.rail_settings_label)) },
                                modifier = Modifier
                                    .padding(bottom = 12.dp)
                                    .testTag("rail_settings_button")
                            )
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        when (currentTab) {
                            HomeTab.LIBRARY -> {
                                LibraryScreen(
                                    items = filteredPdfs,
                                    recentHistory = readingHistory,
                                    historyByKey = historyByKey,
                                    sourceFilter = sourceFilter,
                                    sortOption = sortOption,
                                    viewMode = libraryViewMode,
                                    isScanning = isScanning,
                                    defaultPdfStatus = defaultPdfStatus,
                                    thumbnailCache = mainViewModel.thumbnailCache,
                                    onSourceFilterChange = mainViewModel::updateSourceFilter,
                                    onSortChange = mainViewModel::updateSortOption,
                                    onToggleViewMode = mainViewModel::toggleLibraryViewMode,
                                    onRefresh = { mainViewModel.refreshScannedPdfs(force = true) },
                                    onOpenDocument = { mainViewModel.openDocument(it) },
                                    onOpenHistory = mainViewModel::openHistoryItem,
                                    onSeeAllRecent = { showRecentScreen = true },
                                    onShareDocument = {
                                        mainViewModel.sharePdf(it.title, it.uriString, it.localPath)
                                    },
                                    onRenameDocument = { doc, newName ->
                                        mainViewModel.renameDocument(doc, newName)
                                    },
                                    onDeleteDocument = { doc ->
                                        mainViewModel.deleteDocumentPermanently(doc)
                                    },
                                    onSetDefaultPdf = mainViewModel::triggerSetAsDefaultPdf,
                                    onOpenSettings = { showSettings = true }
                                )
                            }

                            HomeTab.SEARCH -> {
                                SearchScreen(
                                    results = searchTabResults,
                                    historyByKey = historyByKey,
                                    searchQuery = searchQuery,
                                    activeQuickFilters = searchQuickFilters,
                                    recentSearches = recentSearchQueries,
                                    thumbnailCache = mainViewModel.thumbnailCache,
                                    onSearchChange = mainViewModel::updateSearchQuery,
                                    onToggleQuickFilter = mainViewModel::toggleSearchQuickFilter,
                                    onClearQuickFilters = mainViewModel::clearSearchFilters,
                                    onRecordSearchQuery = mainViewModel::recordSearchQuery,
                                    onRemoveSearchQuery = mainViewModel::removeSearchQuery,
                                    onClearSearchQueries = mainViewModel::clearSearchQueries,
                                    onOpenDocument = { mainViewModel.openDocument(it) },
                                    onShareDocument = {
                                        mainViewModel.sharePdf(it.title, it.uriString, it.localPath)
                                    },
                                    onRenameDocument = { doc, newName ->
                                        mainViewModel.renameDocument(doc, newName)
                                    },
                                    onDeleteDocument = { doc ->
                                        mainViewModel.deleteDocumentPermanently(doc)
                                    },
                                    onOpenSettings = { showSettings = true }
                                )
                            }

                            HomeTab.BOOKMARKS -> {
                                BookmarksScreen(
                                    bookmarks = bookmarks,
                                    onOpenBookmark = mainViewModel::openBookmarkItem,
                                    onUpdateBookmarkNote = mainViewModel::updateBookmarkNote,
                                    onRemoveBookmark = mainViewModel::removeBookmark,
                                    onOpenSettings = { showSettings = true }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Loading Overlay for external / http PDF import or APK update download
    if (isImportingExternal || isDownloadingUpdate) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = if (isDownloadingUpdate) {
                            stringResource(R.string.overlay_downloading_update)
                        } else {
                            importingLabel
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }

    // Friendly Error Dialog
    val errMsg = errorDialogMessage
    if (errMsg != null) {
        AlertDialog(
            onDismissRequest = mainViewModel::dismissErrorDialog,
            title = { Text(stringResource(R.string.dialog_doc_info_title)) },
            text = { Text(errMsg) },
            confirmButton = {
                Button(onClick = mainViewModel::dismissErrorDialog) {
                    Text(stringResource(R.string.action_understood))
                }
            }
        )
    }

    // Unknown Sources Beginner-Friendly Permission Dialog
    val unknownGuide = unknownSourcesGuide
    if (unknownGuide != null) {
        AlertDialog(
            onDismissRequest = mainViewModel::cancelUnknownSourcesGuide,
            title = { Text(stringResource(R.string.dialog_unknown_sources_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.dialog_unknown_sources_body,
                        unknownGuide.versionTag
                    )
                )
            },
            confirmButton = {
                Button(onClick = mainViewModel::confirmOpenUnknownSourcesSettings) {
                    Text(stringResource(R.string.dialog_unknown_sources_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = mainViewModel::cancelUnknownSourcesGuide) {
                    Text(stringResource(R.string.action_later))
                }
            }
        )
    }

    // GitHub Release Update ModalBottomSheet
    val updateInfo = updateSheetInfo
    if (updateInfo != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = mainViewModel::dismissUpdateSheet,
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.update_available_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (updateInfo.apkSizeBytes > 0L) {
                                stringResource(
                                    R.string.update_version_transition_with_size,
                                    BuildConfig.VERSION_NAME,
                                    updateInfo.versionTag,
                                    formatFileSize(updateInfo.apkSizeBytes)
                                )
                            } else {
                                stringResource(
                                    R.string.update_version_transition,
                                    BuildConfig.VERSION_NAME,
                                    updateInfo.versionTag
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.update_notes_heading),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = updateInfo.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = {
                        mainViewModel.beginUpdateInstallation(updateInfo)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("update_now_button")
                ) {
                    Text(
                        text = stringResource(R.string.update_now_button),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.update_security_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

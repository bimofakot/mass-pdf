package com.massbim.masspdf.ui

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.massbim.masspdf.R
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.files.PdfLibraryViewMode
import com.massbim.masspdf.data.files.PdfSortOption
import com.massbim.masspdf.data.files.PdfSourceFilter
import com.massbim.masspdf.data.files.SearchQuickFilter
import com.massbim.masspdf.data.local.BookmarkEntity
import com.massbim.masspdf.data.local.ReadingHistoryEntity
import com.massbim.masspdf.pdf.ThumbnailCacheManager
import com.massbim.masspdf.ui.navigation.HomeTab
import com.massbim.masspdf.ui.navigation.MassPdfRoute
import com.massbim.masspdf.ui.navigation.hasReaderRoute
import com.massbim.masspdf.ui.screens.AppBlockingLoadingOverlay
import com.massbim.masspdf.ui.screens.AppErrorAlertDialog
import com.massbim.masspdf.ui.screens.BookmarksScreen
import com.massbim.masspdf.ui.screens.ChangelogScreen
import com.massbim.masspdf.ui.screens.DeviceBrandGuidesScreen
import com.massbim.masspdf.ui.screens.LibraryScreen
import com.massbim.masspdf.ui.screens.ReaderScreen
import com.massbim.masspdf.ui.screens.RecentScreen
import com.massbim.masspdf.ui.screens.SearchScreen
import com.massbim.masspdf.ui.screens.SettingsScreen
import com.massbim.masspdf.ui.screens.UnknownSourcesPermissionDialog
import com.massbim.masspdf.ui.screens.UpdateAvailableBottomSheet
import com.massbim.masspdf.ui.viewmodel.MainAction
import com.massbim.masspdf.ui.viewmodel.MainViewModel
import com.massbim.masspdf.ui.viewmodel.ReaderViewModel

@Composable
fun MassPdfApp(mainViewModel: MainViewModel, readerViewModel: ReaderViewModel) {
    val navController = rememberNavController()
    val activity = LocalContext.current as? Activity
    val readerRequest by mainViewModel.readerLaunchRequest.collectAsStateWithLifecycle()
    val isImportingExternal by mainViewModel.isImportingExternal.collectAsStateWithLifecycle()
    val importingLabel by mainViewModel.importingLabel.collectAsStateWithLifecycle()
    val updateSheetInfo by mainViewModel.updateSheetInfo.collectAsStateWithLifecycle()
    val unknownSourcesGuide by mainViewModel.unknownSourcesGuideInfo.collectAsStateWithLifecycle()
    val isDownloadingUpdate by mainViewModel.isDownloadingUpdate.collectAsStateWithLifecycle()
    val snackbarMessage by mainViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val errorDialogMessage by mainViewModel.errorDialogMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(HomeTab.LIBRARY) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.consumeSnackbar()
    }

    DisposableEffect(navController, activity) {
        var wasOnReader = navController.currentBackStackEntry
            ?.destination
            ?.hasRoute<MassPdfRoute.Reader>() == true
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            val isReader = destination.hasRoute<MassPdfRoute.Reader>()
            val isConfigChange = activity?.isChangingConfigurations == true
            if (wasOnReader && !isReader && !isConfigChange) {
                readerViewModel.closeDocument()
                mainViewModel.closeReader()
            }
            wasOnReader = isReader
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
        }
    }

    LaunchedEffect(readerRequest) {
        val req = readerRequest ?: return@LaunchedEffect
        val currentEntry = navController.currentBackStackEntry
        if (!currentEntry.hasReaderRoute(req.document.docKey, req.initialPage)) {
            val isOnReader = currentEntry?.destination?.hasRoute<MassPdfRoute.Reader>() == true
            navController.navigate(MassPdfRoute.fromLaunchRequest(req)) {
                launchSingleTop = true
                if (isOnReader) {
                    popUpTo<MassPdfRoute.Reader> { inclusive = true }
                }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = MassPdfRoute.Home
    ) {
        composable<MassPdfRoute.Home> {
            HomeShellDestination(
                mainViewModel = mainViewModel,
                currentTab = currentTab,
                snackbarHostState = snackbarHostState,
                onSelectTab = { currentTab = it },
                onOpenSettings = { navController.navigate(MassPdfRoute.Settings) { launchSingleTop = true } },
                onSeeAllRecent = { navController.navigate(MassPdfRoute.Recent) { launchSingleTop = true } }
            )
        }

        composable<MassPdfRoute.Recent> {
            val readingHistory by mainViewModel.readingHistory.collectAsStateWithLifecycle()
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            ) { innerPadding ->
                RecentScreen(
                    history = readingHistory,
                    thumbnailCache = mainViewModel.thumbnailCache,
                    onOpenHistory = mainViewModel::openHistoryItem,
                    onRemoveHistory = { mainViewModel.onAction(MainAction.RemoveHistory(it)) },
                    onClearAllHistory = { mainViewModel.onAction(MainAction.ClearAllHistory) },
                    onBack = { navController.popBackStack() },
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                )
            }
        }

        composable<MassPdfRoute.Settings> {
            val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
            val defaultPdfStatus by mainViewModel.defaultPdfStatus.collectAsStateWithLifecycle()
            val cacheStats by mainViewModel.cacheStats.collectAsStateWithLifecycle()
            val isCheckingUpdate by mainViewModel.isCheckingUpdate.collectAsStateWithLifecycle()
            val isUpdating by mainViewModel.isDownloadingUpdate.collectAsStateWithLifecycle()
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
                    isDownloadingUpdate = isUpdating,
                    onThemeModeChange = { mainViewModel.onAction(MainAction.SetThemeMode(it)) },
                    onSetDefaultPdf = { mainViewModel.onAction(MainAction.TriggerSetAsDefaultPdf) },
                    onClearCache = { mainViewModel.onAction(MainAction.ClearAllCache) },
                    onCheckUpdates = { mainViewModel.onAction(MainAction.CheckUpdatesManually) },
                    onOpenBrandGuides = {
                        navController.navigate(MassPdfRoute.BrandGuides) { launchSingleTop = true }
                    },
                    onOpenChangelog = {
                        navController.navigate(MassPdfRoute.Changelog) { launchSingleTop = true }
                    },
                    onBack = { navController.popBackStack() },
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                )
            }
        }

        composable<MassPdfRoute.BrandGuides> {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                DeviceBrandGuidesScreen(
                    onBack = { navController.popBackStack() },
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                )
            }
        }

        composable<MassPdfRoute.Changelog> {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                ChangelogScreen(
                    onBack = { navController.popBackStack() },
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                )
            }
        }

        composable<MassPdfRoute.Reader> { entry ->
            val route = entry.toRoute<MassPdfRoute.Reader>()
            DisposableEffect(entry.id) {
                onDispose {
                    val isConfigChange = activity?.isChangingConfigurations == true
                    val stillOnReader = navController.currentBackStackEntry
                        ?.destination
                        ?.hasRoute<MassPdfRoute.Reader>() == true
                    if (!isConfigChange && !stillOnReader) {
                        readerViewModel.closeDocument()
                        mainViewModel.closeReader()
                    }
                }
            }
            ReaderScreen(
                document = route.toPdfDocumentItem(),
                initialPage = route.initialPage,
                viewModel = readerViewModel,
                onClose = { navController.popBackStack() }
            )
        }
    }

    if (isImportingExternal || isDownloadingUpdate) {
        AppBlockingLoadingOverlay(
            isDownloadingUpdate = isDownloadingUpdate,
            importingLabel = importingLabel
        )
    }

    errorDialogMessage?.let { errMsg ->
        AppErrorAlertDialog(
            message = errMsg,
            onDismiss = mainViewModel::dismissErrorDialog
        )
    }

    unknownSourcesGuide?.let { guide ->
        UnknownSourcesPermissionDialog(
            versionTag = guide.versionTag,
            onConfirm = { mainViewModel.onAction(MainAction.ConfirmOpenUnknownSourcesSettings) },
            onDismiss = { mainViewModel.onAction(MainAction.CancelUnknownSourcesGuide) }
        )
    }

    updateSheetInfo?.let { info ->
        UpdateAvailableBottomSheet(
            updateInfo = info,
            onDismiss = { mainViewModel.onAction(MainAction.DismissUpdateSheet) },
            onUpdateNow = { mainViewModel.onAction(MainAction.BeginUpdateInstallation(it)) }
        )
    }
}

@Composable
private fun HomeShellDestination(
    mainViewModel: MainViewModel,
    currentTab: HomeTab,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (HomeTab) -> Unit,
    onOpenSettings: () -> Unit,
    onSeeAllRecent: () -> Unit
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

    val historyByKey = remember(readingHistory) { readingHistory.associateBy { it.docKey } }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    HomeBottomNavigationBar(currentTab = currentTab, onSelectTab = onSelectTab)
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
                    HomeNavigationRail(
                        currentTab = currentTab,
                        onSelectTab = onSelectTab,
                        onOpenSettings = onOpenSettings
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    HomeTabContent(
                        currentTab = currentTab,
                        filteredPdfs = filteredPdfs,
                        searchTabResults = searchTabResults,
                        readingHistory = readingHistory,
                        historyByKey = historyByKey,
                        bookmarks = bookmarks,
                        searchQuery = searchQuery,
                        searchQuickFilters = searchQuickFilters,
                        recentSearchQueries = recentSearchQueries,
                        sourceFilter = sourceFilter,
                        sortOption = sortOption,
                        libraryViewMode = libraryViewMode,
                        isScanning = isScanning,
                        defaultPdfStatus = defaultPdfStatus,
                        thumbnailCache = mainViewModel.thumbnailCache,
                        mainViewModel = mainViewModel,
                        onSeeAllRecent = onSeeAllRecent,
                        onOpenSettings = onOpenSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeBottomNavigationBar(currentTab: HomeTab, onSelectTab: (HomeTab) -> Unit) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp
    ) {
        HomeTab.entries.forEach { tab ->
            val selected = currentTab == tab
            val tabLabel = stringResource(tab.labelRes)
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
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

@Composable
private fun HomeNavigationRail(currentTab: HomeTab, onSelectTab: (HomeTab) -> Unit, onOpenSettings: () -> Unit) {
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
                onClick = { onSelectTab(tab) },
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
            onClick = onOpenSettings,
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
}

@Composable
private fun HomeTabContent(
    currentTab: HomeTab,
    filteredPdfs: List<PdfDocumentItem>,
    searchTabResults: List<PdfDocumentItem>,
    readingHistory: List<ReadingHistoryEntity>,
    historyByKey: Map<String, ReadingHistoryEntity>,
    bookmarks: List<BookmarkEntity>,
    searchQuery: String,
    searchQuickFilters: Set<SearchQuickFilter>,
    recentSearchQueries: List<String>,
    sourceFilter: PdfSourceFilter,
    sortOption: PdfSortOption,
    libraryViewMode: PdfLibraryViewMode,
    isScanning: Boolean,
    defaultPdfStatus: com.massbim.masspdf.data.files.DefaultPdfStatus,
    thumbnailCache: ThumbnailCacheManager,
    mainViewModel: MainViewModel,
    onSeeAllRecent: () -> Unit,
    onOpenSettings: () -> Unit
) {
    when (currentTab) {
        HomeTab.LIBRARY -> LibraryScreen(
            items = filteredPdfs,
            recentHistory = readingHistory,
            historyByKey = historyByKey,
            sourceFilter = sourceFilter,
            sortOption = sortOption,
            viewMode = libraryViewMode,
            isScanning = isScanning,
            defaultPdfStatus = defaultPdfStatus,
            thumbnailCache = thumbnailCache,
            onSourceFilterChange = { mainViewModel.onAction(MainAction.SetSourceFilter(it)) },
            onSortChange = { mainViewModel.onAction(MainAction.SetSortOption(it)) },
            onToggleViewMode = { mainViewModel.onAction(MainAction.ToggleLibraryViewMode) },
            onRefresh = { mainViewModel.refreshScannedPdfs(force = true) },
            onOpenDocument = { mainViewModel.openDocument(it) },
            onOpenHistory = mainViewModel::openHistoryItem,
            onSeeAllRecent = onSeeAllRecent,
            onShareDocument = {
                mainViewModel.onAction(MainAction.SharePdf(it.title, it.uriString, it.localPath))
            },
            onRenameDocument = { doc, newName ->
                mainViewModel.onAction(MainAction.RenameDocument(doc, newName))
            },
            onDeleteDocument = { doc ->
                mainViewModel.onAction(MainAction.DeleteDocument(doc))
            },
            onSetDefaultPdf = { mainViewModel.onAction(MainAction.TriggerSetAsDefaultPdf) },
            onOpenSettings = onOpenSettings
        )

        HomeTab.SEARCH -> SearchScreen(
            results = searchTabResults,
            historyByKey = historyByKey,
            searchQuery = searchQuery,
            activeQuickFilters = searchQuickFilters,
            recentSearches = recentSearchQueries,
            thumbnailCache = thumbnailCache,
            onSearchChange = mainViewModel::updateSearchQuery,
            onToggleQuickFilter = { mainViewModel.onAction(MainAction.ToggleQuickFilter(it)) },
            onClearQuickFilters = { mainViewModel.onAction(MainAction.ClearQuickFilters) },
            onRecordSearchQuery = { mainViewModel.onAction(MainAction.RecordSearchQuery(it)) },
            onRemoveSearchQuery = { mainViewModel.onAction(MainAction.RemoveSearchQuery(it)) },
            onClearSearchQueries = { mainViewModel.onAction(MainAction.ClearSearchQueries) },
            onOpenDocument = { mainViewModel.openDocument(it) },
            onShareDocument = {
                mainViewModel.onAction(MainAction.SharePdf(it.title, it.uriString, it.localPath))
            },
            onRenameDocument = { doc, newName ->
                mainViewModel.onAction(MainAction.RenameDocument(doc, newName))
            },
            onDeleteDocument = { doc ->
                mainViewModel.onAction(MainAction.DeleteDocument(doc))
            },
            onOpenSettings = onOpenSettings
        )

        HomeTab.BOOKMARKS -> BookmarksScreen(
            bookmarks = bookmarks,
            onOpenBookmark = mainViewModel::openBookmarkItem,
            onUpdateBookmarkNote = { id, note ->
                mainViewModel.onAction(MainAction.UpdateBookmarkNote(id, note))
            },
            onRemoveBookmark = { mainViewModel.onAction(MainAction.RemoveBookmark(it)) },
            onOpenSettings = onOpenSettings
        )
    }
}

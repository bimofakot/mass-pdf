package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.formatFileSize
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.RecentScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ReaderViewModel
import com.example.update.AvailableUpdateInfo

enum class HomeTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    ALL("Semua", Icons.Filled.Folder, Icons.Outlined.Folder, "tab_all"),
    RECENT("Terakhir", Icons.Filled.History, Icons.Outlined.History, "tab_recent"),
    BOOKMARKS("Bookmark", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "tab_bookmarks"),
    SETTINGS("Pengaturan", Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MassPdfApp(
    mainViewModel: MainViewModel,
    readerViewModel: ReaderViewModel = viewModel()
) {
    val context = LocalContext.current

    val filteredPdfs by mainViewModel.filteredPdfs.collectAsStateWithLifecycle()
    val searchQuery by mainViewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by mainViewModel.sortOption.collectAsStateWithLifecycle()
    val isScanning by mainViewModel.isScanning.collectAsStateWithLifecycle()
    val defaultPdfStatus by mainViewModel.defaultPdfStatus.collectAsStateWithLifecycle()
    val readingHistory by mainViewModel.readingHistory.collectAsStateWithLifecycle()
    val bookmarks by mainViewModel.bookmarks.collectAsStateWithLifecycle()
    val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
    val cacheStats by mainViewModel.cacheStats.collectAsStateWithLifecycle()

    val readerRequest by mainViewModel.readerLaunchRequest.collectAsStateWithLifecycle()
    val isImportingExternal by mainViewModel.isImportingExternal.collectAsStateWithLifecycle()
    val importingLabel by mainViewModel.importingLabel.collectAsStateWithLifecycle()

    val updateSheetInfo by mainViewModel.updateSheetInfo.collectAsStateWithLifecycle()
    val unknownSourcesGuide by mainViewModel.unknownSourcesGuideInfo.collectAsStateWithLifecycle()
    val isCheckingUpdate by mainViewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val isDownloadingUpdate by mainViewModel.isDownloadingUpdate.collectAsStateWithLifecycle()

    val snackbarMessage by mainViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val errorDialogMessage by mainViewModel.errorDialogMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(HomeTab.ALL) }
    val snackbarHostState = remember { SnackbarHostState() }

    // OpenDocument launcher for "Buka File" FAB
    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            mainViewModel.openPickedDocument(uri)
        }
    }

    // Notification permission launcher for Android 13+ before DownloadManager starts
    var pendingNotificationUpdate by remember { mutableStateOf<AvailableUpdateInfo?>(null) }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val info = pendingNotificationUpdate
        pendingNotificationUpdate = null
        if (info != null) {
            mainViewModel.beginUpdateInstallation(info)
        }
    }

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
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentTab == HomeTab.ALL) {
                    ExtendedFloatingActionButton(
                        onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null
                            )
                        },
                        text = { Text("Buka File") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_open_pdf")
                    )
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    HomeTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    HomeTab.ALL -> {
                        LibraryScreen(
                            items = filteredPdfs,
                            searchQuery = searchQuery,
                            sortOption = sortOption,
                            isScanning = isScanning,
                            defaultPdfStatus = defaultPdfStatus,
                            thumbnailCache = mainViewModel.thumbnailCache,
                            onSearchChange = mainViewModel::updateSearchQuery,
                            onSortChange = mainViewModel::updateSortOption,
                            onRefresh = mainViewModel::refreshScannedPdfs,
                            onOpenDocument = { mainViewModel.openDocument(it) },
                            onShareDocument = {
                                mainViewModel.sharePdf(it.title, it.uriString, it.localPath)
                            },
                            onSetDefaultPdf = mainViewModel::triggerSetAsDefaultPdf,
                            onPickFileFallback = {
                                openPdfLauncher.launch(arrayOf("application/pdf"))
                            }
                        )
                    }

                    HomeTab.RECENT -> {
                        RecentScreen(
                            history = readingHistory,
                            thumbnailCache = mainViewModel.thumbnailCache,
                            onOpenHistory = mainViewModel::openHistoryItem,
                            onRemoveHistory = mainViewModel::removeHistoryItem
                        )
                    }

                    HomeTab.BOOKMARKS -> {
                        BookmarksScreen(
                            bookmarks = bookmarks,
                            onOpenBookmark = mainViewModel::openBookmarkItem,
                            onRemoveBookmark = mainViewModel::removeBookmark
                        )
                    }

                    HomeTab.SETTINGS -> {
                        SettingsScreen(
                            themeMode = themeMode,
                            defaultPdfStatus = defaultPdfStatus,
                            cacheStats = cacheStats,
                            isCheckingUpdate = isCheckingUpdate,
                            isDownloadingUpdate = isDownloadingUpdate,
                            onThemeModeChange = mainViewModel::setThemeMode,
                            onSetDefaultPdf = mainViewModel::triggerSetAsDefaultPdf,
                            onClearCache = mainViewModel::clearAllCache,
                            onCheckUpdates = mainViewModel::checkUpdatesManually
                        )
                    }
                }
            }
        }
    }

    // Loading Overlay for external / http PDF import
    if (isImportingExternal) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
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
                        text = importingLabel,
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
            title = { Text("Info Dokumen") },
            text = { Text(errMsg) },
            confirmButton = {
                Button(onClick = mainViewModel::dismissErrorDialog) {
                    Text("Mengerti")
                }
            }
        )
    }

    // Unknown Sources Beginner-Friendly Permission Dialog
    val unknownGuide = unknownSourcesGuide
    if (unknownGuide != null) {
        AlertDialog(
            onDismissRequest = mainViewModel::cancelUnknownSourcesGuide,
            title = { Text("Izinkan Pemasangan Pembaruan") },
            text = {
                Text(
                    "Agar Mass PDF dapat memperbarui aplikasinya ke versi ${unknownGuide.versionTag}, aktifkan tombol 'Izinkan dari sumber ini' di halaman pengaturan berikut.\n\nSetelah aktif lalu Anda kembali ke sini, proses unduhan akan langsung berjalan otomatis."
                )
            },
            confirmButton = {
                Button(onClick = mainViewModel::confirmOpenUnknownSourcesSettings) {
                    Text("Buka Pengaturan")
                }
            },
            dismissButton = {
                TextButton(onClick = mainViewModel::cancelUnknownSourcesGuide) {
                    Text("Nanti Saja")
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
                            text = "Pembaruan Tersedia",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = buildString {
                                append("Versi ${updateInfo.versionTag}")
                                if (updateInfo.apkSizeBytes > 0L) {
                                    append(" • ${formatFileSize(updateInfo.apkSizeBytes)}")
                                }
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
                            text = "Apa yang baru:",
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
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            pendingNotificationUpdate = updateInfo
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            mainViewModel.beginUpdateInstallation(updateInfo)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("update_now_button")
                ) {
                    Text(
                        text = "Perbarui Sekarang",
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
                        text = "Pengguna Samsung: jika pemasangan ditolak, matikan sebentar opsi Pemblokir Otomatis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

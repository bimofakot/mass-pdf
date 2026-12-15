package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.files.DefaultPdfStatus
import com.example.data.files.PdfDocumentItem
import com.example.data.files.PdfLibraryViewMode
import com.example.data.files.PdfSortOption
import com.example.data.files.PdfSourceFilter
import com.example.data.files.StoragePermissionHelper
import com.example.data.local.ReadingHistoryEntity
import com.example.pdf.ThumbnailCacheManager
import com.example.ui.components.DefaultPdfHandlerCard
import com.example.ui.components.DeletePdfConfirmDialog
import com.example.ui.components.PdfDetailInfoDialog
import com.example.ui.components.PdfDocumentGridCard
import com.example.ui.components.PdfDocumentListCard
import com.example.ui.components.PdfGridShimmerCard
import com.example.ui.components.PdfListShimmerCard
import com.example.ui.components.RecentMiniCard
import com.example.ui.components.RenamePdfDialog
import com.example.ui.components.rememberShimmerBrush

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    items: List<PdfDocumentItem>,
    recentHistory: List<ReadingHistoryEntity>,
    historyByKey: Map<String, ReadingHistoryEntity>,
    sourceFilter: PdfSourceFilter,
    sortOption: PdfSortOption,
    viewMode: PdfLibraryViewMode,
    isScanning: Boolean,
    defaultPdfStatus: DefaultPdfStatus,
    thumbnailCache: ThumbnailCacheManager,
    onSourceFilterChange: (PdfSourceFilter) -> Unit,
    onSortChange: (PdfSortOption) -> Unit,
    onToggleViewMode: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDocument: (PdfDocumentItem) -> Unit,
    onOpenHistory: (ReadingHistoryEntity) -> Unit,
    onSeeAllRecent: () -> Unit,
    onShareDocument: (PdfDocumentItem) -> Unit,
    onRenameDocument: (PdfDocumentItem, String) -> Unit,
    onDeleteDocument: (PdfDocumentItem) -> Unit,
    onSetDefaultPdf: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAllFilesAccess by remember {
        mutableStateOf(StoragePermissionHelper.hasAllFilesAccess(context))
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PdfDocumentItem?>(null) }
    var infoTarget by remember { mutableStateOf<PdfDocumentItem?>(null) }
    var deleteTarget by remember { mutableStateOf<PdfDocumentItem?>(null) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()

    LaunchedEffect(isPullRefreshing, isScanning) {
        if (isPullRefreshing && !isScanning) {
            delay(350L)
            if (!isScanning) {
                isPullRefreshing = false
            }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = StoragePermissionHelper.hasAllFilesAccess(context)
                if (updated != hasAllFilesAccess) {
                    hasAllFilesAccess = updated
                    if (updated) onRefresh()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it } || StoragePermissionHelper.hasAllFilesAccess(context)
        hasAllFilesAccess = granted
        if (granted) onRefresh()
    }

    val shimmerBrush = rememberShimmerBrush()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.library_doc_count, items.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleViewMode,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_view_mode_button")
                    ) {
                        Icon(
                            imageVector = if (viewMode == PdfLibraryViewMode.LIST) {
                                Icons.Outlined.GridView
                            } else {
                                Icons.AutoMirrored.Outlined.ViewList
                            },
                            contentDescription = stringResource(
                                if (viewMode == PdfLibraryViewMode.LIST) {
                                    R.string.library_switch_to_grid_cd
                                } else {
                                    R.string.library_switch_to_list_cd
                                }
                            )
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { sortMenuExpanded = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sort_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Sort,
                                contentDescription = stringResource(R.string.library_sort_cd)
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            PdfSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(option.labelRes)) },
                                    trailingIcon = {
                                        if (sortOption == option) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    },
                                    onClick = {
                                        sortMenuExpanded = false
                                        onSortChange(option)
                                    },
                                    modifier = Modifier.testTag("sort_option_${option.name.lowercase()}")
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_library_button")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.library_refresh_cd)
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("header_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.open_settings_cd)
                        )
                    }
                }
            }

            // Source Filter Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PdfSourceFilter.entries) { filter ->
                    FilterChip(
                        selected = sourceFilter == filter,
                        onClick = { onSourceFilterChange(filter) },
                        label = { Text(stringResource(filter.labelRes)) },
                        modifier = Modifier.testTag("source_filter_${filter.name.lowercase()}")
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isPullRefreshing,
                onRefresh = {
                    isPullRefreshing = true
                    onRefresh()
                },
                state = pullToRefreshState,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyVerticalGrid(
                    columns = if (viewMode == PdfLibraryViewMode.GRID) {
                        GridCells.Adaptive(minSize = 148.dp)
                    } else {
                        GridCells.Fixed(1)
                    },
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Compact Default PDF Banner
                    if (defaultPdfStatus !is DefaultPdfStatus.IsDefault) {
                        item(
                            key = "default_pdf_banner",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            DefaultPdfHandlerCard(
                                status = defaultPdfStatus,
                                compactBanner = true,
                                onActionClick = onSetDefaultPdf,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }

                    // All-files access permission card for Android 8.0-16
                    if (!hasAllFilesAccess) {
                        item(
                            key = "all_files_storage_permission",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ),
                                modifier = Modifier.testTag("all_files_permission_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.all_files_card_title),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = stringResource(R.string.all_files_card_body),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Button(
                                        onClick = {
                                            if (StoragePermissionHelper.isAndroid11OrAbove()) {
                                                StoragePermissionHelper.openAllFilesAccessSettings(context)
                                            } else {
                                                legacyStorageLauncher.launch(
                                                    StoragePermissionHelper.legacyPermissions()
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("grant_all_files_button")
                                    ) {
                                        Text(
                                            stringResource(
                                                if (StoragePermissionHelper.isAndroid11OrAbove()) {
                                                    R.string.all_files_card_btn_android11
                                                } else {
                                                    R.string.all_files_card_btn_legacy
                                                }
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Compact "Terakhir Dibaca" Carousel (max 15 items)
                    if (recentHistory.isNotEmpty()) {
                        item(
                            key = "recent_carousel_section",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp, bottom = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.recent_section_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(
                                        onClick = onSeeAllRecent,
                                        modifier = Modifier.testTag("see_all_recent_button")
                                    ) {
                                        Text(stringResource(R.string.recent_see_all))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(
                                        items = recentHistory.take(15),
                                        key = { "mini_${it.docKey}" }
                                    ) { entry ->
                                        RecentMiniCard(
                                            entry = entry,
                                            thumbnailCache = thumbnailCache,
                                            onClick = { onOpenHistory(entry) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section header for main PDF list
                    if (items.isNotEmpty() || isScanning) {
                        item(
                            key = "library_section_header",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (sourceFilter == PdfSourceFilter.ALL) {
                                        stringResource(R.string.library_all_docs_heading)
                                    } else {
                                        stringResource(
                                            R.string.library_filtered_docs_heading,
                                            stringResource(sourceFilter.labelRes)
                                        )
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = stringResource(sortOption.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isScanning && items.isEmpty()) {
                        items(6, key = { "shimmer_$it" }) {
                            if (viewMode == PdfLibraryViewMode.GRID) {
                                PdfGridShimmerCard(brush = shimmerBrush)
                            } else {
                                PdfListShimmerCard(brush = shimmerBrush)
                            }
                        }
                    } else if (items.isEmpty()) {
                        item(
                            key = "empty_library_state",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            EmptyLibraryState(
                                sourceFilter = sourceFilter,
                                onResetFilter = { onSourceFilterChange(PdfSourceFilter.ALL) }
                            )
                        }
                    } else {
                        items(items, key = { it.docKey }) { item ->
                            val historyEntry = historyByKey[item.docKey]
                            if (viewMode == PdfLibraryViewMode.GRID) {
                                PdfDocumentGridCard(
                                    item = item,
                                    thumbnailCache = thumbnailCache,
                                    onClick = { onOpenDocument(item) },
                                    onShareClick = { onShareDocument(item) },
                                    onRenameClick = { renameTarget = item },
                                    onShowInfoClick = { infoTarget = item },
                                    onDeleteClick = { deleteTarget = item },
                                    readingHistory = historyEntry
                                )
                            } else {
                                PdfDocumentListCard(
                                    item = item,
                                    thumbnailCache = thumbnailCache,
                                    onClick = { onOpenDocument(item) },
                                    onShareClick = { onShareDocument(item) },
                                    onRenameClick = { renameTarget = item },
                                    onShowInfoClick = { infoTarget = item },
                                    onDeleteClick = { deleteTarget = item },
                                    readingHistory = historyEntry
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { doc ->
        RenamePdfDialog(
            document = doc,
            onDismiss = { renameTarget = null },
            onConfirmRename = { newName ->
                renameTarget = null
                onRenameDocument(doc, newName)
            }
        )
    }

    infoTarget?.let { doc ->
        PdfDetailInfoDialog(
            document = doc,
            historyEntry = historyByKey[doc.docKey],
            onDismiss = { infoTarget = null }
        )
    }

    deleteTarget?.let { doc ->
        DeletePdfConfirmDialog(
            document = doc,
            onDismiss = { deleteTarget = null },
            onConfirmDelete = {
                deleteTarget = null
                onDeleteDocument(doc)
            }
        )
    }
}

@Composable
private fun EmptyLibraryState(
    sourceFilter: PdfSourceFilter,
    onResetFilter: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_pdf_1797080671906),
            contentDescription = stringResource(R.string.empty_library_illustration_cd),
            modifier = Modifier
                .size(width = 210.dp, height = 158.dp)
                .clip(RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop
        )

        Text(
            text = if (sourceFilter == PdfSourceFilter.ALL) {
                stringResource(R.string.empty_library_title_all)
            } else {
                stringResource(
                    R.string.empty_library_title_filtered,
                    stringResource(sourceFilter.labelRes)
                )
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = if (sourceFilter == PdfSourceFilter.ALL) {
                stringResource(R.string.empty_library_body_all)
            } else {
                stringResource(R.string.empty_library_body_filtered)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (sourceFilter != PdfSourceFilter.ALL) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(onClick = onResetFilter) {
                Text(stringResource(R.string.empty_library_reset_filter))
            }
        }
    }
}

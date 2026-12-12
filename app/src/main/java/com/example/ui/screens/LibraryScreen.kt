package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.files.DefaultPdfStatus
import com.example.data.files.PdfDocumentItem
import com.example.data.files.PdfSortOption
import com.example.data.files.StoragePermissionHelper
import com.example.pdf.ThumbnailCacheManager
import com.example.ui.components.DefaultPdfHandlerCard
import com.example.ui.components.PdfThumbnailBox
import com.example.ui.components.formatDateShort
import com.example.ui.components.formatFileSize

@Composable
fun LibraryScreen(
    items: List<PdfDocumentItem>,
    searchQuery: String,
    sortOption: PdfSortOption,
    isScanning: Boolean,
    defaultPdfStatus: DefaultPdfStatus,
    thumbnailCache: ThumbnailCacheManager,
    onSearchChange: (String) -> Unit,
    onSortChange: (PdfSortOption) -> Unit,
    onRefresh: () -> Unit,
    onOpenDocument: (PdfDocumentItem) -> Unit,
    onShareDocument: (PdfDocumentItem) -> Unit,
    onSetDefaultPdf: () -> Unit,
    onPickFileFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAllFilesAccess by remember {
        mutableStateOf(StoragePermissionHelper.hasAllFilesAccess(context))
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

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Mass PDF",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${items.size} dokumen tersedia offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                            contentDescription = "Pindai ulang folder PDF"
                        )
                    }
                }
            }

            // Search Field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("search_pdf_input"),
                placeholder = { Text("Cari nama file PDF...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Hapus pencarian"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            // Sort Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PdfSortOption.entries) { option ->
                    FilterChip(
                        selected = sortOption == option,
                        onClick = { onSortChange(option) },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("sort_chip_${option.name.lowercase()}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact Default PDF Banner (auto-hides if Mass PDF is already default)
                if (defaultPdfStatus !is DefaultPdfStatus.IsDefault) {
                    item(key = "default_pdf_banner") {
                        AnimatedVisibility(visible = true) {
                            DefaultPdfHandlerCard(
                                status = defaultPdfStatus,
                                compactBanner = true,
                                onActionClick = onSetDefaultPdf,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }

                // All-files access permission card for Android 8.0-16
                if (!hasAllFilesAccess) {
                    item(key = "all_files_storage_permission") {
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
                                    text = "Izinkan Akses Semua File",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Agar Mass PDF bisa memindai otomatis seluruh file PDF di WhatsApp, Telegram, Unduhan, Dokumen, hingga kartu SD.",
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
                                        if (StoragePermissionHelper.isAndroid11OrAbove()) {
                                            "Buka Pengaturan Izin"
                                        } else {
                                            "Izinkan Pemindaian"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (items.isEmpty() && !isScanning) {
                    item(key = "empty_library_state") {
                        EmptyLibraryState(
                            hasSearchQuery = searchQuery.isNotBlank(),
                            onPickFile = onPickFileFallback
                        )
                    }
                } else {
                    items(items, key = { it.docKey }) { item ->
                        PdfDocumentListCard(
                            item = item,
                            thumbnailCache = thumbnailCache,
                            onClick = { onOpenDocument(item) },
                            onShareClick = { onShareDocument(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfDocumentListCard(
    item: PdfDocumentItem,
    thumbnailCache: ThumbnailCacheManager,
    onClick: () -> Unit,
    onShareClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("pdf_item_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PdfThumbnailBox(
                docKey = item.docKey,
                uriString = item.uriString,
                localPath = item.localPath,
                thumbnailCache = thumbnailCache
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = item.folderLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            if (item.pageCount > 0) {
                                append("${item.pageCount} hal • ")
                            }
                            append(formatFileSize(item.sizeBytes))
                            val date = formatDateShort(item.lastModifiedMs)
                            if (date.isNotEmpty()) {
                                append(" • ")
                                append(date)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onShareClick,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = "Bagikan ${item.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    hasSearchQuery: Boolean,
    onPickFile: () -> Unit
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
            contentDescription = "Ilustrasi belum ada file PDF",
            modifier = Modifier
                .size(width = 210.dp, height = 158.dp)
                .clip(RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop
        )

        Text(
            text = if (hasSearchQuery) {
                "File PDF tidak ditemukan"
            } else {
                "Belum ada PDF di Unduhan atau Dokumen"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = if (hasSearchQuery) {
                "Coba kata kunci lain atau ketuk tombol Buka File di pojok kanan bawah."
            } else {
                "Anda bisa langsung membuka file PDF dari penyimpanan ponsel, kartu SD, atau WhatsApp."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (!hasSearchQuery) {
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onPickFile) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pilih File PDF")
            }
        }
    }
}

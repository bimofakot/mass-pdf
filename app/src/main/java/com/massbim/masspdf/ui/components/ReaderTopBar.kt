package com.massbim.masspdf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.massbim.masspdf.R

@Composable
fun ReaderTopBar(
    documentTitle: String,
    currentPage: Int,
    totalPages: Int,
    isBookmarked: Boolean,
    hasBookmarkNote: Boolean,
    keepScreenOn: Boolean,
    orientationLocked: Boolean,
    autoCropMargins: Boolean,
    hasCustomBrightness: Boolean,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenJumpDialog: () -> Unit,
    onOpenBookmarkNoteDialog: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    onToggleAutoCropMargins: () -> Unit,
    onOpenBrightnessDialog: () -> Unit,
    onPrintDocument: () -> Unit,
    onShareDocument: () -> Unit,
    onShowDocumentInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        tonalElevation = 4.dp,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("reader_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.reader_close_cd)
                )
            }

            Text(
                text = documentTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .testTag("reader_document_title")
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenJumpDialog)
                    .testTag("page_indicator_pill")
            ) {
                Text(
                    text = stringResource(R.string.page_progress_spaced, currentPage + 1, totalPages),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("reader_search_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.reader_search_in_pdf_cd)
                )
            }

            BookmarkBarButton(
                isBookmarked = isBookmarked,
                hasBookmarkNote = hasBookmarkNote,
                onClick = onOpenBookmarkNoteDialog
            )

            Box {
                IconButton(
                    onClick = { overflowExpanded = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reader_overflow_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.reader_overflow_cd)
                    )
                }

                ReaderOverflowDropdown(
                    expanded = overflowExpanded,
                    onDismiss = { overflowExpanded = false },
                    keepScreenOn = keepScreenOn,
                    orientationLocked = orientationLocked,
                    autoCropMargins = autoCropMargins,
                    hasCustomBrightness = hasCustomBrightness,
                    onOpenSearch = onOpenSearch,
                    onToggleKeepScreenOn = onToggleKeepScreenOn,
                    onToggleOrientationLock = onToggleOrientationLock,
                    onToggleAutoCropMargins = onToggleAutoCropMargins,
                    onOpenBrightnessDialog = onOpenBrightnessDialog,
                    onPrintDocument = onPrintDocument,
                    onShareDocument = onShareDocument,
                    onShowDocumentInfo = onShowDocumentInfo
                )
            }
        }
    }
}

@Composable
private fun BookmarkBarButton(isBookmarked: Boolean, hasBookmarkNote: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("reader_bookmark_button")
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = if (isBookmarked) {
                    Icons.Filled.Bookmark
                } else {
                    Icons.Outlined.BookmarkBorder
                },
                contentDescription = if (isBookmarked) {
                    stringResource(R.string.reader_bookmark_edit_cd)
                } else {
                    stringResource(R.string.reader_bookmark_add_cd)
                },
                tint = if (isBookmarked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            if (isBookmarked && hasBookmarkNote) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
            }
        }
    }
}

@Composable
private fun ReaderOverflowDropdown(
    expanded: Boolean,
    onDismiss: () -> Unit,
    keepScreenOn: Boolean,
    orientationLocked: Boolean,
    autoCropMargins: Boolean,
    hasCustomBrightness: Boolean,
    onOpenSearch: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    onToggleAutoCropMargins: () -> Unit,
    onOpenBrightnessDialog: () -> Unit,
    onPrintDocument: () -> Unit,
    onShareDocument: () -> Unit,
    onShowDocumentInfo: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.reader_menu_search_text)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            onClick = {
                onDismiss()
                onOpenSearch()
            },
            modifier = Modifier.testTag("menu_search_in_pdf")
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ReaderToggleMenuItem(
            label = stringResource(R.string.reader_menu_keep_screen_on),
            icon = if (keepScreenOn) Icons.Filled.WbSunny else Icons.Outlined.WbSunny,
            checked = keepScreenOn,
            checkedDescription = stringResource(R.string.state_active),
            onClick = {
                onDismiss()
                onToggleKeepScreenOn()
            },
            modifier = Modifier.testTag("menu_keep_screen_on")
        )
        ReaderToggleMenuItem(
            label = stringResource(R.string.reader_menu_lock_rotation),
            icon = if (orientationLocked) Icons.Filled.ScreenLockRotation else Icons.Outlined.ScreenRotation,
            checked = orientationLocked,
            checkedDescription = stringResource(R.string.state_active),
            onClick = {
                onDismiss()
                onToggleOrientationLock()
            },
            modifier = Modifier.testTag("menu_lock_rotation")
        )
        ReaderToggleMenuItem(
            label = stringResource(R.string.reader_menu_auto_crop),
            icon = Icons.Outlined.Crop,
            checked = autoCropMargins,
            checkedDescription = stringResource(R.string.state_active),
            onClick = {
                onDismiss()
                onToggleAutoCropMargins()
            },
            modifier = Modifier.testTag("menu_auto_crop")
        )
        ReaderToggleMenuItem(
            label = stringResource(R.string.reader_menu_brightness),
            icon = if (hasCustomBrightness) Icons.Filled.Brightness6 else Icons.Outlined.Brightness6,
            checked = hasCustomBrightness,
            checkedDescription = stringResource(R.string.state_custom),
            onClick = {
                onDismiss()
                onOpenBrightnessDialog()
            },
            modifier = Modifier.testTag("menu_reader_brightness")
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DropdownMenuItem(
            text = { Text(stringResource(R.string.reader_menu_print)) },
            leadingIcon = { Icon(Icons.Outlined.Print, contentDescription = null) },
            onClick = {
                onDismiss()
                onPrintDocument()
            },
            modifier = Modifier.testTag("menu_print_pdf")
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.share_pdf)) },
            leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
            onClick = {
                onDismiss()
                onShareDocument()
            },
            modifier = Modifier.testTag("menu_share_pdf")
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.dialog_doc_info_title)) },
            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            onClick = {
                onDismiss()
                onShowDocumentInfo()
            },
            modifier = Modifier.testTag("menu_doc_info")
        )
    }
}

@Composable
private fun ReaderToggleMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    checkedDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = if (checked) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = checkedDescription,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            null
        },
        onClick = onClick,
        modifier = modifier
    )
}

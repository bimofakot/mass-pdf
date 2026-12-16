package com.massbim.masspdf.ui.viewmodel

import android.content.Context
import android.net.Uri
import com.massbim.masspdf.data.files.IntentPdfImporter
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.files.PdfSortOption
import com.massbim.masspdf.data.files.PdfSourceFilter
import com.massbim.masspdf.data.files.SearchQuickFilter
import com.massbim.masspdf.data.local.BookmarkEntity
import com.massbim.masspdf.data.local.ReadingHistoryEntity
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private const val FIVE_MB_BYTES = 5L * 1024L * 1024L

internal object MainDocumentQuery {

    fun matchesSearchQuery(item: PdfDocumentItem, query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase(Locale.ROOT)
        return item.title.lowercase(Locale.ROOT).contains(q) ||
            item.folderLabel.lowercase(Locale.ROOT).contains(q) ||
            (item.localPath?.lowercase(Locale.ROOT)?.contains(q) == true)
    }

    fun matchesQuickFilter(item: PdfDocumentItem, filter: SearchQuickFilter, startOfTodayMs: Long): Boolean =
        when (filter) {
            SearchQuickFilter.WHATSAPP -> item.folderLabel.equals("WhatsApp", ignoreCase = true)
            SearchQuickFilter.TODAY -> item.lastModifiedMs >= startOfTodayMs
            SearchQuickFilter.LARGE_FILES -> item.sizeBytes >= FIVE_MB_BYTES
        }

    fun matchesSourceFilter(item: PdfDocumentItem, filter: PdfSourceFilter): Boolean = when (filter) {
        PdfSourceFilter.ALL -> true
        PdfSourceFilter.WHATSAPP -> item.folderLabel.equals("WhatsApp", ignoreCase = true)
        PdfSourceFilter.TELEGRAM -> item.folderLabel.equals("Telegram", ignoreCase = true)
        PdfSourceFilter.DOWNLOADS -> item.folderLabel.equals("Unduhan", ignoreCase = true)
        PdfSourceFilter.DOCUMENTS -> item.folderLabel.equals("Dokumen", ignoreCase = true)
        PdfSourceFilter.OTHER -> {
            !item.folderLabel.equals("WhatsApp", ignoreCase = true) &&
                !item.folderLabel.equals("Telegram", ignoreCase = true) &&
                !item.folderLabel.equals("Unduhan", ignoreCase = true) &&
                !item.folderLabel.equals("Dokumen", ignoreCase = true)
        }
    }

    fun sortDocuments(items: List<PdfDocumentItem>, sort: PdfSortOption): List<PdfDocumentItem> = when (sort) {
        PdfSortOption.NEWEST -> items.sortedByDescending { it.lastModifiedMs }
        PdfSortOption.NAME_ASC -> items.sortedBy { it.title.lowercase(Locale.ROOT) }
        PdfSortOption.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
    }

    fun startOfTodayTimestampMs(): Long {
        val zone = ZoneId.systemDefault()
        return LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun resolveMigratedPath(context: Context, localPath: String?): Pair<String?, String?> {
        if (localPath.isNullOrBlank()) return null to null
        val file = File(localPath)
        if (file.exists()) return file.absolutePath to Uri.fromFile(file).toString()

        val legacySegment = "/${IntentPdfImporter.LEGACY_IMPORTED_DIR_NAME}/"
        if (localPath.contains(legacySegment)) {
            val migrated = File(File(context.filesDir, IntentPdfImporter.SAVED_DIR_NAME), file.name)
            if (migrated.exists()) {
                return migrated.absolutePath to Uri.fromFile(migrated).toString()
            }
        }
        return localPath to null
    }

    fun documentFromHistory(context: Context, entry: ReadingHistoryEntity): PdfDocumentItem {
        val (resolvedPath, resolvedUri) = resolveMigratedPath(context, entry.localPath)
        return PdfDocumentItem(
            docKey = entry.docKey,
            title = entry.title,
            uriString = resolvedUri ?: entry.uriString,
            localPath = resolvedPath,
            sizeBytes = entry.fileSizeBytes,
            lastModifiedMs = entry.lastOpenedAt,
            folderLabel = entry.sourceLabel,
            pageCount = entry.totalPages
        )
    }

    fun documentFromBookmark(
        context: Context,
        bookmark: BookmarkEntity,
        matchedScanned: PdfDocumentItem?,
        matchedHistory: ReadingHistoryEntity?
    ): PdfDocumentItem {
        val (resolvedPath, resolvedUri) = resolveMigratedPath(
            context,
            matchedScanned?.localPath ?: matchedHistory?.localPath ?: bookmark.localPath
        )
        val fallbackUri = matchedScanned?.uriString ?: bookmark.uriString
        val fallbackModified = matchedHistory?.lastOpenedAt ?: bookmark.createdAt
        return PdfDocumentItem(
            docKey = bookmark.docKey,
            title = matchedScanned?.title ?: matchedHistory?.title ?: bookmark.docTitle,
            uriString = resolvedUri ?: fallbackUri,
            localPath = resolvedPath,
            sizeBytes = matchedScanned?.sizeBytes ?: matchedHistory?.fileSizeBytes ?: 0L,
            lastModifiedMs = matchedScanned?.lastModifiedMs ?: fallbackModified,
            folderLabel = matchedScanned?.folderLabel ?: matchedHistory?.sourceLabel ?: "Bookmark",
            pageCount = maxOf(
                bookmark.totalPages,
                matchedScanned?.pageCount ?: 0,
                matchedHistory?.totalPages ?: 0
            )
        )
    }

    fun applyRenameToDocumentList(
        list: List<PdfDocumentItem>,
        oldDocKey: String,
        newDocKey: String,
        newTitle: String,
        newUriString: String,
        newLocalPath: String?
    ): List<PdfDocumentItem> = list.map { current ->
        if (current.docKey == oldDocKey) {
            current.copy(
                docKey = newDocKey,
                title = newTitle,
                uriString = newUriString,
                localPath = newLocalPath
            )
        } else {
            current
        }
    }
}

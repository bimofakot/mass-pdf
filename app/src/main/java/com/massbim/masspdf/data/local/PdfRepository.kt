package com.massbim.masspdf.data.local

import android.os.Environment
import com.massbim.masspdf.data.files.PdfDocumentItem
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.Flow

class PdfRepository(private val dao: MassPdfDao) {
    val readingHistory: Flow<List<ReadingHistoryEntity>> = dao.getAllHistory()
    val allBookmarks: Flow<List<BookmarkEntity>> = dao.getAllBookmarks()
    val cachedPdfs: Flow<List<CachedPdfEntity>> = dao.getAllCachedPdfs()

    fun bookmarksForDocument(docKey: String): Flow<List<BookmarkEntity>> = dao.getBookmarksForDoc(docKey)

    suspend fun getHistoryByKey(docKey: String): ReadingHistoryEntity? = dao.getHistoryByKey(docKey)

    suspend fun getCachedPdfsOnce(): List<CachedPdfEntity> = dao.getAllCachedPdfsOnce()

    suspend fun syncScannedPdfs(
        scanned: List<PdfDocumentItem>,
        pruneExternallyDeleted: Boolean
    ): List<PdfDocumentItem> {
        val now = System.currentTimeMillis()
        val existingByKey = dao.getAllCachedPdfsOnce().associateBy { it.docKey }
        val entities = buildCachedEntities(scanned, existingByKey, now)

        if (entities.isNotEmpty()) {
            dao.upsertCachedPdfs(entities)
        }

        val scannedKeys = entities.map { it.docKey }.toSet()
        val scannedByPath = indexEntitiesByCanonicalPath(entities)

        reconcileReadingHistory(scannedKeys, scannedByPath)
        reconcileBookmarks(scannedKeys, scannedByPath)

        val staleKeys = existingByKey.keys.filter { it !in scannedKeys }
        if (staleKeys.isNotEmpty()) {
            staleKeys.chunked(200).forEach { chunk ->
                dao.deleteCachedPdfsByKeys(chunk)
            }
        }

        if (pruneExternallyDeleted) {
            pruneMissingFileEntries(scannedKeys)
        }

        return entities.map { it.toDocumentItem() }
    }

    private fun buildCachedEntities(
        scanned: List<PdfDocumentItem>,
        existingByKey: Map<String, CachedPdfEntity>,
        nowMs: Long
    ): List<CachedPdfEntity> = scanned.map { item ->
        val existing = existingByKey[item.docKey]
        val preservedPageCount = when {
            item.pageCount > 0 -> item.pageCount
            existing != null &&
                existing.pageCount > 0 &&
                existing.sizeBytes == item.sizeBytes &&
                existing.lastModifiedMs == item.lastModifiedMs -> existing.pageCount
            else -> -1
        }
        CachedPdfEntity(
            docKey = item.docKey,
            title = item.title,
            uriString = item.uriString,
            localPath = item.localPath,
            folderLabel = item.folderLabel,
            sizeBytes = item.sizeBytes,
            lastModifiedMs = item.lastModifiedMs,
            pageCount = preservedPageCount,
            lastIndexedAt = nowMs
        )
    }

    private fun indexEntitiesByCanonicalPath(entities: List<CachedPdfEntity>): Map<String, CachedPdfEntity> {
        return entities.mapNotNull { entity ->
            val raw = entity.localPath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            canonicalKey(raw) to entity
        }.toMap()
    }

    private suspend fun reconcileReadingHistory(scannedKeys: Set<String>, scannedByPath: Map<String, CachedPdfEntity>) {
        dao.getAllHistoryOnce().forEach { history ->
            val localPath = history.localPath
            if (history.docKey !in scannedKeys && !localPath.isNullOrBlank()) {
                val matched = scannedByPath[canonicalKey(localPath)]
                if (matched != null) {
                    val existingTarget = dao.getHistoryByKey(matched.docKey)
                    dao.deleteHistoryByKey(history.docKey)
                    val winner = if (existingTarget != null && existingTarget.lastOpenedAt >= history.lastOpenedAt) {
                        existingTarget
                    } else {
                        history.copy(
                            docKey = matched.docKey,
                            title = matched.title,
                            uriString = matched.uriString,
                            localPath = matched.localPath
                        )
                    }
                    dao.upsertHistory(winner)
                }
            }
        }
    }

    private suspend fun reconcileBookmarks(scannedKeys: Set<String>, scannedByPath: Map<String, CachedPdfEntity>) {
        val bookmarksByOldKey = dao.getAllBookmarksOnce()
            .filter { it.docKey !in scannedKeys && !it.localPath.isNullOrBlank() }
            .groupBy { it.docKey }

        bookmarksByOldKey.forEach { (oldDocKey, oldBookmarks) ->
            val samplePath = oldBookmarks.firstOrNull { !it.localPath.isNullOrBlank() }?.localPath
                ?: return@forEach
            val matched = scannedByPath[canonicalKey(samplePath)] ?: return@forEach
            migrateBookmarksToKey(
                oldDocKey = oldDocKey,
                oldBookmarks = oldBookmarks,
                newDocKey = matched.docKey,
                newTitle = matched.title,
                newUriString = matched.uriString,
                newLocalPath = matched.localPath
            )
        }
    }

    private suspend fun migrateBookmarksToKey(
        oldDocKey: String,
        oldBookmarks: List<BookmarkEntity>,
        newDocKey: String,
        newTitle: String,
        newUriString: String,
        newLocalPath: String?
    ) {
        var hasRemainingToMigrate = false
        oldBookmarks.forEach { oldBookmark ->
            val existingTarget = dao.getBookmark(newDocKey, oldBookmark.pageIndex)
            if (existingTarget != null) {
                if (existingTarget.note.isBlank() && oldBookmark.note.isNotBlank()) {
                    dao.updateBookmarkNoteById(existingTarget.id, oldBookmark.note)
                }
                dao.deleteBookmarkById(oldBookmark.id)
            } else {
                hasRemainingToMigrate = true
            }
        }
        if (hasRemainingToMigrate) {
            dao.updateBookmarksDocMetadata(
                oldDocKey = oldDocKey,
                newDocKey = newDocKey,
                newTitle = newTitle,
                newUriString = newUriString,
                newLocalPath = newLocalPath
            )
        }
    }

    private suspend fun pruneMissingFileEntries(scannedKeys: Set<String>) {
        dao.getAllHistoryOnce().forEach { history ->
            val path = history.localPath
            if (history.docKey !in scannedKeys && !path.isNullOrBlank() && isConfirmablyMissingOnMountedParent(path)) {
                dao.deleteHistoryByKey(history.docKey)
            }
        }
        dao.getAllBookmarksOnce().forEach { bookmark ->
            val path = bookmark.localPath
            if (bookmark.docKey !in scannedKeys && !path.isNullOrBlank() && isConfirmablyMissingOnMountedParent(path)) {
                dao.deleteBookmarksByDocKey(bookmark.docKey)
            }
        }
    }

    private fun isConfirmablyMissingOnMountedParent(path: String): Boolean {
        val file = File(path)
        if (file.exists()) return false
        val parent = file.parentFile ?: return false
        if (!parent.exists() || !parent.isDirectory || !parent.canRead()) return false
        if (parent.listFiles() == null) return false
        val storageState = runCatching { Environment.getExternalStorageState(file) }.getOrNull()
        return storageState == null ||
            storageState == Environment.MEDIA_UNKNOWN ||
            storageState == Environment.MEDIA_MOUNTED ||
            storageState == Environment.MEDIA_MOUNTED_READ_ONLY
    }

    private fun canonicalKey(path: String): String = runCatching { File(path).canonicalPath.lowercase(Locale.ROOT) }
        .getOrDefault(path.lowercase(Locale.ROOT))

    suspend fun updateCachedPageCount(docKey: String, pageCount: Int) {
        if (pageCount > 0) {
            dao.updateCachedPdfPageCount(docKey, pageCount)
        }
    }

    suspend fun deleteDocumentEntries(docKey: String) {
        dao.deleteCachedPdfByKey(docKey)
        dao.deleteHistoryByKey(docKey)
        dao.deleteBookmarksByDocKey(docKey)
    }

    suspend fun renameDocumentEntries(
        oldDocKey: String,
        newDocKey: String,
        newTitle: String,
        newUriString: String,
        newLocalPath: String?
    ) {
        val existingCache = dao.getCachedPdfByKey(oldDocKey)
        if (existingCache != null) {
            if (oldDocKey != newDocKey) {
                dao.deleteCachedPdfByKey(oldDocKey)
            }
            dao.upsertCachedPdfs(
                listOf(
                    existingCache.copy(
                        docKey = newDocKey,
                        title = newTitle,
                        uriString = newUriString,
                        localPath = newLocalPath,
                        lastIndexedAt = System.currentTimeMillis()
                    )
                )
            )
        }

        val existingHistory = dao.getHistoryByKey(oldDocKey)
        if (existingHistory != null) {
            if (oldDocKey != newDocKey) {
                dao.deleteHistoryByKey(oldDocKey)
            }
            dao.upsertHistory(
                existingHistory.copy(
                    docKey = newDocKey,
                    title = newTitle,
                    uriString = newUriString,
                    localPath = newLocalPath
                )
            )
        }

        if (oldDocKey != newDocKey) {
            migrateBookmarksToKey(
                oldDocKey = oldDocKey,
                oldBookmarks = dao.getBookmarksForDocOnce(oldDocKey),
                newDocKey = newDocKey,
                newTitle = newTitle,
                newUriString = newUriString,
                newLocalPath = newLocalPath
            )
        }
        dao.updateBookmarksDocMetadata(
            oldDocKey = newDocKey,
            newDocKey = newDocKey,
            newTitle = newTitle,
            newUriString = newUriString,
            newLocalPath = newLocalPath
        )
    }

    suspend fun saveReadingProgress(
        docKey: String,
        title: String,
        uriString: String,
        localPath: String?,
        lastPage: Int,
        totalPages: Int,
        fileSizeBytes: Long,
        sourceLabel: String
    ) {
        dao.upsertHistory(
            ReadingHistoryEntity(
                docKey = docKey,
                title = title,
                uriString = uriString,
                localPath = localPath,
                lastPage = lastPage,
                totalPages = totalPages,
                fileSizeBytes = fileSizeBytes,
                sourceLabel = sourceLabel,
                lastOpenedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeHistory(docKey: String) {
        dao.deleteHistoryByKey(docKey)
    }

    suspend fun clearAllHistory() {
        dao.clearAllHistory()
    }

    suspend fun getBookmark(docKey: String, pageIndex: Int): BookmarkEntity? = dao.getBookmark(docKey, pageIndex)

    suspend fun toggleBookmark(
        docKey: String,
        docTitle: String,
        uriString: String,
        localPath: String?,
        pageIndex: Int,
        totalPages: Int,
        note: String = ""
    ): Boolean {
        val existing = dao.getBookmark(docKey, pageIndex)
        return if (existing != null) {
            dao.deleteBookmark(docKey, pageIndex)
            false
        } else {
            dao.insertBookmark(
                BookmarkEntity(
                    docKey = docKey,
                    docTitle = docTitle,
                    uriString = uriString,
                    localPath = localPath,
                    pageIndex = pageIndex,
                    totalPages = totalPages,
                    note = note.trim(),
                    createdAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun upsertBookmarkWithNote(
        docKey: String,
        docTitle: String,
        uriString: String,
        localPath: String?,
        pageIndex: Int,
        totalPages: Int,
        note: String
    ) {
        val cleanNote = note.trim()
        val existing = dao.getBookmark(docKey, pageIndex)
        if (existing != null) {
            dao.updateBookmarkNote(docKey, pageIndex, cleanNote)
        } else {
            dao.insertBookmark(
                BookmarkEntity(
                    docKey = docKey,
                    docTitle = docTitle,
                    uriString = uriString,
                    localPath = localPath,
                    pageIndex = pageIndex,
                    totalPages = totalPages,
                    note = cleanNote,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun updateBookmarkNoteById(id: Long, note: String) {
        dao.updateBookmarkNoteById(id, note.trim())
    }

    suspend fun deleteBookmark(docKey: String, pageIndex: Int) {
        dao.deleteBookmark(docKey, pageIndex)
    }

    suspend fun deleteBookmarkById(id: Long) {
        dao.deleteBookmarkById(id)
    }
}

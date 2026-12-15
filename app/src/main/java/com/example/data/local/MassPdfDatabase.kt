package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.files.PdfDocumentItem
import kotlinx.coroutines.flow.Flow
import java.io.File

@Entity(tableName = "reading_history")
data class ReadingHistoryEntity(
    @PrimaryKey val docKey: String,
    val title: String,
    val uriString: String,
    val localPath: String?,
    val lastPage: Int,
    val totalPages: Int,
    val fileSizeBytes: Long,
    val sourceLabel: String,
    val lastOpenedAt: Long
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val docKey: String,
    val docTitle: String,
    val uriString: String,
    val localPath: String?,
    val pageIndex: Int,
    val totalPages: Int,
    val note: String = "",
    val createdAt: Long
)

@Entity(tableName = "cached_pdfs")
data class CachedPdfEntity(
    @PrimaryKey val docKey: String,
    val title: String,
    val uriString: String,
    val localPath: String?,
    val folderLabel: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val pageCount: Int = -1,
    val lastIndexedAt: Long
) {
    fun toDocumentItem(): PdfDocumentItem = PdfDocumentItem(
        docKey = docKey,
        title = title,
        uriString = uriString,
        localPath = localPath,
        sizeBytes = sizeBytes,
        lastModifiedMs = lastModifiedMs,
        folderLabel = folderLabel,
        pageCount = pageCount
    )
}

@Dao
interface MassPdfDao {
    @Query("SELECT * FROM reading_history ORDER BY lastOpenedAt DESC")
    fun getAllHistory(): Flow<List<ReadingHistoryEntity>>

    @Query("SELECT * FROM reading_history ORDER BY lastOpenedAt DESC")
    suspend fun getAllHistoryOnce(): List<ReadingHistoryEntity>

    @Query("SELECT * FROM reading_history WHERE docKey = :docKey LIMIT 1")
    suspend fun getHistoryByKey(docKey: String): ReadingHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entity: ReadingHistoryEntity)

    @Query("DELETE FROM reading_history WHERE docKey = :docKey")
    suspend fun deleteHistoryByKey(docKey: String)

    @Query("DELETE FROM reading_history")
    suspend fun clearAllHistory()

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun getAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    suspend fun getAllBookmarksOnce(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE docKey = :docKey ORDER BY pageIndex ASC")
    fun getBookmarksForDoc(docKey: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE docKey = :docKey ORDER BY pageIndex ASC")
    suspend fun getBookmarksForDocOnce(docKey: String): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks WHERE docKey = :docKey AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getBookmark(docKey: String, pageIndex: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(entity: BookmarkEntity)

    @Query(
        "UPDATE bookmarks SET docKey = :newDocKey, docTitle = :newTitle, " +
            "uriString = :newUriString, localPath = :newLocalPath WHERE docKey = :oldDocKey"
    )
    suspend fun updateBookmarksDocMetadata(
        oldDocKey: String,
        newDocKey: String,
        newTitle: String,
        newUriString: String,
        newLocalPath: String?
    )

    @Query("UPDATE bookmarks SET note = :note WHERE docKey = :docKey AND pageIndex = :pageIndex")
    suspend fun updateBookmarkNote(docKey: String, pageIndex: Int, note: String)

    @Query("UPDATE bookmarks SET note = :note WHERE id = :id")
    suspend fun updateBookmarkNoteById(id: Long, note: String)

    @Query("DELETE FROM bookmarks WHERE docKey = :docKey AND pageIndex = :pageIndex")
    suspend fun deleteBookmark(docKey: String, pageIndex: Int)

    @Query("DELETE FROM bookmarks WHERE docKey = :docKey")
    suspend fun deleteBookmarksByDocKey(docKey: String)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("SELECT * FROM cached_pdfs ORDER BY lastModifiedMs DESC")
    fun getAllCachedPdfs(): Flow<List<CachedPdfEntity>>

    @Query("SELECT * FROM cached_pdfs ORDER BY lastModifiedMs DESC")
    suspend fun getAllCachedPdfsOnce(): List<CachedPdfEntity>

    @Query("SELECT * FROM cached_pdfs WHERE docKey = :docKey LIMIT 1")
    suspend fun getCachedPdfByKey(docKey: String): CachedPdfEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedPdfs(items: List<CachedPdfEntity>)

    @Query("UPDATE cached_pdfs SET pageCount = :pageCount WHERE docKey = :docKey")
    suspend fun updateCachedPdfPageCount(docKey: String, pageCount: Int)

    @Query("DELETE FROM cached_pdfs WHERE docKey = :docKey")
    suspend fun deleteCachedPdfByKey(docKey: String)

    @Query("DELETE FROM cached_pdfs WHERE docKey IN (:keys)")
    suspend fun deleteCachedPdfsByKeys(keys: List<String>)
}

@Database(
    entities = [ReadingHistoryEntity::class, BookmarkEntity::class, CachedPdfEntity::class],
    version = 2,
    exportSchema = false
)
abstract class MassPdfDatabase : RoomDatabase() {
    abstract fun massPdfDao(): MassPdfDao

    companion object {
        @Volatile
        private var INSTANCE: MassPdfDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_pdfs` (
                        `docKey` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `uriString` TEXT NOT NULL,
                        `localPath` TEXT,
                        `folderLabel` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `lastModifiedMs` INTEGER NOT NULL,
                        `pageCount` INTEGER NOT NULL,
                        `lastIndexedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`docKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): MassPdfDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MassPdfDatabase::class.java,
                    "mass_pdf.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class PdfRepository(private val dao: MassPdfDao) {
    val readingHistory: Flow<List<ReadingHistoryEntity>> = dao.getAllHistory()
    val allBookmarks: Flow<List<BookmarkEntity>> = dao.getAllBookmarks()
    val cachedPdfs: Flow<List<CachedPdfEntity>> = dao.getAllCachedPdfs()

    fun bookmarksForDocument(docKey: String): Flow<List<BookmarkEntity>> =
        dao.getBookmarksForDoc(docKey)

    suspend fun getHistoryByKey(docKey: String): ReadingHistoryEntity? =
        dao.getHistoryByKey(docKey)

    suspend fun getCachedPdfsOnce(): List<CachedPdfEntity> =
        dao.getAllCachedPdfsOnce()

    suspend fun syncScannedPdfs(
        scanned: List<PdfDocumentItem>,
        pruneExternallyDeleted: Boolean
    ): List<PdfDocumentItem> {
        val now = System.currentTimeMillis()
        val existingByKey = dao.getAllCachedPdfsOnce().associateBy { it.docKey }
        val entities = scanned.map { item ->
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
                lastIndexedAt = now
            )
        }

        if (entities.isNotEmpty()) {
            dao.upsertCachedPdfs(entities)
        }

        val scannedKeys = entities.map { it.docKey }.toSet()
        val scannedByPath = entities.mapNotNull { entity ->
            val raw = entity.localPath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val canonical = runCatching { File(raw).canonicalPath.lowercase() }.getOrDefault(raw.lowercase())
            canonical to entity
        }.toMap()

        // Reconcile history & bookmarks when MediaStore re-indexes a file (e.g. file_<hash> -> media_<id>)
        dao.getAllHistoryOnce().forEach { history ->
            if (history.docKey !in scannedKeys && !history.localPath.isNullOrBlank()) {
                val canonical = runCatching { File(history.localPath).canonicalPath.lowercase() }
                    .getOrDefault(history.localPath.lowercase())
                val matched = scannedByPath[canonical]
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
        val bookmarksByOldKey = dao.getAllBookmarksOnce()
            .filter { it.docKey !in scannedKeys && !it.localPath.isNullOrBlank() }
            .groupBy { it.docKey }
        bookmarksByOldKey.forEach { (oldDocKey, oldBookmarks) ->
            val samplePath = oldBookmarks.firstOrNull { !it.localPath.isNullOrBlank() }?.localPath
                ?: return@forEach
            val canonical = runCatching { File(samplePath).canonicalPath.lowercase() }
                .getOrDefault(samplePath.lowercase())
            val matched = scannedByPath[canonical] ?: return@forEach

            var hasRemainingToMigrate = false
            oldBookmarks.forEach { oldBookmark ->
                val existingTarget = dao.getBookmark(matched.docKey, oldBookmark.pageIndex)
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
                    newDocKey = matched.docKey,
                    newTitle = matched.title,
                    newUriString = matched.uriString,
                    newLocalPath = matched.localPath
                )
            }
        }

        val staleKeys = existingByKey.keys.filter { it !in scannedKeys }
        if (staleKeys.isNotEmpty()) {
            staleKeys.chunked(200).forEach { chunk ->
                dao.deleteCachedPdfsByKeys(chunk)
            }
        }

        if (pruneExternallyDeleted) {
            // Remove history & bookmarks only when a file-backed localPath is verified missing on disk
            dao.getAllHistoryOnce().forEach { history ->
                val path = history.localPath
                if (history.docKey !in scannedKeys && !path.isNullOrBlank() && !File(path).exists()) {
                    dao.deleteHistoryByKey(history.docKey)
                }
            }
            dao.getAllBookmarksOnce().forEach { bookmark ->
                val path = bookmark.localPath
                if (bookmark.docKey !in scannedKeys && !path.isNullOrBlank() && !File(path).exists()) {
                    dao.deleteBookmarksByDocKey(bookmark.docKey)
                }
            }
        }

        return entities.map { it.toDocumentItem() }
    }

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
            val oldBookmarks = dao.getBookmarksForDocOnce(oldDocKey)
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
            dao.updateBookmarksDocMetadata(
                oldDocKey = newDocKey,
                newDocKey = newDocKey,
                newTitle = newTitle,
                newUriString = newUriString,
                newLocalPath = newLocalPath
            )
        } else {
            dao.updateBookmarksDocMetadata(
                oldDocKey = oldDocKey,
                newDocKey = newDocKey,
                newTitle = newTitle,
                newUriString = newUriString,
                newLocalPath = newLocalPath
            )
        }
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

    suspend fun getBookmark(docKey: String, pageIndex: Int): BookmarkEntity? =
        dao.getBookmark(docKey, pageIndex)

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

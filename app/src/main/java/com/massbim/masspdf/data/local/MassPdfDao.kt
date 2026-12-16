package com.massbim.masspdf.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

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

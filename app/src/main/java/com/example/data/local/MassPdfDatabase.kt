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
import kotlinx.coroutines.flow.Flow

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

@Dao
interface MassPdfDao {
    @Query("SELECT * FROM reading_history ORDER BY lastOpenedAt DESC")
    fun getAllHistory(): Flow<List<ReadingHistoryEntity>>

    @Query("SELECT * FROM reading_history WHERE docKey = :docKey LIMIT 1")
    suspend fun getHistoryByKey(docKey: String): ReadingHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entity: ReadingHistoryEntity)

    @Query("DELETE FROM reading_history WHERE docKey = :docKey")
    suspend fun deleteHistoryByKey(docKey: String)

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun getAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE docKey = :docKey ORDER BY pageIndex ASC")
    fun getBookmarksForDoc(docKey: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE docKey = :docKey AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getBookmark(docKey: String, pageIndex: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(entity: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE docKey = :docKey AND pageIndex = :pageIndex")
    suspend fun deleteBookmark(docKey: String, pageIndex: Int)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)
}

@Database(
    entities = [ReadingHistoryEntity::class, BookmarkEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MassPdfDatabase : RoomDatabase() {
    abstract fun massPdfDao(): MassPdfDao

    companion object {
        @Volatile
        private var INSTANCE: MassPdfDatabase? = null

        fun getInstance(context: Context): MassPdfDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MassPdfDatabase::class.java,
                    "mass_pdf.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class PdfRepository(private val dao: MassPdfDao) {
    val readingHistory: Flow<List<ReadingHistoryEntity>> = dao.getAllHistory()
    val allBookmarks: Flow<List<BookmarkEntity>> = dao.getAllBookmarks()

    fun bookmarksForDocument(docKey: String): Flow<List<BookmarkEntity>> =
        dao.getBookmarksForDoc(docKey)

    suspend fun getHistoryByKey(docKey: String): ReadingHistoryEntity? =
        dao.getHistoryByKey(docKey)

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

    suspend fun toggleBookmark(
        docKey: String,
        docTitle: String,
        uriString: String,
        localPath: String?,
        pageIndex: Int,
        totalPages: Int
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
                    createdAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun deleteBookmarkById(id: Long) {
        dao.deleteBookmarkById(id)
    }
}

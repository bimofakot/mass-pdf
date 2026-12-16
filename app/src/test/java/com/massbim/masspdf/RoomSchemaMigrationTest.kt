package com.massbim.masspdf

import android.app.Application
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.massbim.masspdf.data.local.CachedPdfEntity
import com.massbim.masspdf.data.local.MassPdfDatabase
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomSchemaMigrationTest {

    @Test
    fun migration1To2_preservesV1RowsAndCreatesCachedPdfsTable() = runTest {
        val context: Application = ApplicationProvider.getApplicationContext()
        val dbName = "migration_test_${System.nanoTime()}.db"
        context.deleteDatabase(dbName)

        // 1. Create authentic v1 SQLite database matching MassPdfDatabase v1
        val v1Callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reading_history` (
                        `docKey` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `uriString` TEXT NOT NULL,
                        `localPath` TEXT,
                        `lastPage` INTEGER NOT NULL,
                        `totalPages` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `lastOpenedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`docKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookmarks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `docKey` TEXT NOT NULL,
                        `docTitle` TEXT NOT NULL,
                        `uriString` TEXT NOT NULL,
                        `localPath` TEXT,
                        `pageIndex` INTEGER NOT NULL,
                        `totalPages` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(v1Callback)
            .build()
        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(config)
        v1Helper.writableDatabase.use { v1Db ->
            v1Db.insert(
                "reading_history",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("docKey", "v1_doc")
                    put("title", "Arsip_V1.pdf")
                    put("uriString", "file:///storage/Arsip_V1.pdf")
                    put("localPath", "/storage/Arsip_V1.pdf")
                    put("lastPage", 7)
                    put("totalPages", 20)
                    put("fileSizeBytes", 4096L)
                    put("sourceLabel", "Unduhan")
                    put("lastOpenedAt", 123456789L)
                }
            )
            v1Db.insert(
                "bookmarks",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("docKey", "v1_doc")
                    put("docTitle", "Arsip_V1.pdf")
                    put("uriString", "file:///storage/Arsip_V1.pdf")
                    put("localPath", "/storage/Arsip_V1.pdf")
                    put("pageIndex", 6)
                    put("totalPages", 20)
                    put("note", "Catatan lama v1")
                    put("createdAt", 123456999L)
                }
            )
        }
        v1Helper.close()

        // 2. Open with Room v2 + MIGRATION_1_2 (validates full Room table/column contract)
        val roomDb = Room.databaseBuilder(context, MassPdfDatabase::class.java, dbName)
            .addMigrations(MassPdfDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = roomDb.massPdfDao()
            val preservedHistory = dao.getHistoryByKey("v1_doc")
            assertNotNull(preservedHistory)
            assertEquals(7, preservedHistory!!.lastPage)

            val preservedBookmarks = dao.getBookmarksForDocOnce("v1_doc")
            assertEquals(1, preservedBookmarks.size)
            assertEquals("Catatan lama v1", preservedBookmarks[0].note)

            dao.upsertCachedPdfs(
                listOf(
                    CachedPdfEntity(
                        docKey = "v2_doc",
                        title = "Baru_V2.pdf",
                        uriString = "file:///storage/Baru_V2.pdf",
                        localPath = "/storage/Baru_V2.pdf",
                        folderLabel = "Dokumen",
                        sizeBytes = 2048L,
                        lastModifiedMs = 9999L,
                        pageCount = 12,
                        lastIndexedAt = 10000L
                    )
                )
            )
            assertEquals(1, dao.getAllCachedPdfsOnce().size)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }

        // 3. Verify exported Room v2 schema artifact exists
        val schemaFile = File("schemas/com.massbim.masspdf.data.local.MassPdfDatabase/2.json")
        assertTrue("Expected exported schema 2.json at ${schemaFile.absolutePath}", schemaFile.exists())
        val schemaText = schemaFile.readText()
        assertTrue(schemaText.contains("""tableName": "cached_pdfs"""))
    }
}

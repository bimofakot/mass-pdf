package com.massbim.masspdf.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ReadingHistoryEntity::class, BookmarkEntity::class, CachedPdfEntity::class],
    version = 2,
    exportSchema = true
)
abstract class MassPdfDatabase : RoomDatabase() {
    abstract fun massPdfDao(): MassPdfDao

    companion object {
        @Volatile
        private var instance: MassPdfDatabase? = null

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

        fun getInstance(context: Context): MassPdfDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                MassPdfDatabase::class.java,
                "mass_pdf.db"
            )
                .addMigrations(MIGRATION_1_2)
                .build()
                .also { instance = it }
        }
    }
}

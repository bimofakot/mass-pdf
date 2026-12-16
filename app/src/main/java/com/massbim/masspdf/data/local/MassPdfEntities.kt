package com.massbim.masspdf.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.massbim.masspdf.data.files.PdfDocumentItem

@Immutable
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

@Immutable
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

@Immutable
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

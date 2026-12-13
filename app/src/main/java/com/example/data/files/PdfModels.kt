package com.example.data.files

data class PdfDocumentItem(
    val docKey: String,
    val title: String,
    val uriString: String,
    val localPath: String?,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val folderLabel: String,
    val pageCount: Int = -1
)

enum class PdfSortOption(val label: String) {
    NEWEST("Terbaru"),
    NAME_ASC("Nama A-Z"),
    SIZE_DESC("Ukuran Terbesar")
}

sealed class ImportedPdfResult {
    data class Success(val item: PdfDocumentItem) : ImportedPdfResult()
    data class Error(val message: String) : ImportedPdfResult()
}

enum class PdfLibraryViewMode(val label: String) {
    LIST("Daftar"),
    GRID("Grid Sampul")
}

enum class PdfSourceFilter(val label: String) {
    ALL("Semua"),
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram"),
    DOWNLOADS("Unduhan"),
    DOCUMENTS("Dokumen"),
    OTHER("Folder Lain")
}

enum class SearchQuickFilter(val label: String) {
    WHATSAPP("WhatsApp"),
    TODAY("Hari Ini"),
    LARGE_FILES("> 5 MB")
}

sealed class RenamePdfResult {
    data class Success(
        val newDocKey: String,
        val newTitle: String,
        val newUriString: String,
        val newLocalPath: String?
    ) : RenamePdfResult()

    data class Error(val message: String) : RenamePdfResult()
}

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

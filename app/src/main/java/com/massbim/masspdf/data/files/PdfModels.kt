package com.massbim.masspdf.data.files

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.massbim.masspdf.R

@Immutable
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

enum class PdfSortOption(val label: String, @StringRes val labelRes: Int) {
    NEWEST("Terbaru", R.string.sort_newest),
    NAME_ASC("Nama A-Z", R.string.sort_name_asc),
    SIZE_DESC("Ukuran Terbesar", R.string.sort_size_desc)
}

sealed class ImportedPdfResult {
    data class Success(val item: PdfDocumentItem) : ImportedPdfResult()
    data class Error(val message: String) : ImportedPdfResult()
}

enum class PdfLibraryViewMode(val label: String, @StringRes val labelRes: Int) {
    LIST("Daftar", R.string.view_mode_list),
    GRID("Grid Sampul", R.string.view_mode_grid)
}

enum class PdfSourceFilter(val label: String, @StringRes val labelRes: Int) {
    ALL("Semua", R.string.source_all),
    WHATSAPP("WhatsApp", R.string.source_whatsapp),
    TELEGRAM("Telegram", R.string.source_telegram),
    DOWNLOADS("Unduhan", R.string.source_downloads),
    DOCUMENTS("Dokumen", R.string.source_documents),
    OTHER("Folder Lain", R.string.source_other)
}

enum class SearchQuickFilter(val label: String, @StringRes val labelRes: Int) {
    WHATSAPP("WhatsApp", R.string.quick_filter_whatsapp),
    TODAY("Hari Ini", R.string.quick_filter_today),
    LARGE_FILES("> 5 MB", R.string.quick_filter_large)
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

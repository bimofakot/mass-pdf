package com.massbim.masspdf.ui.viewmodel

import androidx.compose.runtime.Immutable
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.files.PdfSortOption
import com.massbim.masspdf.data.files.PdfSourceFilter
import com.massbim.masspdf.data.files.SearchQuickFilter
import com.massbim.masspdf.data.prefs.AppThemeMode
import com.massbim.masspdf.update.AvailableUpdateInfo

@Immutable
data class CacheStats(val thumbnailsBytes: Long = 0L, val temporaryShareBytes: Long = 0L, val updatesBytes: Long = 0L) {
    val totalBytes: Long get() = thumbnailsBytes + temporaryShareBytes + updatesBytes
}

@Immutable
data class ReaderLaunchRequest(
    val document: PdfDocumentItem,
    val initialPage: Int? = null,
    val requestId: Long = System.nanoTime()
)

sealed interface MainAction {
    data class SetSortOption(val option: PdfSortOption) : MainAction
    data class SetSourceFilter(val filter: PdfSourceFilter) : MainAction
    data class ToggleQuickFilter(val filter: SearchQuickFilter) : MainAction
    data object ClearQuickFilters : MainAction
    data class RecordSearchQuery(val query: String) : MainAction
    data class RemoveSearchQuery(val query: String) : MainAction
    data object ClearSearchQueries : MainAction
    data object ToggleLibraryViewMode : MainAction
    data class SetThemeMode(val mode: AppThemeMode) : MainAction
    data class SharePdf(val title: String, val uriString: String, val localPath: String?) : MainAction
    data class RenameDocument(
        val document: PdfDocumentItem,
        val newName: String,
        val onResult: ((Boolean) -> Unit)? = null
    ) : MainAction
    data class DeleteDocument(val document: PdfDocumentItem, val onResult: ((Boolean) -> Unit)? = null) : MainAction
    data class RemoveHistory(val docKey: String) : MainAction
    data object ClearAllHistory : MainAction
    data class RemoveBookmark(val id: Long) : MainAction
    data class UpdateBookmarkNote(val id: Long, val note: String) : MainAction
    data object ClearAllCache : MainAction
    data object TriggerSetAsDefaultPdf : MainAction
    data object CheckUpdatesManually : MainAction
    data object DismissUpdateSheet : MainAction
    data class BeginUpdateInstallation(val info: AvailableUpdateInfo) : MainAction
    data object ConfirmOpenUnknownSourcesSettings : MainAction
    data object CancelUnknownSourcesGuide : MainAction
}

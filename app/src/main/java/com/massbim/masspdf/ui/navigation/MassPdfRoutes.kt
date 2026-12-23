package com.massbim.masspdf.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import com.massbim.masspdf.R
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.ui.viewmodel.ReaderLaunchRequest
import kotlinx.serialization.Serializable

enum class HomeTab(
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    LIBRARY(R.string.tab_library, Icons.Filled.Folder, Icons.Outlined.Folder, "tab_library"),
    SEARCH(R.string.tab_search, Icons.Filled.Search, Icons.Outlined.Search, "tab_search"),
    BOOKMARKS(R.string.tab_bookmarks, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, "tab_bookmarks")
}

sealed interface MassPdfRoute {
    @Serializable
    data object Home : MassPdfRoute

    @Serializable
    data object Recent : MassPdfRoute

    @Serializable
    data object Settings : MassPdfRoute

    @Serializable
    data object BrandGuides : MassPdfRoute

    @Serializable
    data object Changelog : MassPdfRoute

    @Serializable
    data class Reader(
        val docKey: String,
        val title: String,
        val uriString: String,
        val localPath: String? = null,
        val sizeBytes: Long = 0L,
        val lastModifiedMs: Long = 0L,
        val folderLabel: String = "Penyimpanan",
        val pageCount: Int = -1,
        val initialPage: Int? = null
    ) : MassPdfRoute {
        fun toPdfDocumentItem(): PdfDocumentItem = PdfDocumentItem(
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

    companion object {
        fun fromLaunchRequest(request: ReaderLaunchRequest): Reader = Reader(
            docKey = request.document.docKey,
            title = request.document.title,
            uriString = request.document.uriString,
            localPath = request.document.localPath,
            sizeBytes = request.document.sizeBytes,
            lastModifiedMs = request.document.lastModifiedMs,
            folderLabel = request.document.folderLabel,
            pageCount = request.document.pageCount,
            initialPage = request.initialPage
        )
    }
}

fun NavBackStackEntry?.hasReaderRoute(docKey: String, initialPage: Int? = null): Boolean {
    if (this == null) return false
    if (!destination.hasRoute<MassPdfRoute.Reader>()) return false
    return runCatching {
        val route = toRoute<MassPdfRoute.Reader>()
        route.docKey == docKey && route.initialPage == initialPage
    }.getOrDefault(false)
}

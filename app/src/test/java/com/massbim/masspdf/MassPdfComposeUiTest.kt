package com.massbim.masspdf

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.massbim.masspdf.data.files.DefaultPdfStatus
import com.massbim.masspdf.data.files.PdfDocumentItem
import com.massbim.masspdf.data.files.PdfLibraryViewMode
import com.massbim.masspdf.data.files.PdfSortOption
import com.massbim.masspdf.data.files.PdfSourceFilter
import com.massbim.masspdf.data.local.BookmarkEntity
import com.massbim.masspdf.data.local.ReadingHistoryEntity
import com.massbim.masspdf.data.prefs.AppThemeMode
import com.massbim.masspdf.pdf.ThumbnailCacheManager
import com.massbim.masspdf.ui.screens.AppChangelogCatalog
import com.massbim.masspdf.ui.screens.BookmarksScreen
import com.massbim.masspdf.ui.screens.ChangelogScreen
import com.massbim.masspdf.ui.screens.LibraryScreen
import com.massbim.masspdf.ui.screens.RecentScreen
import com.massbim.masspdf.ui.screens.SettingsScreen
import com.massbim.masspdf.ui.theme.MassPdfTheme
import com.massbim.masspdf.ui.viewmodel.CacheStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MassPdfComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Application
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun libraryScreen_displaysDocumentsFiltersAndSortDropdown() {
        val docs = listOf(
            PdfDocumentItem("k1", "Skripsi_Akhir.pdf", "file:///a.pdf", null, 2048L, 1_000L, "Unduhan", 14)
        )
        var selectedFilter: PdfSourceFilter? = null
        var selectedSort: PdfSortOption? = null

        composeRule.setContent {
            MassPdfTheme {
                LibraryScreen(
                    items = docs,
                    recentHistory = emptyList(),
                    historyByKey = emptyMap(),
                    sourceFilter = PdfSourceFilter.ALL,
                    sortOption = PdfSortOption.NEWEST,
                    viewMode = PdfLibraryViewMode.LIST,
                    isScanning = false,
                    defaultPdfStatus = DefaultPdfStatus.IsDefault,
                    thumbnailCache = ThumbnailCacheManager(context),
                    onSourceFilterChange = { selectedFilter = it },
                    onSortChange = { selectedSort = it },
                    onToggleViewMode = {},
                    onRefresh = {},
                    onOpenDocument = {},
                    onOpenHistory = {},
                    onSeeAllRecent = {},
                    onShareDocument = {},
                    onRenameDocument = { _, _ -> },
                    onDeleteDocument = {},
                    onSetDefaultPdf = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("Skripsi_Akhir.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("source_filter_whatsapp").performClick()
        assertEquals(PdfSourceFilter.WHATSAPP, selectedFilter)

        composeRule.onNodeWithTag("sort_menu_button").performClick()
        composeRule.onNodeWithTag("sort_option_name_asc").performClick()
        assertEquals(PdfSortOption.NAME_ASC, selectedSort)
    }

    @Test
    fun settingsScreen_handlesThemeChangeAndSubscreenButtons() {
        var themeChosen: AppThemeMode? = null
        var openedGuides = false
        var openedChangelog = false

        composeRule.setContent {
            MassPdfTheme {
                SettingsScreen(
                    themeMode = AppThemeMode.SYSTEM,
                    defaultPdfStatus = DefaultPdfStatus.IsDefault,
                    cacheStats = CacheStats(thumbnailsBytes = 1024L),
                    isCheckingUpdate = false,
                    isDownloadingUpdate = false,
                    onThemeModeChange = { themeChosen = it },
                    onSetDefaultPdf = {},
                    onClearCache = {},
                    onCheckUpdates = {},
                    onOpenBrandGuides = { openedGuides = true },
                    onOpenChangelog = { openedChangelog = true },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("theme_option_dark").performClick()
        assertEquals(AppThemeMode.DARK, themeChosen)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("open_brand_guides_button"))
        composeRule.onNodeWithTag("open_brand_guides_button").performClick()
        assertTrue(openedGuides)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("open_changelog_button"))
        composeRule.onNodeWithTag("open_changelog_button").performClick()
        assertTrue(openedChangelog)
    }

    @Test
    fun bookmarksScreen_rendersBookmarkItemsAndNotes() {
        val bookmark = BookmarkEntity(
            id = 1L,
            docKey = "doc1",
            docTitle = "Modul_Praktikum.pdf",
            uriString = "file:///m.pdf",
            localPath = null,
            pageIndex = 3,
            totalPages = 12,
            note = "Rumus penting",
            createdAt = 10_000L
        )

        composeRule.setContent {
            MassPdfTheme {
                BookmarksScreen(
                    bookmarks = listOf(bookmark),
                    onOpenBookmark = {},
                    onUpdateBookmarkNote = { _, _ -> },
                    onRemoveBookmark = {},
                    onOpenSettings = {}
                )
            }
        }
        composeRule.onNodeWithTag("bookmark_item_card").assertIsDisplayed()
        composeRule.onNodeWithText("Rumus penting").assertIsDisplayed()
    }

    @Test
    fun recentScreen_rendersItemsAndClearConfirmation() {
        var clearTriggered = false
        val history = ReadingHistoryEntity(
            docKey = "doc1",
            title = "Modul_Praktikum.pdf",
            uriString = "file:///m.pdf",
            localPath = null,
            lastPage = 5,
            totalPages = 12,
            fileSizeBytes = 4096L,
            sourceLabel = "Dokumen",
            lastOpenedAt = 10_000L
        )

        composeRule.setContent {
            MassPdfTheme {
                RecentScreen(
                    history = listOf(history),
                    thumbnailCache = ThumbnailCacheManager(context),
                    onOpenHistory = {},
                    onRemoveHistory = {},
                    onClearAllHistory = { clearTriggered = true },
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("recent_item_card").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_all_history_button").performClick()
        composeRule.onNodeWithTag("confirm_clear_history_button").performClick()
        assertTrue(clearTriggered)
    }

    @Test
    fun changelogScreen_highlightsInstalledVersion() {
        composeRule.setContent {
            MassPdfTheme {
                ChangelogScreen(onBack = {})
            }
        }

        val semVerRegex = Regex("""^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$""")
        assertTrue(semVerRegex.matches(BuildConfig.VERSION_NAME))
        val parts = BuildConfig.VERSION_NAME.split(".").map { it.toInt() }
        val baseVersionCode = (parts[0] * 1_000_000) + (parts[1] * 10_000) + (parts[2] * 100)
        assertTrue(BuildConfig.VERSION_CODE in baseVersionCode..(baseVersionCode + 99))
        assertTrue(BuildConfig.VERSION_CODE >= 1_040_000)
        assertEquals(AppChangelogCatalog.entries.first().version, BuildConfig.VERSION_NAME)
        composeRule.onNodeWithTag("changelog_card_${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.changelog_installed_badge)).assertIsDisplayed()
    }
}

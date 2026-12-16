package com.massbim.masspdf.data.prefs

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.massbim.masspdf.R
import com.massbim.masspdf.data.files.PdfLibraryViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.massPdfDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mass_pdf_prefs"
)

enum class AppThemeMode(val label: String, @StringRes val labelRes: Int) {
    SYSTEM("Ikuti Sistem", R.string.theme_system),
    LIGHT("Terang", R.string.theme_light),
    DARK("Gelap", R.string.theme_dark)
}

enum class ReaderColorTheme(val label: String, @StringRes val labelRes: Int) {
    LIGHT("Terang", R.string.reader_theme_light),
    SEPIA("Sepia Hangat", R.string.reader_theme_sepia),
    NIGHT("Mode Malam", R.string.reader_theme_night)
}

enum class ReaderScrollMode(val label: String, @StringRes val labelRes: Int) {
    VERTICAL("Gulir Vertikal", R.string.scroll_mode_vertical),
    HORIZONTAL("Geser Horizontal", R.string.scroll_mode_horizontal)
}

@Immutable
data class PendingUpdateData(
    val versionTag: String,
    val apkUrl: String,
    val apkName: String,
    val sha256: String?,
    val releaseNotes: String
)

@Immutable
data class CachedUpdateData(
    val versionTag: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val sha256Digest: String
)

class UserPreferencesRepository(context: Context) {

    private val dataStore = context.massPdfDataStore

    val themeMode: Flow<AppThemeMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_THEME_MODE] ?: AppThemeMode.SYSTEM.name
        runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
    }

    val readerColorTheme: Flow<ReaderColorTheme> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_READER_COLOR_THEME]
        if (raw != null) {
            runCatching { ReaderColorTheme.valueOf(raw) }.getOrDefault(ReaderColorTheme.LIGHT)
        } else if (prefs[KEY_NIGHT_READING] == true) {
            ReaderColorTheme.NIGHT
        } else {
            ReaderColorTheme.LIGHT
        }
    }

    val nightReadingMode: Flow<Boolean> = readerColorTheme.map { it == ReaderColorTheme.NIGHT }

    val readerScrollMode: Flow<ReaderScrollMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_READER_SCROLL_MODE] ?: ReaderScrollMode.VERTICAL.name
        runCatching { ReaderScrollMode.valueOf(raw) }.getOrDefault(ReaderScrollMode.VERTICAL)
    }

    val readerAutoCropMargins: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_READER_AUTO_CROP] ?: false
    }

    val readerBrightness: Flow<Float> = dataStore.data.map { prefs ->
        prefs[KEY_READER_BRIGHTNESS] ?: SYSTEM_BRIGHTNESS
    }

    val libraryViewMode: Flow<PdfLibraryViewMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_LIBRARY_VIEW_MODE] ?: PdfLibraryViewMode.LIST.name
        runCatching { PdfLibraryViewMode.valueOf(raw) }.getOrDefault(PdfLibraryViewMode.LIST)
    }

    val recentSearchQueries: Flow<List<String>> = dataStore.data.map { prefs ->
        parseSearchHistoryJson(prefs[KEY_RECENT_SEARCH_QUERIES])
    }

    val pendingUpdate: Flow<PendingUpdateData?> = dataStore.data.map { prefs ->
        val tag = prefs[KEY_PENDING_VERSION]
        val url = prefs[KEY_PENDING_URL]
        val name = prefs[KEY_PENDING_NAME]
        if (tag.isNullOrBlank() || url.isNullOrBlank() || name.isNullOrBlank()) {
            null
        } else {
            PendingUpdateData(
                versionTag = tag,
                apkUrl = url,
                apkName = name,
                sha256 = prefs[KEY_PENDING_SHA256],
                releaseNotes = prefs[KEY_PENDING_NOTES].orEmpty()
            )
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setReaderColorTheme(theme: ReaderColorTheme) {
        dataStore.edit {
            it[KEY_READER_COLOR_THEME] = theme.name
            it[KEY_NIGHT_READING] = (theme == ReaderColorTheme.NIGHT)
        }
    }

    suspend fun setNightReadingMode(enabled: Boolean) {
        setReaderColorTheme(if (enabled) ReaderColorTheme.NIGHT else ReaderColorTheme.LIGHT)
    }

    suspend fun setReaderScrollMode(mode: ReaderScrollMode) {
        dataStore.edit { it[KEY_READER_SCROLL_MODE] = mode.name }
    }

    suspend fun setReaderAutoCropMargins(enabled: Boolean) {
        dataStore.edit { it[KEY_READER_AUTO_CROP] = enabled }
    }

    suspend fun setReaderBrightness(brightness: Float) {
        val clamped = if (brightness < 0f) SYSTEM_BRIGHTNESS else brightness.coerceIn(0.05f, 1f)
        dataStore.edit { it[KEY_READER_BRIGHTNESS] = clamped }
    }

    suspend fun setLibraryViewMode(mode: PdfLibraryViewMode) {
        dataStore.edit { it[KEY_LIBRARY_VIEW_MODE] = mode.name }
    }

    suspend fun addSearchQuery(query: String) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return
        dataStore.edit { prefs ->
            val current = parseSearchHistoryJson(prefs[KEY_RECENT_SEARCH_QUERIES])
                .filterNot { it.equals(cleaned, ignoreCase = true) }
            val updated = (listOf(cleaned) + current).take(MAX_RECENT_SEARCHES)
            prefs[KEY_RECENT_SEARCH_QUERIES] = encodeSearchHistoryJson(updated)
        }
    }

    suspend fun removeSearchQuery(query: String) {
        dataStore.edit { prefs ->
            val updated = parseSearchHistoryJson(prefs[KEY_RECENT_SEARCH_QUERIES])
                .filterNot { it.equals(query, ignoreCase = true) }
            prefs[KEY_RECENT_SEARCH_QUERIES] = encodeSearchHistoryJson(updated)
        }
    }

    suspend fun clearSearchQueries() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_RECENT_SEARCH_QUERIES)
        }
    }

    suspend fun getGithubEtag(): String? = dataStore.data.first()[KEY_GITHUB_ETAG]

    suspend fun getLastUpdateCheckMs(): Long = dataStore.data.first()[KEY_LAST_UPDATE_CHECK] ?: 0L

    suspend fun getCachedUpdate(): CachedUpdateData? {
        val prefs = dataStore.data.first()
        val tag = prefs[KEY_CACHED_UPDATE_TAG]?.takeIf { it.isNotBlank() } ?: return null
        val url = prefs[KEY_CACHED_UPDATE_URL]?.takeIf { it.isNotBlank() } ?: return null
        val name = prefs[KEY_CACHED_UPDATE_NAME]?.takeIf { it.isNotBlank() } ?: return null
        val sha = prefs[KEY_CACHED_UPDATE_SHA256]?.takeIf { it.isNotBlank() } ?: return null
        return CachedUpdateData(
            versionTag = tag,
            releaseTitle = prefs[KEY_CACHED_UPDATE_TITLE].orEmpty().ifBlank { "Mass PDF $tag" },
            releaseNotes = prefs[KEY_CACHED_UPDATE_NOTES].orEmpty(),
            apkUrl = url,
            apkName = name,
            apkSizeBytes = prefs[KEY_CACHED_UPDATE_SIZE] ?: 0L,
            sha256Digest = sha
        )
    }

    suspend fun saveUpdateCheckMetadata(etag: String?, timestampMs: Long, cachedUpdate: CachedUpdateData? = null) {
        dataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) {
                prefs[KEY_GITHUB_ETAG] = etag
            }
            prefs[KEY_LAST_UPDATE_CHECK] = timestampMs
            if (cachedUpdate != null) {
                prefs[KEY_CACHED_UPDATE_TAG] = cachedUpdate.versionTag
                prefs[KEY_CACHED_UPDATE_TITLE] = cachedUpdate.releaseTitle
                prefs[KEY_CACHED_UPDATE_NOTES] = cachedUpdate.releaseNotes
                prefs[KEY_CACHED_UPDATE_URL] = cachedUpdate.apkUrl
                prefs[KEY_CACHED_UPDATE_NAME] = cachedUpdate.apkName
                prefs[KEY_CACHED_UPDATE_SIZE] = cachedUpdate.apkSizeBytes
                prefs[KEY_CACHED_UPDATE_SHA256] = cachedUpdate.sha256Digest
            }
        }
    }

    suspend fun clearCachedUpdate() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_CACHED_UPDATE_TAG)
            prefs.remove(KEY_CACHED_UPDATE_TITLE)
            prefs.remove(KEY_CACHED_UPDATE_NOTES)
            prefs.remove(KEY_CACHED_UPDATE_URL)
            prefs.remove(KEY_CACHED_UPDATE_NAME)
            prefs.remove(KEY_CACHED_UPDATE_SIZE)
            prefs.remove(KEY_CACHED_UPDATE_SHA256)
        }
    }

    suspend fun savePendingUpdate(data: PendingUpdateData) {
        dataStore.edit { prefs ->
            prefs[KEY_PENDING_VERSION] = data.versionTag
            prefs[KEY_PENDING_URL] = data.apkUrl
            prefs[KEY_PENDING_NAME] = data.apkName
            if (!data.sha256.isNullOrBlank()) {
                prefs[KEY_PENDING_SHA256] = data.sha256
            } else {
                prefs.remove(KEY_PENDING_SHA256)
            }
            prefs[KEY_PENDING_NOTES] = data.releaseNotes
        }
    }

    suspend fun clearPendingUpdate() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_PENDING_VERSION)
            prefs.remove(KEY_PENDING_URL)
            prefs.remove(KEY_PENDING_NAME)
            prefs.remove(KEY_PENDING_SHA256)
            prefs.remove(KEY_PENDING_NOTES)
        }
    }

    companion object {
        private const val MAX_RECENT_SEARCHES = 10
        const val SYSTEM_BRIGHTNESS = -1f

        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_NIGHT_READING = booleanPreferencesKey("night_reading_mode")
        private val KEY_READER_COLOR_THEME = stringPreferencesKey("reader_color_theme")
        private val KEY_READER_SCROLL_MODE = stringPreferencesKey("reader_scroll_mode")
        private val KEY_READER_AUTO_CROP = booleanPreferencesKey("reader_auto_crop_margins")
        private val KEY_READER_BRIGHTNESS = floatPreferencesKey("reader_brightness")
        private val KEY_LIBRARY_VIEW_MODE = stringPreferencesKey("library_view_mode")
        private val KEY_RECENT_SEARCH_QUERIES = stringPreferencesKey("recent_search_queries")
        private val KEY_GITHUB_ETAG = stringPreferencesKey("github_etag")
        private val KEY_LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_ms")
        private val KEY_PENDING_VERSION = stringPreferencesKey("pending_update_version")
        private val KEY_PENDING_URL = stringPreferencesKey("pending_update_url")
        private val KEY_PENDING_NAME = stringPreferencesKey("pending_update_name")
        private val KEY_PENDING_SHA256 = stringPreferencesKey("pending_update_sha256")
        private val KEY_PENDING_NOTES = stringPreferencesKey("pending_update_notes")
        private val KEY_CACHED_UPDATE_TAG = stringPreferencesKey("cached_update_tag")
        private val KEY_CACHED_UPDATE_TITLE = stringPreferencesKey("cached_update_title")
        private val KEY_CACHED_UPDATE_NOTES = stringPreferencesKey("cached_update_notes")
        private val KEY_CACHED_UPDATE_URL = stringPreferencesKey("cached_update_url")
        private val KEY_CACHED_UPDATE_NAME = stringPreferencesKey("cached_update_name")
        private val KEY_CACHED_UPDATE_SIZE = longPreferencesKey("cached_update_size")
        private val KEY_CACHED_UPDATE_SHA256 = stringPreferencesKey("cached_update_sha256")

        internal fun parseSearchHistoryJson(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val value = arr.optString(i).trim()
                        if (value.isNotEmpty()) add(value)
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        internal fun encodeSearchHistoryJson(queries: List<String>): String {
            val arr = JSONArray()
            queries.forEach { arr.put(it) }
            return arr.toString()
        }
    }
}

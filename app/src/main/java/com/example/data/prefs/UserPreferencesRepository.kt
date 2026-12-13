package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.massPdfDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mass_pdf_prefs"
)

enum class AppThemeMode(val label: String) {
    SYSTEM("Ikuti Sistem"),
    LIGHT("Terang"),
    DARK("Gelap")
}

data class PendingUpdateData(
    val versionTag: String,
    val apkUrl: String,
    val apkName: String,
    val sha256: String?,
    val releaseNotes: String
)

data class CachedUpdateData(
    val versionTag: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val sha256Digest: String
)

class UserPreferencesRepository(private val context: Context) {

    private val dataStore = context.massPdfDataStore

    val themeMode: Flow<AppThemeMode> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_THEME_MODE] ?: AppThemeMode.SYSTEM.name
        runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
    }

    val nightReadingMode: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_NIGHT_READING] ?: false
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

    suspend fun setNightReadingMode(enabled: Boolean) {
        dataStore.edit { it[KEY_NIGHT_READING] = enabled }
    }

    suspend fun getGithubEtag(): String? = dataStore.data.first()[KEY_GITHUB_ETAG]

    suspend fun getLastUpdateCheckMs(): Long = dataStore.data.first()[KEY_LAST_UPDATE_CHECK] ?: 0L

    suspend fun getCachedUpdate(): CachedUpdateData? {
        val prefs = dataStore.data.first()
        val tag = prefs[KEY_CACHED_UPDATE_TAG]
        val url = prefs[KEY_CACHED_UPDATE_URL]
        val name = prefs[KEY_CACHED_UPDATE_NAME]
        val sha = prefs[KEY_CACHED_UPDATE_SHA256]
        if (tag.isNullOrBlank() || url.isNullOrBlank() || name.isNullOrBlank() || sha.isNullOrBlank()) {
            return null
        }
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

    suspend fun saveUpdateCheckMetadata(
        etag: String?,
        timestampMs: Long,
        cachedUpdate: CachedUpdateData? = null
    ) {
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
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_NIGHT_READING = booleanPreferencesKey("night_reading_mode")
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
    }
}

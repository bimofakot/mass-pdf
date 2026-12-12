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

    suspend fun saveLastPage(docKey: String, pageIndex: Int) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("page_$docKey")] = pageIndex.toString()
        }
    }

    suspend fun getSavedPage(docKey: String): Int {
        val prefs = dataStore.data.first()
        return prefs[stringPreferencesKey("page_$docKey")]?.toIntOrNull() ?: 0
    }

    suspend fun getGithubEtag(): String? = dataStore.data.first()[KEY_GITHUB_ETAG]

    suspend fun getLastUpdateCheckMs(): Long = dataStore.data.first()[KEY_LAST_UPDATE_CHECK] ?: 0L

    suspend fun saveUpdateCheckMetadata(etag: String?, timestampMs: Long) {
        dataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) {
                prefs[KEY_GITHUB_ETAG] = etag
            }
            prefs[KEY_LAST_UPDATE_CHECK] = timestampMs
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

    suspend fun saveActiveDownloadId(id: Long?) {
        dataStore.edit { prefs ->
            if (id != null && id > 0L) {
                prefs[KEY_ACTIVE_DOWNLOAD_ID] = id
            } else {
                prefs.remove(KEY_ACTIVE_DOWNLOAD_ID)
            }
        }
    }

    suspend fun getActiveDownloadId(): Long? = dataStore.data.first()[KEY_ACTIVE_DOWNLOAD_ID]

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
        private val KEY_ACTIVE_DOWNLOAD_ID = longPreferencesKey("active_download_id")
    }
}

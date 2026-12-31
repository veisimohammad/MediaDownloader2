package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppSettings
import com.example.domain.model.ThemeMode
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "media_downloader_settings"
)

class DataStoreSettingsRepository(
    private val context: Context
) : SettingsRepository {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val SEGMENT_COUNT = intPreferencesKey("segment_count")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val CUSTOM_TREE_URI = stringPreferencesKey("custom_tree_uri")
        val CUSTOM_DIR_NAME = stringPreferencesKey("custom_dir_display_name")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val AUTO_RETRY_COUNT = intPreferencesKey("auto_retry_count")
    }

    override val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppSettings(
                language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
                themeMode = ThemeMode.fromName(prefs[Keys.THEME_MODE]),
                maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 5),
                segmentCount = (prefs[Keys.SEGMENT_COUNT] ?: 4).coerceIn(1, 8),
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                customTreeUri = prefs[Keys.CUSTOM_TREE_URI],
                customDirectoryDisplayName = prefs[Keys.CUSTOM_DIR_NAME],
                wifiOnlyDownloads = prefs[Keys.WIFI_ONLY] ?: false,
                autoRetryCount = (prefs[Keys.AUTO_RETRY_COUNT] ?: 2).coerceIn(0, 5)
            )
        }

    override suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    override suspend fun setMaxConcurrentDownloads(limit: Int) {
        context.settingsDataStore.edit { it[Keys.MAX_CONCURRENT] = limit.coerceIn(1, 5) }
    }

    override suspend fun setSegmentCount(count: Int) {
        context.settingsDataStore.edit { it[Keys.SEGMENT_COUNT] = count.coerceIn(1, 8) }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    override suspend fun setWifiOnlyDownloads(wifiOnly: Boolean) {
        context.settingsDataStore.edit { it[Keys.WIFI_ONLY] = wifiOnly }
    }

    override suspend fun setAutoRetryCount(retries: Int) {
        context.settingsDataStore.edit { it[Keys.AUTO_RETRY_COUNT] = retries.coerceIn(0, 5) }
    }

    override suspend fun setCustomDirectory(treeUri: String?, displayName: String?) {
        context.settingsDataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_TREE_URI)
                prefs.remove(Keys.CUSTOM_DIR_NAME)
            } else {
                prefs[Keys.CUSTOM_TREE_URI] = treeUri
                prefs[Keys.CUSTOM_DIR_NAME] = displayName ?: treeUri
            }
        }
    }
}

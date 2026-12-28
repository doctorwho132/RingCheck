package com.ringcheck.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ringcheck_settings")

data class AppSettings(
    val detectionEnabled: Boolean = true,
    val skipContacts: Boolean = true,
    val warnHiddenNumber: Boolean = true,
    val warnSuspiciousForeign: Boolean = true,
    val fallbackNotification: Boolean = true,
    val syncFeedUrl: String = DEFAULT_SYNC_FEED_URL,
    val autoSyncEnabled: Boolean = true,
    val syncIntervalHours: Int = 24,
    val lastSyncTime: Long = 0L,
    val lastSyncStatus: String = "尚未同步（目前使用內建基礎資料庫）",
    val onlineApiEnabled: Boolean = false,
    val onlineApiUrlTemplate: String = "",
    val onlineApiHeaderName: String = "",
    val onlineApiHeaderValue: String = "",
    val onlineApiTimeoutMs: Long = 2000L
) {
    companion object {
        // Default Taiwan 165 open data feed placeholder (can be replaced with any JSON/CSV feed URL)
        const val DEFAULT_SYNC_FEED_URL =
            "https://od.moi.gov.tw/api/v1/rest/datastore/A01010000C-001277-053"
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DETECTION_ENABLED = booleanPreferencesKey("detection_enabled")
        val SKIP_CONTACTS = booleanPreferencesKey("skip_contacts")
        val WARN_HIDDEN_NUMBER = booleanPreferencesKey("warn_hidden_number")
        val WARN_SUSPICIOUS_FOREIGN = booleanPreferencesKey("warn_suspicious_foreign")
        val FALLBACK_NOTIFICATION = booleanPreferencesKey("fallback_notification")
        val SYNC_FEED_URL = stringPreferencesKey("sync_feed_url")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val SYNC_INTERVAL_HOURS = intPreferencesKey("sync_interval_hours")
        val LAST_SYNC_TIME = longPreferencesKey("last_sync_time")
        val LAST_SYNC_STATUS = stringPreferencesKey("last_sync_status")
        val ONLINE_API_ENABLED = booleanPreferencesKey("online_api_enabled")
        val ONLINE_API_URL_TEMPLATE = stringPreferencesKey("online_api_url_template")
        val ONLINE_API_HEADER_NAME = stringPreferencesKey("online_api_header_name")
        val ONLINE_API_HEADER_VALUE = stringPreferencesKey("online_api_header_value")
        val ONLINE_API_TIMEOUT_MS = longPreferencesKey("online_api_timeout_ms")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            detectionEnabled = prefs[Keys.DETECTION_ENABLED] ?: true,
            skipContacts = prefs[Keys.SKIP_CONTACTS] ?: true,
            warnHiddenNumber = prefs[Keys.WARN_HIDDEN_NUMBER] ?: true,
            warnSuspiciousForeign = prefs[Keys.WARN_SUSPICIOUS_FOREIGN] ?: true,
            fallbackNotification = prefs[Keys.FALLBACK_NOTIFICATION] ?: true,
            syncFeedUrl = prefs[Keys.SYNC_FEED_URL] ?: AppSettings.DEFAULT_SYNC_FEED_URL,
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            syncIntervalHours = prefs[Keys.SYNC_INTERVAL_HOURS] ?: 24,
            lastSyncTime = prefs[Keys.LAST_SYNC_TIME] ?: 0L,
            lastSyncStatus = prefs[Keys.LAST_SYNC_STATUS] ?: "尚未同步（目前使用內建基礎資料庫）",
            onlineApiEnabled = prefs[Keys.ONLINE_API_ENABLED] ?: false,
            onlineApiUrlTemplate = prefs[Keys.ONLINE_API_URL_TEMPLATE] ?: "",
            onlineApiHeaderName = prefs[Keys.ONLINE_API_HEADER_NAME] ?: "",
            onlineApiHeaderValue = prefs[Keys.ONLINE_API_HEADER_VALUE] ?: "",
            onlineApiTimeoutMs = prefs[Keys.ONLINE_API_TIMEOUT_MS] ?: 2000L
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun setDetectionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DETECTION_ENABLED] = enabled }
    }

    suspend fun setSkipContacts(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SKIP_CONTACTS] = enabled }
    }

    suspend fun setWarnHiddenNumber(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WARN_HIDDEN_NUMBER] = enabled }
    }

    suspend fun setWarnSuspiciousForeign(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WARN_SUSPICIOUS_FOREIGN] = enabled }
    }

    suspend fun setFallbackNotification(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FALLBACK_NOTIFICATION] = enabled }
    }

    suspend fun updateSyncConfig(url: String, autoSync: Boolean, intervalHours: Int) {
        context.dataStore.edit {
            it[Keys.SYNC_FEED_URL] = url.trim()
            it[Keys.AUTO_SYNC_ENABLED] = autoSync
            it[Keys.SYNC_INTERVAL_HOURS] = intervalHours.coerceIn(6, 168)
        }
    }

    suspend fun updateLastSyncResult(timestamp: Long, status: String) {
        context.dataStore.edit {
            it[Keys.LAST_SYNC_TIME] = timestamp
            it[Keys.LAST_SYNC_STATUS] = status
        }
    }

    suspend fun updateOnlineApiConfig(
        enabled: Boolean,
        urlTemplate: String,
        headerName: String,
        headerValue: String,
        timeoutMs: Long
    ) {
        context.dataStore.edit {
            it[Keys.ONLINE_API_ENABLED] = enabled
            it[Keys.ONLINE_API_URL_TEMPLATE] = urlTemplate.trim()
            it[Keys.ONLINE_API_HEADER_NAME] = headerName.trim()
            it[Keys.ONLINE_API_HEADER_VALUE] = headerValue.trim()
            it[Keys.ONLINE_API_TIMEOUT_MS] = timeoutMs.coerceIn(500L, 5000L)
        }
    }
}

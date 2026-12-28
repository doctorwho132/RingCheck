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
import com.ringcheck.app.data.db.PhoneEntryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ringcheck_settings")

data class AppSettings(
    val detectionEnabled: Boolean = true,
    val skipContacts: Boolean = true,
    val warnHiddenNumber: Boolean = true,
    val warnSuspiciousForeign: Boolean = true,
    val warnHighRiskPrefixes: Boolean = true,
    val fallbackNotification: Boolean = true,
    val feeds: List<DataFeedSource> = DataFeedSource.defaultBuiltInFeeds(),
    val autoSyncEnabled: Boolean = true,
    val syncWifiOnly: Boolean = false,
    val syncIntervalHours: Int = 24,
    val lastSyncTime: Long = 0L,
    val lastSyncStatus: String = "尚未同步（目前使用內建官方基礎資料庫）",
    val onlineApiEnabled: Boolean = false,
    val onlineApiUrlTemplate: String = "",
    val onlineApiHeaderName: String = "",
    val onlineApiHeaderValue: String = "",
    val onlineApiTimeoutMs: Long = 2000L
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DETECTION_ENABLED = booleanPreferencesKey("detection_enabled")
        val SKIP_CONTACTS = booleanPreferencesKey("skip_contacts")
        val WARN_HIDDEN_NUMBER = booleanPreferencesKey("warn_hidden_number")
        val WARN_SUSPICIOUS_FOREIGN = booleanPreferencesKey("warn_suspicious_foreign")
        val WARN_HIGH_RISK_PREFIXES = booleanPreferencesKey("warn_high_risk_prefixes")
        val FALLBACK_NOTIFICATION = booleanPreferencesKey("fallback_notification")
        val LEGACY_SYNC_FEED_URL = stringPreferencesKey("sync_feed_url")
        val FEEDS_JSON = stringPreferencesKey("feeds_json_v2")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val SYNC_WIFI_ONLY = booleanPreferencesKey("sync_wifi_only")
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
        val feeds = resolveFeeds(prefs)
        AppSettings(
            detectionEnabled = prefs[Keys.DETECTION_ENABLED] ?: true,
            skipContacts = prefs[Keys.SKIP_CONTACTS] ?: true,
            warnHiddenNumber = prefs[Keys.WARN_HIDDEN_NUMBER] ?: true,
            warnSuspiciousForeign = prefs[Keys.WARN_SUSPICIOUS_FOREIGN] ?: true,
            warnHighRiskPrefixes = prefs[Keys.WARN_HIGH_RISK_PREFIXES] ?: true,
            fallbackNotification = prefs[Keys.FALLBACK_NOTIFICATION] ?: true,
            feeds = feeds,
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            syncWifiOnly = prefs[Keys.SYNC_WIFI_ONLY] ?: false,
            syncIntervalHours = prefs[Keys.SYNC_INTERVAL_HOURS] ?: 24,
            lastSyncTime = prefs[Keys.LAST_SYNC_TIME] ?: 0L,
            lastSyncStatus = prefs[Keys.LAST_SYNC_STATUS] ?: "尚未同步（目前使用內建官方基礎資料庫）",
            onlineApiEnabled = prefs[Keys.ONLINE_API_ENABLED] ?: false,
            onlineApiUrlTemplate = prefs[Keys.ONLINE_API_URL_TEMPLATE] ?: "",
            onlineApiHeaderName = prefs[Keys.ONLINE_API_HEADER_NAME] ?: "",
            onlineApiHeaderValue = prefs[Keys.ONLINE_API_HEADER_VALUE] ?: "",
            onlineApiTimeoutMs = prefs[Keys.ONLINE_API_TIMEOUT_MS] ?: 2000L
        )
    }

    private fun resolveFeeds(prefs: Preferences): List<DataFeedSource> {
        val saved = DataFeedSource.decodeList(prefs[Keys.FEEDS_JSON])
        if (saved != null) {
            return DataFeedSource.mergeWithBuiltIns(saved)
        }
        val defaults = DataFeedSource.defaultBuiltInFeeds().toMutableList()
        val legacyUrl = prefs[Keys.LEGACY_SYNC_FEED_URL]?.trim().orEmpty()
        if (legacyUrl.isNotEmpty() && !legacyUrl.contains("od.moi.gov.tw", ignoreCase = true)) {
            defaults.add(
                DataFeedSource(
                    id = "custom-migrated",
                    name = "已保留的自訂來源",
                    description = "從舊版設定自動匯入的自訂 URL",
                    url = legacyUrl,
                    enabled = true,
                    priority = PhoneEntryEntity.PRIORITY_CUSTOM_FEED,
                    defaultCategory = "SCAM",
                    isBuiltIn = false
                )
            )
        }
        return defaults
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun migrateLegacyFeedsIfNeeded() {
        context.dataStore.edit { prefs ->
            val resolved = resolveFeeds(prefs)
            prefs[Keys.FEEDS_JSON] = DataFeedSource.encodeList(resolved)
            prefs.remove(Keys.LEGACY_SYNC_FEED_URL)
        }
    }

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

    suspend fun setWarnHighRiskPrefixes(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WARN_HIGH_RISK_PREFIXES] = enabled }
    }

    suspend fun setFallbackNotification(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FALLBACK_NOTIFICATION] = enabled }
    }

    suspend fun updateSyncSchedule(autoSync: Boolean, wifiOnly: Boolean, intervalHours: Int) {
        context.dataStore.edit {
            it[Keys.AUTO_SYNC_ENABLED] = autoSync
            it[Keys.SYNC_WIFI_ONLY] = wifiOnly
            it[Keys.SYNC_INTERVAL_HOURS] = intervalHours.coerceIn(6, 168)
        }
    }

    suspend fun setFeedEnabled(feedId: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val updated = resolveFeeds(prefs).map { feed ->
                if (feed.id == feedId) feed.copy(enabled = enabled) else feed
            }
            prefs[Keys.FEEDS_JSON] = DataFeedSource.encodeList(updated)
        }
    }

    suspend fun addCustomFeed(name: String, url: String, isSpamPriority: Boolean) {
        val cleanName = name.trim().ifEmpty { "自訂資料來源" }
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        context.dataStore.edit { prefs ->
            val list = resolveFeeds(prefs).toMutableList()
            list.add(
                DataFeedSource(
                    id = "custom-${UUID.randomUUID().toString().take(8)}",
                    name = cleanName,
                    description = "使用者自訂 JSON／CSV 清單",
                    url = cleanUrl,
                    enabled = true,
                    priority = if (isSpamPriority) {
                        PhoneEntryEntity.PRIORITY_SPAM_FEED
                    } else {
                        PhoneEntryEntity.PRIORITY_CUSTOM_FEED
                    },
                    defaultCategory = if (isSpamPriority) "SCAM" else "BUSINESS",
                    isBuiltIn = false
                )
            )
            prefs[Keys.FEEDS_JSON] = DataFeedSource.encodeList(list)
        }
    }

    suspend fun removeCustomFeed(feedId: String) {
        context.dataStore.edit { prefs ->
            val updated = resolveFeeds(prefs).filterNot { it.id == feedId && !it.isBuiltIn }
            prefs[Keys.FEEDS_JSON] = DataFeedSource.encodeList(updated)
        }
    }

    suspend fun updateFeedSyncStatus(
        feedId: String,
        timestamp: Long,
        count: Int,
        success: Boolean,
        message: String
    ) {
        context.dataStore.edit { prefs ->
            val updated = resolveFeeds(prefs).map { feed ->
                if (feed.id == feedId) {
                    feed.copy(
                        lastSyncTime = timestamp,
                        lastSyncCount = if (success) count else feed.lastSyncCount,
                        lastSyncSuccess = success,
                        lastSyncMessage = message
                    )
                } else {
                    feed
                }
            }
            prefs[Keys.FEEDS_JSON] = DataFeedSource.encodeList(updated)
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

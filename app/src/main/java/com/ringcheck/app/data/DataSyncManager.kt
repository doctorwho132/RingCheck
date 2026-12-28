package com.ringcheck.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ringcheck.app.RingCheckApplication
import com.ringcheck.app.data.db.PhoneEntryDao
import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SyncResult(
    val success: Boolean,
    val importedCount: Int,
    val message: String
)

class DataSyncManager(
    private val context: Context,
    private val phoneEntryDao: PhoneEntryDao,
    private val settingsRepository: SettingsRepository,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()
) {

    suspend fun ensureSeedDataLoaded() {
        settingsRepository.migrateLegacyFeedsIfNeeded()
        // Always refresh built-in official seed entries cleanly (never touches user tags or synced feeds)
        phoneEntryDao.replaceFeedEntries(PhoneEntryEntity.FEED_SEED, SeedDataProvider.defaultEntries())
    }

    suspend fun removeFeedData(feedId: String) {
        phoneEntryDao.deleteByFeedId(feedId)
    }

    suspend fun syncSingleFeed(feedId: String): SyncResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getCurrentSettings()
        val feed = settings.feeds.firstOrNull { it.id == feedId }
            ?: return@withContext SyncResult(false, 0, "找不到指定的資料來源")
        val res = syncFeedInternal(feed)
        val now = System.currentTimeMillis()
        settingsRepository.updateLastSyncResult(now, "${feed.name}：${res.message}")
        res
    }

    suspend fun syncAllEnabledFeeds(): SyncResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getCurrentSettings()
        val enabledFeeds = settings.feeds.filter { it.enabled }
        val disabledFeeds = settings.feeds.filterNot { it.enabled }

        // Clean out data from disabled feeds so local DB reflects active subscriptions
        disabledFeeds.forEach { phoneEntryDao.deleteByFeedId(it.id) }

        if (enabledFeeds.isEmpty()) {
            val msg = "尚未啟用任何公開資料來源"
            settingsRepository.updateLastSyncResult(System.currentTimeMillis(), msg)
            return@withContext SyncResult(false, 0, msg)
        }

        var succeeded = 0
        var failed = 0
        var totalImported = 0

        for (feed in enabledFeeds) {
            val result = syncFeedInternal(feed)
            if (result.success) {
                succeeded++
                totalImported += result.importedCount
            } else {
                failed++
            }
        }

        val now = System.currentTimeMillis()
        val summary = when {
            failed == 0 -> "全部成功（$succeeded 個來源，共 $totalImported 筆）"
            succeeded > 0 -> "部分成功（$succeeded 成功／$failed 失敗，共更新 $totalImported 筆）"
            else -> "同步失敗（$failed 個來源皆無法下載，請檢查網路連線）"
        }
        settingsRepository.updateLastSyncResult(now, summary)
        SyncResult(succeeded > 0, totalImported, summary)
    }

    private suspend fun syncFeedInternal(feed: DataFeedSource): SyncResult {
        val url = feed.url.trim()
        val now = System.currentTimeMillis()
        if (url.isEmpty()) {
            val msg = "URL 為空"
            settingsRepository.updateFeedSyncStatus(feed.id, now, 0, false, msg)
            return SyncResult(false, 0, msg)
        }

        return try {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json, text/csv, text/plain")
                .header("User-Agent", "RingCheck-Android/1.1")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = "HTTP ${response.code}"
                    settingsRepository.updateFeedSyncStatus(feed.id, now, 0, false, msg)
                    return SyncResult(false, 0, msg)
                }

                val body = response.body?.string().orEmpty()
                val parsed = FeedParser.parseAuto(
                    content = body,
                    defaultSource = DataSourceType.OPEN_DATA,
                    feedId = feed.id,
                    priority = feed.priority,
                    defaultCategory = CallerCategory.fromString(feed.defaultCategory)
                )

                if (parsed.isEmpty()) {
                    val msg = "無可解析的號碼資料"
                    settingsRepository.updateFeedSyncStatus(feed.id, now, 0, false, msg)
                    return SyncResult(false, 0, msg)
                }

                // Atomically replace only this feed's entries (never touches user tags or other feeds)
                phoneEntryDao.replaceFeedEntries(feed.id, parsed)

                val msg = "已更新 ${parsed.size} 筆"
                settingsRepository.updateFeedSyncStatus(feed.id, now, parsed.size, true, msg)
                SyncResult(true, parsed.size, msg)
            }
        } catch (e: Exception) {
            val msg = "連線失敗（${e.javaClass.simpleName}）"
            settingsRepository.updateFeedSyncStatus(feed.id, now, 0, false, msg)
            SyncResult(false, 0, msg)
        }
    }

    fun schedulePeriodicSync(enabled: Boolean, intervalHours: Int, wifiOnly: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }

        val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .build()

        val request = PeriodicWorkRequestBuilder<SyncWorker>(
            intervalHours.toLong().coerceAtLeast(6L),
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    companion object {
        const val WORK_NAME = "ringcheck_open_data_sync"
    }
}

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RingCheckApplication ?: return Result.failure()
        val syncResult = app.container.dataSyncManager.syncAllEnabledFeeds()
        return if (syncResult.success) Result.success() else Result.retry()
    }
}

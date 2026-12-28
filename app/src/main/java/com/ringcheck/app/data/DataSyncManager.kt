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
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {

    suspend fun ensureSeedDataLoaded() {
        if (phoneEntryDao.count() == 0) {
            phoneEntryDao.upsertAll(SeedDataProvider.defaultEntries())
        }
    }

    suspend fun syncFromConfiguredFeed(): SyncResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getCurrentSettings()
        val url = settings.syncFeedUrl.trim()
        if (url.isEmpty()) {
            val msg = "未設定公開資料來源 URL"
            settingsRepository.updateLastSyncResult(System.currentTimeMillis(), msg)
            return@withContext SyncResult(false, 0, msg)
        }

        try {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json, text/csv, text/plain")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = "下載失敗（HTTP ${response.code}）"
                    settingsRepository.updateLastSyncResult(System.currentTimeMillis(), msg)
                    return@withContext SyncResult(false, 0, msg)
                }

                val body = response.body?.string().orEmpty()
                val parsed = FeedParser.parseAuto(body, DataSourceType.OPEN_DATA)
                if (parsed.isEmpty()) {
                    val msg = "來源回應無可解析的電話號碼資料"
                    settingsRepository.updateLastSyncResult(System.currentTimeMillis(), msg)
                    return@withContext SyncResult(false, 0, msg)
                }

                // Preserve user custom tags by only replacing OPEN_DATA or upserting non-user entries
                val existingUserNumbers = phoneEntryDao.getAll()
                    .filter { it.source == DataSourceType.USER_TAG.name }
                    .map { it.normalizedNumber }
                    .toSet()

                val toInsert = parsed.filter { it.normalizedNumber !in existingUserNumbers }
                phoneEntryDao.upsertAll(toInsert)

                val msg = "同步成功：已更新 ${toInsert.size} 筆公開資料"
                settingsRepository.updateLastSyncResult(System.currentTimeMillis(), msg)
                SyncResult(true, toInsert.size, msg)
            }
        } catch (e: Exception) {
            val msg = "同步錯誤：${e.localizedMessage ?: e.javaClass.simpleName}"
            settingsRepository.updateLastSyncResult(System.currentTimeMillis(), msg)
            SyncResult(false, 0, msg)
        }
    }

    fun schedulePeriodicSync(enabled: Boolean, intervalHours: Int) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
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
        val syncResult = app.container.dataSyncManager.syncFromConfiguredFeed()
        return if (syncResult.success) Result.success() else Result.retry()
    }
}

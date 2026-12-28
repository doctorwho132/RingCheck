package com.ringcheck.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ringcheck.app.AppContainer
import com.ringcheck.app.data.AppSettings
import com.ringcheck.app.data.FeedParser
import com.ringcheck.app.data.db.CallLogEntity
import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.domain.PhoneNumberAnalyzer
import com.ringcheck.app.domain.RiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class RingCheckViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val dbEntryCount: StateFlow<Int> = container.phoneEntryDao.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val feedCounts: StateFlow<Map<String, Int>> = container.phoneEntryDao.observeFeedCounts()
        .map { rows -> rows.associate { it.feedId to it.count } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val totalCallLogs: StateFlow<Int> = container.callLogDao.observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val riskCallLogs: StateFlow<Int> = container.callLogDao.observeRiskCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentLogs: StateFlow<List<CallLogEntity>> = container.callLogDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<CallerCategory?>(null)
    val selectedCategory: StateFlow<CallerCategory?> = _selectedCategory.asStateFlow()

    val filteredEntries: StateFlow<List<PhoneEntryEntity>> =
        combine(_searchQuery, _selectedCategory) { query, cat -> query.trim() to cat?.name }
            .flatMapLatest { (query, catName) ->
                container.phoneEntryDao.observeFilteredLimited(
                    query = query,
                    category = catName,
                    limit = 100
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _manualLookupResult = MutableStateFlow<LookupResult?>(null)
    val manualLookupResult: StateFlow<LookupResult?> = _manualLookupResult.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncingFeedId = MutableStateFlow<String?>(null)
    val syncingFeedId: StateFlow<String?> = _syncingFeedId.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var manualLookupJob: Job? = null

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSelectedCategory(category: CallerCategory?) {
        _selectedCategory.value = category
    }

    fun performManualLookup(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            _manualLookupResult.value = null
            return
        }
        manualLookupJob?.cancel()
        manualLookupJob = viewModelScope.launch {
            val currentSettings = container.settingsRepository.getCurrentSettings()
            container.lookupEngine.lookupFlow(trimmed, currentSettings, isRestrictedPresentation = false)
                .collect { result ->
                    _manualLookupResult.value = result
                }
        }
    }

    fun saveCustomEntry(
        rawNumber: String,
        label: String,
        category: CallerCategory,
        riskLevel: RiskLevel,
        note: String
    ) {
        val normalized = PhoneNumberAnalyzer.normalize(rawNumber)
        if (normalized.length < 3 || label.isBlank()) {
            showMessage("請輸入有效的電話號碼與標籤名稱")
            return
        }
        viewModelScope.launch {
            val entity = PhoneEntryEntity(
                normalizedNumber = normalized,
                feedId = PhoneEntryEntity.FEED_USER,
                rawNumber = rawNumber.trim(),
                label = label.trim(),
                category = category.name,
                riskLevel = riskLevel.name,
                source = DataSourceType.USER_TAG.name,
                priority = PhoneEntryEntity.PRIORITY_USER,
                note = note.trim(),
                reportCount = 1,
                updatedAt = System.currentTimeMillis()
            )
            container.phoneEntryDao.upsert(entity)
            container.callLogDao.updateLogsForNumber(
                normalizedNumber = normalized,
                label = entity.label,
                category = entity.category,
                riskLevel = entity.riskLevel,
                source = entity.source
            )
            showMessage("已儲存本機標記：${entity.label}")
        }
    }

    fun deleteEntry(normalizedNumber: String, feedId: String) {
        viewModelScope.launch {
            container.phoneEntryDao.deleteByNumberAndFeed(normalizedNumber, feedId)
            showMessage("已移除號碼紀錄")
        }
    }

    fun clearCallHistory() {
        viewModelScope.launch {
            container.callLogDao.clearAll()
            showMessage("已清除所有來電檢測紀錄")
        }
    }

    fun setDetectionEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDetectionEnabled(enabled) }
    }

    fun setSkipContacts(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setSkipContacts(enabled) }
    }

    fun setWarnHiddenNumber(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setWarnHiddenNumber(enabled) }
    }

    fun setWarnSuspiciousForeign(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setWarnSuspiciousForeign(enabled) }
    }

    fun setWarnHighRiskPrefixes(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setWarnHighRiskPrefixes(enabled) }
    }

    fun setFallbackNotification(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setFallbackNotification(enabled) }
    }

    fun saveSyncSchedule(autoSync: Boolean, wifiOnly: Boolean, intervalHours: Int) {
        viewModelScope.launch {
            container.settingsRepository.updateSyncSchedule(autoSync, wifiOnly, intervalHours)
            container.dataSyncManager.schedulePeriodicSync(autoSync, intervalHours, wifiOnly)
            showMessage("已儲存背景同步排程設定")
        }
    }

    fun toggleFeed(feedId: String, enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setFeedEnabled(feedId, enabled)
            if (enabled) {
                syncSingleFeed(feedId)
            } else {
                container.dataSyncManager.removeFeedData(feedId)
                showMessage("已關閉此來源並清理其本機快取")
            }
        }
    }

    fun addCustomFeed(name: String, url: String, isSpamPriority: Boolean) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            showMessage("請輸入有效的 http:// 或 https:// 資料來源網址")
            return
        }
        viewModelScope.launch {
            container.settingsRepository.addCustomFeed(name, cleanUrl, isSpamPriority)
            showMessage("已新增資料來源，點擊「同步全部」即可立即下載")
        }
    }

    fun removeCustomFeed(feedId: String) {
        viewModelScope.launch {
            container.settingsRepository.removeCustomFeed(feedId)
            container.dataSyncManager.removeFeedData(feedId)
            showMessage("已移除自訂資料來源")
        }
    }

    fun syncSingleFeed(feedId: String) {
        if (_isSyncing.value || _syncingFeedId.value != null) return
        viewModelScope.launch {
            _syncingFeedId.value = feedId
            val result = container.dataSyncManager.syncSingleFeed(feedId)
            _syncingFeedId.value = null
            showMessage(result.message)
        }
    }

    fun syncAllFeeds() {
        if (_isSyncing.value || _syncingFeedId.value != null) return
        viewModelScope.launch {
            _isSyncing.value = true
            val result = container.dataSyncManager.syncAllEnabledFeeds()
            _isSyncing.value = false
            showMessage(result.message)
        }
    }

    fun saveOnlineApiSettings(
        enabled: Boolean,
        urlTemplate: String,
        headerName: String,
        headerValue: String,
        timeoutMs: Long
    ) {
        viewModelScope.launch {
            container.settingsRepository.updateOnlineApiConfig(
                enabled = enabled,
                urlTemplate = urlTemplate,
                headerName = headerName,
                headerValue = headerValue,
                timeoutMs = timeoutMs
            )
            showMessage("已儲存線上查詢 API 設定")
        }
    }

    fun testOnlineApi(urlTemplate: String, headerName: String, headerValue: String, timeoutMs: Long) {
        if (urlTemplate.isBlank()) {
            showMessage("請先輸入外部 API URL 範本")
            return
        }
        viewModelScope.launch {
            val response = container.onlineLookupClient.lookup(
                normalizedNumber = "0223493456",
                rawNumber = "0223493456",
                urlTemplate = urlTemplate,
                headerName = headerName,
                headerValue = headerValue,
                timeoutMs = timeoutMs
            )
            if (response != null) {
                showMessage("API 測試成功：${response.label}（${response.riskLevel.displayName}）")
            } else {
                showMessage("API 測試無回應或未解析到有效 JSON（請檢查網址與格式）")
            }
        }
    }

    fun importListContent(rawContent: String) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.Default) {
                FeedParser.parseAuto(
                    content = rawContent,
                    defaultSource = DataSourceType.USER_TAG,
                    feedId = PhoneEntryEntity.FEED_USER,
                    priority = PhoneEntryEntity.PRIORITY_USER
                )
            }
            if (parsed.isEmpty()) {
                showMessage("匯入失敗：找不到有效的電話號碼欄位")
            } else {
                parsed.chunked(1000).forEach { container.phoneEntryDao.upsertAll(it) }
                showMessage("已成功匯入 ${parsed.size} 筆號碼資料至本機自訂清單")
            }
        }
    }

    suspend fun buildExportJson(): String = withContext(Dispatchers.IO) {
        val userEntries = container.phoneEntryDao.getByFeedId(PhoneEntryEntity.FEED_USER)
        val toExport = userEntries.ifEmpty { container.phoneEntryDao.getAll().take(5000) }
        FeedParser.exportToJson(toExport)
    }

    suspend fun buildExportCsv(): String = withContext(Dispatchers.IO) {
        val userEntries = container.phoneEntryDao.getByFeedId(PhoneEntryEntity.FEED_USER)
        val toExport = userEntries.ifEmpty { container.phoneEntryDao.getAll().take(5000) }
        FeedParser.exportToCsv(toExport)
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RingCheckViewModel(container) as T
        }
    }
}

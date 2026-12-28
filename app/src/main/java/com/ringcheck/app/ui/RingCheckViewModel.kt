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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RingCheckViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val dbEntryCount: StateFlow<Int> = container.phoneEntryDao.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalCallLogs: StateFlow<Int> = container.callLogDao.observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val riskCallLogs: StateFlow<Int> = container.callLogDao.observeRiskCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentLogs: StateFlow<List<CallLogEntity>> = container.callLogDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allEntries: StateFlow<List<PhoneEntryEntity>> = container.phoneEntryDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isOverlayShowing: StateFlow<Boolean> = container.incomingCallCoordinator.isOverlayShowing

    val lastActiveResult: StateFlow<LookupResult?> = container.incomingCallCoordinator.lastActiveResult

    private val _manualLookupResult = MutableStateFlow<LookupResult?>(null)
    val manualLookupResult: StateFlow<LookupResult?> = _manualLookupResult.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var manualLookupJob: Job? = null

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun simulateIncomingCall(rawNumber: String?, isRestricted: Boolean = false) {
        container.incomingCallCoordinator.simulateIncomingCall(rawNumber, isRestricted)
    }

    fun dismissSimulatedCall() {
        container.incomingCallCoordinator.dismissActiveAlert()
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
                rawNumber = rawNumber.trim(),
                label = label.trim(),
                category = category.name,
                riskLevel = riskLevel.name,
                source = DataSourceType.USER_TAG.name,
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
            showMessage("已儲存標記：${entity.label}")
        }
    }

    fun deleteEntry(normalizedNumber: String) {
        viewModelScope.launch {
            container.phoneEntryDao.deleteByNumber(normalizedNumber)
            showMessage("已移除號碼紀錄")
        }
    }

    fun deleteCallLog(id: Long) {
        viewModelScope.launch {
            container.callLogDao.deleteById(id)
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

    fun setFallbackNotification(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setFallbackNotification(enabled) }
    }

    fun saveSyncSettings(url: String, autoSync: Boolean, intervalHours: Int) {
        viewModelScope.launch {
            container.settingsRepository.updateSyncConfig(url, autoSync, intervalHours)
            container.dataSyncManager.schedulePeriodicSync(autoSync, intervalHours)
            showMessage("已儲存公開資料同步設定")
        }
    }

    fun syncNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val result = container.dataSyncManager.syncFromConfiguredFeed()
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
                normalizedNumber = "0900000165",
                rawNumber = "0900000165",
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
                FeedParser.parseAuto(rawContent, DataSourceType.USER_TAG)
            }
            if (parsed.isEmpty()) {
                showMessage("匯入失敗：找不到有效的電話號碼欄位")
            } else {
                container.phoneEntryDao.upsertAll(parsed)
                showMessage("已成功匯入 ${parsed.size} 筆號碼資料")
            }
        }
    }

    suspend fun buildExportJson(): String = withContext(Dispatchers.IO) {
        FeedParser.exportToJson(container.phoneEntryDao.getAll())
    }

    suspend fun buildExportCsv(): String = withContext(Dispatchers.IO) {
        FeedParser.exportToCsv(container.phoneEntryDao.getAll())
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RingCheckViewModel(container) as T
        }
    }
}

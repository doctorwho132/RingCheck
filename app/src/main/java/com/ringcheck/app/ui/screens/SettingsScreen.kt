package com.ringcheck.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringcheck.app.data.AppSettings
import com.ringcheck.app.data.DataFeedSource
import com.ringcheck.app.ui.components.formatTimestamp
import kotlin.math.roundToLong

@Composable
fun SettingsScreen(
    settings: AppSettings,
    feedCounts: Map<String, Int>,
    isSyncing: Boolean,
    syncingFeedId: String?,
    onToggleSkipContacts: (Boolean) -> Unit,
    onToggleWarnHidden: (Boolean) -> Unit,
    onToggleWarnForeign: (Boolean) -> Unit,
    onToggleWarnHighRiskPrefixes: (Boolean) -> Unit,
    onToggleFallbackNotification: (Boolean) -> Unit,
    onToggleFeed: (feedId: String, enabled: Boolean) -> Unit,
    onSyncFeed: (feedId: String) -> Unit,
    onSyncAllFeeds: () -> Unit,
    onAddCustomFeed: (name: String, url: String, isSpamPriority: Boolean) -> Unit,
    onRemoveCustomFeed: (feedId: String) -> Unit,
    onSaveSyncSchedule: (autoSync: Boolean, wifiOnly: Boolean, intervalHours: Int) -> Unit,
    onSaveOnlineApiConfig: (
        enabled: Boolean,
        urlTemplate: String,
        headerName: String,
        headerValue: String,
        timeoutMs: Long
    ) -> Unit,
    onTestOnlineApi: (
        urlTemplate: String,
        headerName: String,
        headerValue: String,
        timeoutMs: Long
    ) -> Unit
) {
    var autoSync by remember { mutableStateOf(settings.autoSyncEnabled) }
    var wifiOnly by remember { mutableStateOf(settings.syncWifiOnly) }
    var syncInterval by remember { mutableIntStateOf(settings.syncIntervalHours) }
    var showAddFeedDialog by remember { mutableStateOf(false) }

    var apiEnabled by remember { mutableStateOf(settings.onlineApiEnabled) }
    var apiUrl by remember { mutableStateOf(settings.onlineApiUrlTemplate) }
    var apiHeaderName by remember { mutableStateOf(settings.onlineApiHeaderName) }
    var apiHeaderValue by remember { mutableStateOf(settings.onlineApiHeaderValue) }
    var apiTimeoutMs by remember { mutableFloatStateOf(settings.onlineApiTimeoutMs.toFloat()) }

    LaunchedEffect(settings) {
        autoSync = settings.autoSyncEnabled
        wifiOnly = settings.syncWifiOnly
        syncInterval = settings.syncIntervalHours
        apiEnabled = settings.onlineApiEnabled
        apiUrl = settings.onlineApiUrlTemplate
        apiHeaderName = settings.onlineApiHeaderName
        apiHeaderValue = settings.onlineApiHeaderValue
        apiTimeoutMs = settings.onlineApiTimeoutMs.toFloat()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "偵測規則與資料同步設定",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // 1. Multi-Source Open-Data Feed Manager Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "公開資料庫來源管理",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { showAddFeedDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("新增 URL")
                        }
                    }
                    Text(
                        text = "由 GitHub Actions 每日清洗官方公開資料並透過 CDN 穩定分發。衝突優先順序：本機自訂標記 > 反詐黑名單 > 官方電銷／客服 > 官方機構庫。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    settings.feeds.forEachIndexed { idx, feed ->
                        if (idx > 0) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                        }
                        FeedSourceRow(
                            feed = feed,
                            localCount = feedCounts[feed.id] ?: 0,
                            isBusy = isSyncing || syncingFeedId == feed.id,
                            onToggle = { enabled -> onToggleFeed(feed.id, enabled) },
                            onSyncSingle = { onSyncFeed(feed.id) },
                            onRemoveCustom = if (!feed.isBuiltIn) {
                                { onRemoveCustomFeed(feed.id) }
                            } else {
                                null
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onSyncAllFeeds,
                        enabled = !isSyncing && syncingFeedId == null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("同步中…")
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("一鍵同步所有已啟用來源")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp))

                    SettingToggleRow(
                        title = "背景自動定期同步（WorkManager）",
                        subtitle = "自動於背景同步已啟用的公開資料庫",
                        checked = autoSync,
                        onCheckedChange = {
                            autoSync = it
                            onSaveSyncSchedule(it, wifiOnly, syncInterval)
                        }
                    )

                    if (autoSync) {
                        Spacer(modifier = Modifier.height(8.dp))
                        SettingToggleRow(
                            title = "僅在 Wi-Fi 環境下自動同步",
                            subtitle = "開啟後僅於 Wi-Fi 執行背景排程（手動點擊立即同步不受限）",
                            checked = wifiOnly,
                            onCheckedChange = {
                                wifiOnly = it
                                onSaveSyncSchedule(autoSync, it, syncInterval)
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(12 to "每 12 小時", 24 to "每 24 小時", 72 to "每 3 天").forEach { (hrs, label) ->
                                FilterChip(
                                    selected = syncInterval == hrs,
                                    onClick = {
                                        syncInterval = hrs
                                        onSaveSyncSchedule(autoSync, wifiOnly, hrs)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Detection Rules Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "來電偵測與顯示規則",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    SettingToggleRow(
                        title = "略過通訊錄聯絡人",
                        subtitle = "已儲存於手機聯絡人的來電不顯示懸浮視窗",
                        checked = settings.skipContacts,
                        onCheckedChange = onToggleSkipContacts
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    SettingToggleRow(
                        title = "境外與變造 +886 號碼警示",
                        subtitle = "自動偵測異常 +886 變造市話／官方號與非台灣國碼來電",
                        checked = settings.warnSuspiciousForeign,
                        onCheckedChange = onToggleWarnForeign
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    SettingToggleRow(
                        title = "積極高風險號段離線警示",
                        subtitle = "070 網路電話與 0203／0204 付費語音標記異常留意；高風險境外國碼（+855/+95/+856/+63/+86/+852）升級高風險紅牌警示",
                        checked = settings.warnHighRiskPrefixes,
                        onCheckedChange = onToggleWarnHighRiskPrefixes
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    SettingToggleRow(
                        title = "未顯示號碼提醒",
                        subtitle = "收到隱藏號碼／私人來電時顯示提醒卡片",
                        checked = settings.warnHiddenNumber,
                        onCheckedChange = onToggleWarnHidden
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    SettingToggleRow(
                        title = "無懸浮窗權限時改用彈出通知",
                        subtitle = "若未授權上層顯示權限，自動改發高優先通知顯示結果",
                        checked = settings.fallbackNotification,
                        onCheckedChange = onToggleFallbackNotification
                    )
                }
            }
        }

        // 3. Pluggable Custom Online Lookup API Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "可擴充線上查詢 API（選用）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                apiUrl = com.ringcheck.app.data.HttpOnlineLookupClient.TELLOWS_API_TEMPLATE
                                apiEnabled = true
                            }
                        ) {
                            Text("套用 Tellows 範本")
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "若本地資料庫查無此號碼，響鈴時先於毫秒內顯示歸屬地與 NCC 業者分析，並同時非同步呼叫此 API（原生相容一般 JSON 與 Tellows JSON）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingToggleRow(
                        title = "啟用外部 API 並行查詢",
                        subtitle = "關閉時來電期間完全離線執行",
                        checked = apiEnabled,
                        onCheckedChange = { apiEnabled = it }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = apiUrl,
                        onValueChange = { apiUrl = it },
                        label = { Text("查詢 URL 範本（使用 {number} 或 {raw}）") },
                        placeholder = { Text("https://api.example.com/lookup?phone={number}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = apiHeaderName,
                            onValueChange = { apiHeaderName = it },
                            label = { Text("選填 Header 名稱") },
                            placeholder = { Text("Authorization") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = apiHeaderValue,
                            onValueChange = { apiHeaderValue = it },
                            label = { Text("Header 值") },
                            placeholder = { Text("Bearer token") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "查詢逾時上限：${apiTimeoutMs.roundToLong()} ms",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = apiTimeoutMs,
                        onValueChange = { apiTimeoutMs = it },
                        valueRange = 500f..4000f,
                        steps = 6
                    )

                    Text(
                        text = "預期 JSON 格式範例：{\"label\":\"疑似詐騙\",\"category\":\"SCAM\",\"riskLevel\":\"HIGH\",\"note\":\"來源說明\"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onTestOnlineApi(apiUrl, apiHeaderName, apiHeaderValue, apiTimeoutMs.roundToLong())
                            },
                            enabled = apiUrl.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("測試連線")
                        }
                        Button(
                            onClick = {
                                onSaveOnlineApiConfig(
                                    apiEnabled,
                                    apiUrl,
                                    apiHeaderName,
                                    apiHeaderValue,
                                    apiTimeoutMs.roundToLong()
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("儲存 API 設定")
                        }
                    }
                }
            }
        }
    }

    if (showAddFeedDialog) {
        AddCustomFeedDialog(
            onDismiss = { showAddFeedDialog = false },
            onAdd = { name, url, isSpam ->
                onAddCustomFeed(name, url, isSpam)
                showAddFeedDialog = false
            }
        )
    }
}

@Composable
private fun FeedSourceRow(
    feed: DataFeedSource,
    localCount: Int,
    isBusy: Boolean,
    onToggle: (Boolean) -> Unit,
    onSyncSingle: () -> Unit,
    onRemoveCustom: (() -> Unit)?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = feed.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = feed.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = feed.enabled,
                onCheckedChange = onToggle
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val statusColor = when (feed.lastSyncSuccess) {
                true -> Color(0xFF16A34A)
                false -> MaterialTheme.colorScheme.error
                null -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append("本機 $localCount 筆  •  ")
                        append(feed.lastSyncMessage)
                        if (feed.lastSyncTime > 0L) {
                            append("（").append(formatTimestamp(feed.lastSyncTime)).append("）")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (feed.enabled) {
                    IconButton(
                        onClick = onSyncSingle,
                        enabled = !isBusy,
                        modifier = Modifier.size(32.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "同步此來源",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                if (onRemoveCustom != null) {
                    IconButton(
                        onClick = onRemoveCustom,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "移除自訂來源",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCustomFeedDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, isSpamPriority: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var isSpamPriority by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增自訂資料來源") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("來源名稱") },
                    placeholder = { Text("例如：我的反詐黑名單") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("JSON 或 CSV 網址") },
                    placeholder = { Text("https://raw.githubusercontent.com/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isSpamPriority,
                        onCheckedChange = { isSpamPriority = it }
                    )
                    Text(
                        text = "設為高優先反詐／電銷來源（優先於官方機構庫）",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, url, isSpamPriority) },
                enabled = url.isNotBlank()
            ) {
                Text("新增")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

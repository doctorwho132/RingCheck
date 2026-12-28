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
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringcheck.app.data.AppSettings
import com.ringcheck.app.ui.components.formatTimestamp
import kotlin.math.roundToLong

@Composable
fun SettingsScreen(
    settings: AppSettings,
    isSyncing: Boolean,
    onToggleSkipContacts: (Boolean) -> Unit,
    onToggleWarnHidden: (Boolean) -> Unit,
    onToggleWarnForeign: (Boolean) -> Unit,
    onToggleFallbackNotification: (Boolean) -> Unit,
    onSaveSyncConfig: (url: String, autoSync: Boolean, intervalHours: Int) -> Unit,
    onSyncNow: () -> Unit,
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
    var syncUrl by remember { mutableStateOf(settings.syncFeedUrl) }
    var autoSync by remember { mutableStateOf(settings.autoSyncEnabled) }
    var syncInterval by remember { mutableIntStateOf(settings.syncIntervalHours) }

    var apiEnabled by remember { mutableStateOf(settings.onlineApiEnabled) }
    var apiUrl by remember { mutableStateOf(settings.onlineApiUrlTemplate) }
    var apiHeaderName by remember { mutableStateOf(settings.onlineApiHeaderName) }
    var apiHeaderValue by remember { mutableStateOf(settings.onlineApiHeaderValue) }
    var apiTimeoutMs by remember { mutableFloatStateOf(settings.onlineApiTimeoutMs.toFloat()) }

    LaunchedEffect(settings) {
        syncUrl = settings.syncFeedUrl
        autoSync = settings.autoSyncEnabled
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

        // 1. Detection Rules Card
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
                        subtitle = "自動偵測異常 +886 變造市話/官方號與非台灣國碼來電",
                        checked = settings.warnSuspiciousForeign,
                        onCheckedChange = onToggleWarnForeign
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

        // 2. Public Open-Data Sync Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "公開反詐資料庫同步（JSON／CSV）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "支援政府開放資料（165 / MOI datastore JSON）或任何公開 JSON/CSV 黑名單連結，背景定期更新至本地 Room 資料庫，不會覆蓋你的自訂標記。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = syncUrl,
                        onValueChange = { syncUrl = it },
                        label = { Text("公開資料來源 URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingToggleRow(
                        title = "背景自動定期更新（WorkManager）",
                        subtitle = "裝置連網時於背景自動同步最新公開名單",
                        checked = autoSync,
                        onCheckedChange = { autoSync = it }
                    )

                    if (autoSync) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(12 to "每 12 小時", 24 to "每 24 小時", 72 to "每 3 天").forEach { (hrs, label) ->
                                FilterChip(
                                    selected = syncInterval == hrs,
                                    onClick = { syncInterval = hrs },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "上次狀態：${settings.lastSyncStatus}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (settings.lastSyncTime > 0L) {
                        Text(
                            text = "上次執行：${formatTimestamp(settings.lastSyncTime)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveSyncConfig(syncUrl, autoSync, syncInterval) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("儲存同步設定")
                        }
                        Button(
                            onClick = {
                                onSaveSyncConfig(syncUrl, autoSync, syncInterval)
                                onSyncNow()
                            },
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("同步中…")
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("立即同步")
                            }
                        }
                    }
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
                    Text(
                        text = "可擴充線上查詢 API（選用）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "若本地資料庫查無此號碼，響鈴時會先在 50ms 內顯示號碼歸屬與特徵分析，並同時非同步呼叫此 API；若在逾時內回傳即自動更新懸浮卡並快取至本地。",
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

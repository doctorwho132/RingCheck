package com.ringcheck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringcheck.app.data.AppSettings
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.ui.PermissionStatus
import com.ringcheck.app.ui.components.LookupResultCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    settings: AppSettings,
    permissionStatus: PermissionStatus,
    dbEntryCount: Int,
    totalCallLogs: Int,
    riskCallLogs: Int,
    isOverlayShowing: Boolean,
    lastActiveResult: LookupResult?,
    onToggleDetection: (Boolean) -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onSimulateCall: (number: String?, isHidden: Boolean) -> Unit,
    onDismissSimulatedCall: () -> Unit
) {
    var simNumberInput by remember { mutableStateOf("0900000165") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Protection Status Card
        item {
            val active = settings.detectionEnabled && permissionStatus.isCoreReady
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (active) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = when {
                                        !settings.detectionEnabled -> "來電偵測已暫停"
                                        permissionStatus.isCoreReady -> "響查防護運作中"
                                        else -> "尚未完成必要權限設定"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "僅提示不攔截・響鈴即時辨識・接聽自動隱藏",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.detectionEnabled,
                            onCheckedChange = onToggleDetection
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatChip(
                            label = "本地資料庫",
                            value = "$dbEntryCount 筆",
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = "累計偵測",
                            value = "$totalCallLogs 通",
                            modifier = Modifier.weight(1f)
                        )
                        StatChip(
                            label = "風險提醒",
                            value = "$riskCallLogs 次",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. One-Tap Permission & Role Onboarding Checklist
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
                            text = "權限與系統角色設定",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${permissionStatus.grantedCount}/${permissionStatus.totalCount} 已就緒",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (permissionStatus.grantedCount == permissionStatus.totalCount) {
                                Color(0xFF16A34A)
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    PermissionRow(
                        title = "預設來電過濾應用程式（必要）",
                        subtitle = "Android 10+ 官方 API，背景接收陌生來電號碼進行檢測",
                        granted = permissionStatus.hasCallScreeningRole,
                        actionLabel = "設為預設",
                        onAction = onRequestCallScreeningRole
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    PermissionRow(
                        title = "顯示在其他應用程式上層（懸浮窗）",
                        subtitle = "來電響鈴時顯示可拖曳的即時辨識卡片（未授權將降級為通知）",
                        granted = permissionStatus.hasOverlayPermission,
                        actionLabel = "前往授權",
                        onAction = onRequestOverlayPermission
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    PermissionRow(
                        title = "電話狀態（自動關閉懸浮窗）",
                        subtitle = "偵測接聽或掛斷事件，落實最不打擾自動消失",
                        granted = permissionStatus.hasPhoneStatePermission,
                        actionLabel = "授權",
                        onAction = onRequestRuntimePermissions
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    PermissionRow(
                        title = "通訊錄權限（略過熟人聯絡人）",
                        subtitle = "已在手機聯絡人的來電自動略過不彈窗",
                        granted = permissionStatus.hasContactsPermission,
                        actionLabel = "授權",
                        onAction = onRequestRuntimePermissions
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    PermissionRow(
                        title = "通知權限（無懸浮窗降級提醒）",
                        subtitle = "未開啟懸浮權限時改用高優先彈出通知顯示結果",
                        granted = permissionStatus.hasNotificationPermission,
                        actionLabel = "授權",
                        onAction = onRequestRuntimePermissions
                    )
                }
            }
        }

        // 3. Built-in Incoming Call Simulator
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "模擬來電測試",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "無需實際撥號即可測試本地比對、境外變造警示、懸浮卡片或降級通知效果。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                simNumberInput = "0900000165"
                                onSimulateCall("0900000165", false)
                            },
                            label = { Text("詐騙示範號") }
                        )
                        AssistChip(
                            onClick = {
                                simNumberInput = "0221234567"
                                onSimulateCall("0221234567", false)
                            },
                            label = { Text("推銷電話") }
                        )
                        AssistChip(
                            onClick = {
                                simNumberInput = "+886221821988"
                                onSimulateCall("+886221821988", false)
                            },
                            label = { Text("+886 變造冒用銀行") }
                        )
                        AssistChip(
                            onClick = {
                                simNumberInput = "+85512345678"
                                onSimulateCall("+85512345678", false)
                            },
                            label = { Text("境外號碼") }
                        )
                        AssistChip(
                            onClick = {
                                onSimulateCall(null, true)
                            },
                            label = { Text("未顯示號碼") }
                        )
                        AssistChip(
                            onClick = {
                                simNumberInput = "0221821988"
                                onSimulateCall("0221821988", false)
                            },
                            label = { Text("玉山銀行客服") }
                        )
                        AssistChip(
                            onClick = {
                                simNumberInput = "0423456789"
                                onSimulateCall("0423456789", false)
                            },
                            label = { Text("未知台中號碼") }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = simNumberInput,
                        onValueChange = { simNumberInput = it },
                        label = { Text("自訂測試號碼") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onSimulateCall(simNumberInput, false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("模擬來電響鈴")
                        }

                        if (isOverlayShowing || lastActiveResult != null) {
                            OutlinedButton(
                                onClick = onDismissSimulatedCall,
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                            ) {
                                Icon(Icons.Default.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("模擬接聽／掛斷")
                            }
                        }
                    }

                    if (lastActiveResult != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "最近一次偵測預覽",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LookupResultCard(result = lastActiveResult)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) Color(0xFF16A34A) else Color(0xFFD97706),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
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
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            Text(
                text = "已啟用",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF16A34A),
                fontWeight = FontWeight.Bold
            )
        } else {
            FilledTonalButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

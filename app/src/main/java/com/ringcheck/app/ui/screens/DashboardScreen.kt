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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringcheck.app.data.AppSettings
import com.ringcheck.app.data.db.CallLogEntity
import com.ringcheck.app.domain.RiskLevel
import com.ringcheck.app.ui.PermissionStatus
import com.ringcheck.app.ui.components.RiskBadge
import com.ringcheck.app.ui.components.formatTimestamp

@Composable
fun DashboardScreen(
    settings: AppSettings,
    permissionStatus: PermissionStatus,
    dbEntryCount: Int,
    totalCallLogs: Int,
    riskCallLogs: Int,
    recentLogs: List<CallLogEntity>,
    isSyncing: Boolean,
    onToggleDetection: (Boolean) -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onSyncAllNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val enabledFeedsCount = settings.feeds.count { it.enabled }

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
                            label = "本地號碼庫",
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

        // 2. Database Sync Summary Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "資料庫同步狀態",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(onClick = onOpenSettings) {
                            Text("管理來源 ($enabledFeedsCount/${settings.feeds.size})")
                        }
                    }

                    Text(
                        text = settings.lastSyncStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (settings.lastSyncTime > 0L) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "上次同步：${formatTimestamp(settings.lastSyncTime)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onSyncAllNow,
                        enabled = !isSyncing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在更新公開資料庫…")
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("立即同步已啟用資料庫")
                        }
                    }
                }
            }
        }

        // 3. One-Tap Permission & Role Onboarding Checklist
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

        // 4. Recent Incoming Call Summary (up to 3 latest)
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
                            text = "最近來電偵測",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (recentLogs.isNotEmpty()) {
                            TextButton(onClick = onOpenHistory) {
                                Text("查看全部")
                            }
                        }
                    }

                    val preview = recentLogs.take(3)
                    if (preview.isEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "目前尚無陌生來電紀錄。完成上方權限設定後，當有非聯絡人來電時會自動即時辨識並記錄於此。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        preview.forEachIndexed { idx, log ->
                            if (idx > 0) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = log.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${log.phoneNumber}  •  ${formatTimestamp(log.timestamp)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                RiskBadge(riskLevel = RiskLevel.fromString(log.riskLevel))
                            }
                        }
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

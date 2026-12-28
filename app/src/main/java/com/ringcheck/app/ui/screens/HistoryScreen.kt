package com.ringcheck.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringcheck.app.data.db.CallLogEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.RiskLevel
import com.ringcheck.app.ui.ExternalLookupHelper
import com.ringcheck.app.ui.components.RiskBadge
import com.ringcheck.app.ui.components.TagNumberBottomSheet
import com.ringcheck.app.ui.components.formatTimestamp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    logs: List<CallLogEntity>,
    onTagNumber: (number: String, label: String, category: CallerCategory, risk: RiskLevel, note: String) -> Unit,
    onClearAll: () -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf<RiskLevel?>(null) }
    var editingLog by remember { mutableStateOf<CallLogEntity?>(null) }

    val filteredLogs = remember(logs, selectedFilter) {
        if (selectedFilter == null) logs
        else logs.filter { RiskLevel.fromString(it.riskLevel) == selectedFilter }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "來電檢測紀錄",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "點擊紀錄可標記標籤，或一鍵網頁反查與回報至社群庫",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (logs.isNotEmpty()) {
                IconButton(onClick = onClearAll) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "清除紀錄"
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text("全部 (${logs.size})") }
                )
            }
            items(listOf(RiskLevel.HIGH, RiskLevel.MEDIUM, RiskLevel.CAUTION, RiskLevel.SAFE, RiskLevel.UNKNOWN)) { level ->
                FilterChip(
                    selected = selectedFilter == level,
                    onClick = { selectedFilter = if (selectedFilter == level) null else level },
                    label = { Text(level.displayName) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "尚無符合條件的檢測紀錄\n當有陌生來電時，響查會自動記錄辨識結果並顯示於此。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredLogs, key = { it.id }) { log ->
                    val risk = RiskLevel.fromString(log.riskLevel)
                    val source = DataSourceType.fromString(log.source)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = log.normalizedNumber != "HIDDEN") {
                                editingLog = log
                            },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RiskBadge(riskLevel = risk)
                                Text(
                                    text = formatTimestamp(log.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = log.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${log.phoneNumber}  •  ${log.regionInfo}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (log.normalizedNumber != "HIDDEN") {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "標記號碼",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (log.detailNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = log.detailNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "來源：${source.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (log.normalizedNumber != "HIDDEN") {
                                Spacer(modifier = Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    TextButton(
                                        onClick = { ExternalLookupHelper.openGoogleSearch(context, log.normalizedNumber) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Google", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = { ExternalLookupHelper.openTellowsTaiwan(context, log.normalizedNumber) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Tellows", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = {
                                            ExternalLookupHelper.openCommunityReport(
                                                context = context,
                                                rawNumber = log.normalizedNumber,
                                                label = if (risk == RiskLevel.UNKNOWN) "" else log.label,
                                                category = CallerCategory.fromString(log.category).let {
                                                    if (it == CallerCategory.UNKNOWN) CallerCategory.SCAM else it
                                                },
                                                riskLevel = if (risk == RiskLevel.UNKNOWN) RiskLevel.HIGH else risk,
                                                note = log.detailNote
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("回報社群", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingLog?.let { log ->
        TagNumberBottomSheet(
            initialNumber = log.normalizedNumber,
            initialLabel = if (RiskLevel.fromString(log.riskLevel) == RiskLevel.UNKNOWN) "" else log.label,
            initialCategory = CallerCategory.fromString(log.category).let {
                if (it == CallerCategory.UNKNOWN) CallerCategory.SCAM else it
            },
            initialRisk = RiskLevel.fromString(log.riskLevel).let {
                if (it == RiskLevel.UNKNOWN) RiskLevel.HIGH else it
            },
            initialNote = log.detailNote,
            allowNumberEdit = false,
            onDismiss = { editingLog = null },
            onSave = onTagNumber
        )
    }
}

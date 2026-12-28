package com.ringcheck.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.domain.RiskLevel
import com.ringcheck.app.ui.theme.riskPaletteFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RiskBadge(
    riskLevel: RiskLevel,
    modifier: Modifier = Modifier
) {
    val palette = riskPaletteFor(riskLevel)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.container)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = riskLevel.displayName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = palette.onContainer
        )
    }
}

@Composable
fun LookupResultCard(
    result: LookupResult,
    onTagClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = riskPaletteFor(result.riskLevel)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, palette.accent.copy(alpha = 0.7f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RiskBadge(riskLevel = result.riskLevel)
                if (result.isOnlineChecking) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "查詢線上 API…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = result.source.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = result.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = buildString {
                    append(result.displayNumber)
                    if (result.regionInfo.isNotBlank()) {
                        append("  •  ").append(result.regionInfo)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (result.detailNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = result.detailNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (onTagClick != null && result.normalizedNumber != "HIDDEN") {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onTagClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("標記或回報此號碼")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TagNumberBottomSheet(
    initialNumber: String,
    initialLabel: String = "",
    initialCategory: CallerCategory = CallerCategory.SCAM,
    initialRisk: RiskLevel = RiskLevel.HIGH,
    initialNote: String = "",
    allowNumberEdit: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (number: String, label: String, category: CallerCategory, risk: RiskLevel, note: String) -> Unit
) {
    var number by remember { mutableStateOf(initialNumber) }
    var label by remember { mutableStateOf(initialLabel) }
    var category by remember { mutableStateOf(initialCategory) }
    var risk by remember { mutableStateOf(initialRisk) }
    var note by remember { mutableStateOf(initialNote) }

    val selectableCategories = listOf(
        CallerCategory.SCAM,
        CallerCategory.TELEMARKETING,
        CallerCategory.SUSPICIOUS_FOREIGN,
        CallerCategory.BANK,
        CallerCategory.MEDICAL,
        CallerCategory.GOVERNMENT,
        CallerCategory.DELIVERY,
        CallerCategory.BUSINESS,
        CallerCategory.USER_TAG
    )

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = if (allowNumberEdit) "新增或編輯本地號碼標記" else "標記號碼標籤",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = number,
                onValueChange = { if (allowNumberEdit) number = it },
                enabled = allowNumberEdit,
                label = { Text("電話號碼") },
                placeholder = { Text("例如 0912345678 或 +886223456789") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("顯示標籤名稱") },
                placeholder = { Text("例如：假冒銀行客服、房仲推銷、常用宅配") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text("分類", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectableCategories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = {
                            category = cat
                            if (cat != CallerCategory.USER_TAG) {
                                risk = cat.defaultRisk
                            }
                        },
                        label = { Text(cat.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("風險等級", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(RiskLevel.HIGH, RiskLevel.MEDIUM, RiskLevel.CAUTION, RiskLevel.SAFE).forEach { r ->
                    FilterChip(
                        selected = risk == r,
                        onClick = { risk = r },
                        label = { Text(r.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("備註說明（選填）") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        onSave(number, label, category, risk, note)
                        onDismiss()
                    },
                    enabled = number.isNotBlank() && label.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("儲存標記")
                }
            }
        }
    }
}

fun formatTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "尚未紀錄"
    val sdf = SimpleDateFormat("MM/dd HH:mm", Locale.TAIWAN)
    return sdf.format(Date(timestamp))
}

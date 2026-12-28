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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringcheck.app.data.db.PhoneEntryEntity
import com.ringcheck.app.domain.CallerCategory
import com.ringcheck.app.domain.DataSourceType
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.domain.RiskLevel
import com.ringcheck.app.ui.components.LookupResultCard
import com.ringcheck.app.ui.components.RiskBadge
import com.ringcheck.app.ui.components.TagNumberBottomSheet

@Composable
fun LookupScreen(
    entries: List<PhoneEntryEntity>,
    totalDbCount: Int,
    searchQuery: String,
    selectedCategory: CallerCategory?,
    manualLookupResult: LookupResult?,
    onSearchQueryChange: (String) -> Unit,
    onCategoryChange: (CallerCategory?) -> Unit,
    onManualLookup: (String) -> Unit,
    onSaveEntry: (number: String, label: String, category: CallerCategory, risk: RiskLevel, note: String) -> Unit,
    onDeleteEntry: (normalizedNumber: String, feedId: String) -> Unit,
    onImportClick: () -> Unit,
    onExportJsonClick: () -> Unit,
    onExportCsvClick: () -> Unit
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<PhoneEntryEntity?>(null) }
    var taggingLookupResult by remember { mutableStateOf<LookupResult?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddSheet = true }) {
                Icon(Icons.Default.Add, contentDescription = "新增號碼標記")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "反查號碼與本地名單",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onImportClick,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("匯入", style = MaterialTheme.typography.labelMedium)
                        }
                        Column {
                            OutlinedButton(
                                onClick = { showExportMenu = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("匯出", style = MaterialTheme.typography.labelMedium)
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("匯出為 JSON 檔案") },
                                    onClick = {
                                        showExportMenu = false
                                        onExportJsonClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("匯出為 CSV 檔案") },
                                    onClick = {
                                        showExportMenu = false
                                        onExportCsvClick()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Instant reverse lookup + SQL search bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("輸入號碼反查或關鍵字搜尋全庫…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onManualLookup(searchQuery) },
                        enabled = searchQuery.isNotBlank()
                    ) {
                        Text("反查")
                    }
                }
            }

            if (manualLookupResult != null) {
                item {
                    LookupResultCard(
                        result = manualLookupResult,
                        onTagClick = { taggingLookupResult = manualLookupResult }
                    )
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { onCategoryChange(null) },
                            label = { Text("全部 ($totalDbCount)") }
                        )
                    }
                    items(
                        listOf(
                            CallerCategory.SCAM,
                            CallerCategory.TELEMARKETING,
                            CallerCategory.BANK,
                            CallerCategory.GOVERNMENT,
                            CallerCategory.SCHOOL,
                            CallerCategory.MEDICAL,
                            CallerCategory.DELIVERY,
                            CallerCategory.BUSINESS,
                            CallerCategory.USER_TAG
                        )
                    ) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onCategoryChange(if (selectedCategory == cat) null else cat) },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
            }

            item {
                Text(
                    text = if (totalDbCount > 100) {
                        "依優先權顯示前 ${entries.size} 筆（本機資料庫共 $totalDbCount 筆，輸入關鍵字或號碼可即時搜尋全庫）"
                    } else {
                        "共顯示 ${entries.size} 筆資料"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(entries, key = { "${it.normalizedNumber}_${it.feedId}" }) { entry ->
                val risk = RiskLevel.fromString(entry.riskLevel)
                val source = DataSourceType.fromString(entry.source)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RiskBadge(riskLevel = risk)
                            Row {
                                IconButton(
                                    onClick = { editingEntry = entry },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "編輯",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteEntry(entry.normalizedNumber, entry.feedId) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "刪除",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = entry.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${entry.normalizedNumber}  •  ${source.displayName}（${entry.feedId}）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (entry.note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = entry.note,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }

    if (showAddSheet) {
        TagNumberBottomSheet(
            initialNumber = searchQuery.filter { it.isDigit() || it == '+' },
            allowNumberEdit = true,
            onDismiss = { showAddSheet = false },
            onSave = onSaveEntry
        )
    }

    editingEntry?.let { entry ->
        TagNumberBottomSheet(
            initialNumber = entry.normalizedNumber,
            initialLabel = entry.label,
            initialCategory = CallerCategory.fromString(entry.category),
            initialRisk = RiskLevel.fromString(entry.riskLevel),
            initialNote = entry.note,
            allowNumberEdit = false,
            onDismiss = { editingEntry = null },
            onSave = onSaveEntry
        )
    }

    taggingLookupResult?.let { result ->
        TagNumberBottomSheet(
            initialNumber = result.normalizedNumber,
            initialLabel = if (result.riskLevel == RiskLevel.UNKNOWN) "" else result.label,
            initialCategory = if (result.category == CallerCategory.UNKNOWN) CallerCategory.SCAM else result.category,
            initialRisk = if (result.riskLevel == RiskLevel.UNKNOWN) RiskLevel.HIGH else result.riskLevel,
            initialNote = result.detailNote,
            allowNumberEdit = false,
            onDismiss = { taggingLookupResult = null },
            onSave = { number, label, category, risk, note ->
                onSaveEntry(number, label, category, risk, note)
                onManualLookup(number)
            }
        )
    }
}

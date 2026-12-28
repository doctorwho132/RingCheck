package com.ringcheck.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ringcheck.app.ui.PermissionHelper
import com.ringcheck.app.ui.RingCheckViewModel
import com.ringcheck.app.ui.screens.DashboardScreen
import com.ringcheck.app.ui.screens.HistoryScreen
import com.ringcheck.app.ui.screens.LookupScreen
import com.ringcheck.app.ui.screens.SettingsScreen
import com.ringcheck.app.ui.theme.RingCheckTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: RingCheckViewModel by viewModels {
        RingCheckViewModel.Factory((application as RingCheckApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RingCheckTheme {
                RingCheckApp(viewModel = viewModel)
            }
        }
    }
}

private enum class NavTab(val label: String, val icon: ImageVector) {
    DASHBOARD("首頁", Icons.Default.Shield),
    HISTORY("紀錄", Icons.Default.History),
    LOOKUP("查號", Icons.Default.Search),
    SETTINGS("設定", Icons.Default.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RingCheckApp(viewModel: RingCheckViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var permissionStatus by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val dbEntryCount by viewModel.dbEntryCount.collectAsStateWithLifecycle()
    val feedCounts by viewModel.feedCounts.collectAsStateWithLifecycle()
    val totalCallLogs by viewModel.totalCallLogs.collectAsStateWithLifecycle()
    val riskCallLogs by viewModel.riskCallLogs.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val filteredEntries by viewModel.filteredEntries.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val manualLookupResult by viewModel.manualLookupResult.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncingFeedId by viewModel.syncingFeedId.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionStatus = PermissionHelper.checkAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        permissionStatus = PermissionHelper.checkAll(context)
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        permissionStatus = PermissionHelper.checkAll(context)
    }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionStatus = PermissionHelper.checkAll(context)
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (content != null) {
                    viewModel.importListContent(content)
                } else {
                    viewModel.showMessage("讀取匯入檔案失敗")
                }
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = viewModel.buildExportJson()
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(payload)
                        }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                viewModel.showMessage(if (ok) "已匯出 JSON 名單檔" else "匯出 JSON 失敗")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = viewModel.buildExportCsv()
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(payload)
                        }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                viewModel.showMessage(if (ok) "已匯出 CSV 名單檔" else "匯出 CSV 失敗")
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "響查 RingCheck",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavTab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (NavTab.entries[selectedTab]) {
                NavTab.DASHBOARD -> DashboardScreen(
                    settings = settings,
                    permissionStatus = permissionStatus,
                    dbEntryCount = dbEntryCount,
                    totalCallLogs = totalCallLogs,
                    riskCallLogs = riskCallLogs,
                    recentLogs = recentLogs,
                    isSyncing = isSyncing,
                    onToggleDetection = viewModel::setDetectionEnabled,
                    onRequestCallScreeningRole = {
                        val intent = PermissionHelper.createCallScreeningRoleIntent(context)
                        if (intent != null) {
                            roleLauncher.launch(intent)
                        } else {
                            viewModel.showMessage("此裝置不支援來電過濾角色設定")
                        }
                    },
                    onRequestOverlayPermission = {
                        overlayLauncher.launch(PermissionHelper.createOverlaySettingsIntent(context))
                    },
                    onRequestRuntimePermissions = {
                        runtimePermLauncher.launch(PermissionHelper.runtimePermissionsToRequest())
                    },
                    onSyncAllNow = viewModel::syncAllFeeds,
                    onOpenSettings = { selectedTab = NavTab.SETTINGS.ordinal },
                    onOpenHistory = { selectedTab = NavTab.HISTORY.ordinal }
                )

                NavTab.HISTORY -> HistoryScreen(
                    logs = recentLogs,
                    onTagNumber = viewModel::saveCustomEntry,
                    onClearAll = viewModel::clearCallHistory
                )

                NavTab.LOOKUP -> LookupScreen(
                    entries = filteredEntries,
                    totalDbCount = dbEntryCount,
                    searchQuery = searchQuery,
                    selectedCategory = selectedCategory,
                    manualLookupResult = manualLookupResult,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onCategoryChange = viewModel::updateSelectedCategory,
                    onManualLookup = viewModel::performManualLookup,
                    onSaveEntry = viewModel::saveCustomEntry,
                    onDeleteEntry = viewModel::deleteEntry,
                    onImportClick = {
                        importFileLauncher.launch(arrayOf("application/json", "text/csv", "text/plain", "*/*"))
                    },
                    onExportJsonClick = { exportJsonLauncher.launch("ringcheck_numbers.json") },
                    onExportCsvClick = { exportCsvLauncher.launch("ringcheck_numbers.csv") }
                )

                NavTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    feedCounts = feedCounts,
                    isSyncing = isSyncing,
                    syncingFeedId = syncingFeedId,
                    onToggleSkipContacts = viewModel::setSkipContacts,
                    onToggleWarnHidden = viewModel::setWarnHiddenNumber,
                    onToggleWarnForeign = viewModel::setWarnSuspiciousForeign,
                    onToggleWarnHighRiskPrefixes = viewModel::setWarnHighRiskPrefixes,
                    onToggleFallbackNotification = viewModel::setFallbackNotification,
                    onToggleFeed = viewModel::toggleFeed,
                    onSyncFeed = viewModel::syncSingleFeed,
                    onSyncAllFeeds = viewModel::syncAllFeeds,
                    onAddCustomFeed = viewModel::addCustomFeed,
                    onRemoveCustomFeed = viewModel::removeCustomFeed,
                    onSaveSyncSchedule = viewModel::saveSyncSchedule,
                    onSaveOnlineApiConfig = viewModel::saveOnlineApiSettings,
                    onTestOnlineApi = viewModel::testOnlineApi
                )
            }
        }
    }
}

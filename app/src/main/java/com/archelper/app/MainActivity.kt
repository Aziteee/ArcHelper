package com.archelper.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.archelper.app.core.data.ThemeMode
import com.archelper.app.ui.MainTab
import com.archelper.app.ui.MainViewModel
import com.archelper.app.ui.b50.B50Screen
import com.archelper.app.ui.completion.CompletionScreen
import com.archelper.app.ui.ocr.OcrScreen
import com.archelper.app.ui.settings.SettingsScreen
import com.archelper.app.ui.theme.ArcHelperTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settingsState by viewModel.settingsState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (settingsState.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT
                    ) { useDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        AndroidColor.argb(0xe6, 0xFF, 0xFF, 0xFF),
                        AndroidColor.argb(0x80, 0x1b, 0x1b, 0x1b)
                    ) { useDarkTheme }
                )
            }

            ArcHelperTheme(
                darkTheme = useDarkTheme,
                dynamicColor = settingsState.dynamicColorEnabled
            ) {
                ArcHelperApp(
                    viewModel = viewModel,
                    onShareImageUri = { uri, title -> sharePngReport(uri, title) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            } ?: intent.clipData?.let { clip ->
                if (clip.itemCount > 0) clip.getItemAt(0).uri else null
            }

            if (uri != null) {
                viewModel.onImageSelectedOrShared(uri, switchToOcrTab = true)
            }
        }
    }

    private fun sharePngReport(uri: Uri, chooserTitle: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArcHelperApp(
    viewModel: MainViewModel,
    onShareImageUri: (Uri, String) -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val b50State by viewModel.b50State.collectAsState()
    val scoreHistories by viewModel.scoreHistories.collectAsState()
    val completionState by viewModel.completionState.collectAsState()
    val ocrState by viewModel.ocrState.collectAsState()
    val settingsState by viewModel.settingsState.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(b50State.statusMessage) {
        val message = b50State.statusMessage
        if (!message.isNullOrBlank()) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearB50StatusMessage()
        }
    }

    LaunchedEffect(completionState.statusMessage) {
        val message = completionState.statusMessage
        if (!message.isNullOrBlank()) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearCompletionStatusMessage()
        }
    }

    LaunchedEffect(settingsState.message) {
        val message = settingsState.message
        if (!message.isNullOrBlank()) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearSettingsMessage()
        }
    }

    val st3Picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importSt3FromUri(uri)
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.onImageSelectedOrShared(uri, switchToOcrTab = false)
    }

    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = activeTab.title,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        bottomBar = {
            if (!isWideScreen) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(tabIcon(tab), contentDescription = tab.title) },
                            label = { Text(tab.title) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isWideScreen) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    MainTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(tabIcon(tab), contentDescription = tab.title) },
                            label = { Text(tab.title) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                when (activeTab) {
                    MainTab.B50 -> B50Screen(
                        state = b50State,
                        scoreHistories = scoreHistories,
                        onExtractRoot = { viewModel.extractSt3ViaRoot() },
                        onPickSt3File = { st3Picker.launch(arrayOf("*/*")) },
                        onExportReport = {
                            viewModel.exportB50Report { uri ->
                                onShareImageUri(uri, "分享 Arcaea B50 报告")
                            }
                        },
                        onFilterChange = { viewModel.setB50Filter(it) },
                        onSearchChange = { viewModel.setB50Search(it) },
                        onDismissMessages = { viewModel.clearB50Messages() },
                        onSimulateTargetImpact = { chart, target, isClear ->
                            viewModel.simulateChartTargetImpact(chart, target, isClear)
                        },
                        onSaveLocalScore = { chart, score, clear, pure, shiny, far, lost ->
                            viewModel.saveLocalScoreOverride(chart, score, clear, pure, shiny, far, lost)
                        },
                        onDeleteLocalOverride = { chart ->
                            viewModel.deleteLocalScoreOverride(chart)
                        },
                        onSnapshotPtt = { note -> viewModel.snapshotCurrentPtt(note) },
                        onAddManualPtt = { ptt, note -> viewModel.addManualPttRecord(ptt, note) },
                        onDeletePttHistory = { id -> viewModel.deletePttHistoryRecord(id) },
                        onClearPttHistory = { viewModel.clearPttHistory() },
                        onTogglePttHistoryExpanded = { viewModel.togglePttHistoryExpanded() },
                        onDeleteScoreHistory = { key, id ->
                            viewModel.deleteChartScoreHistory(key, id)
                        }
                    )
                    MainTab.COMPLETION -> CompletionScreen(
                        state = completionState,
                        scoreHistories = scoreHistories,
                        isLoadingSt3 = b50State.isLoading,
                        chartDbVersion = settingsState.chartDbVersion,
                        onExtractRoot = { viewModel.extractSt3ViaRoot() },
                        onPickSt3File = { st3Picker.launch(arrayOf("*/*")) },
                        onExportCompletion = {
                            viewModel.exportCompletionReport { uri ->
                                onShareImageUri(uri, "分享 Arcaea 完成表")
                            }
                        },
                        onRangeChange = { upper, lower -> viewModel.setCompletionRange(upper, lower) },
                        onToggleHideUnplayed = { viewModel.toggleCompletionHideUnplayed() },
                        onDifficultyFilterChange = { viewModel.setCompletionDifficultyFilter(it) },
                        onSortModeChange = { viewModel.setCompletionSortMode(it) },
                        onSearchChange = { viewModel.setCompletionSearch(it) },
                        onToggleSectionCollapsed = { viewModel.toggleCompletionSectionCollapsed(it) },
                        onSetAllCollapsed = { viewModel.setAllCompletionSectionsCollapsed(it) },
                        onDismissError = { viewModel.clearCompletionMessages() },
                        onSimulateTargetImpact = { chart, target, isClear ->
                            viewModel.simulateChartTargetImpact(chart, target, isClear)
                        },
                        onSaveLocalScore = { chart, score, clear, pure, shiny, far, lost ->
                            viewModel.saveLocalScoreOverride(chart, score, clear, pure, shiny, far, lost)
                        },
                        onDeleteLocalOverride = { chart ->
                            viewModel.deleteLocalScoreOverride(chart)
                        },
                        onDeleteScoreHistory = { key, id ->
                            viewModel.deleteChartScoreHistory(key, id)
                        },
                        onFindB50Rank = { key -> viewModel.findB50Rank(key) }
                    )
                    MainTab.OCR -> OcrScreen(
                        state = ocrState,
                        onPickImage = { imagePicker.launch("image/*") },
                        onRetryOcr = { viewModel.retryLastOcr() },
                        onSelectCandidate = { viewModel.selectCandidateChart(it) },
                        onScoreChange = { viewModel.updateOcrScore(it) },
                        onClearStatusChange = { viewModel.updateOcrClearStatus(it) },
                        onSearchCharts = { viewModel.searchAllCharts(it) }
                    )
                    MainTab.SETTINGS -> SettingsScreen(
                        state = settingsState,
                        onSaveSettings = { key, pkg -> viewModel.saveSettings(key, pkg) },
                        onAutoReadSt3OnLaunchChange = { viewModel.setAutoReadSt3OnLaunch(it) },
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        onDynamicColorChange = { viewModel.setDynamicColor(it) },
                        onUpdateChartDb = { viewModel.updateChartDatabase() },
                        onClearLocalOverrides = { viewModel.clearAllLocalScoreOverrides() },
                        onClearPttHistory = { viewModel.clearPttHistory() },
                        onClearScoreHistory = { viewModel.clearAllScoreHistory() }
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab) = when (tab) {
    MainTab.B50 -> Icons.Default.Assessment
    MainTab.COMPLETION -> Icons.Default.GridView
    MainTab.OCR -> Icons.Default.DocumentScanner
    MainTab.SETTINGS -> Icons.Default.Settings
}

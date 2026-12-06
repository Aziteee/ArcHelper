package com.archelper.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import com.archelper.app.ui.MainTab
import com.archelper.app.ui.MainViewModel
import com.archelper.app.ui.b50.B50Screen
import com.archelper.app.ui.ocr.OcrScreen
import com.archelper.app.ui.settings.SettingsScreen
import com.archelper.app.ui.theme.ArcBg
import com.archelper.app.ui.theme.ArcHelperTheme
import com.archelper.app.ui.theme.ArcSurface

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            ArcHelperTheme {
                ArcHelperApp(
                    viewModel = viewModel,
                    onShareImageUri = { uri -> sharePngReport(uri) }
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

    private fun sharePngReport(uri: Uri) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "分享 Arcaea B50 报告"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArcHelperApp(
    viewModel: MainViewModel,
    onShareImageUri: (Uri) -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val b50State by viewModel.b50State.collectAsState()
    val ocrState by viewModel.ocrState.collectAsState()
    val settingsState by viewModel.settingsState.collectAsState()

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
        containerColor = ArcBg,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "ArcHelper · ${activeTab.title}",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = ArcSurface
                )
            )
        },
        bottomBar = {
            if (!isWideScreen) {
                NavigationBar(containerColor = ArcSurface) {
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
                NavigationRail(containerColor = ArcSurface) {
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
                        onExtractRoot = { viewModel.extractSt3ViaRoot() },
                        onPickSt3File = { st3Picker.launch(arrayOf("*/*")) },
                        onExportReport = { viewModel.exportB50Report(onShareImageUri) },
                        onFilterChange = { viewModel.setB50Filter(it) },
                        onSearchChange = { viewModel.setB50Search(it) },
                        onDismissMessages = { viewModel.clearB50Messages() }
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
                        onCheckRoot = { viewModel.checkRoot() },
                        onUpdateChartDb = { viewModel.updateChartDatabase() }
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab) = when (tab) {
    MainTab.B50 -> Icons.Default.Assessment
    MainTab.OCR -> Icons.Default.DocumentScanner
    MainTab.SETTINGS -> Icons.Default.Settings
}

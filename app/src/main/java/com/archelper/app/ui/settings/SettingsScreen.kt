package com.archelper.app.ui.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.archelper.app.BuildConfig
import com.archelper.app.core.data.ThemeMode
import com.archelper.app.ui.SettingsUiState

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onSaveSettings: (apiKey: String, arcaeaPackage: String) -> Unit,
    onAutoReadSt3OnLaunchChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onUpdateChartDb: () -> Unit,
    onClearLocalOverrides: () -> Unit = {},
    onClearPttHistory: () -> Unit = {},
    onClearScoreHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var apiKeyInput by remember(state.deepSeekApiKey) { mutableStateOf(state.deepSeekApiKey) }
    var pkgInput by remember(state.arcaeaPackage) { mutableStateOf(state.arcaeaPackage) }
    var showKey by remember { mutableStateOf(false) }
    var showClearOverridesConfirm by remember { mutableStateOf(false) }
    var showClearPttHistoryConfirm by remember { mutableStateOf(false) }
    var showClearScoreHistoryConfirm by remember { mutableStateOf(false) }

    val colorScheme = MaterialTheme.colorScheme
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Appearance & Theme card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsCardHeader(icon = Icons.Default.Palette, title = "外观与主题")

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("动态取色 (Material You)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (supportsDynamicColor) {
                                "从系统壁纸提取主题强调色"
                            } else {
                                "需要 Android 12 及以上系统，当前使用默认配色"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.dynamicColorEnabled && supportsDynamicColor,
                        onCheckedChange = onDynamicColorChange,
                        enabled = supportsDynamicColor
                    )
                }
            }
        }

        // DeepSeek & Game package settings
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsCardHeader(icon = Icons.Default.Tune, title = "API 与游戏配置")

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("DeepSeek API Key") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "显示/隐藏"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pkgInput,
                    onValueChange = { pkgInput = it },
                    label = { Text("Arcaea 应用包名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(onClick = { onSaveSettings(apiKeyInput, pkgInput) }) {
                    Text("保存设置")
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "启动时自动读取 ST3 存档",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "每次打开软件时自动通过 Root 读取最新的本地 ST3 存档",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.autoReadSt3OnLaunch,
                        onCheckedChange = onAutoReadSt3OnLaunchChange
                    )
                }

                if (state.message != null) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.primary
                    )
                }
            }
        }

        // Chart database card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsCardHeader(icon = Icons.Default.LibraryMusic, title = "曲目定数数据库")
                Text(
                    "当前版本：v${state.chartDbVersion.ifBlank { "未知" }}（更新日期 ${state.chartDbUpdatedAt.ifBlank { "-" }}）· 共 ${state.chartCount} 张谱面",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                Text(
                    "数据来源：SmartRTE/SmartRTE.github.io",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onUpdateChartDb, enabled = !state.isUpdatingDb) {
                    if (state.isUpdatingDb) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("在线更新最新定数表")
                }
            }
        }

        // Local score override records card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsCardHeader(icon = Icons.Default.History, title = "本地分数记录")
                Text(
                    "当前已保存 ${state.localOverrideCount} 条手动修改/本地最高记录。" +
                        "导入新的 ST3 存档时，低于记录的分数会沿用本地记录，高于记录的分数会自动覆盖。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { showClearOverridesConfirm = true },
                    enabled = state.localOverrideCount > 0
                ) {
                    Text("清空本地分数记录 (${state.localOverrideCount})")
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                Text(
                    "历史折线记录：PTT 历史 ${state.pttHistoryCount} 条 · 单曲历史 ${state.scoreHistoryCount} 条（覆盖 ${state.trackedChartCount} 张谱面）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showClearPttHistoryConfirm = true },
                        enabled = state.pttHistoryCount > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("清空 PTT 历史", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showClearScoreHistoryConfirm = true },
                        enabled = state.scoreHistoryCount > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("清空单曲历史", maxLines = 1)
                    }
                }
            }
        }

        // About & acknowledgements card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsCardHeader(icon = Icons.Default.Info, title = "关于")

                Text(
                    text = "ArcHelper v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )

                AboutLinkRow(
                    title = "开源仓库",
                    subtitle = REPO_URL,
                    onClick = { runCatching { uriHandler.openUri(REPO_URL) } }
                )

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                Text(
                    text = "数据致谢",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )

                AboutLinkRow(
                    title = "SmartRTE/SmartRTE.github.io",
                    subtitle = SMARTRTE_REPO_URL,
                    onClick = { runCatching { uriHandler.openUri(SMARTRTE_REPO_URL) } }
                )
            }
        }
    }

    if (showClearOverridesConfirm) {
        AlertDialog(
            onDismissRequest = { showClearOverridesConfirm = false },
            title = { Text("确认清空本地记录？") },
            text = { Text("将清除所有手动录入或记录的本地分数（共 ${state.localOverrideCount} 条），并恢复为当前 ST3 存档中的成绩。") },
            confirmButton = {
                Button(onClick = {
                    onClearLocalOverrides()
                    showClearOverridesConfirm = false
                }) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearOverridesConfirm = false }) { Text("取消") }
            }
        )
    }

    if (showClearPttHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearPttHistoryConfirm = false },
            title = { Text("确认清空 PTT 历史记录？") },
            text = { Text("将清除全部 ${state.pttHistoryCount} 条 PTT 历史折线记录，不影响当前 B50 成绩。") },
            confirmButton = {
                Button(onClick = {
                    onClearPttHistory()
                    showClearPttHistoryConfirm = false
                }) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearPttHistoryConfirm = false }) { Text("取消") }
            }
        )
    }

    if (showClearScoreHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearScoreHistoryConfirm = false },
            title = { Text("确认清空单曲分数历史？") },
            text = { Text("将清除全部 ${state.scoreHistoryCount} 条单曲历史折线记录（共 ${state.trackedChartCount} 张谱面），不影响当前 ST3 存档和本地最高分。") },
            confirmButton = {
                Button(onClick = {
                    onClearScoreHistory()
                    showClearScoreHistoryConfirm = false
                }) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearScoreHistoryConfirm = false }) { Text("取消") }
            }
        )
    }
}

private const val REPO_URL = "https://github.com/Aziteee/ArcHelper"
private const val SMARTRTE_REPO_URL = "https://github.com/SmartRTE/SmartRTE.github.io"

@Composable
private fun SettingsCardHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AboutLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.primary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "打开链接",
            tint = colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
    }
}

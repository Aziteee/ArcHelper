package com.archelper.app.ui.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.archelper.app.ui.SettingsUiState
import com.archelper.app.ui.theme.ArcCardBorder
import com.archelper.app.ui.theme.ArcGreen
import com.archelper.app.ui.theme.ArcRed
import com.archelper.app.ui.theme.ArcSecondary
import com.archelper.app.ui.theme.ArcSurface
import com.archelper.app.ui.theme.ArcTextSecondary

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onSaveSettings: (apiKey: String, arcaeaPackage: String) -> Unit,
    onCheckRoot: () -> Unit,
    onUpdateChartDb: () -> Unit,
    modifier: Modifier = Modifier
) {
    var apiKeyInput by remember(state.deepSeekApiKey) { mutableStateOf(state.deepSeekApiKey) }
    var pkgInput by remember(state.arcaeaPackage) { mutableStateOf(state.arcaeaPackage) }
    var showKey by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // DeepSeek & Game package settings
        Card(
            colors = CardDefaults.cardColors(containerColor = ArcSurface),
            border = BorderStroke(1.dp, ArcCardBorder),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("API 与游戏配置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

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

                if (state.message != null) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = ArcSecondary
                    )
                }
            }
        }

        // Root Zero-trace check card
        Card(
            colors = CardDefaults.cardColors(containerColor = ArcSurface),
            border = BorderStroke(1.dp, ArcCardBorder),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = ArcGreen)
                    Text("Root 零痕迹读取说明", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    "ArcHelper 通过 `su -c cat /data/data/<包名>/files/st3` 将字节流直接从标准输出管道读入" +
                        "本应用私有目录，再于本地以只读模式打开 SQLite 数据库。整个过程不会向 Arcaea 目录写入、修改或删除任何文件，" +
                        "也不会在 /sdcard 或 /data/local/tmp 留下任何临时副本。",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArcTextSecondary
                )

                OutlinedButton(onClick = onCheckRoot, enabled = !state.isCheckingRoot) {
                    if (state.isCheckingRoot) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("检测 Root 权限")
                }

                state.rootCheck?.let { chk ->
                    Surface(
                        color = (if (chk.available) ArcGreen else ArcRed).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (chk.available) "Root 可用 (${chk.identity})" else "Root 不可用",
                                fontWeight = FontWeight.Bold,
                                color = if (chk.available) ArcGreen else ArcRed
                            )
                            Text(chk.detail, style = MaterialTheme.typography.bodySmall, color = Color.White)
                        }
                    }
                }
            }
        }

        // Chart database card
        Card(
            colors = CardDefaults.cardColors(containerColor = ArcSurface),
            border = BorderStroke(1.dp, ArcCardBorder),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("曲目定数数据库", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "当前版本：v${state.chartDbVersion.ifBlank { "未知" }}（更新日期 ${state.chartDbUpdatedAt.ifBlank { "-" }}）· 共 ${state.chartCount} 张谱面",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArcTextSecondary
                )
                Text(
                    "数据来源：SmartRTE/SmartRTE.github.io (songlist + constants.json + chartmeta.json)",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArcTextSecondary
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
    }
}

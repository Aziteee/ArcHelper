package com.archelper.app.ui.ocr

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.OcrAnalysisResult
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.OcrUiState
import com.archelper.app.ui.components.SongJacketImage
import com.archelper.app.ui.theme.LocalArcColors
import com.archelper.app.ui.theme.difficultyColor
import java.io.File
import java.util.Locale

@Composable
fun OcrScreen(
    state: OcrUiState,
    onPickImage: () -> Unit,
    onRetryOcr: () -> Unit,
    onSelectCandidate: (ChartRecord) -> Unit,
    onScoreChange: (Int) -> Unit,
    onClearStatusChange: (Boolean) -> Unit,
    onSearchCharts: (String) -> List<ChartRecord>,
    modifier: Modifier = Modifier
) {
    var showRawText by remember { mutableStateOf(false) }
    var showManualSearch by remember { mutableStateOf(false) }
    var showScoreEdit by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top action card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "成绩截图 OCR 识别 & PTT 计算",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "在 Arcaea 结算页面点击「分享」并选择 ArcHelper，或手动选择一张成绩截图；" +
                        "支持立绘遮挡右侧曲名/曲师时的模糊前缀与物量联合匹配。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickImage,
                        enabled = !state.isProcessing
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("选择成绩截图")
                    }
                    if (state.cachedImagePath != null) {
                        OutlinedButton(
                            onClick = onRetryOcr,
                            enabled = !state.isProcessing
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重新识别")
                        }
                    }
                }
            }
        }

        if (state.isProcessing) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("正在调用 DeepSeek OCR 识别并匹配曲目…", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        if (state.errorMessage != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = state.errorMessage,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        if (state.cachedImagePath != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                AsyncImage(
                    model = File(state.cachedImagePath),
                    contentDescription = "待识别截图",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }

        val res = state.result
        if (res != null) {
            ResultBreakdownCard(
                res = res,
                onToggleClear = onClearStatusChange,
                onEditScore = { showScoreEdit = true },
                onOpenManualSearch = { showManualSearch = true }
            )

            CandidatesCard(
                res = res,
                onSelectCandidate = onSelectCandidate,
                onOpenManualSearch = { showManualSearch = true }
            )

            // Raw OCR text toggle
            OutlinedButton(
                onClick = { showRawText = !showRawText },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showRawText) "隐藏 OCR 原始文本" else "查看 OCR 原始文本")
            }
            AnimatedVisibility(visible = showRawText) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = res.parsed.rawText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }

    if (showScoreEdit) {
        state.result?.let { currentResult ->
            EditScoreDialog(
                initialScore = currentResult.effectiveScore,
                onDismiss = { showScoreEdit = false },
                onConfirm = {
                    onScoreChange(it)
                    showScoreEdit = false
                }
            )
        }
    }

    if (showManualSearch) {
        ManualChartSearchDialog(
            onSearch = onSearchCharts,
            onSelect = {
                onSelectCandidate(it)
                showManualSearch = false
            },
            onDismiss = { showManualSearch = false }
        )
    }
}

@Composable
private fun ResultBreakdownCard(
    res: OcrAnalysisResult,
    onToggleClear: (Boolean) -> Unit,
    onEditScore: () -> Unit,
    onOpenManualSearch: () -> Unit
) {
    val arcColors = LocalArcColors.current
    val colorScheme = MaterialTheme.colorScheme
    val chart = res.selectedChart
    Card(
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
        border = BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (chart != null) {
                    SongJacketImage(
                        chart = chart,
                        size = 72.dp,
                        borderColor = difficultyColor(chart.diff, arcColors.isDark)
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (chart != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val diffClr = difficultyColor(chart.diff, arcColors.isDark)
                            Surface(
                                color = diffClr.copy(alpha = if (arcColors.isDark) 0.25f else 0.14f),
                                border = BorderStroke(1.dp, diffClr),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "${chart.diff} ${chart.levelLabel} · 定数 ${chart.constant}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (arcColors.isDark) Color.White else diffClr,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (chart.notes != null) {
                                Text(
                                    "物量 ${chart.notes}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = chart.displayTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = chart.displayArtist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "未能自动锁定曲目",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = arcColors.gold
                        )
                        OutlinedButton(onClick = onOpenManualSearch) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("手动选择谱面")
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("单曲 PTT", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    Text(
                        text = res.playPotential?.let { PttCalculator.floorTruncate(it, 3) } ?: "--",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.primary,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // Score + Grade + Clear toggle
            Surface(
                color = colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("识别分数", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = PttCalculator.formatScore(res.effectiveScore),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Surface(
                                color = colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    res.grade,
                                    color = colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    TextButton(onClick = onEditScore) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("修改分数")
                    }
                }
            }

            // Judgements & Clear toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val p = res.parsed.pure?.toString() ?: "-"
                val f = res.parsed.far?.toString() ?: "-"
                val l = res.parsed.lost?.toString() ?: "-"
                val sumStr = res.parsed.totalNotes?.let { " (总 $it)" } ?: ""
                Text(
                    text = "PURE $p  ·  FAR $f  ·  LOST $l$sumStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (res.effectiveIsClear) "已通关 (+0.2)" else "Track Lost (+0)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (res.effectiveIsClear) arcColors.success else colorScheme.error
                    )
                    Switch(
                        checked = res.effectiveIsClear,
                        onCheckedChange = onToggleClear
                    )
                }
            }

            // B50 Impact preview if ST3 loaded
            res.b50Impact?.let { impact ->
                val deltaStr = String.format(Locale.US, "%+.3f", impact.delta)
                val rankStr = impact.newRank?.let { "位列第 #$it" } ?: "未入榜"
                val accent = if (impact.delta > 0.0) arcColors.success else colorScheme.primary
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (impact.delta > 0.0) arcColors.success else colorScheme.outlineVariant)
                ) {
                    Text(
                        text = if (impact.delta > 0.00001) {
                            "计入当前 ST3 后：$rankStr · 总 PTT ${PttCalculator.floorTruncate(impact.oldOverallPotential, 3)} → ${PttCalculator.floorTruncate(impact.newOverallPotential, 3)} ($deltaStr)"
                        } else {
                            "对比当前 ST3：$rankStr · 未超越现有该谱面最高分或未进 B50"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidatesCard(
    res: OcrAnalysisResult,
    onSelectCandidate: (ChartRecord) -> Unit,
    onOpenManualSearch: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "候选匹配曲目（点击切换）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onOpenManualSearch) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("手动搜索")
                }
            }

            if (res.candidates.isEmpty()) {
                Text(
                    "未自动匹配到候选曲目，请点击右上角「手动搜索」选择谱面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    res.candidates.forEach { cand ->
                        val selected = res.selectedChart?.key == cand.chart.key
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCandidate(cand.chart) },
                            label = {
                                Column(modifier = Modifier.padding(vertical = 2.dp)) {
                                    Text(
                                        "${cand.chart.displayTitle} [${cand.chart.diff} ${cand.chart.constant}] · ${cand.confidencePercent}%",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (cand.reasons.isNotEmpty()) {
                                        Text(
                                            cand.reasons.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditScoreDialog(
    initialScore: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var text by remember { mutableStateOf(initialScore.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改分数") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input -> text = input.filter { it.isDigit() }.take(8) },
                label = { Text("整数分数 (如 9837577)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(text.toIntOrNull() ?: initialScore) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun ManualChartSearchDialog(
    onSearch: (String) -> List<ChartRecord>,
    onSelect: (ChartRecord) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(query) { onSearch(query) }
    val arcColors = LocalArcColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手动选择谱面") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("输入曲名 / 曲师 / songId…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(matches, key = { it.key }) { chart ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(chart) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SongJacketImage(
                                    chart = chart,
                                    size = 44.dp,
                                    borderColor = difficultyColor(chart.diff, arcColors.isDark),
                                    cornerRadius = 8.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        chart.displayTitle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        chart.displayArtist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${chart.diff} ${chart.constant}",
                                    color = difficultyColor(chart.diff, arcColors.isDark),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

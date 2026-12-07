package com.archelper.app.ui.b50

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archelper.app.core.model.B50Impact
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.CompletionEntry
import com.archelper.app.core.model.PttHistoryRecord
import com.archelper.app.core.model.ScoreHistoryRecord
import com.archelper.app.core.model.ScoredChart
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.B50Filter
import com.archelper.app.ui.B50UiState
import com.archelper.app.ui.components.ChartScoreDetailDialog
import com.archelper.app.ui.components.SongJacketImage
import com.archelper.app.ui.theme.LocalArcColors
import com.archelper.app.ui.theme.difficultyColor
import java.util.Locale

@Composable
fun B50Screen(
    state: B50UiState,
    scoreHistories: Map<String, List<ScoreHistoryRecord>>,
    onExtractRoot: () -> Unit,
    onPickSt3File: () -> Unit,
    onExportReport: () -> Unit,
    onFilterChange: (B50Filter) -> Unit,
    onSearchChange: (String) -> Unit,
    onDismissMessages: () -> Unit,
    onSimulateTargetImpact: (ChartRecord, Int, Boolean) -> B50Impact?,
    onSaveLocalScore: (ChartRecord, Int, ClearStatus, Int, Int, Int, Int) -> Unit,
    onDeleteLocalOverride: (ChartRecord) -> Unit,
    onSnapshotPtt: (String) -> Unit,
    onAddManualPtt: (Double, String) -> Unit,
    onDeletePttHistory: (String) -> Unit,
    onClearPttHistory: () -> Unit,
    onTogglePttHistoryExpanded: () -> Unit,
    onDeleteScoreHistory: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.report
    var selectedChartKey by remember { mutableStateOf<String?>(null) }
    var showPttHistoryDialog by remember { mutableStateOf(false) }
    val selectedPair = remember(report, selectedChartKey) {
        val key = selectedChartKey ?: return@remember null
        val idx = report?.allScores?.indexOfFirst { it.chart.key == key } ?: -1
        if (idx >= 0 && report != null) (idx + 1) to report.allScores[idx] else null
    }
    val displayedItems = remember(report, state.filter, state.searchQuery) {
        if (report == null) {
            emptyList()
        } else {
            val baseList = when (state.filter) {
                B50Filter.BEST50 -> report.best50.mapIndexed { idx, item -> (idx + 1) to item }
                B50Filter.OVERFLOW -> report.overflow.mapIndexed { idx, item -> (51 + idx) to item }
                B50Filter.ALL -> report.allScores.mapIndexed { idx, item -> (idx + 1) to item }
            }
            val q = state.searchQuery.trim().lowercase()
            if (q.isEmpty()) {
                baseList
            } else {
                baseList.filter { (_, item) ->
                    item.chart.displayTitle.lowercase().contains(q) ||
                        item.chart.displayArtist.lowercase().contains(q) ||
                        item.chart.diff.lowercase().contains(q) ||
                        item.chart.songId.lowercase().contains(q)
                }
            }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 300.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            ActionHeaderCard(
                state = state,
                onExtractRoot = onExtractRoot,
                onPickSt3File = onPickSt3File,
                onExportReport = onExportReport
            )
        }

        if (state.isLoading || state.isExporting) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (state.errorTitle != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ErrorBanner(
                    title = state.errorTitle,
                    body = state.errorDetail.orEmpty(),
                    onDismiss = onDismissMessages
                )
            }
        }

        if (report != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PotentialSummaryCard(
                    report = report,
                    pttHistory = state.pttHistory
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                PttHistoryCard(
                    history = state.pttHistory,
                    expanded = state.pttHistoryExpanded,
                    onToggleExpanded = onTogglePttHistoryExpanded,
                    onOpenDetailDialog = { showPttHistoryDialog = true }
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                FilterAndSearchRow(
                    filter = state.filter,
                    searchQuery = state.searchQuery,
                    onFilterChange = onFilterChange,
                    onSearchChange = onSearchChange
                )
            }

            itemsIndexed(
                items = displayedItems,
                key = { _, pair -> "${pair.first}_${pair.second.chart.key}" }
            ) { _, (rank, scored) ->
                B50ScoreCard(
                    rank = rank,
                    item = scored,
                    onClick = { selectedChartKey = scored.chart.key }
                )
            }
        } else if (!state.isLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptySt3GuideCard(
                    onExtractRoot = onExtractRoot,
                    onPickSt3File = onPickSt3File
                )
            }
            if (state.pttHistory.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    PttHistoryCard(
                        history = state.pttHistory,
                        expanded = state.pttHistoryExpanded,
                        onToggleExpanded = onTogglePttHistoryExpanded,
                        onOpenDetailDialog = { showPttHistoryDialog = true }
                    )
                }
            }
        }
    }

    selectedPair?.let { (rank, scored) ->
        ChartScoreDetailDialog(
            entry = CompletionEntry(chart = scored.chart, scored = scored),
            hasScores = true,
            b50Rank = rank,
            hasLocalOverride = scored.isLocalOverride,
            scoreHistory = scoreHistories[scored.chart.key].orEmpty(),
            onSimulateTargetImpact = onSimulateTargetImpact,
            onSaveLocalScore = onSaveLocalScore,
            onDeleteLocalOverride = onDeleteLocalOverride,
            onDeleteScoreHistory = onDeleteScoreHistory,
            onDismiss = { selectedChartKey = null }
        )
    }

    if (showPttHistoryDialog) {
        PttHistoryDetailDialog(
            history = state.pttHistory,
            currentReport = report,
            onSnapshotCurrent = onSnapshotPtt,
            onAddManualPtt = onAddManualPtt,
            onDeleteRecord = onDeletePttHistory,
            onClearAll = onClearPttHistory,
            onDismiss = { showPttHistoryDialog = false }
        )
    }
}

@Composable
private fun ActionHeaderCard(
    state: B50UiState,
    onExtractRoot: () -> Unit,
    onPickSt3File: () -> Unit,
    onExportReport: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "ST3 存档解析 & B50 报告",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onExtractRoot,
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1.2f)
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Root 读取 ST3", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onPickSt3File,
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入 ST3", maxLines = 1)
                }

                if (state.report != null) {
                    OutlinedButton(
                        onClick = onExportReport,
                        enabled = !state.isExporting,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导出 B50 图", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PotentialSummaryCard(
    report: B50Report,
    pttHistory: List<PttHistoryRecord>
) {
    val arcColors = LocalArcColors.current
    val colorScheme = MaterialTheme.colorScheme
    val gradient = Brush.linearGradient(
        listOf(
            colorScheme.primaryContainer,
            colorScheme.secondaryContainer
        )
    )
    val recentDelta = remember(pttHistory) {
        if (pttHistory.size >= 2) {
            pttHistory.last().overallPotential - pttHistory[pttHistory.lastIndex - 1].overallPotential
        } else null
    }
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Potential",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            letterSpacing = 1.2.sp
                        )
                        if (recentDelta != null) {
                            val dClr = when {
                                recentDelta > 0.00001 -> arcColors.success
                                recentDelta < -0.00001 -> colorScheme.error
                                else -> colorScheme.onSurfaceVariant
                            }
                            Surface(
                                color = colorScheme.surface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "较上次 %+.3f", recentDelta),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = dClr,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = report.formattedPotential,
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = 44.sp,
                            lineHeight = 48.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.primary
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatPill("B10 均分", PttCalculator.floorTruncate(report.b10Average, 3), colorScheme.primary)
                    StatPill("B50 均分", PttCalculator.floorTruncate(report.b50Average, 3), colorScheme.secondary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniMetric("B10 门槛", PttCalculator.floorTruncate(report.b10Floor, 3), Modifier.weight(1f))
                MiniMetric("B50 门槛", PttCalculator.floorTruncate(report.b50Floor, 3), Modifier.weight(1f))
                MiniMetric("天地差", PttCalculator.floorTruncate(report.b50Spread, 3), Modifier.weight(1f))
                MiniMetric("PM / FR", "${report.pmCount} / ${report.frCount}", Modifier.weight(1f))
                MiniMetric("EX+ / EX", "${report.exPlusCount} / ${report.exCount}", Modifier.weight(1f))
            }

            if (report.unmatchedCount > 0) {
                Text(
                    text = "注：有 ${report.unmatchedCount} 条未知曲目 ID 未匹配，可在「设置」中更新定数表。",
                    style = MaterialTheme.typography.bodySmall,
                    color = arcColors.gold
                )
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, color: Color) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.74f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FilterAndSearchRow(
    filter: B50Filter,
    searchQuery: String,
    onFilterChange: (B50Filter) -> Unit,
    onSearchChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B50Filter.entries.forEach { item ->
                FilterChip(
                    selected = filter == item,
                    onClick = { onFilterChange(item) },
                    label = { Text(item.label) }
                )
            }
        }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("按曲名、曲师或难度筛选…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "清除")
                    }
                }
            },
            shape = RoundedCornerShape(14.dp)
        )
    }
}

@Composable
private fun B50ScoreCard(
    rank: Int,
    item: ScoredChart,
    onClick: () -> Unit
) {
    val arcColors = LocalArcColors.current
    val colorScheme = MaterialTheme.colorScheme
    val isB10 = rank <= 10
    val isB50 = rank <= 50
    val borderColor = when {
        isB10 -> colorScheme.primary.copy(alpha = 0.72f)
        isB50 -> colorScheme.outlineVariant
        else -> colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val containerColor = when {
        isB10 -> colorScheme.primaryContainer.copy(alpha = if (arcColors.isDark) 0.42f else 0.5f)
        isB50 -> colorScheme.surfaceContainerLow
        else -> colorScheme.surfaceContainerLowest
    }
    val diffClr = difficultyColor(item.chart.diff, arcColors.isDark)
    val relTime = remember(item.date) { PttCalculator.formatRelativeTime(item.date) }
    val judgementsText = remember(item.perfect, item.shinyPerfect, item.far, item.lost, item.isLocalOverride, arcColors, colorScheme) {
        buildAnnotatedString {
            if (item.isLocalOverride && item.perfect == 0 && item.far == 0 && item.lost == 0) {
                withStyle(SpanStyle(color = colorScheme.primary)) {
                    append("本地记录")
                }
            } else {
                withStyle(SpanStyle(color = arcColors.pure)) {
                    append("P: ${item.perfect} (+${item.shinyPerfect})")
                }
                append("  ")
                withStyle(SpanStyle(color = arcColors.far)) {
                    append("F: ${item.far}")
                }
                append("  ")
                withStyle(SpanStyle(color = arcColors.lost)) {
                    append("L: ${item.lost}")
                }
            }
        }
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isB10) 1.5.dp else 1.dp, borderColor),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SongJacketImage(
                chart = item.chart,
                size = 84.dp,
                borderColor = Color.Transparent,
                cornerRadius = 10.dp,
                borderWidth = 0.dp
            )
            Spacer(Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(15.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(diffClr)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.chart.displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isB10) FontWeight.Bold else FontWeight.Medium,
                        color = if (isB10) colorScheme.primary else colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Text(
                    text = PttCalculator.formatScore(item.score),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 23.sp,
                        lineHeight = 27.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Potential ${item.chart.constant} > ${PttCalculator.floorTruncate(item.playPotential, 4)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            lineHeight = 16.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = if (item.isLocalOverride) "${item.clearStatus.shortLabel} · 本地" else item.clearStatus.shortLabel,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.isLocalOverride) colorScheme.primary else colorScheme.onSurface,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = judgementsText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (relTime.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = relTime,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySt3GuideCard(
    onExtractRoot: () -> Unit,
    onPickSt3File: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "尚未加载 ST3 存档",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "点击「Root 读取 ST3」即可通过 su 管道零痕迹读取 /data/data/moe.low.arc/files/st3 并生成 Arcaea v7.x B50 报告；" +
                    "你也可以通过「导入 ST3」手动选择已备份的 st3 文件。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onExtractRoot) { Text("立即 Root 读取") }
                OutlinedButton(onClick = onPickSt3File) { Text("选择本地 ST3") }
            }
        }
    }
}

@Composable
private fun ErrorBanner(
    title: String,
    body: String,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        color = colorScheme.errorContainer,
        border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = colorScheme.error, fontWeight = FontWeight.Bold)
                if (body.isNotBlank()) {
                    Text(body, style = MaterialTheme.typography.bodySmall, color = colorScheme.onErrorContainer)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "关闭", tint = colorScheme.error)
            }
        }
    }
}

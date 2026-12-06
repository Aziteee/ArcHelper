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
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ScoredChart
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.B50Filter
import com.archelper.app.ui.B50UiState
import com.archelper.app.ui.components.SongJacketImage
import com.archelper.app.ui.theme.ArcCardBorder
import com.archelper.app.ui.theme.ArcGold
import com.archelper.app.ui.theme.ArcGreen
import com.archelper.app.ui.theme.ArcPrimary
import com.archelper.app.ui.theme.ArcRed
import com.archelper.app.ui.theme.ArcSecondary
import com.archelper.app.ui.theme.ArcSurface
import com.archelper.app.ui.theme.ArcSurfaceVariant
import com.archelper.app.ui.theme.ArcTextSecondary
import com.archelper.app.ui.theme.difficultyColor

@Composable
fun B50Screen(
    state: B50UiState,
    onExtractRoot: () -> Unit,
    onPickSt3File: () -> Unit,
    onExportReport: () -> Unit,
    onFilterChange: (B50Filter) -> Unit,
    onSearchChange: (String) -> Unit,
    onDismissMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.report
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
                    color = ArcSecondary
                )
            }
        }

        if (state.errorTitle != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                MessageBanner(
                    title = state.errorTitle,
                    body = state.errorDetail.orEmpty(),
                    isError = true,
                    onDismiss = onDismissMessages
                )
            }
        } else if (state.statusMessage != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                MessageBanner(
                    title = "状态",
                    body = state.statusMessage,
                    isError = false,
                    onDismiss = onDismissMessages
                )
            }
        }

        if (report != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PotentialSummaryCard(report = report)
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
                B50ScoreCard(rank = rank, item = scored)
            }
        } else if (!state.isLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptySt3GuideCard(
                    onExtractRoot = onExtractRoot,
                    onPickSt3File = onPickSt3File
                )
            }
        }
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
        colors = CardDefaults.cardColors(containerColor = ArcSurface),
        border = BorderStroke(1.dp, ArcCardBorder),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ST3 存档解析 & B50 报告",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "只读流式镜像提取 · 不修改游戏目录任何文件与权限",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArcGreen
                    )
                }
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = ArcGreen,
                    modifier = Modifier.size(24.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onExtractRoot,
                    enabled = !state.isLoading,
                    modifier = Modifier.weight(1.2f),
                    colors = ButtonDefaults.buttonColors(containerColor = ArcPrimary)
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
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
private fun PotentialSummaryCard(report: B50Report) {
    val gradient = Brush.linearGradient(
        listOf(Color(0xFF281F52), Color(0xFF1A2246), Color(0xFF18152E))
    )
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, ArcPrimary.copy(alpha = 0.6f))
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
                    Text(
                        text = "ARCAEA v7.x POTENTIAL",
                        style = MaterialTheme.typography.labelMedium,
                        color = ArcTextSecondary,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = report.formattedPotential,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ArcGold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "(2×ΣB10 + ΣB11..50) / 60",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArcTextSecondary
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatPill("B10 均分", PttCalculator.floorTruncate(report.b10Average, 3), ArcGold)
                    StatPill("B50 均分", PttCalculator.floorTruncate(report.b50Average, 3), ArcSecondary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniMetric("B10 门槛", PttCalculator.floorTruncate(report.b10Floor, 3), Modifier.weight(1f))
                MiniMetric("B50 门槛", PttCalculator.floorTruncate(report.b50Floor, 3), Modifier.weight(1f))
                MiniMetric("已录入谱面", "${report.totalCount}", Modifier.weight(1f))
                MiniMetric("PM / FR", "${report.pmCount} / ${report.frCount}", Modifier.weight(1f))
                MiniMetric("EX+ / EX", "${report.exPlusCount} / ${report.exCount}", Modifier.weight(1f))
            }

            if (report.unmatchedCount > 0) {
                Text(
                    text = "注：有 ${report.unmatchedCount} 条未知曲目 ID 未匹配，可在「设置」中更新定数表。",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArcGold
                )
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, color: Color) {
    Surface(
        color = Color.Black.copy(alpha = 0.28f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = ArcTextSecondary)
            Text(
                value,
                style = MaterialTheme.typography.labelLarge,
                color = color,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.24f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = ArcTextSecondary, maxLines = 1)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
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
            placeholder = { Text("按曲名、曲师或难度 (FTR/BYD/ETR/INS) 筛选…") },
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
private fun B50ScoreCard(rank: Int, item: ScoredChart) {
    val isB10 = rank <= 10
    val isB50 = rank <= 50
    val borderColor = when {
        isB10 -> ArcGold.copy(alpha = 0.85f)
        isB50 -> ArcCardBorder
        else -> ArcCardBorder.copy(alpha = 0.45f)
    }
    val diffClr = difficultyColor(item.chart.diff)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isB10) Color(0xFF231D44) else ArcSurfaceVariant
        ),
        border = BorderStroke(if (isB10) 1.5.dp else 1.dp, borderColor),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SongJacketImage(
                chart = item.chart,
                size = 64.dp,
                borderColor = diffClr
            )
            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isB10) ArcGold else ArcTextSecondary
                    )
                    Text(
                        text = item.chart.displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = diffClr.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, diffClr)
                    ) {
                        Text(
                            text = "${item.chart.diff} ${item.chart.constant}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = PttCalculator.formatScore(item.score),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )

                Text(
                    text = "P:${item.perfect}(+${item.shinyPerfect}) F:${item.far} L:${item.lost}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArcTextSecondary,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "PTT",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArcTextSecondary
                )
                Text(
                    text = PttCalculator.floorTruncate(item.playPotential, 3),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ArcSecondary,
                    fontFamily = FontFamily.Monospace
                )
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
        colors = CardDefaults.cardColors(containerColor = ArcSurface),
        border = BorderStroke(1.dp, ArcCardBorder),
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
                color = ArcTextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onExtractRoot) { Text("立即 Root 读取") }
                OutlinedButton(onClick = onPickSt3File) { Text("选择本地 ST3") }
            }
        }
    }
}

@Composable
private fun MessageBanner(
    title: String,
    body: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    val accent = if (isError) ArcRed else ArcGreen
    Surface(
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.Bold)
                if (body.isNotBlank()) {
                    Text(body, style = MaterialTheme.typography.bodySmall, color = Color.White)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "关闭", tint = accent)
            }
        }
    }
}

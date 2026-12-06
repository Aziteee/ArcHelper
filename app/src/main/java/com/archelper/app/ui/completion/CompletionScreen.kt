package com.archelper.app.ui.completion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archelper.app.core.completion.CompletionCalculator
import com.archelper.app.core.model.B50Impact
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.CompletionEntry
import com.archelper.app.core.model.CompletionReport
import com.archelper.app.core.model.CompletionSortMode
import com.archelper.app.core.model.CompletionStats
import com.archelper.app.core.model.ConstantSection
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.CompletionUiState
import com.archelper.app.ui.components.SongJacketImage
import com.archelper.app.ui.theme.LocalArcColors
import com.archelper.app.ui.theme.difficultyColor
import kotlinx.coroutines.launch
import java.util.Locale

private val DIFF_FILTERS = listOf(null, "PST", "PRS", "FTR", "BYD", "ETR", "INS")

@Composable
fun CompletionScreen(
    state: CompletionUiState,
    isLoadingSt3: Boolean,
    chartDbVersion: String,
    onExtractRoot: () -> Unit,
    onPickSt3File: () -> Unit,
    onExportCompletion: () -> Unit,
    onRangeChange: (upperTenths: Int, lowerTenths: Int) -> Unit,
    onToggleHideUnplayed: () -> Unit,
    onDifficultyFilterChange: (String?) -> Unit,
    onSortModeChange: (CompletionSortMode) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleSectionCollapsed: (Int) -> Unit,
    onSetAllCollapsed: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    onSimulateTargetImpact: (ChartRecord, Int) -> B50Impact?,
    modifier: Modifier = Modifier
) {
    val report = state.report
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    var showRangeDialog by remember { mutableStateOf(false) }
    var selectedEntry by remember { mutableStateOf<CompletionEntry?>(null) }

    val showProgress = state.isExporting || isLoadingSt3
    val showError = state.errorMessage != null
    val hasReport = report != null
    val jumpGroups = remember(report) {
        if (report == null) emptyList()
        else {
            val seen = LinkedHashMap<String, Int>()
            for (sec in report.sections) {
                seen.putIfAbsent(sec.levelLabel, sec.constantTenths)
            }
            seen.entries.map { it.key to it.value }
        }
    }
    val showJumpRow = hasReport && jumpGroups.size >= 2

    val sectionHeaderIndices = remember(
        report,
        state.collapsedConstants,
        showProgress,
        showError,
        showJumpRow
    ) {
        if (report == null) emptyMap()
        else {
            var idx = 1 // ActionHeaderCard
            if (showProgress) idx++
            if (showError) idx++
            idx++ // SummaryCard
            idx++ // ControlsCard
            if (showJumpRow) idx++
            val map = HashMap<Int, Int>(report.sections.size)
            for (sec in report.sections) {
                map[sec.constantTenths] = idx
                idx++
                if (sec.constantTenths !in state.collapsedConstants) {
                    idx += sec.visibleEntries.size
                }
            }
            map
        }
    }

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            CompletionActionHeader(
                state = state,
                report = report,
                isLoadingSt3 = isLoadingSt3,
                chartDbVersion = chartDbVersion,
                onExtractRoot = onExtractRoot,
                onPickSt3File = onPickSt3File,
                onExportCompletion = onExportCompletion,
                onOpenRangeDialog = { showRangeDialog = true }
            )
        }

        if (showProgress) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (showError) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CompletionErrorBanner(
                    message = state.errorMessage.orEmpty(),
                    onDismiss = onDismissError
                )
            }
        }

        if (report != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CompletionSummaryCard(report = report)
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                CompletionControlsCard(
                    state = state,
                    report = report,
                    onRangeChange = onRangeChange,
                    onOpenRangeDialog = { showRangeDialog = true },
                    onToggleHideUnplayed = onToggleHideUnplayed,
                    onDifficultyFilterChange = onDifficultyFilterChange,
                    onSortModeChange = onSortModeChange,
                    onSearchChange = onSearchChange,
                    onSetAllCollapsed = onSetAllCollapsed
                )
            }

            if (showJumpRow) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LevelQuickJumpRow(
                        jumpGroups = jumpGroups,
                        onJumpToConstant = { targetTenths ->
                            val itemIdx = sectionHeaderIndices[targetTenths] ?: return@LevelQuickJumpRow
                            scope.launch { gridState.animateScrollToItem(itemIdx) }
                        }
                    )
                }
            }

            if (report.sections.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyFilterCard(
                        hasScores = report.hasScores,
                        hideUnplayed = state.hideUnplayed,
                        onShowUnplayed = onToggleHideUnplayed,
                        onResetSearch = { onSearchChange("") }
                    )
                }
            } else {
                for (section in report.sections) {
                    val isCollapsed = section.constantTenths in state.collapsedConstants
                    item(
                        key = "header_${section.constantTenths}",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        ConstantSectionHeader(
                            section = section,
                            isCollapsed = isCollapsed,
                            onToggleCollapse = { onToggleSectionCollapsed(section.constantTenths) }
                        )
                    }
                    if (!isCollapsed) {
                        items(
                            items = section.visibleEntries,
                            key = { it.chart.key }
                        ) { entry ->
                            CompletionChartTile(
                                entry = entry,
                                onClick = { selectedEntry = entry }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRangeDialog && report != null) {
        ConstantRangeDialog(
            availableConstantsTenths = report.availableConstantsTenths,
            currentUpperTenths = state.upperTenths,
            currentLowerTenths = state.lowerTenths,
            onDismiss = { showRangeDialog = false },
            onConfirm = { upper, lower ->
                onRangeChange(upper, lower)
                showRangeDialog = false
            }
        )
    }

    selectedEntry?.let { entry ->
        CompletionEntryDetailDialog(
            entry = entry,
            hasScores = report?.hasScores == true,
            onSimulateTargetImpact = onSimulateTargetImpact,
            onDismiss = { selectedEntry = null }
        )
    }
}

@Composable
private fun CompletionActionHeader(
    state: CompletionUiState,
    report: CompletionReport?,
    isLoadingSt3: Boolean,
    chartDbVersion: String,
    onExtractRoot: () -> Unit,
    onPickSt3File: () -> Unit,
    onExportCompletion: () -> Unit,
    onOpenRangeDialog: () -> Unit
) {
    val rangeText = "${CompletionCalculator.formatConstantTenths(state.upperTenths)} ~ ${
        CompletionCalculator.formatConstantTenths(state.lowerTenths)
    }"
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "各级定数完成表",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitle = buildString {
                        append("范围 $rangeText")
                        if (chartDbVersion.isNotBlank()) append(" · DB v$chartDbVersion")
                        if (report != null) append(" · ${report.totalMatchingCharts} 谱")
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable(onClick = onOpenRangeDialog)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = "调整定数范围",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = rangeText,
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (report?.hasScores != true) {
                    Button(
                        onClick = onExtractRoot,
                        enabled = !isLoadingSt3,
                        modifier = Modifier.weight(1.1f)
                    ) {
                        if (isLoadingSt3) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text("Root 读取", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPickSt3File,
                        enabled = !isLoadingSt3,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("导入 ST3", maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = onExportCompletion,
                        enabled = !state.isExporting && (report.totalVisibleCharts > 0),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        if (state.isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isExporting) "正在导出…" else "导出完成表", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPickSt3File,
                        enabled = !isLoadingSt3,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("换 ST3", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletionSummaryCard(report: CompletionReport) {
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    val stats = report.overallStats
    val gradient = Brush.linearGradient(
        listOf(colorScheme.primaryContainer, colorScheme.secondaryContainer)
    )
    val pctStr = String.format(Locale.US, "%.1f%%", stats.completionRatio * 100f)

    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = if (report.hasScores) "RANGE COMPLETION" else "NO ST3 LOADED",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        letterSpacing = 1.sp
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${stats.playedCount}/${stats.totalCount}",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 34.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.ExtraBold,
                            color = colorScheme.primary,
                            modifier = Modifier.alignByBaseline()
                        )
                        Text(
                            text = "($pctStr)",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.alignByBaseline()
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SummaryPill("通关", "${stats.clearedCount}", arcColors.success)
                    if (stats.theoreticalCount > 0) {
                        SummaryPill("理论值", "${stats.theoreticalCount}", arcColors.pure)
                    } else {
                        SummaryPill("未游玩", "${stats.unplayedCount}", colorScheme.onSurfaceVariant)
                    }
                }
            }

            SegmentedCompletionBar(stats = stats, height = 8.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SummaryMetric("PM", "${stats.pmCount}", arcColors.pure, Modifier.weight(1f))
                SummaryMetric("FR", "${stats.frCount}", colorScheme.primary, Modifier.weight(1f))
                SummaryMetric("EX+", "${stats.exPlusCount}", arcColors.gold, Modifier.weight(1f))
                SummaryMetric("EX", "${stats.exCount}", arcColors.success, Modifier.weight(1f))
                SummaryMetric("AA", "${stats.aaCount}", colorScheme.onSurface, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryPill(label: String, value: String, color: Color) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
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
private fun SummaryMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SegmentedCompletionBar(
    stats: CompletionStats,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val total = stats.totalCount.coerceAtLeast(1).toFloat()
    val arcColors = LocalArcColors.current
    val colorScheme = MaterialTheme.colorScheme
    val belowEx = (stats.aaCount + stats.aCount + stats.bCount + stats.cCount + stats.dCount)

    val segments = listOf(
        stats.pmCount to arcColors.pure,
        stats.exPlusCount to arcColors.gold,
        stats.exCount to arcColors.success,
        belowEx to colorScheme.primary.copy(alpha = 0.55f)
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(colorScheme.surface.copy(alpha = 0.65f))
    ) {
        for ((count, color) in segments) {
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .weight(count / total)
                        .height(height)
                        .background(color)
                )
            }
        }
        if (stats.unplayedCount > 0) {
            Spacer(modifier = Modifier.weight(stats.unplayedCount / total))
        }
    }
}

@Composable
private fun CompletionControlsCard(
    state: CompletionUiState,
    report: CompletionReport,
    onRangeChange: (Int, Int) -> Unit,
    onOpenRangeDialog: () -> Unit,
    onToggleHideUnplayed: () -> Unit,
    onDifficultyFilterChange: (String?) -> Unit,
    onSortModeChange: (CompletionSortMode) -> Unit,
    onSearchChange: (String) -> Unit,
    onSetAllCollapsed: (Boolean) -> Unit
) {
    val maxConst = report.availableConstantsTenths.maxOrNull() ?: 120
    val minConst = report.availableConstantsTenths.minOrNull() ?: 10
    val presets = remember(maxConst, minConst) {
        listOf(
            Triple("9.0+", maxConst, 90),
            Triple("10.0+", maxConst, 100),
            Triple("10.7+", maxConst, 107),
            Triple("11.0+", maxConst, 110),
            Triple("8.0+", maxConst, 80),
            Triple("全定数", maxConst, minConst)
        )
    }
    var diffMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val allCollapsed = report.sections.isNotEmpty() &&
        report.sections.all { it.constantTenths in state.collapsedConstants }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Quick range presets
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(presets) { (label, upper, lower) ->
                val selected = state.upperTenths == upper && state.lowerTenths == lower
                FilterChip(
                    selected = selected,
                    onClick = { onRangeChange(upper, lower) },
                    label = { Text(label) }
                )
            }
            item {
                val isPreset = presets.any { it.second == state.upperTenths && it.third == state.lowerTenths }
                FilterChip(
                    selected = !isPreset,
                    onClick = onOpenRangeDialog,
                    label = { Text("自定义") },
                    leadingIcon = {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
        }

        // Filter & Sort toggles
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = state.hideUnplayed,
                    onClick = onToggleHideUnplayed,
                    label = { Text(if (state.hideUnplayed) "仅看已打" else "隐藏未游玩") },
                    leadingIcon = {
                        Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
            item {
                Box {
                    FilterChip(
                        selected = state.difficultyFilter != null,
                        onClick = { diffMenuExpanded = true },
                        label = { Text("难度: ${state.difficultyFilter ?: "全部"}") },
                        leadingIcon = {
                            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    DropdownMenu(
                        expanded = diffMenuExpanded,
                        onDismissRequest = { diffMenuExpanded = false }
                    ) {
                        DIFF_FILTERS.forEach { diff ->
                            DropdownMenuItem(
                                text = { Text(diff ?: "全部难度") },
                                onClick = {
                                    onDifficultyFilterChange(diff)
                                    diffMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            item {
                Box {
                    FilterChip(
                        selected = state.sortMode != CompletionSortMode.SCORE_DESC,
                        onClick = { sortMenuExpanded = true },
                        label = { Text("排序: ${state.sortMode.label}") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        CompletionSortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                onClick = {
                                    onSortModeChange(mode)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            if (report.sections.isNotEmpty()) {
                item {
                    FilterChip(
                        selected = allCollapsed,
                        onClick = { onSetAllCollapsed(!allCollapsed) },
                        label = { Text(if (allCollapsed) "全部展开" else "全部折叠") },
                        leadingIcon = {
                            Icon(
                                if (allCollapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }

        // Search bar
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("按曲名、曲师、难度 (FTR/BYD/ETR/INS) 筛选…") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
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
private fun LevelQuickJumpRow(
    jumpGroups: List<Pair<String, Int>>,
    onJumpToConstant: (Int) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            Text(
                text = "快速跳转:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 2.dp)
            )
        }
        items(jumpGroups, key = { it.first }) { (levelLabel, firstTenths) ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable { onJumpToConstant(firstTenths) }
            ) {
                Text(
                    text = "Lv.$levelLabel",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConstantSectionHeader(
    section: ConstantSection,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    val stats = section.stats
    val tierColor = constantTierColor(section.constantTenths, arcColors.isDark, colorScheme.primary)

    Surface(
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clickable(onClick = onToggleCollapse)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = tierColor,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = section.constantLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        color = tierColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Lv.${section.levelLabel}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = tierColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "已打 ${stats.playedCount}/${stats.totalCount} · 通关 ${stats.clearedCount}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    Icon(
                        imageVector = if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = if (isCollapsed) "展开" else "折叠",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            SegmentedCompletionBar(stats = stats, height = 5.dp)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val pmLabel = if (stats.theoreticalCount > 0) {
                    "PM ${stats.pmCount}/${stats.totalCount} (理论${stats.theoreticalCount})"
                } else {
                    "PM ${stats.pmCount}/${stats.totalCount}"
                }
                StatMicroChip(pmLabel, arcColors.pure)
                StatMicroChip("FR ${stats.frCount}/${stats.totalCount}", colorScheme.primary)
                StatMicroChip("EX+ ${stats.exPlusCount}/${stats.totalCount}", arcColors.gold)
                StatMicroChip("EX ${stats.exCount}/${stats.totalCount}", arcColors.success)
                if (stats.aaCount > 0) {
                    StatMicroChip("AA ${stats.aaCount}", colorScheme.onSurfaceVariant)
                }
                val belowAa = stats.aCount + stats.bCount + stats.cCount + stats.dCount
                if (belowAa > 0) {
                    StatMicroChip("≤A $belowAa", colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StatMicroChip(text: String, accent: Color) {
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontFeatureSettings = "tnum"
            ),
            fontWeight = FontWeight.SemiBold,
            color = accent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CompletionChartTile(
    entry: CompletionEntry,
    onClick: () -> Unit
) {
    val chart = entry.chart
    val scored = entry.scored
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    val diffClr = difficultyColor(chart.diff, arcColors.isDark)
    val theoreticalColor = if (arcColors.isDark) Color(0xFF33E6F2) else Color(0xFF0097A7)

    val borderColor = when {
        entry.isTheoretical -> theoreticalColor
        entry.isPm -> arcColors.pure.copy(alpha = 0.85f)
        entry.isFullRecall -> colorScheme.primary.copy(alpha = 0.72f)
        entry.hasRecord -> colorScheme.outlineVariant
        else -> colorScheme.outlineVariant.copy(alpha = 0.45f)
    }
    val borderWidth = if (entry.isTheoretical || entry.isPm) 1.6.dp else 1.dp
    val containerColor = when {
        entry.isTheoretical -> theoreticalColor.copy(alpha = if (arcColors.isDark) 0.14f else 0.08f)
        entry.isPm -> colorScheme.primaryContainer.copy(alpha = if (arcColors.isDark) 0.35f else 0.42f)
        entry.hasRecord -> colorScheme.surfaceContainerLow
        else -> colorScheme.surfaceContainerLowest
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(borderWidth, borderColor),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Top bar: Play Potential (or diff) + Grade badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (scored != null) diffClr else diffClr.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(5.dp)
                ) {
                    Text(
                        text = if (scored != null) {
                            PttCalculator.floorTruncate(scored.playPotential, 4)
                        } else {
                            chart.diff
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }

                val (gradeLabel, gradeColor) = when {
                    entry.isTheoretical -> "PM★" to theoreticalColor
                    entry.isPm -> "PM" to arcColors.pure
                    entry.isFullRecall -> "FR" to colorScheme.primary
                    scored != null -> scored.grade to when (scored.grade) {
                        "EX+" -> arcColors.gold
                        "EX" -> arcColors.success
                        else -> colorScheme.onSurface
                    }
                    else -> "--" to colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                }
                Text(
                    text = gradeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = gradeColor,
                    maxLines = 1
                )
            }

            // Square jacket with corner badges
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                SongJacketImage(
                    chart = chart,
                    borderColor = Color.Transparent,
                    cornerRadius = 8.dp,
                    borderWidth = 0.dp,
                    dimmed = !entry.hasRecord,
                    modifier = Modifier.fillMaxSize()
                )

                // Difficulty pill bottom-left
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                ) {
                    Text(
                        text = chart.diff,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = diffClr,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.5.dp)
                    )
                }

                // Clear status or score grade supplement bottom-right (FR's grade or Track Lost)
                if (scored != null && (entry.isFullRecall || scored.clearStatus == ClearStatus.TRACK_LOST)) {
                    val lampText = if (entry.isFullRecall) scored.grade else "TL"
                    val lampColor = if (entry.isFullRecall) Color.White else Color(0xFFFF6B8B)
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = lampText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = lampColor,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }

            // Song title + Score
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = chart.displayTitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    ),
                    fontWeight = if (entry.hasRecord) FontWeight.Medium else FontWeight.Normal,
                    color = if (entry.hasRecord) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (scored != null) PttCalculator.formatScore(scored.score) else "未游玩",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = if (scored != null) FontWeight.Bold else FontWeight.Normal,
                    color = if (scored != null) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ConstantRangeDialog(
    availableConstantsTenths: List<Int>,
    currentUpperTenths: Int,
    currentLowerTenths: Int,
    onDismiss: () -> Unit,
    onConfirm: (upperTenths: Int, lowerTenths: Int) -> Unit
) {
    var draftUpper by remember { mutableIntStateOf(currentUpperTenths) }
    var draftLower by remember { mutableIntStateOf(currentLowerTenths) }
    val colorScheme = MaterialTheme.colorScheme
    val maxConst = availableConstantsTenths.maxOrNull() ?: 120
    val minConst = availableConstantsTenths.minOrNull() ?: 10

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置定数显示范围") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val quickRanges = listOf(
                        Triple("9.0~Max", maxConst, 90),
                        Triple("10.0~Max", maxConst, 100),
                        Triple("10.0~10.9", 109, 100),
                        Triple("9.0~9.9", 99, 90),
                        Triple("全部", maxConst, minConst)
                    )
                    items(quickRanges) { (label, u, l) ->
                        FilterChip(
                            selected = draftUpper == u && draftLower == l,
                            onClick = {
                                draftUpper = u
                                draftLower = l
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ConstantPickerColumn(
                        title = "最高定数",
                        constants = availableConstantsTenths,
                        selectedTenths = draftUpper,
                        onSelect = { draftUpper = it },
                        modifier = Modifier.weight(1f)
                    )
                    ConstantPickerColumn(
                        title = "最低定数",
                        constants = availableConstantsTenths,
                        selectedTenths = draftLower,
                        onSelect = { draftLower = it },
                        modifier = Modifier.weight(1f)
                    )
                }

                val normU = maxOf(draftUpper, draftLower)
                val normL = minOf(draftUpper, draftLower)
                Text(
                    text = "将显示 ${CompletionCalculator.formatConstantTenths(normU)} ~ ${
                        CompletionCalculator.formatConstantTenths(normL)
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(maxOf(draftUpper, draftLower), minOf(draftUpper, draftLower))
            }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun ConstantPickerColumn(
    title: String,
    constants: List<Int>,
    selectedTenths: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val initialIndex = remember(constants, selectedTenths) {
        (constants.indexOf(selectedTenths) - 2).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    androidx.compose.runtime.LaunchedEffect(selectedTenths) {
        val idx = constants.indexOf(selectedTenths)
        if (idx >= 0) {
            listState.animateScrollToItem((idx - 2).coerceAtLeast(0))
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colorScheme.surfaceContainerHigh),
            contentPadding = PaddingValues(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(constants, key = { it }) { tenths ->
                val isSelected = tenths == selectedTenths
                Surface(
                    color = if (isSelected) colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(tenths) }
                ) {
                    Text(
                        text = CompletionCalculator.formatConstantTenths(tenths),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletionEntryDetailDialog(
    entry: CompletionEntry,
    hasScores: Boolean,
    onSimulateTargetImpact: (ChartRecord, Int) -> B50Impact?,
    onDismiss: () -> Unit
) {
    val chart = entry.chart
    val scored = entry.scored
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    val diffClr = difficultyColor(chart.diff, arcColors.isDark)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SongJacketImage(
                    chart = chart,
                    size = 64.dp,
                    borderColor = diffClr,
                    cornerRadius = 10.dp,
                    dimmed = !entry.hasRecord
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = chart.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (chart.displayArtist.isNotBlank()) {
                        Text(
                            text = chart.displayArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = diffClr.copy(alpha = if (arcColors.isDark) 0.25f else 0.14f),
                            border = BorderStroke(1.dp, diffClr),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${chart.diff} ${chart.levelLabel} · 定数 ${chart.constant}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (arcColors.isDark) Color.White else diffClr,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (chart.notes != null) {
                            Text(
                                text = "${chart.notes} Notes",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (scored != null) {
                    val relTime = remember(scored.date) { PttCalculator.formatRelativeTime(scored.date) }
                    Surface(
                        color = colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = PttCalculator.formatScore(scored.score),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        color = colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (entry.isTheoretical) "PM 理论值" else entry.effectiveGrade,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        color = colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = scored.clearStatus.shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "单曲 PTT: ${PttCalculator.floorTruncate(scored.playPotential, 4)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.primary
                                )
                                if (relTime.isNotEmpty()) {
                                    Text(
                                        text = "$relTime 前",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = arcColors.pure, fontWeight = FontWeight.SemiBold)) {
                                        append("P: ${scored.perfect} (+${scored.shinyPerfect})")
                                    }
                                    append("   ")
                                    withStyle(SpanStyle(color = arcColors.far, fontWeight = FontWeight.SemiBold)) {
                                        append("F: ${scored.far}")
                                    }
                                    append("   ")
                                    withStyle(SpanStyle(color = arcColors.lost, fontWeight = FontWeight.SemiBold)) {
                                        append("L: ${scored.lost}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    val milestoneHint = when {
                        entry.isTheoretical -> "已达成最高理论值 (MAX)"
                        entry.isPm && scored.perfect > 0 -> "距离理论值还差 ${scored.perfect - scored.shinyPerfect} 个大 P"
                        scored.score >= 9_900_000 -> "距离 PM (10'000'000) 还差 ${10_000_000 - scored.score} 分"
                        scored.score >= 9_800_000 -> "距离 EX+ (9'900'000) 还差 ${9_900_000 - scored.score} 分"
                        else -> "距离 EX (9'800'000) 还差 ${9_800_000 - scored.score} 分"
                    }
                    Text(
                        text = milestoneHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                } else {
                    Surface(
                        color = colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (hasScores) "当前 ST3 存档中暂无此谱面游玩记录。" else "尚未加载 ST3 存档，载入后将自动填入成绩。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }

                // Target PTT reference (especially useful for unplayed or pushing)
                val targetScores = listOf(
                    "EX (9.8M)" to 9_800_000,
                    "EX+ (9.9M)" to 9_900_000,
                    "PM (10M)" to 10_000_000
                ).filter { (_, target) -> scored == null || scored.score < target }

                if (targetScores.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "目标单曲 PTT 参考（按通关计）：",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        targetScores.forEach { (label, targetScore) ->
                            val targetPtt = PttCalculator.calculatePlayPotential(
                                score = targetScore,
                                constant = chart.constant,
                                isClear = true
                            )
                            val impact = if (hasScores) onSimulateTargetImpact(chart, targetScore) else null
                            val impactText = if (impact != null && impact.delta > 0.00001) {
                                String.format(Locale.US, " (总PTT %+.3f)", impact.delta)
                            } else {
                                ""
                            }
                            Text(
                                text = "• $label → ${PttCalculator.floorTruncate(targetPtt, 4)}$impactText",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
private fun EmptyFilterCard(
    hasScores: Boolean,
    hideUnplayed: Boolean,
    onShowUnplayed: () -> Unit,
    onResetSearch: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (!hasScores && hideUnplayed) {
                    "尚未加载 ST3 成绩，且已开启「隐藏未游玩」"
                } else {
                    "当前筛选条件下没有匹配的谱面"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hideUnplayed) {
                    OutlinedButton(onClick = onShowUnplayed) { Text("显示未游玩曲目") }
                }
                OutlinedButton(onClick = onResetSearch) { Text("清空搜索") }
            }
        }
    }
}

@Composable
private fun CompletionErrorBanner(
    message: String,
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
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "关闭", tint = colorScheme.error)
            }
        }
    }
}

private fun constantTierColor(tenths: Int, isDark: Boolean, fallback: Color): Color = when {
    tenths >= 120 -> if (isDark) Color(0xFFFF6B8B) else Color(0xFFB91C1C)
    tenths >= 110 -> if (isDark) Color(0xFFEF5350) else Color(0xFFC62828)
    tenths >= 107 -> if (isDark) Color(0xFFAB47BC) else Color(0xFF7E22CE)
    tenths >= 100 -> if (isDark) Color(0xFF9B87FF) else Color(0xFF5B4BDB)
    tenths >= 97 -> if (isDark) Color(0xFF38B2CE) else Color(0xFF0E7490)
    tenths >= 90 -> if (isDark) Color(0xFF5CE0A0) else Color(0xFF15803D)
    else -> fallback
}

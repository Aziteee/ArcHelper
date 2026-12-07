package com.archelper.app.ui.b50

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.PttHistoryRecord
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.components.HistoryLineChart
import com.archelper.app.ui.components.LineChartPoint
import com.archelper.app.ui.theme.LocalArcColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PttHistoryRange(val label: String, val limit: Int?) {
    RECENT_10("近 10 次", 10),
    RECENT_30("近 30 次", 30),
    ALL("全部", null)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PttHistoryCard(
    history: List<PttHistoryRecord>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onOpenDetailDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    var range by remember { mutableStateOf(PttHistoryRange.ALL) }

    val displayedHistory = remember(history, range) {
        val lim = range.limit
        if (lim == null || history.size <= lim) history else history.takeLast(lim)
    }

    val chartPoints = remember(displayedHistory) {
        displayedHistory.toLineChartPoints()
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "PTT 历史折线图",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onOpenDetailDialog,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("明细", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "收起" else "展开"
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (history.size > 10) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PttHistoryRange.entries.forEach { option ->
                                FilterChip(
                                    selected = range == option,
                                    onClick = { range = option },
                                    label = { Text(option.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    if (displayedHistory.isNotEmpty()) {
                        val peak = displayedHistory.maxOf { it.overallPotential }
                        val first = displayedHistory.first().overallPotential
                        val latest = displayedHistory.last().overallPotential
                        val spanDelta = latest - first
                        val deltaColor = when {
                            spanDelta > 0.0005 -> arcColors.success
                            spanDelta < -0.0005 -> colorScheme.error
                            else -> colorScheme.onSurfaceVariant
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PttStatPill(
                                label = "区间最高",
                                value = PttCalculator.floorTruncate(peak, 3),
                                valueColor = colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            PttStatPill(
                                label = "区间起点",
                                value = PttCalculator.floorTruncate(first, 3),
                                valueColor = colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            PttStatPill(
                                label = "累计变化",
                                value = String.format(Locale.US, "%+.3f", spanDelta),
                                valueColor = deltaColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HistoryLineChart(
                        points = chartPoints,
                        formatYAxis = { PttCalculator.floorTruncate(it, 3) },
                        lineColor = colorScheme.primary,
                        minSpan = 0.02,
                        chartHeight = 178.dp,
                        emptyText = "导入 ST3 或添加记录后，将在此绘制 PTT 变化折线图"
                    )
                }
            }
        }
    }
}

@Composable
private fun PttStatPill(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PttHistoryDetailDialog(
    history: List<PttHistoryRecord>,
    currentReport: B50Report?,
    onSnapshotCurrent: (note: String) -> Unit,
    onAddManualPtt: (ptt: Double, note: String) -> Unit,
    onDeleteRecord: (id: String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    var range by remember { mutableStateOf(PttHistoryRange.ALL) }
    var showAddForm by remember { mutableStateOf(false) }
    var manualPttInput by remember(currentReport?.overallPotential) {
        mutableStateOf(currentReport?.let { PttCalculator.floorTruncate(it.overallPotential, 3) }.orEmpty())
    }
    var noteInput by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val displayedHistory = remember(history, range) {
        val lim = range.limit
        if (lim == null || history.size <= lim) history else history.takeLast(lim)
    }
    val chartPoints = remember(displayedHistory) {
        displayedHistory.toLineChartPoints()
    }
    val reversedWithPrev = remember(history) {
        history.mapIndexed { idx, rec ->
            val prev = if (idx > 0) history[idx - 1] else null
            rec to prev
        }.reversed()
    }
    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 22.dp)
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, top = 14.dp, end = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PTT 历史记录",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "共 ${history.size} 条记录 · 按时间升序绘制折线",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = { showAddForm = !showAddForm },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("手动记录", style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "关闭")
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        AnimatedVisibility(visible = showAddForm) {
                            Surface(
                                color = colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                            ) {
                                val parsedPtt = manualPttInput.toDoubleOrNull()
                                val validPtt = parsedPtt != null && parsedPtt in 0.0..15.0
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "添加 PTT 历史节点",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedTextField(
                                        value = manualPttInput,
                                        onValueChange = { raw ->
                                            manualPttInput = raw.filter { it.isDigit() || it == '.' }.take(7)
                                        },
                                        label = { Text("PTT 数值 (例如 12.312)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        isError = manualPttInput.isNotEmpty() && !validPtt,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = noteInput,
                                        onValueChange = { noteInput = it.take(40) },
                                        label = { Text("备注（选填，例如：摘星 / 推分阶段）") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (currentReport != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    onSnapshotCurrent(noteInput)
                                                    noteInput = ""
                                                    showAddForm = false
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("记录当前B50", maxLines = 1)
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                val ptt = parsedPtt ?: return@Button
                                                onAddManualPtt(ptt, noteInput)
                                                noteInput = ""
                                                showAddForm = false
                                            },
                                            enabled = validPtt,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("保存数值")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (history.size > 10) {
                        item {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                PttHistoryRange.entries.forEach { option ->
                                    FilterChip(
                                        selected = range == option,
                                        onClick = { range = option },
                                        label = { Text(option.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        HistoryLineChart(
                            points = chartPoints,
                            formatYAxis = { PttCalculator.floorTruncate(it, 3) },
                            lineColor = colorScheme.primary,
                            minSpan = 0.02,
                            chartHeight = 186.dp,
                            emptyText = "暂无 PTT 历史记录"
                        )
                    }

                    if (reversedWithPrev.isNotEmpty()) {
                        item {
                            Text(
                                text = "历史明细（最新在前）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        itemsIndexed(
                            items = reversedWithPrev,
                            key = { _, pair -> pair.first.id }
                        ) { _, (record, prev) ->
                            val delta = prev?.let { record.overallPotential - it.overallPotential }
                            val deltaColor = when {
                                delta == null -> colorScheme.onSurfaceVariant
                                delta > 0.00001 -> arcColors.success
                                delta < -0.00001 -> colorScheme.error
                                else -> colorScheme.onSurfaceVariant
                            }
                            Surface(
                                color = colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = PttCalculator.floorTruncate(record.overallPotential, 3),
                                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colorScheme.onSurface
                                            )
                                            if (delta != null) {
                                                Text(
                                                    text = String.format(Locale.US, "%+.3f", delta),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = deltaColor
                                                )
                                            }
                                            Surface(
                                                color = colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = record.source.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = buildString {
                                                append(dateFormatter.format(Date(record.timestampMillis)))
                                                append(" · B10 ${PttCalculator.floorTruncate(record.b10Average, 3)}")
                                                append(" · B50 ${PttCalculator.floorTruncate(record.b50Average, 3)}")
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        if (record.note.isNotBlank()) {
                                            Text(
                                                text = record.note,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colorScheme.primary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { onDeleteRecord(record.id) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "删除此条记录",
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (history.isNotEmpty()) {
                        TextButton(onClick = { showClearConfirm = true }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("清空 PTT 历史", color = colorScheme.error)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("确认清空 PTT 历史？") },
            text = { Text("将删除全部 ${history.size} 条 PTT 历史记录，不会影响当前的 ST3 成绩和本地最高分。") },
            confirmButton = {
                Button(onClick = {
                    onClearAll()
                    showClearConfirm = false
                }) {
                    Text("确认清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

private fun List<PttHistoryRecord>.toLineChartPoints(): List<LineChartPoint> =
    mapIndexed { idx, rec ->
        val prev = if (idx > 0) this[idx - 1] else null
        val delta = prev?.let { rec.overallPotential - it.overallPotential }
        val deltaText = delta?.let { String.format(Locale.US, "%+.3f", it) }
        val isPositive = when {
            delta == null -> null
            delta > 0.00001 -> true
            delta < -0.00001 -> false
            else -> null
        }
        val subtitle = buildString {
            append("B10 ${PttCalculator.floorTruncate(rec.b10Average, 3)}")
            append(" · B50 ${PttCalculator.floorTruncate(rec.b50Average, 3)}")
            if (rec.note.isNotBlank()) {
                append(" · ${rec.note}")
            }
        }
        LineChartPoint(
            id = rec.id,
            value = rec.overallPotential,
            timestampMillis = rec.timestampMillis,
            formattedValue = PttCalculator.floorTruncate(rec.overallPotential, 3),
            deltaText = deltaText,
            isPositiveDelta = isPositive,
            badge = rec.source.label,
            subtitle = subtitle
        )
    }

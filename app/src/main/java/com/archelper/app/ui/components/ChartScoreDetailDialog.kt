package com.archelper.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.archelper.app.core.model.B50Impact
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.CompletionEntry
import com.archelper.app.core.model.ScoreHistoryRecord
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.theme.LocalArcColors
import com.archelper.app.ui.theme.difficultyColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val CLEAR_STATUS_OPTIONS = listOf(
    ClearStatus.PURE_MEMORY,
    ClearStatus.FULL_RECALL,
    ClearStatus.HARD_CLEAR,
    ClearStatus.NORMAL_CLEAR,
    ClearStatus.EASY_CLEAR,
    ClearStatus.TRACK_LOST
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartScoreDetailDialog(
    entry: CompletionEntry,
    hasScores: Boolean,
    b50Rank: Int? = null,
    hasLocalOverride: Boolean = false,
    scoreHistory: List<ScoreHistoryRecord> = emptyList(),
    onSimulateTargetImpact: (ChartRecord, Int, Boolean) -> B50Impact?,
    onSaveLocalScore: (
        chart: ChartRecord,
        score: Int,
        clearStatus: ClearStatus,
        perfect: Int,
        shinyPerfect: Int,
        far: Int,
        lost: Int
    ) -> Unit,
    onDeleteLocalOverride: (ChartRecord) -> Unit,
    onDeleteScoreHistory: (chartKey: String, recordId: String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val chart = entry.chart
    val scored = entry.scored
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    val diffClr = difficultyColor(chart.diff, arcColors.isDark)
    val isOverrideActive = hasLocalOverride || (scored?.isLocalOverride == true)

    var isEditing by remember(chart.key) { mutableStateOf(false) }
    var scoreText by remember(chart.key, scored?.score) {
        mutableStateOf(scored?.score?.toString().orEmpty())
    }
    var selectedClear by remember(chart.key, scored?.clearStatus) {
        mutableStateOf(scored?.clearStatus ?: ClearStatus.NORMAL_CLEAR)
    }
    var showJudgementsEditor by remember(chart.key) { mutableStateOf(false) }
    var pureText by remember(chart.key, scored?.perfect) {
        mutableStateOf(if ((scored?.perfect ?: 0) > 0) scored!!.perfect.toString() else "")
    }
    var shinyText by remember(chart.key, scored?.shinyPerfect) {
        mutableStateOf(if ((scored?.shinyPerfect ?: 0) > 0) scored!!.shinyPerfect.toString() else "")
    }
    var farText by remember(chart.key, scored?.far) {
        mutableStateOf(if ((scored?.far ?: 0) > 0) scored!!.far.toString() else "")
    }
    var lostText by remember(chart.key, scored?.lost) {
        mutableStateOf(if ((scored?.lost ?: 0) > 0) scored!!.lost.toString() else "")
    }
    var judgementsTouched by remember(chart.key) { mutableStateOf(false) }

    fun enterEditMode(prefillScore: Int? = null, prefillClear: ClearStatus? = null) {
        val initialScore = prefillScore ?: scored?.score
        scoreText = initialScore?.toString().orEmpty()
        selectedClear = prefillClear ?: when {
            initialScore != null && initialScore >= 10_000_000 -> ClearStatus.PURE_MEMORY
            initialScore != null && initialScore < 7_000_000 -> ClearStatus.TRACK_LOST
            scored != null -> scored.clearStatus
            else -> ClearStatus.NORMAL_CLEAR
        }
        pureText = if ((scored?.perfect ?: 0) > 0) scored!!.perfect.toString() else ""
        shinyText = if ((scored?.shinyPerfect ?: 0) > 0) scored!!.shinyPerfect.toString() else ""
        farText = if ((scored?.far ?: 0) > 0) scored!!.far.toString() else ""
        lostText = if ((scored?.lost ?: 0) > 0) scored!!.lost.toString() else ""
        judgementsTouched = false
        showJudgementsEditor = false
        isEditing = true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Hero header banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    diffClr.copy(alpha = if (arcColors.isDark) 0.28f else 0.16f),
                                    colorScheme.surfaceContainerLow
                                )
                            )
                        )
                        .padding(start = 18.dp, top = 16.dp, end = 10.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SongJacketImage(
                            chart = chart,
                            size = 78.dp,
                            borderColor = diffClr,
                            cornerRadius = 12.dp,
                            borderWidth = 1.5.dp,
                            dimmed = !entry.hasRecord && !isEditing
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    color = diffClr,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "${chart.diff} ${chart.levelLabel} · ${chart.constant}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                    )
                                }
                                if (b50Rank != null) {
                                    val (rankText, rankBg, rankFg) = when {
                                        b50Rank <= 10 -> Triple("B10 #$b50Rank · ×2", colorScheme.primary, colorScheme.onPrimary)
                                        b50Rank <= 50 -> Triple("B50 #$b50Rank", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
                                        b50Rank <= 60 -> Triple("溢出 #$b50Rank", colorScheme.surfaceContainerHighest, colorScheme.onSurfaceVariant)
                                        else -> Triple("总榜 #$b50Rank", colorScheme.surfaceContainerHighest, colorScheme.onSurfaceVariant)
                                    }
                                    Surface(color = rankBg, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = rankText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = rankFg,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                                        )
                                    }
                                }
                                if (chart.notes != null) {
                                    Surface(
                                        color = colorScheme.surface.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${chart.notes} Notes",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                                        )
                                    }
                                }
                                if (isOverrideActive) {
                                    Surface(
                                        color = colorScheme.tertiaryContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "本地记录",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = chart.displayTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                fontWeight = FontWeight.ExtraBold,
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
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isEditing) {
                        // View mode: Score + PTT Hero Card
                        Surface(
                            color = colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (scored != null) {
                                    val relTime = remember(scored.date) { PttCalculator.formatRelativeTime(scored.date) }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = if (scored.isLocalOverride) "本地最高记录" else "当前最高成绩",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.onSurfaceVariant
                                                )
                                                if (relTime.isNotEmpty()) {
                                                    Text(
                                                        text = "· $relTime 前",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Text(
                                                text = PttCalculator.formatScore(scored.score),
                                                style = MaterialTheme.typography.headlineMedium.copy(
                                                    fontSize = 28.sp,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colorScheme.onSurface
                                            )
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "单曲 PTT",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = PttCalculator.floorTruncate(scored.playPotential, 4),
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = 22.sp,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colorScheme.primary
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val gradeBadge = if (entry.isTheoretical) "PM 理论值" else entry.effectiveGrade
                                            Surface(
                                                color = colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = gradeBadge,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                            val clearBg = if (scored.clearStatus == ClearStatus.TRACK_LOST) {
                                                colorScheme.errorContainer
                                            } else {
                                                colorScheme.primaryContainer
                                            }
                                            val clearFg = if (scored.clearStatus == ClearStatus.TRACK_LOST) {
                                                colorScheme.onErrorContainer
                                            } else {
                                                colorScheme.onPrimaryContainer
                                            }
                                            Surface(
                                                color = clearBg,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = scored.clearStatus.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = clearFg,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }

                                        FilledTonalButton(
                                            onClick = { enterEditMode() },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("修改分数", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }

                                    if (scored.perfect > 0 || scored.far > 0 || scored.lost > 0) {
                                        val normalPure = (scored.perfect - scored.shinyPerfect).coerceAtLeast(0)
                                        val totalNotes = scored.perfect + scored.far + scored.lost
                                        val shinyPct = if (totalNotes > 0) scored.shinyPerfect * 100.0 / totalNotes else 0.0
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            JudgementTile(
                                                label = "PURE",
                                                value = "${scored.perfect}",
                                                sub = "+${scored.shinyPerfect}",
                                                accent = arcColors.pure,
                                                modifier = Modifier
                                                    .weight(1.1f)
                                                    .fillMaxHeight()
                                            )
                                            JudgementTile(
                                                label = "FAR",
                                                value = "${scored.far}",
                                                sub = null,
                                                accent = arcColors.far,
                                                modifier = Modifier
                                                    .weight(0.8f)
                                                    .fillMaxHeight()
                                            )
                                            JudgementTile(
                                                label = "LOST",
                                                value = "${scored.lost}",
                                                sub = null,
                                                accent = arcColors.lost,
                                                modifier = Modifier
                                                    .weight(0.8f)
                                                    .fillMaxHeight()
                                            )
                                            JudgementTile(
                                                label = "小P / 大P%",
                                                value = "$normalPure",
                                                sub = String.format(Locale.US, "%.1f%%", shinyPct),
                                                accent = colorScheme.secondary,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "未录入 P / F / L 判定明细，点击「修改分数」可补录。",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "暂无成绩记录",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (hasScores) "ST3 存档中未找到该谱面记录，可手动录入本地成绩" else "尚未加载 ST3，可直接手动录入本地成绩",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        FilledTonalButton(onClick = { enterEditMode() }) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("录入分数")
                                        }
                                    }
                                }
                            }
                        }

                        // Milestone hint pill
                        if (scored != null) {
                            val (milestoneIcon, milestoneTint, milestoneText) = when {
                                entry.isTheoretical -> Triple(
                                    Icons.Default.EmojiEvents,
                                    arcColors.pure,
                                    "已达成最高理论值 (MAX)"
                                )
                                entry.isPm && scored.perfect > 0 -> Triple(
                                    Icons.Default.EmojiEvents,
                                    arcColors.pure,
                                    "已达成 Pure Memory · 距理论值还差 ${scored.perfect - scored.shinyPerfect} 个大 P"
                                )
                                scored.score >= 9_900_000 -> Triple(
                                    Icons.AutoMirrored.Filled.TrendingUp,
                                    arcColors.gold,
                                    "距离 PM (10'000'000) 还差 ${10_000_000 - scored.score} 分"
                                )
                                scored.score >= 9_800_000 -> Triple(
                                    Icons.AutoMirrored.Filled.TrendingUp,
                                    arcColors.success,
                                    "距离 EX+ (9'900'000) 还差 ${9_900_000 - scored.score} 分"
                                )
                                else -> Triple(
                                    Icons.AutoMirrored.Filled.TrendingUp,
                                    colorScheme.primary,
                                    "距离 EX (9'800'000) 还差 ${9_800_000 - scored.score} 分"
                                )
                            }
                            Surface(
                                color = milestoneTint.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, milestoneTint.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = milestoneIcon,
                                        contentDescription = null,
                                        tint = milestoneTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = milestoneText,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Medium,
                                        color = colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        // Target PTT cards
                        val targetScores = listOf(
                            "EX · 9,800,000" to 9_800_000,
                            "EX+ · 9,900,000" to 9_900_000,
                            "PM · 10,000,000" to 10_000_000
                        ).filter { (_, target) -> scored == null || scored.score < target }

                        ScoreHistorySection(
                            chart = chart,
                            history = scoreHistory,
                            onDeleteScoreHistory = onDeleteScoreHistory
                        )

                        if (targetScores.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "目标单曲 PTT 参考（按通关计，点击可快速填分）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                                targetScores.forEach { (label, targetScore) ->
                                    val targetPtt = PttCalculator.calculatePlayPotential(
                                        score = targetScore,
                                        constant = chart.constant,
                                        isClear = true
                                    )
                                    val impact = if (hasScores) onSimulateTargetImpact(chart, targetScore, true) else null
                                    Surface(
                                        color = colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                enterEditMode(
                                                    prefillScore = targetScore,
                                                    prefillClear = if (targetScore >= 10_000_000) {
                                                        ClearStatus.PURE_MEMORY
                                                    } else {
                                                        ClearStatus.NORMAL_CLEAR
                                                    }
                                                )
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Medium,
                                                color = colorScheme.onSurface
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "PTT ${PttCalculator.floorTruncate(targetPtt, 4)}",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = colorScheme.primary
                                                )
                                                if (impact != null && impact.delta > 0.00001) {
                                                    Surface(
                                                        color = arcColors.success.copy(alpha = 0.15f),
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = String.format(Locale.US, "%+.3f", impact.delta),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                            fontWeight = FontWeight.Bold,
                                                            color = arcColors.success,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Edit mode: Inline Local Score Editor
                        val parsedScore = scoreText.toIntOrNull()
                        val validScore = parsedScore != null && parsedScore in 0..10_050_000
                        val previewPtt = if (validScore) {
                            PttCalculator.calculatePlayPotential(
                                score = parsedScore!!,
                                constant = chart.constant,
                                isClear = selectedClear.isCleared
                            )
                        } else null
                        val previewGrade = if (validScore) {
                            if (selectedClear == ClearStatus.PURE_MEMORY || parsedScore!! >= 10_000_000) "PM"
                            else PttCalculator.gradeForScore(parsedScore)
                        } else "--"
                        val previewImpact = if (validScore) {
                            onSimulateTargetImpact(chart, parsedScore!!, selectedClear.isCleared)
                        } else null

                        Surface(
                            color = colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "编辑本地成绩",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (previewPtt != null) {
                                        Text(
                                            text = "$previewGrade · PTT ${PttCalculator.floorTruncate(previewPtt, 4)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.primary
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = scoreText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(8)
                                        scoreText = digits
                                        val num = digits.toIntOrNull()
                                        if (num != null) {
                                            selectedClear = when {
                                                num >= 10_000_000 -> ClearStatus.PURE_MEMORY
                                                num < 7_000_000 && selectedClear != ClearStatus.TRACK_LOST -> ClearStatus.TRACK_LOST
                                                num in 7_000_000..9_999_999 &&
                                                    (selectedClear == ClearStatus.PURE_MEMORY || selectedClear == ClearStatus.TRACK_LOST) ->
                                                    ClearStatus.NORMAL_CLEAR
                                                else -> selectedClear
                                            }
                                        }
                                    },
                                    label = { Text("分数 (0 ~ 10050000)") },
                                    supportingText = {
                                        if (validScore) {
                                            Text("格式化显示：${PttCalculator.formatScore(parsedScore!!)}")
                                        } else if (scoreText.isNotEmpty()) {
                                            Text("请输入 0 ~ 10,050,000 之间的整数", color = colorScheme.error)
                                        }
                                    },
                                    isError = scoreText.isNotEmpty() && !validScore,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Quick score fill chips
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        "EX 9.8M" to 9_800_000,
                                        "EX+ 9.9M" to 9_900_000,
                                        "PM 10M" to 10_000_000
                                    ).forEach { (label, preset) ->
                                        FilterChip(
                                            selected = parsedScore == preset,
                                            onClick = {
                                                scoreText = preset.toString()
                                                if (preset >= 10_000_000) {
                                                    selectedClear = ClearStatus.PURE_MEMORY
                                                } else if (!selectedClear.isCleared || selectedClear == ClearStatus.PURE_MEMORY) {
                                                    selectedClear = ClearStatus.NORMAL_CLEAR
                                                }
                                            },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "通关状态 (Clear Lamp)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        CLEAR_STATUS_OPTIONS.forEach { status ->
                                            FilterChip(
                                                selected = selectedClear == status,
                                                onClick = { selectedClear = status },
                                                label = { Text(status.shortLabel) }
                                            )
                                        }
                                    }
                                }

                                // Optional P / F / L editor
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showJudgementsEditor = !showJudgementsEditor }
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "展开修改 P / F / L 判定（选填）",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        imageVector = if (showJudgementsEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = colorScheme.primary
                                    )
                                }

                                AnimatedVisibility(visible = showJudgementsEditor) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = pureText,
                                                onValueChange = {
                                                    pureText = it.filter { ch -> ch.isDigit() }.take(5)
                                                    judgementsTouched = true
                                                },
                                                label = { Text("Pure") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = shinyText,
                                                onValueChange = {
                                                    shinyText = it.filter { ch -> ch.isDigit() }.take(5)
                                                    judgementsTouched = true
                                                },
                                                label = { Text("大P") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = farText,
                                                onValueChange = {
                                                    farText = it.filter { ch -> ch.isDigit() }.take(5)
                                                    judgementsTouched = true
                                                },
                                                label = { Text("Far") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = lostText,
                                                onValueChange = {
                                                    lostText = it.filter { ch -> ch.isDigit() }.take(5)
                                                    judgementsTouched = true
                                                },
                                                label = { Text("Lost") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                if (previewImpact != null) {
                                    val deltaStr = String.format(Locale.US, "%+.3f", previewImpact.delta)
                                    val rankHint = previewImpact.newRank?.let { "第 #$it 位" } ?: "未入榜"
                                    val impactAccent = if (previewImpact.delta > 0.00001) arcColors.success else colorScheme.onSurfaceVariant
                                    Surface(
                                        color = impactAccent.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "保存后预测：$rankHint · 总 PTT ${
                                                PttCalculator.floorTruncate(previewImpact.oldOverallPotential, 3)
                                            } → ${
                                                PttCalculator.floorTruncate(previewImpact.newOverallPotential, 3)
                                            } ($deltaStr)",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "保存后会在本地持久化记录；以后导入 ST3 若低于此分数将沿用本地记录，高于此分数则自动覆盖。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { isEditing = false },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("取消")
                                    }
                                    Button(
                                        onClick = {
                                            val finalScore = parsedScore ?: return@Button
                                            val keepExistingJudgements = !judgementsTouched && scored != null && finalScore == scored.score
                                            val finalPure = when {
                                                judgementsTouched -> (pureText.toIntOrNull() ?: 0).coerceAtLeast(0)
                                                keepExistingJudgements -> scored!!.perfect
                                                else -> 0
                                            }
                                            val finalShiny = when {
                                                judgementsTouched -> (shinyText.toIntOrNull() ?: 0).coerceIn(0, finalPure)
                                                keepExistingJudgements -> scored!!.shinyPerfect
                                                else -> 0
                                            }
                                            val finalFar = when {
                                                judgementsTouched -> (farText.toIntOrNull() ?: 0).coerceAtLeast(0)
                                                keepExistingJudgements -> scored!!.far
                                                else -> 0
                                            }
                                            val finalLost = when {
                                                judgementsTouched -> (lostText.toIntOrNull() ?: 0).coerceAtLeast(0)
                                                keepExistingJudgements -> scored!!.lost
                                                else -> 0
                                            }
                                            onSaveLocalScore(
                                                chart,
                                                finalScore,
                                                selectedClear,
                                                finalPure,
                                                finalShiny,
                                                finalFar,
                                                finalLost
                                            )
                                            isEditing = false
                                        },
                                        enabled = validScore,
                                        modifier = Modifier.weight(1.4f)
                                    ) {
                                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("保存记录")
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                // Footer Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isOverrideActive) {
                        TextButton(
                            onClick = {
                                onDeleteLocalOverride(chart)
                                isEditing = false
                            }
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("恢复 ST3 / 删除记录", color = colorScheme.error)
                        }
                    } else {
                        Spacer(Modifier.height(1.dp))
                    }

                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                }
            }
        }
    }
}

@Composable
private fun JudgementTile(
    label: String,
    value: String,
    sub: String?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.11f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (sub != null) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = accent,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ScoreHistorySection(
    chart: ChartRecord,
    history: List<ScoreHistoryRecord>,
    onDeleteScoreHistory: (chartKey: String, recordId: String) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    val diffClr = difficultyColor(chart.diff, arcColors.isDark)

    var showAllRows by remember(chart.key) { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    val chartPoints = remember(history) {
        history.mapIndexed { idx, rec ->
            val prev = if (idx > 0) history[idx - 1] else null
            val delta = prev?.let { rec.score - it.score }
            val deltaText = delta?.let { String.format(Locale.US, "%+,d", it) }
            val isPositive = when {
                delta == null -> null
                delta > 0 -> true
                delta < 0 -> false
                else -> null
            }
            val clearStatus = ClearStatus.fromCode(rec.clearType, rec.score)
            val grade = PttCalculator.gradeForScore(rec.score, rec.far, rec.lost, rec.perfect)
            val ptt = if (rec.playPotential > 0.0) {
                rec.playPotential
            } else {
                PttCalculator.calculatePlayPotential(rec.score, chart.constant, clearStatus.isCleared)
            }
            val sub = buildString {
                append("PTT ${PttCalculator.floorTruncate(ptt, 4)}")
                append(" · ${rec.source.label}")
                if (rec.note.isNotBlank()) append(" · ${rec.note}")
            }
            LineChartPoint(
                id = rec.id,
                value = rec.score.toDouble(),
                timestampMillis = rec.timestampMillis,
                formattedValue = PttCalculator.formatScore(rec.score),
                deltaText = deltaText,
                isPositiveDelta = isPositive,
                badge = "$grade · ${clearStatus.shortLabel}",
                subtitle = sub
            )
        }
    }

    val referenceLines = remember(colorScheme, arcColors) {
        listOf(
            ChartReferenceLine(9_800_000.0, "EX", colorScheme.primary),
            ChartReferenceLine(9_900_000.0, "EX+", arcColors.success),
            ChartReferenceLine(10_000_000.0, "PM", arcColors.pure)
        )
    }

    Surface(
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = diffClr,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "分数历史趋势",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${history.size} 条",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }

            HistoryLineChart(
                points = chartPoints,
                formatYAxis = { v -> PttCalculator.formatScore(v.roundToInt().coerceIn(0, 10_050_000)) },
                lineColor = diffClr,
                minSpan = 20_000.0,
                chartHeight = 166.dp,
                referenceLines = referenceLines,
                showCallout = false,
                emptyText = "暂无该谱面历史记录，导入 ST3 或修改分数后即可追踪变化"
            )

            if (history.isNotEmpty()) {
                val reversedWithPrev = remember(history) {
                    history.mapIndexed { idx, rec ->
                        val prev = if (idx > 0) history[idx - 1] else null
                        rec to prev
                    }.reversed()
                }
                val visibleRows = if (showAllRows) reversedWithPrev else reversedWithPrev.take(4)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    visibleRows.forEach { (rec, prev) ->
                        val delta = prev?.let { rec.score - it.score }
                        val clearStatus = ClearStatus.fromCode(rec.clearType, rec.score)
                        val grade = PttCalculator.gradeForScore(rec.score, rec.far, rec.lost, rec.perfect)
                        val ptt = if (rec.playPotential > 0.0) {
                            rec.playPotential
                        } else {
                            PttCalculator.calculatePlayPotential(rec.score, chart.constant, clearStatus.isCleared)
                        }

                        Surface(
                            color = colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = PttCalculator.formatScore(rec.score),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onSurface
                                        )
                                        if (delta != null && delta != 0) {
                                            Text(
                                                text = String.format(Locale.US, "%+,d", delta),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = if (delta > 0) arcColors.success else colorScheme.error
                                            )
                                        }
                                        Surface(
                                            color = colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(5.dp)
                                        ) {
                                            Text(
                                                text = "$grade · ${clearStatus.shortLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = buildString {
                                            if (rec.timestampMillis > 0L) {
                                                append(dateFormatter.format(Date(rec.timestampMillis)))
                                            } else {
                                                append("存档未记录时间")
                                            }
                                            append(" · ")
                                            append("PTT ${PttCalculator.floorTruncate(ptt, 4)}")
                                            append(" · ${rec.source.label}")
                                            if (rec.note.isNotBlank()) append(" · ${rec.note}")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = { onDeleteScoreHistory(chart.key, rec.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "删除历史",
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (reversedWithPrev.size > 4) {
                        TextButton(
                            onClick = { showAllRows = !showAllRows },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = if (showAllRows) "收起明细" else "展开全部 ${reversedWithPrev.size} 条记录",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

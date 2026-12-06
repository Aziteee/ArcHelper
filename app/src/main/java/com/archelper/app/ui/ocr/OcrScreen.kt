package com.archelper.app.ui.ocr

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.OcrAnalysisResult
import com.archelper.app.core.model.ChartMatchCandidate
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
    var showImageZoom by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OcrActionHeaderCard(
                isWide = isWide,
                hasCachedImage = state.cachedImagePath != null,
                isProcessing = state.isProcessing,
                onPickImage = onPickImage,
                onRetryOcr = onRetryOcr
            )

            val hasAnyContent = state.cachedImagePath != null ||
                state.result != null ||
                state.isProcessing ||
                state.errorMessage != null

            if (!hasAnyContent) {
                OcrEmptyGuideCard()
            } else if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (state.cachedImagePath != null) {
                        Column(
                            modifier = Modifier.weight(0.38f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ScreenshotPreviewCard(
                                imagePath = state.cachedImagePath,
                                maxHeightDp = 340,
                                onClickPreview = { showImageZoom = true }
                            )
                            state.result?.let { res ->
                                RawOcrTextSection(
                                    rawText = res.parsed.rawText,
                                    expanded = showRawText,
                                    onToggle = { showRawText = !showRawText }
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(if (state.cachedImagePath != null) 0.62f else 1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        OcrStatusAndResultSection(
                            state = state,
                            isWide = true,
                            showRawText = showRawText,
                            includeRawTextSection = state.cachedImagePath == null,
                            onToggleRawText = { showRawText = !showRawText },
                            onSelectCandidate = onSelectCandidate,
                            onClearStatusChange = onClearStatusChange,
                            onEditScore = { showScoreEdit = true },
                            onOpenManualSearch = { showManualSearch = true }
                        )
                    }
                }
            } else {
                if (state.isProcessing) {
                    ProcessingCard()
                }
                if (state.errorMessage != null) {
                    ErrorBanner(message = state.errorMessage)
                }
                if (state.cachedImagePath != null) {
                    ScreenshotPreviewCard(
                        imagePath = state.cachedImagePath,
                        maxHeightDp = 210,
                        onClickPreview = { showImageZoom = true }
                    )
                }
                state.result?.let { res ->
                    ResultBreakdownCard(
                        res = res,
                        onToggleClear = onClearStatusChange,
                        onEditScore = { showScoreEdit = true },
                        onOpenManualSearch = { showManualSearch = true }
                    )
                    CandidatesCard(
                        res = res,
                        isWide = false,
                        onSelectCandidate = onSelectCandidate,
                        onOpenManualSearch = { showManualSearch = true }
                    )
                    RawOcrTextSection(
                        rawText = res.parsed.rawText,
                        expanded = showRawText,
                        onToggle = { showRawText = !showRawText }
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

    if (showImageZoom && state.cachedImagePath != null) {
        ImagePreviewDialog(
            imagePath = state.cachedImagePath,
            onDismiss = { showImageZoom = false }
        )
    }
}

@Composable
private fun OcrActionHeaderCard(
    isWide: Boolean,
    hasCachedImage: Boolean,
    isProcessing: Boolean,
    onPickImage: () -> Unit,
    onRetryOcr: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "成绩截图 OCR 识别 & PTT 计算",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 16.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickImage,
                        enabled = !isProcessing
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("选择成绩截图")
                    }
                    if (hasCachedImage) {
                        FilledTonalButton(
                            onClick = onRetryOcr,
                            enabled = !isProcessing
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重新识别")
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "成绩截图 OCR 识别 & PTT 计算",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickImage,
                        enabled = !isProcessing,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("选择成绩截图", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (hasCachedImage) {
                        FilledTonalButton(
                            onClick = onRetryOcr,
                            enabled = !isProcessing
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重新识别", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrEmptyGuideCard() {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.DocumentScanner,
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Text(
                text = "尚未导入成绩截图",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun OcrStatusAndResultSection(
    state: OcrUiState,
    isWide: Boolean,
    showRawText: Boolean,
    includeRawTextSection: Boolean,
    onToggleRawText: () -> Unit,
    onSelectCandidate: (ChartRecord) -> Unit,
    onClearStatusChange: (Boolean) -> Unit,
    onEditScore: () -> Unit,
    onOpenManualSearch: () -> Unit
) {
    if (state.isProcessing) {
        ProcessingCard()
    }
    if (state.errorMessage != null) {
        ErrorBanner(message = state.errorMessage)
    }
    state.result?.let { res ->
        ResultBreakdownCard(
            res = res,
            onToggleClear = onClearStatusChange,
            onEditScore = onEditScore,
            onOpenManualSearch = onOpenManualSearch
        )
        CandidatesCard(
            res = res,
            isWide = isWide,
            onSelectCandidate = onSelectCandidate,
            onOpenManualSearch = onOpenManualSearch
        )
        if (includeRawTextSection) {
            RawOcrTextSection(
                rawText = res.parsed.rawText,
                expanded = showRawText,
                onToggle = onToggleRawText
            )
        }
    }
}

@Composable
private fun ProcessingCard() {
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

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun ScreenshotPreviewCard(
    imagePath: String,
    maxHeightDp: Int,
    onClickPreview: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClickPreview),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "待识别截图",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "点击放大",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary
                    )
                }
            }
            AsyncImage(
                model = File(imagePath),
                contentDescription = "待识别截图",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeightDp.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorScheme.surfaceContainerHighest)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainerLow),
        border = BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Top song header + PTT badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (chart != null) {
                    SongJacketImage(
                        chart = chart,
                        size = 72.dp,
                        borderColor = difficultyColor(chart.diff, arcColors.isDark)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (chart != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val diffClr = difficultyColor(chart.diff, arcColors.isDark)
                            Surface(
                                color = diffClr.copy(alpha = if (arcColors.isDark) 0.25f else 0.14f),
                                border = BorderStroke(1.dp, diffClr),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.align(Alignment.CenterVertically)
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
                                Surface(
                                    color = colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Text(
                                        "物量 ${chart.notes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = chart.displayTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = chart.displayArtist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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

                Surface(
                    color = colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "单曲 PTT",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                        Text(
                            text = res.playPotential?.let { PttCalculator.floorTruncate(it, 3) } ?: "--",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colorScheme.onPrimaryContainer,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Score + Grade + Clear Status panel
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("识别分数", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = PttCalculator.formatScore(res.effectiveScore),
                                    style = MaterialTheme.typography.headlineSmall,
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
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        FilledTonalButton(onClick = onEditScore) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("修改分数")
                        }
                    }

                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "通关状态（影响 >= 980 万分保底计算）",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (res.effectiveIsClear) "已通关 · 结算保底 +0.2" else "Track Lost · 无保底 (+0)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (res.effectiveIsClear) arcColors.success else colorScheme.error
                            )
                        }
                        Switch(
                            checked = res.effectiveIsClear,
                            onCheckedChange = onToggleClear
                        )
                    }
                }
            }

            // Judgements 3-column metrics
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val totalStr = buildString {
                    val sum = res.parsed.totalNotes
                    if (sum != null) {
                        append("判定合计 $sum")
                        val chartNotes = chart?.notes
                        if (chartNotes != null && chartNotes > 0) {
                            append(if (sum == chartNotes) " · 与谱面物量一致" else " · 谱面物量 $chartNotes")
                        }
                    } else {
                        append("判定分布")
                    }
                }
                Text(
                    text = totalStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JudgementMetricChip(
                        label = "PURE",
                        value = res.parsed.pure?.toString() ?: "-",
                        accent = arcColors.pure,
                        modifier = Modifier.weight(1f)
                    )
                    JudgementMetricChip(
                        label = "FAR",
                        value = res.parsed.far?.toString() ?: "-",
                        accent = arcColors.far,
                        modifier = Modifier.weight(1f)
                    )
                    JudgementMetricChip(
                        label = "LOST",
                        value = res.parsed.lost?.toString() ?: "-",
                        accent = arcColors.lost,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // B50 Impact preview if ST3 loaded
            res.b50Impact?.let { impact ->
                val deltaStr = String.format(Locale.US, "%+.3f", impact.delta)
                val rankStr = impact.newRank?.let { "位列第 #$it" } ?: "未入榜"
                val isImproved = impact.delta > 0.00001
                val accent = if (isImproved) arcColors.success else colorScheme.primary
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = accent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isImproved) arcColors.success else colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isImproved) {
                                "计入当前 ST3 后：$rankStr · 总 PTT ${PttCalculator.floorTruncate(impact.oldOverallPotential, 3)} → ${PttCalculator.floorTruncate(impact.newOverallPotential, 3)} ($deltaStr)"
                            } else {
                                "对比当前 ST3：$rankStr · 未超越现有该谱面最高分或未进 B50"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JudgementMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CandidatesCard(
    res: OcrAnalysisResult,
    isWide: Boolean,
    onSelectCandidate: (ChartRecord) -> Unit,
    onOpenManualSearch: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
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
            } else if (isWide) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    res.candidates.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { cand ->
                                CandidateItemCard(
                                    cand = cand,
                                    selected = res.selectedChart?.key == cand.chart.key,
                                    onClick = { onSelectCandidate(cand.chart) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    res.candidates.forEach { cand ->
                        CandidateItemCard(
                            cand = cand,
                            selected = res.selectedChart?.key == cand.chart.key,
                            onClick = { onSelectCandidate(cand.chart) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateItemCard(
    cand: ChartMatchCandidate,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current
    val diffClr = difficultyColor(cand.chart.diff, arcColors.isDark)

    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colorScheme.primary else colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 34.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(diffClr)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${cand.chart.displayTitle} [${cand.chart.diff} ${cand.chart.constant}]",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (cand.reasons.isNotEmpty()) {
                    Text(
                        text = cand.reasons.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                color = if (selected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "${cand.confidencePercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun RawOcrTextSection(
    rawText: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onToggle,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(if (expanded) "隐藏 OCR 原始文本" else "查看 OCR 原始文本")
        }
        AnimatedVisibility(visible = expanded) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OCR 识别原始输出",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(rawText))
                                Toast.makeText(context, "已复制 OCR 文本", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("复制", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text(
                        text = rawText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ImagePreviewDialog(
    imagePath: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "原图预览",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
                AsyncImage(
                    model = File(imagePath),
                    contentDescription = "原图预览",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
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

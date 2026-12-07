package com.archelper.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archelper.app.ui.theme.LocalArcColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class LineChartPoint(
    val id: String,
    val value: Double,
    val timestampMillis: Long,
    val formattedValue: String,
    val deltaText: String? = null,
    val isPositiveDelta: Boolean? = null,
    val badge: String = "",
    val subtitle: String = ""
)

data class ChartReferenceLine(
    val value: Double,
    val label: String,
    val color: Color
)

@Composable
fun HistoryLineChart(
    points: List<LineChartPoint>,
    formatYAxis: (Double) -> String,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    minSpan: Double = 0.02,
    chartHeight: Dp = 176.dp,
    referenceLines: List<ChartReferenceLine> = emptyList(),
    showCallout: Boolean = true,
    emptyText: String = "暂无历史记录"
) {
    val colorScheme = MaterialTheme.colorScheme
    val arcColors = LocalArcColors.current

    if (points.isEmpty()) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    var selectedIndex by remember(points.size, points.lastOrNull()?.id) {
        mutableIntStateOf(points.lastIndex)
    }
    val safeIndex = selectedIndex.coerceIn(0, points.lastIndex)
    val selectedPoint = points[safeIndex]

    val dateTimeFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val shortDateFormatter = remember { SimpleDateFormat("MM/dd", Locale.getDefault()) }

    val (yMin, yMax) = remember(points, minSpan) {
        val rawMin = points.minOf { it.value }
        val rawMax = points.maxOf { it.value }
        val rawSpan = rawMax - rawMin
        val effectiveSpan = maxOf(rawSpan, minSpan)
        val pad = effectiveSpan * 0.16
        val mid = (rawMin + rawMax) / 2.0
        val low = if (rawSpan < minSpan) (mid - minSpan / 2.0 - pad) else (rawMin - pad)
        val high = if (rawSpan < minSpan) (mid + minSpan / 2.0 + pad) else (rawMax + pad)
        maxOf(0.0, low) to maxOf(high, low + 1e-6)
    }

    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = TextStyle(
        color = colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        fontFeatureSettings = "tnum"
    )

    val yLabels = remember(yMin, yMax) {
        val steps = 4
        (0..steps).map { i ->
            val v = yMax - (yMax - yMin) * (i.toDouble() / steps)
            v to formatYAxis(v)
        }
    }

    val maxYLabelWidthPx = remember(yLabels, axisLabelStyle) {
        yLabels.maxOfOrNull { (_, label) ->
            textMeasurer.measure(label, style = axisLabelStyle).size.width
        } ?: 48
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Selected point callout header
        if (showCallout) {
            Surface(
                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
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
                                text = selectedPoint.formattedValue,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.ExtraBold,
                                color = lineColor
                            )
                            val delta = selectedPoint.deltaText
                            if (!delta.isNullOrBlank()) {
                                val deltaClr = when (selectedPoint.isPositiveDelta) {
                                    true -> arcColors.success
                                    false -> colorScheme.error
                                    null -> colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    color = deltaClr.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = delta,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = deltaClr,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                            if (selectedPoint.badge.isNotBlank()) {
                                Surface(
                                    color = colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = selectedPoint.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }
                        val timeStr = if (selectedPoint.timestampMillis > 0L) {
                            dateTimeFormatter.format(Date(selectedPoint.timestampMillis))
                        } else {
                            "存档未记录时间"
                        }
                        val detailLine = buildString {
                            append("#${safeIndex + 1}/${points.size} · $timeStr")
                            if (selectedPoint.subtitle.isNotBlank()) {
                                append(" · ${selectedPoint.subtitle}")
                            }
                        }
                        Text(
                            text = detailLine,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Interactive Canvas Chart
        Surface(
            color = colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
        ) {
            val gridColor = colorScheme.outlineVariant.copy(alpha = 0.55f)
            val dotBgColor = colorScheme.surfaceContainerLowest

            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(points) {
                            val leftPad = maxYLabelWidthPx + 14.dp.toPx()
                            val rightPad = 14.dp.toPx()
                            val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)

                            fun pickIndex(xPos: Float): Int {
                                if (points.size <= 1) return 0
                                val ratio = ((xPos - leftPad) / chartW).coerceIn(0f, 1f)
                                return (ratio * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            }

                            detectTapGestures { offset ->
                                selectedIndex = pickIndex(offset.x)
                            }
                        }
                        .pointerInput(points) {
                            val leftPad = maxYLabelWidthPx + 14.dp.toPx()
                            val rightPad = 14.dp.toPx()
                            val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)

                            fun pickIndex(xPos: Float): Int {
                                if (points.size <= 1) return 0
                                val ratio = ((xPos - leftPad) / chartW).coerceIn(0f, 1f)
                                return (ratio * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            }

                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                selectedIndex = pickIndex(change.position.x)
                            }
                        }
                ) {
                    val leftPad = maxYLabelWidthPx + 14.dp.toPx()
                    val rightPad = 14.dp.toPx()
                    val topPad = 12.dp.toPx()
                    val bottomPad = 24.dp.toPx()

                    val plotLeft = leftPad
                    val plotRight = (size.width - rightPad).coerceAtLeast(plotLeft + 1f)
                    val plotTop = topPad
                    val plotBottom = (size.height - bottomPad).coerceAtLeast(plotTop + 1f)
                    val plotWidth = plotRight - plotLeft
                    val plotHeight = plotBottom - plotTop

                    fun yForValue(v: Double): Float {
                        val norm = ((v - yMin) / (yMax - yMin)).coerceIn(0.0, 1.0)
                        return (plotBottom - norm * plotHeight).toFloat()
                    }

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    // Horizontal grid lines & Y labels
                    yLabels.forEachIndexed { idx, (_, label) ->
                        val y = plotTop + plotHeight * (idx.toFloat() / (yLabels.size - 1))
                        drawLine(
                            color = gridColor,
                            start = Offset(plotLeft, y),
                            end = Offset(plotRight, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (idx == yLabels.lastIndex) null else dashEffect
                        )
                        val measured = textMeasurer.measure(label, style = axisLabelStyle)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x = (plotLeft - measured.size.width - 6.dp.toPx()).coerceAtLeast(2.dp.toPx()),
                                y = (y - measured.size.height / 2f).coerceIn(0f, size.height - measured.size.height)
                            )
                        )
                    }

                    // Reference milestone lines if inside [yMin, yMax]
                    for (ref in referenceLines) {
                        if (ref.value in yMin..yMax) {
                            val ry = yForValue(ref.value)
                            drawLine(
                                color = ref.color.copy(alpha = 0.55f),
                                start = Offset(plotLeft, ry),
                                end = Offset(plotRight, ry),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashEffect
                            )
                            val refMeasured = textMeasurer.measure(
                                ref.label,
                                style = axisLabelStyle.copy(color = ref.color, fontWeight = FontWeight.Bold)
                            )
                            drawText(
                                textLayoutResult = refMeasured,
                                topLeft = Offset(
                                    x = (plotRight - refMeasured.size.width - 2.dp.toPx()).coerceAtLeast(plotLeft),
                                    y = (ry - refMeasured.size.height - 2.dp.toPx()).coerceAtLeast(0f)
                                )
                            )
                        }
                    }

                    // Coordinates for each point
                    val coords = points.mapIndexed { idx, pt ->
                        val x = if (points.size == 1) {
                            plotLeft + plotWidth / 2f
                        } else {
                            plotLeft + plotWidth * (idx.toFloat() / (points.size - 1))
                        }
                        Offset(x, yForValue(pt.value))
                    }

                    // Area gradient under the line
                    if (coords.size >= 2) {
                        val areaPath = Path().apply {
                            moveTo(coords.first().x, plotBottom)
                            for (c in coords) {
                                lineTo(c.x, c.y)
                            }
                            lineTo(coords.last().x, plotBottom)
                            close()
                        }
                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    lineColor.copy(alpha = 0.28f),
                                    lineColor.copy(alpha = 0.02f)
                                ),
                                startY = plotTop,
                                endY = plotBottom
                            )
                        )

                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                lineTo(coords[i].x, coords[i].y)
                            }
                        }
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Vertical crosshair for selected point
                    val selCoord = coords[safeIndex]
                    drawLine(
                        color = lineColor.copy(alpha = 0.45f),
                        start = Offset(selCoord.x, plotTop),
                        end = Offset(selCoord.x, plotBottom),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    // Point markers (thin out inner dots if > 40 points so it stays clean)
                    val step = if (coords.size > 40) (coords.size / 25).coerceAtLeast(1) else 1
                    coords.forEachIndexed { idx, c ->
                        if (idx == safeIndex || idx == 0 || idx == coords.lastIndex || idx % step == 0) {
                            if (idx == safeIndex) {
                                drawCircle(
                                    color = lineColor.copy(alpha = 0.22f),
                                    radius = 9.dp.toPx(),
                                    center = c
                                )
                                drawCircle(
                                    color = lineColor,
                                    radius = 5.dp.toPx(),
                                    center = c
                                )
                                drawCircle(
                                    color = dotBgColor,
                                    radius = 2.2.dp.toPx(),
                                    center = c
                                )
                            } else {
                                drawCircle(
                                    color = lineColor,
                                    radius = 3.2.dp.toPx(),
                                    center = c
                                )
                                drawCircle(
                                    color = dotBgColor,
                                    radius = 1.5.dp.toPx(),
                                    center = c
                                )
                            }
                        }
                    }

                    // X-axis date labels (start & end, or center if single point)
                    if (points.size == 1) {
                        val ts = points.first().timestampMillis
                        if (ts > 0L) {
                            val lbl = shortDateFormatter.format(Date(ts))
                            val m = textMeasurer.measure(lbl, style = axisLabelStyle)
                            drawText(
                                textLayoutResult = m,
                                topLeft = Offset(
                                    x = (coords.first().x - m.size.width / 2f).coerceIn(plotLeft, plotRight - m.size.width),
                                    y = plotBottom + 5.dp.toPx()
                                )
                            )
                        }
                    } else {
                        val firstTs = points.first().timestampMillis
                        val lastTs = points.last().timestampMillis
                        if (firstTs > 0L) {
                            val firstLbl = shortDateFormatter.format(Date(firstTs))
                            val fm = textMeasurer.measure(firstLbl, style = axisLabelStyle)
                            drawText(
                                textLayoutResult = fm,
                                topLeft = Offset(plotLeft, plotBottom + 5.dp.toPx())
                            )
                        }
                        if (lastTs > 0L) {
                            val lastLbl = shortDateFormatter.format(Date(lastTs))
                            val lm = textMeasurer.measure(lastLbl, style = axisLabelStyle)
                            drawText(
                                textLayoutResult = lm,
                                topLeft = Offset((plotRight - lm.size.width).coerceAtLeast(plotLeft), plotBottom + 5.dp.toPx())
                            )
                        }
                        if (points.size >= 3) {
                            val midIdx = points.size / 2
                            val midTs = points[midIdx].timestampMillis
                            if (midTs > 0L && abs(coords[midIdx].x - plotLeft) > 48.dp.toPx() &&
                                abs(plotRight - coords[midIdx].x) > 48.dp.toPx()
                            ) {
                                val midLbl = shortDateFormatter.format(Date(midTs))
                                val mm = textMeasurer.measure(midLbl, style = axisLabelStyle)
                                drawText(
                                    textLayoutResult = mm,
                                    topLeft = Offset(coords[midIdx].x - mm.size.width / 2f, plotBottom + 5.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.archelper.app.st3

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import com.archelper.app.core.data.ThemeMode
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ScoredChart
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.theme.difficultyColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

typealias ExportedB50Image = ExportedImage

object B50ImageExporter {

    private val mediumTypeface get() = ImageExportSupport.mediumTypeface
    private val regularTypeface get() = ImageExportSupport.regularTypeface
    private val boldTypeface get() = ImageExportSupport.boldTypeface

    suspend fun exportReportPng(
        context: Context,
        report: B50Report,
        chartDbVersion: String,
        themeMode: ThemeMode = ThemeMode.SYSTEM,
        dynamicColor: Boolean = true
    ): ExportedB50Image = withContext(Dispatchers.IO) {
        val jacketFiles = ImageExportSupport.cacheJacketsToDisk(context, report.best50.map { it.chart })
        val jackets = jacketFiles.mapValues { (_, file) ->
            ImageExportSupport.decodeSampledBitmap(file, 160)
        }
        val palette = ImageExportSupport.buildPalette(context, themeMode, dynamicColor)
        val bitmap = renderReportBitmap(report, chartDbVersion, jackets, palette)
        jackets.values.forEach { it?.recycle() }

        val exported = ImageExportSupport.publishBitmap(context, bitmap, "ArcHelper_B50")
        bitmap.recycle()
        exported
    }

    private fun renderReportBitmap(
        report: B50Report,
        chartDbVersion: String,
        jackets: Map<String, Bitmap?>,
        palette: ExportPalette
    ): Bitmap {
        val cols = 5
        val padding = 56f
        val gap = 22f
        val cardW = 456f
        val cardH = 156f
        val headerH = 264f
        val sectionHeaderH = 40f
        val sectionGap = 16f

        val b10Items = report.best50.take(10)
        val b40Items = if (report.best50.size > 10) report.best50.drop(10) else emptyList()
        val b10Rows = if (b10Items.isEmpty()) 0 else ceil(b10Items.size / cols.toDouble()).toInt()
        val b40Rows = if (b40Items.isEmpty()) 0 else ceil(b40Items.size / cols.toDouble()).toInt()

        val width = (padding * 2 + cols * cardW + (cols - 1) * gap).toInt()
        var contentH = padding + headerH
        if (b10Rows > 0) {
            contentH += 36f + sectionHeaderH + sectionGap + b10Rows * cardH + (b10Rows - 1) * gap
        }
        if (b40Rows > 0) {
            contentH += 40f + sectionHeaderH + sectionGap + b40Rows * cardH + (b40Rows - 1) * gap
        }
        val footerH = 64f
        val height = (contentH + footerH + padding * 0.6f).toInt()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Ambient gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                palette.bgStart,
                palette.bgEnd,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Hero Header
        val headerRect = RectF(padding, padding, width - padding, padding + headerH)
        drawHeaderPanel(canvas, headerRect, report, chartDbVersion, palette)

        var cursorY = headerRect.bottom

        // BEST 10 section
        if (b10Items.isNotEmpty()) {
            cursorY += 36f
            drawSectionHeader(
                canvas = canvas,
                left = padding,
                right = width - padding,
                top = cursorY,
                title = "BEST 10",
                badge = "Top 10 · 权重 ×2",
                palette = palette
            )
            cursorY += sectionHeaderH + sectionGap
            b10Items.forEachIndexed { index, item ->
                val row = index / cols
                val col = index % cols
                val left = padding + col * (cardW + gap)
                val top = cursorY + row * (cardH + gap)
                drawChartCard(
                    canvas = canvas,
                    item = item,
                    rank = index + 1,
                    rect = RectF(left, top, left + cardW, top + cardH),
                    jacket = jackets[item.chart.jacketFileName],
                    palette = palette
                )
            }
            cursorY += b10Rows * cardH + (b10Rows - 1) * gap
        }

        // BEST 11 - 50 section
        if (b40Items.isNotEmpty()) {
            cursorY += 40f
            drawSectionHeader(
                canvas = canvas,
                left = padding,
                right = width - padding,
                top = cursorY,
                title = "BEST 11 – 50",
                badge = "#11 – #${10 + b40Items.size}",
                palette = palette
            )
            cursorY += sectionHeaderH + sectionGap
            b40Items.forEachIndexed { index, item ->
                val row = index / cols
                val col = index % cols
                val left = padding + col * (cardW + gap)
                val top = cursorY + row * (cardH + gap)
                drawChartCard(
                    canvas = canvas,
                    item = item,
                    rank = 11 + index,
                    rect = RectF(left, top, left + cardW, top + cardH),
                    jacket = jackets[item.chart.jacketFileName],
                    palette = palette
                )
            }
            cursorY += b40Rows * cardH + (b40Rows - 1) * gap
        }

        // Footer
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(report.generatedAtMillis))
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = 20f
            typeface = regularTypeface
        }
        val footerText = "ArcHelper · Arcaea B50 Report · $dateStr"
        val footerW = footerPaint.measureText(footerText)
        canvas.drawText(footerText, (width - footerW) / 2f, cursorY + 48f, footerPaint)

        return bitmap
    }

    private fun drawHeaderPanel(
        canvas: Canvas,
        rect: RectF,
        report: B50Report,
        chartDbVersion: String,
        palette: ExportPalette
    ) {
        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                palette.headerStart,
                palette.headerEnd,
                Shader.TileMode.CLAMP
            )
            setShadowLayer(18f, 0f, 6f, palette.cardShadow)
        }
        canvas.drawRoundRect(rect, 28f, 28f, panelPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            color = palette.headerBorder
        }
        canvas.drawRoundRect(rect, 28f, 28f, borderPaint)

        val innerLeft = rect.left + 36f
        val innerRight = rect.right - 36f
        val innerTop = rect.top + 28f

        // Brand tag + Title
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
        }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimary
            textSize = 22f
            typeface = boldTypeface
        }
        val badgeLabel = "ArcHelper"
        val badgeW = badgeTextPaint.measureText(badgeLabel) + 28f
        val badgeRect = RectF(innerLeft, innerTop + 6f, innerLeft + badgeW, innerTop + 44f)
        canvas.drawRoundRect(badgeRect, 12f, 12f, badgePaint)
        canvas.drawText(badgeLabel, innerLeft + 14f, innerTop + 33f, badgeTextPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimaryContainer
            textSize = 42f
            typeface = boldTypeface
        }
        canvas.drawText("B50 Report", badgeRect.right + 18f, innerTop + 39f, titlePaint)

        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(report.generatedAtMillis))
        val verText = if (chartDbVersion.isNotBlank()) {
            "Arcaea DB v$chartDbVersion  ·  $dateStr  ·  共 ${report.totalCount} 张谱面"
        } else {
            "$dateStr  ·  共 ${report.totalCount} 张谱面"
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimaryContainer
            alpha = 195
            textSize = 22f
            typeface = regularTypeface
        }
        canvas.drawText(verText, innerLeft, innerTop + 78f, subPaint)

        // Right Potential Hero Block
        val pttValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
            textSize = 86f
            fontFeatureSettings = "tnum"
            typeface = boldTypeface
        }
        val pttLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimaryContainer
            alpha = 200
            textSize = 22f
            typeface = mediumTypeface
        }
        val pttText = report.formattedPotential
        val pttW = pttValuePaint.measureText(pttText)
        val pttX = innerRight - pttW
        canvas.drawText("Potential", pttX + 2f, innerTop + 22f, pttLabelPaint)
        canvas.drawText(pttText, pttX, innerTop + 96f, pttValuePaint)

        // Bottom Stat Tiles Row (fills full header width cleanly)
        val tileTop = rect.bottom - 108f
        val tileBottom = rect.bottom - 26f
        val tileGap = 16f
        val totalTilesW = innerRight - innerLeft
        // Weights: 1, 1, 1, 1, 1, 1.8 => sum = 6.8
        val weights = floatArrayOf(1f, 1f, 1f, 1f, 1f, 1.8f)
        val weightSum = weights.sum()
        val availW = totalTilesW - tileGap * (weights.size - 1)

        val tiles = listOf(
            Triple("B10 均分", PttCalculator.floorTruncate(report.b10Average, 3), palette.primary),
            Triple("B50 均分", PttCalculator.floorTruncate(report.b50Average, 3), palette.onSurface),
            Triple("B10 门槛", PttCalculator.floorTruncate(report.b10Floor, 3), palette.onSurface),
            Triple("B50 门槛", PttCalculator.floorTruncate(report.b50Floor, 3), palette.onSurface),
            Triple("天地差", PttCalculator.floorTruncate(report.b50Spread, 3), palette.onSurface),
            Triple(
                "评级统计",
                "PM ${report.pmCount}  ·  FR ${report.frCount}  ·  EX+ ${report.exPlusCount}  ·  EX ${report.exCount}",
                palette.onSurface
            )
        )

        var tileX = innerLeft
        tiles.forEachIndexed { idx, (label, value, valueColor) ->
            val w = availW * (weights[idx] / weightSum)
            val tileRect = RectF(tileX, tileTop, tileX + w, tileBottom)
            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.headerTileBg
            }
            canvas.drawRoundRect(tileRect, 14f, 14f, tilePaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.onSurfaceVariant
                textSize = 18f
                typeface = mediumTypeface
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valueColor
                textSize = if (idx == 5) 22f else 28f
                fontFeatureSettings = "tnum"
                typeface = boldTypeface
            }

            canvas.drawText(label, tileRect.left + 16f, tileRect.top + 28f, labelPaint)
            canvas.drawText(value, tileRect.left + 16f, tileRect.bottom - 18f, valPaint)

            tileX += w + tileGap
        }
    }

    private fun drawSectionHeader(
        canvas: Canvas,
        left: Float,
        right: Float,
        top: Float,
        title: String,
        badge: String,
        palette: ExportPalette
    ) {
        val centerY = top + 20f
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primary }
        canvas.drawRoundRect(RectF(left, centerY - 13f, left + 7f, centerY + 13f), 3.5f, 3.5f, pillPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = 28f
            typeface = boldTypeface
        }
        val titleX = left + 18f
        canvas.drawText(title, titleX, centerY + 10f, titlePaint)
        val titleW = titlePaint.measureText(title)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = 20f
            typeface = mediumTypeface
        }
        val badgeW = badgePaint.measureText(badge)
        canvas.drawText(badge, right - badgeW, centerY + 7f, badgePaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.dividerLine
            strokeWidth = 2f
        }
        val lineStartX = titleX + titleW + 20f
        val lineEndX = right - badgeW - 20f
        if (lineEndX > lineStartX) {
            canvas.drawLine(lineStartX, centerY, lineEndX, centerY, linePaint)
        }
    }

    private fun drawChartCard(
        canvas: Canvas,
        item: ScoredChart,
        rank: Int,
        rect: RectF,
        jacket: Bitmap?,
        palette: ExportPalette
    ) {
        val isB10 = rank <= 10
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isB10) palette.b10CardSurface else palette.cardSurface
            setShadowLayer(12f, 0f, 4f, palette.cardShadow)
        }
        canvas.drawRoundRect(rect, 18f, 18f, cardPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isB10) 1.8f else 1.1f
            color = if (isB10) palette.b10CardBorder else palette.cardBorder
        }
        canvas.drawRoundRect(rect, 18f, 18f, strokePaint)

        val diffColor = difficultyColor(item.chart.diff, palette.isDark).toArgb()

        // Left cover thumbnail
        val jacketSize = 126f
        val jacketRect = RectF(
            rect.left + 15f,
            rect.top + (rect.height() - jacketSize) / 2f,
            rect.left + 15f + jacketSize,
            rect.top + (rect.height() + jacketSize) / 2f
        )
        if (jacket != null) {
            canvas.save()
            val clipPath = Path().apply { addRoundRect(jacketRect, 12f, 12f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(jacket, Rect(0, 0, jacket.width, jacket.height), jacketRect, null)
            canvas.restore()
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.jacketPlaceholder }
            canvas.drawRoundRect(jacketRect, 12f, 12f, placeholderPaint)
        }

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = diffColor
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = 21f
            typeface = mediumTypeface
        }
        val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isB10) palette.primary else palette.onSurfaceVariant
            textSize = 19f
            fontFeatureSettings = "tnum"
            typeface = if (isB10) boldTypeface else mediumTypeface
        }
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = 33f
            fontFeatureSettings = "tnum"
            typeface = mediumTypeface
        }
        val potPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = 18f
            fontFeatureSettings = "tnum"
            typeface = regularTypeface
        }
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = 18f
            typeface = mediumTypeface
        }
        val judgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16.5f
            fontFeatureSettings = "tnum"
            typeface = mediumTypeface
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = 16.5f
            fontFeatureSettings = "tnum"
            typeface = regularTypeface
        }

        val x = jacketRect.right + 15f
        val rightEdge = rect.right - 15f

        // Row 1: Vertical difficulty pill + Title + #rank
        val barRect = RectF(x, rect.top + 19f, x + 5.5f, rect.top + 39f)
        canvas.drawRoundRect(barRect, 2.75f, 2.75f, barPaint)

        val rankStr = "#$rank"
        val rankW = rankPaint.measureText(rankStr)
        val titleStartX = x + 13f
        val availTitleW = (rightEdge - titleStartX - rankW - 10f).coerceAtLeast(40f)
        val title = ImageExportSupport.ellipsize(item.chart.displayTitle, titlePaint, availTitleW)

        canvas.drawText(title, titleStartX, rect.top + 36f, titlePaint)
        canvas.drawText(rankStr, rightEdge - rankW, rect.top + 36f, rankPaint)

        // Row 2: Score
        canvas.drawText(PttCalculator.formatScore(item.score), x, rect.top + 79f, scorePaint)

        // Row 3: Potential <const> > <4-decimal ptt> <clear>
        val potStr = "Potential ${item.chart.constant} > ${PttCalculator.floorTruncate(item.playPotential, 4)}"
        val potW = potPaint.measureText(potStr)
        canvas.drawText(potStr, x, rect.top + 109f, potPaint)
        canvas.drawText(item.clearStatus.shortLabel, x + potW + 12f, rect.top + 109f, clearPaint)

        // Row 4: Colored P/F/L + relative time (or 本地记录 when manual without judgements)
        val relTime = PttCalculator.formatRelativeTime(item.date)
        val timeW = if (relTime.isNotEmpty()) timePaint.measureText(relTime) else 0f

        if (item.isLocalOverride && item.perfect == 0 && item.far == 0 && item.lost == 0) {
            judgePaint.color = palette.primary
            canvas.drawText("本地记录", x, rect.top + 138f, judgePaint)
        } else {
            val pStr = "P: ${item.perfect} (+${item.shinyPerfect})"
            val fStr = "F: ${item.far}"
            val lStr = "L: ${item.lost}"
            val gapW = 10f

            judgePaint.color = palette.pureColor
            canvas.drawText(pStr, x, rect.top + 138f, judgePaint)
            val fX = x + judgePaint.measureText(pStr) + gapW
            judgePaint.color = palette.farColor
            canvas.drawText(fStr, fX, rect.top + 138f, judgePaint)
            val lX = fX + judgePaint.measureText(fStr) + gapW
            judgePaint.color = palette.lostColor
            canvas.drawText(lStr, lX, rect.top + 138f, judgePaint)
        }

        if (relTime.isNotEmpty()) {
            canvas.drawText(relTime, rightEdge - timeW, rect.top + 138f, timePaint)
        }
    }
}

package com.archelper.app.st3

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.ui.graphics.toArgb
import com.archelper.app.core.completion.CompletionCalculator
import com.archelper.app.core.data.ThemeMode
import com.archelper.app.core.model.ClearStatus
import com.archelper.app.core.model.CompletionEntry
import com.archelper.app.core.model.CompletionReport
import com.archelper.app.core.model.ConstantSection
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.theme.difficultyColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

object CompletionImageExporter {

    private const val MAX_BITMAP_HEIGHT = 28_000f

    private val mediumTypeface get() = ImageExportSupport.mediumTypeface
    private val regularTypeface get() = ImageExportSupport.regularTypeface
    private val boldTypeface get() = ImageExportSupport.boldTypeface

    suspend fun exportCompletionPng(
        context: Context,
        report: CompletionReport,
        chartDbVersion: String,
        themeMode: ThemeMode = ThemeMode.SYSTEM,
        dynamicColor: Boolean = true
    ): ExportedImage = withContext(Dispatchers.IO) {
        require(report.totalVisibleCharts > 0) { "当前筛选范围内没有可导出的谱面。" }

        val allCharts = report.sections.flatMap { section -> section.visibleEntries.map { it.chart } }
        val jacketFiles = ImageExportSupport.cacheJacketsToDisk(context, allCharts)
        val palette = ImageExportSupport.buildPalette(context, themeMode, dynamicColor)

        val bitmap = renderCompletionBitmap(report, chartDbVersion, jacketFiles, palette)
        val exported = ImageExportSupport.publishBitmap(context, bitmap, "ArcHelper_Completion")
        bitmap.recycle()
        exported
    }

    private fun renderCompletionBitmap(
        report: CompletionReport,
        chartDbVersion: String,
        jacketFiles: Map<String, File>,
        palette: ExportPalette
    ): Bitmap {
        val cols = if (report.totalVisibleCharts <= 200) 8 else 10
        val padding = 44f
        val gap = if (cols == 8) 16f else 14f
        val cardW = if (cols == 8) 186f else 148f
        val cardH = if (cols == 8) 252f else 214f
        val headerH = 248f
        val sectionTopGap = 24f
        val sectionHeaderH = 54f
        val sectionBottomGap = 14f

        val width = (padding * 2 + cols * cardW + (cols - 1) * gap).toInt()
        var contentH = padding + headerH
        for (section in report.sections) {
            val rows = ceil(section.visibleEntries.size / cols.toDouble()).toInt()
            contentH += sectionTopGap + sectionHeaderH + sectionBottomGap +
                rows * cardH + (rows - 1).coerceAtLeast(0) * gap
        }
        val footerH = 60f
        val totalHeight = contentH + footerH + padding * 0.5f
        check(totalHeight <= MAX_BITMAP_HEIGHT) {
            "当前筛选共 ${report.totalVisibleCharts} 张谱面，生成图片高度将超过系统限制，请缩小定数范围或开启「隐藏未游玩」后再导出。"
        }

        val config = if (totalHeight > 16_000f) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val bitmap = Bitmap.createBitmap(width, totalHeight.toInt(), config)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), totalHeight,
                palette.bgStart,
                palette.bgEnd,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), totalHeight, bgPaint)

        val headerRect = RectF(padding, padding, width - padding, padding + headerH)
        drawHeaderPanel(canvas, headerRect, report, chartDbVersion, palette)

        val jacketCache = LruCache<String, Bitmap>(48)
        var cursorY = headerRect.bottom

        for (section in report.sections) {
            cursorY += sectionTopGap
            drawSectionHeader(
                canvas = canvas,
                left = padding,
                right = width - padding,
                top = cursorY,
                height = sectionHeaderH,
                section = section,
                palette = palette
            )
            cursorY += sectionHeaderH + sectionBottomGap

            section.visibleEntries.forEachIndexed { idx, entry ->
                val row = idx / cols
                val col = idx % cols
                val left = padding + col * (cardW + gap)
                val top = cursorY + row * (cardH + gap)
                val jacket = loadJacketFromCache(entry.chart.jacketFileName, jacketFiles, jacketCache)
                drawEntryCard(
                    canvas = canvas,
                    entry = entry,
                    rect = RectF(left, top, left + cardW, top + cardH),
                    jacket = jacket,
                    palette = palette
                )
            }
            val rows = ceil(section.visibleEntries.size / cols.toDouble()).toInt()
            cursorY += rows * cardH + (rows - 1).coerceAtLeast(0) * gap
        }

        jacketCache.evictAll()

        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(report.generatedAtMillis))
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = 20f
            typeface = regularTypeface
        }
        val footerText = "ArcHelper · Arcaea Completion Table · $dateStr"
        val footerW = footerPaint.measureText(footerText)
        canvas.drawText(footerText, (width - footerW) / 2f, cursorY + 42f, footerPaint)

        return bitmap
    }

    private fun loadJacketFromCache(
        fileName: String,
        jacketFiles: Map<String, File>,
        cache: LruCache<String, Bitmap>
    ): Bitmap? {
        cache.get(fileName)?.let { return it }
        val file = jacketFiles[fileName] ?: return null
        val bmp = ImageExportSupport.decodeSampledBitmap(file, 160) ?: return null
        cache.put(fileName, bmp)
        return bmp
    }

    private fun drawHeaderPanel(
        canvas: Canvas,
        rect: RectF,
        report: CompletionReport,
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
            setShadowLayer(16f, 0f, 6f, palette.cardShadow)
        }
        canvas.drawRoundRect(rect, 26f, 26f, panelPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            color = palette.headerBorder
        }
        canvas.drawRoundRect(rect, 26f, 26f, borderPaint)

        val innerLeft = rect.left + 32f
        val innerRight = rect.right - 32f
        val innerTop = rect.top + 26f

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primary }
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimary
            textSize = 21f
            typeface = boldTypeface
        }
        val badgeLabel = "ArcHelper"
        val badgeW = badgeTextPaint.measureText(badgeLabel) + 26f
        val badgeRect = RectF(innerLeft, innerTop + 6f, innerLeft + badgeW, innerTop + 42f)
        canvas.drawRoundRect(badgeRect, 12f, 12f, badgePaint)
        canvas.drawText(badgeLabel, innerLeft + 13f, innerTop + 31f, badgeTextPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimaryContainer
            textSize = 40f
            typeface = boldTypeface
        }
        canvas.drawText("Completion Table · 完成表", badgeRect.right + 16f, innerTop + 37f, titlePaint)

        val rangeStr = "${CompletionCalculator.formatConstantTenths(report.rangeUpperTenths)} ~ ${
            CompletionCalculator.formatConstantTenths(report.rangeLowerTenths)
        }"
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(report.generatedAtMillis))
        val verText = buildString {
            append("定数范围 $rangeStr")
            if (chartDbVersion.isNotBlank()) append("  ·  DB v$chartDbVersion")
            append("  ·  $dateStr")
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimaryContainer
            alpha = 195
            textSize = 21f
            typeface = regularTypeface
        }
        canvas.drawText(verText, innerLeft, innerTop + 74f, subPaint)

        val stats = report.overallStats
        val pct = String.format(Locale.US, "%.1f%%", stats.completionRatio * 100f)
        val heroValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
            textSize = 62f
            fontFeatureSettings = "tnum"
            typeface = boldTypeface
        }
        val heroLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimaryContainer
            alpha = 200
            textSize = 20f
            typeface = mediumTypeface
        }
        val heroText = "${stats.playedCount}/${stats.totalCount} ($pct)"
        val heroW = heroValuePaint.measureText(heroText)
        val heroX = innerRight - heroW
        canvas.drawText("已游玩谱面", heroX + 2f, innerTop + 20f, heroLabelPaint)
        canvas.drawText(heroText, heroX, innerTop + 78f, heroValuePaint)

        // Bottom Stat Tiles Row
        val tileTop = rect.bottom - 102f
        val tileBottom = rect.bottom - 24f
        val tileGap = 14f
        val totalTilesW = innerRight - innerLeft
        val tiles = listOf(
            Triple("通关 / 总计", "${stats.clearedCount} / ${stats.totalCount}", palette.successColor),
            Triple(
                "PM",
                if (stats.theoreticalCount > 0) "${stats.pmCount} (理论 ${stats.theoreticalCount})" else "${stats.pmCount}",
                palette.pureColor
            ),
            Triple("FR", "${stats.frCount}", palette.primary),
            Triple("EX+", "${stats.exPlusCount}", palette.goldColor),
            Triple("EX", "${stats.exCount}", palette.onSurface),
            Triple("AA / 未打", "${stats.aaCount} / ${stats.unplayedCount}", palette.onSurfaceVariant)
        )
        val tileW = (totalTilesW - tileGap * (tiles.size - 1)) / tiles.size
        tiles.forEachIndexed { idx, (label, value, valueColor) ->
            val x = innerLeft + idx * (tileW + tileGap)
            val tileRect = RectF(x, tileTop, x + tileW, tileBottom)
            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.headerTileBg }
            canvas.drawRoundRect(tileRect, 14f, 14f, tilePaint)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.onSurfaceVariant
                textSize = 18f
                typeface = mediumTypeface
            }
            val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = valueColor
                textSize = 26f
                fontFeatureSettings = "tnum"
                typeface = boldTypeface
            }
            canvas.drawText(label, tileRect.left + 14f, tileRect.top + 26f, labelPaint)
            canvas.drawText(value, tileRect.left + 14f, tileRect.bottom - 16f, valPaint)
        }
    }

    private fun drawSectionHeader(
        canvas: Canvas,
        left: Float,
        right: Float,
        top: Float,
        height: Float,
        section: ConstantSection,
        palette: ExportPalette
    ) {
        val barRect = RectF(left, top, right, top + height)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardSurface
        }
        canvas.drawRoundRect(barRect, 14f, 14f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = palette.cardBorder
        }
        canvas.drawRoundRect(barRect, 14f, 14f, borderPaint)

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primary }
        val pillRect = RectF(left + 12f, top + 9f, left + 104f, top + height - 9f)
        canvas.drawRoundRect(pillRect, 10f, 10f, pillPaint)

        val constPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimary
            textSize = 24f
            fontFeatureSettings = "tnum"
            typeface = boldTypeface
        }
        val constW = constPaint.measureText(section.constantLabel)
        canvas.drawText(
            section.constantLabel,
            pillRect.centerX() - constW / 2f,
            pillRect.centerY() + 8.5f,
            constPaint
        )

        val lvPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = 19f
            typeface = mediumTypeface
        }
        val stats = section.stats
        val summaryText = "Lv.${section.levelLabel}  ·  已打 ${stats.playedCount}/${stats.totalCount}  ·  通关 ${stats.clearedCount}"
        canvas.drawText(summaryText, pillRect.right + 16f, top + height / 2f + 7f, lvPaint)

        val statText = "PM ${stats.pmCount}  ·  FR ${stats.frCount}  ·  EX+ ${stats.exPlusCount}  ·  EX ${stats.exCount}  ·  AA ${stats.aaCount}"
        val statPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = 19f
            fontFeatureSettings = "tnum"
            typeface = mediumTypeface
        }
        val statW = statPaint.measureText(statText)
        canvas.drawText(statText, right - 18f - statW, top + height / 2f + 7f, statPaint)
    }

    private fun drawEntryCard(
        canvas: Canvas,
        entry: CompletionEntry,
        rect: RectF,
        jacket: Bitmap?,
        palette: ExportPalette
    ) {
        val chart = entry.chart
        val scored = entry.scored
        val diffClr = difficultyColor(chart.diff, palette.isDark).toArgb()

        val cardBgColor = when {
            !entry.hasRecord -> palette.cardSurface
            entry.isPm -> palette.b10CardSurface
            else -> palette.cardSurface
        }
        val cardBorderColor = when {
            entry.isTheoretical -> Color.rgb(0, 210, 210)
            entry.isPm -> palette.primary
            entry.isFullRecall -> palette.pureColor
            else -> palette.cardBorder
        }
        val borderWidth = if (entry.isTheoretical || entry.isPm) 2.4f else 1.1f

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardBgColor
        }
        canvas.drawRoundRect(rect, 12f, 12f, cardPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderWidth
            color = cardBorderColor
        }
        canvas.drawRoundRect(rect, 12f, 12f, strokePaint)

        val pad = 8f
        val topBarTop = rect.top + 7f
        val topBarBottom = rect.top + 28f

        // Top-left diff/PTT pill
        val pttText = if (scored != null) {
            PttCalculator.floorTruncate(scored.playPotential, 4)
        } else {
            chart.diff
        }
        val pttPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = diffClr
            alpha = if (scored != null) 255 else 155
        }
        val pttTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f
            fontFeatureSettings = "tnum"
            typeface = boldTypeface
        }
        val pttPillW = (pttTextPaint.measureText(pttText) + 12f).coerceAtMost(rect.width() * 0.58f)
        val pttPillRect = RectF(rect.left + pad, topBarTop, rect.left + pad + pttPillW, topBarBottom)
        canvas.drawRoundRect(pttPillRect, 6f, 6f, pttPillPaint)
        canvas.drawText(pttText, pttPillRect.left + 6f, topBarBottom - 5f, pttTextPaint)

        // Top-right Grade label
        val gradeText = when {
            entry.isTheoretical -> "PM★"
            entry.isPm -> "PM"
            entry.isFullRecall && scored != null -> "FR"
            scored != null -> scored.grade
            else -> "--"
        }
        val gradeColor = when {
            entry.isTheoretical -> Color.rgb(0, 195, 210)
            entry.isPm -> palette.pureColor
            entry.isFullRecall -> palette.primary
            gradeText == "EX+" -> palette.goldColor
            gradeText == "EX" -> palette.successColor
            scored != null -> palette.onSurface
            else -> palette.onSurfaceVariant
        }
        val gradePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gradeColor
            textSize = 15f
            fontFeatureSettings = "tnum"
            typeface = boldTypeface
        }
        val gradeW = gradePaint.measureText(gradeText)
        canvas.drawText(gradeText, rect.right - pad - gradeW, topBarBottom - 5f, gradePaint)

        // Square jacket
        val jacketSize = rect.width() - pad * 2
        val jacketRect = RectF(
            rect.left + pad,
            topBarBottom + 5f,
            rect.left + pad + jacketSize,
            topBarBottom + 5f + jacketSize
        )
        if (jacket != null) {
            canvas.save()
            val clipPath = Path().apply { addRoundRect(jacketRect, 8f, 8f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(jacket, Rect(0, 0, jacket.width, jacket.height), jacketRect, null)
            if (!entry.hasRecord) {
                val dimPaint = Paint().apply {
                    color = Color.argb(128, 22, 22, 30)
                }
                canvas.drawRect(jacketRect, dimPaint)
            }
            canvas.restore()
        } else {
            val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.jacketPlaceholder }
            canvas.drawRoundRect(jacketRect, 8f, 8f, phPaint)
        }

        // Bottom-left diff tag overlay on jacket
        val diffBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(205, 16, 16, 24)
        }
        val diffBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = diffClr
            textSize = 12f
            typeface = boldTypeface
        }
        val diffW = diffBadgeTextPaint.measureText(chart.diff) + 10f
        val diffRect = RectF(jacketRect.left + 4f, jacketRect.bottom - 20f, jacketRect.left + 4f + diffW, jacketRect.bottom - 4f)
        canvas.drawRoundRect(diffRect, 4f, 4f, diffBadgePaint)
        canvas.drawText(chart.diff, diffRect.left + 5f, diffRect.bottom - 4f, diffBadgeTextPaint)

        // Bottom-right clear status overlay if TL or FR (when showing grade)
        if (scored != null && (scored.clearStatus == ClearStatus.TRACK_LOST || entry.isFullRecall)) {
            val statusStr = if (entry.isFullRecall) scored.grade else "TL"
            val statusColor = if (entry.isFullRecall) Color.WHITE else Color.rgb(255, 107, 139)
            val statusTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = statusColor
                textSize = 12f
                typeface = boldTypeface
            }
            val sw = statusTextPaint.measureText(statusStr) + 10f
            val sRect = RectF(jacketRect.right - 4f - sw, jacketRect.bottom - 20f, jacketRect.right - 4f, jacketRect.bottom - 4f)
            canvas.drawRoundRect(sRect, 4f, 4f, diffBadgePaint)
            canvas.drawText(statusStr, sRect.left + 5f, sRect.bottom - 4f, statusTextPaint)
        }

        // Song title (1 line)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (entry.hasRecord) palette.onSurface else palette.onSurfaceVariant
            textSize = 13f
            typeface = mediumTypeface
        }
        val title = ImageExportSupport.ellipsize(chart.displayTitle, titlePaint, jacketSize)
        canvas.drawText(title, rect.left + pad, jacketRect.bottom + 17f, titlePaint)

        // Score (or 未游玩)
        val scoreStr = if (scored != null) PttCalculator.formatScore(scored.score) else "未游玩"
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (scored != null) palette.onSurface else palette.onSurfaceVariant
            alpha = if (scored != null) 255 else 185
            textSize = 16f
            fontFeatureSettings = "tnum"
            typeface = if (scored != null) boldTypeface else regularTypeface
        }
        val scoreW = scorePaint.measureText(scoreStr)
        canvas.drawText(scoreStr, rect.centerX() - scoreW / 2f, rect.bottom - 8f, scorePaint)
    }
}

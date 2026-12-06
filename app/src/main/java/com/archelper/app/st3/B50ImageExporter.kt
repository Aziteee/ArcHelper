package com.archelper.app.st3

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.archelper.app.core.data.ThemeMode
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ScoredChart
import com.archelper.app.core.ptt.PttCalculator
import com.archelper.app.ui.theme.difficultyColor
import com.archelper.app.ui.theme.isDarkThemeActive
import com.archelper.app.ui.theme.resolveColorScheme
import com.archelper.app.ui.theme.resolveExtraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

data class ExportedB50Image(
    val shareUri: Uri,
    val cacheFile: File,
    val gallerySaved: Boolean
)

private data class ExportPalette(
    val isDark: Boolean,
    val bgStart: Int,
    val bgEnd: Int,
    val headerStart: Int,
    val headerEnd: Int,
    val headerBorder: Int,
    val headerTileBg: Int,
    val headerSpreadBg: Int,
    val primary: Int,
    val onPrimary: Int,
    val onPrimaryContainer: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val cardSurface: Int,
    val b10CardSurface: Int,
    val cardBorder: Int,
    val b10CardBorder: Int,
    val cardShadow: Int,
    val jacketPlaceholder: Int,
    val dividerLine: Int,
    val pureColor: Int,
    val farColor: Int,
    val lostColor: Int,
    val goldColor: Int
)

object B50ImageExporter {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val mediumTypeface: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val regularTypeface: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val boldTypeface: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    suspend fun exportReportPng(
        context: Context,
        report: B50Report,
        chartDbVersion: String,
        themeMode: ThemeMode = ThemeMode.SYSTEM,
        dynamicColor: Boolean = true
    ): ExportedB50Image = withContext(Dispatchers.IO) {
        val jackets = fetchJackets(report.best50)
        val palette = buildPalette(context, themeMode, dynamicColor)
        val bitmap = renderReportBitmap(report, chartDbVersion, jackets, palette)
        jackets.values.forEach { it?.recycle() }

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(exportsDir, "ArcHelper_B50_$stamp.png")
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }

        val gallerySaved = saveToGallery(context, bitmap, "ArcHelper_B50_$stamp.png")
        bitmap.recycle()

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        ExportedB50Image(shareUri = shareUri, cacheFile = file, gallerySaved = gallerySaved)
    }

    private fun buildPalette(
        context: Context,
        themeMode: ThemeMode,
        dynamicColor: Boolean
    ): ExportPalette {
        val isDark = isDarkThemeActive(context, themeMode)
        val scheme = resolveColorScheme(context, isDark, dynamicColor)
        val extra = resolveExtraColors(isDark)
        val bg = scheme.background
        return ExportPalette(
            isDark = isDark,
            bgStart = scheme.background.toArgb(),
            bgEnd = scheme.surfaceContainer.toArgb(),
            headerStart = scheme.primaryContainer.toArgb(),
            headerEnd = scheme.secondaryContainer.toArgb(),
            headerBorder = scheme.primary.copy(alpha = 0.28f).compositeOver(bg).toArgb(),
            headerTileBg = scheme.surface.copy(alpha = if (isDark) 0.58f else 0.80f)
                .compositeOver(scheme.primaryContainer).toArgb(),
            headerSpreadBg = scheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f)
                .compositeOver(scheme.surface.copy(alpha = 0.85f).compositeOver(scheme.primaryContainer))
                .toArgb(),
            primary = scheme.primary.toArgb(),
            onPrimary = scheme.onPrimary.toArgb(),
            onPrimaryContainer = scheme.onPrimaryContainer.toArgb(),
            onSurface = scheme.onSurface.toArgb(),
            onSurfaceVariant = scheme.onSurfaceVariant.toArgb(),
            cardSurface = scheme.surfaceContainerLowest.toArgb(),
            b10CardSurface = scheme.primaryContainer.copy(alpha = if (isDark) 0.36f else 0.26f)
                .compositeOver(scheme.surfaceContainerLowest).toArgb(),
            cardBorder = scheme.outlineVariant.copy(alpha = 0.65f).compositeOver(bg).toArgb(),
            b10CardBorder = scheme.primary.copy(alpha = 0.55f).compositeOver(bg).toArgb(),
            cardShadow = if (isDark) Color.argb(72, 0, 0, 0) else Color.argb(24, 20, 24, 38),
            jacketPlaceholder = scheme.surfaceContainerHigh.toArgb(),
            dividerLine = scheme.outlineVariant.copy(alpha = 0.65f).compositeOver(bg).toArgb(),
            pureColor = extra.pure.toArgb(),
            farColor = extra.far.toArgb(),
            lostColor = extra.lost.toArgb(),
            goldColor = extra.gold.toArgb()
        )
    }

    private suspend fun fetchJackets(items: List<ScoredChart>): Map<String, Bitmap?> = coroutineScope {
        items.distinctBy { it.chart.jacketFileName }
            .map { item ->
                async(Dispatchers.IO) {
                    item.chart.jacketFileName to downloadJacketBitmap(item.chart)
                }
            }
            .awaitAll()
            .toMap()
    }

    private fun downloadJacketBitmap(chart: ChartRecord): Bitmap? {
        for (url in listOf(chart.jacketUrl, chart.jacketFallbackUrl)) {
            val bmp = runCatching {
                val req = Request.Builder().url(url).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }.getOrNull()
            if (bmp != null) return bmp
        }
        return null
    }

    private fun saveToGallery(context: Context, bitmap: Bitmap, filename: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ArcHelper")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                false
            }
        }.getOrDefault(false)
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
        // Weights: 1, 1, 1, 1, 1.05, 1.75 => sum = 6.8
        val weights = floatArrayOf(1f, 1f, 1f, 1f, 1.05f, 1.75f)
        val weightSum = weights.sum()
        val availW = totalTilesW - tileGap * (weights.size - 1)

        val tiles = listOf(
            Triple("B10 均分", PttCalculator.floorTruncate(report.b10Average, 3), palette.primary),
            Triple("B50 均分", PttCalculator.floorTruncate(report.b50Average, 3), palette.onSurface),
            Triple("B10 门槛", PttCalculator.floorTruncate(report.b10Floor, 3), palette.onSurface),
            Triple("B50 门槛", PttCalculator.floorTruncate(report.b50Floor, 3), palette.onSurface),
            Triple("天地差", PttCalculator.floorTruncate(report.b50Spread, 3), palette.goldColor),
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
            val isSpread = idx == 4
            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isSpread) palette.headerSpreadBg else palette.headerTileBg
            }
            canvas.drawRoundRect(tileRect, 14f, 14f, tilePaint)

            if (isSpread) {
                val tileStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1.4f
                    color = palette.headerBorder
                }
                canvas.drawRoundRect(tileRect, 14f, 14f, tileStroke)
            }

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
        val title = ellipsize(item.chart.displayTitle, titlePaint, availTitleW)

        canvas.drawText(title, titleStartX, rect.top + 36f, titlePaint)
        canvas.drawText(rankStr, rightEdge - rankW, rect.top + 36f, rankPaint)

        // Row 2: Score
        canvas.drawText(PttCalculator.formatScore(item.score), x, rect.top + 79f, scorePaint)

        // Row 3: Potential <const> > <4-decimal ptt> <clear>
        val potStr = "Potential ${item.chart.constant} > ${PttCalculator.floorTruncate(item.playPotential, 4)}"
        val potW = potPaint.measureText(potStr)
        canvas.drawText(potStr, x, rect.top + 109f, potPaint)
        canvas.drawText(item.clearStatus.shortLabel, x + potW + 12f, rect.top + 109f, clearPaint)

        // Row 4: Colored P/F/L + relative time
        val relTime = PttCalculator.formatRelativeTime(item.date)
        val timeW = if (relTime.isNotEmpty()) timePaint.measureText(relTime) else 0f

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

        if (relTime.isNotEmpty()) {
            canvas.drawText(relTime, rightEdge - timeW, rect.top + 138f, timePaint)
        }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}

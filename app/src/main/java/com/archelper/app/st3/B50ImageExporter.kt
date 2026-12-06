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
import androidx.core.content.FileProvider
import com.archelper.app.core.model.B50Report
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.core.model.ScoredChart
import com.archelper.app.core.ptt.PttCalculator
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

object B50ImageExporter {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun exportReportPng(
        context: Context,
        report: B50Report,
        chartDbVersion: String
    ): ExportedB50Image = withContext(Dispatchers.IO) {
        val jackets = fetchJackets(report.best50)
        val bitmap = renderReportBitmap(report, chartDbVersion, jackets)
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
        jackets: Map<String, Bitmap?>
    ): Bitmap {
        val cols = 5
        val padding = 48f
        val gap = 20f
        val cardW = 410f
        val cardH = 148f
        val headerH = 230f
        val rows = ceil(report.best50.size.coerceAtLeast(1) / cols.toDouble()).toInt()
        val width = (padding * 2 + cols * cardW + (cols - 1) * gap).toInt()
        val height = (padding * 2 + headerH + 36f + rows * cardH + (rows - 1) * gap + 48f).toInt()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.parseColor("#110F22"), Color.parseColor("#1B1636"), Color.parseColor("#12172B")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Header panel
        val headerRect = RectF(padding, padding, width - padding, padding + headerH)
        val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#231E42")
        }
        canvas.drawRoundRect(headerRect, 28f, 28f, panelPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.parseColor("#6C5CE7")
        }
        canvas.drawRoundRect(headerRect, 28f, 28f, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B8B2D8")
            textSize = 26f
        }
        val bigPttPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD166")
            textSize = 78f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText("ArcHelper  B50 Report", padding + 36f, padding + 72f, titlePaint)
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(report.generatedAtMillis))
        val verText = if (chartDbVersion.isNotBlank()) "Arcaea DB v$chartDbVersion  •  $dateStr" else dateStr
        canvas.drawText(verText, padding + 36f, padding + 114f, subPaint)

        val statsLine = "B50 Avg: ${PttCalculator.floorTruncate(report.b50Average, 3)}   •   " +
            "B10 Avg: ${PttCalculator.floorTruncate(report.b10Average, 3)}   •   " +
            "#10: ${PttCalculator.floorTruncate(report.b10Floor, 3)}   •   " +
            "#50: ${PttCalculator.floorTruncate(report.b50Floor, 3)}"
        canvas.drawText(statsLine, padding + 36f, padding + 162f, subPaint)

        val countsLine = "Charts: ${report.totalCount}   •   PM: ${report.pmCount}   •   FR: ${report.frCount}   •   EX+: ${report.exPlusCount}   •   EX: ${report.exCount}"
        canvas.drawText(countsLine, padding + 36f, padding + 202f, subPaint)

        val pttText = report.formattedPotential
        val pttLabelW = bigPttPaint.measureText(pttText)
        canvas.drawText("POTENTIAL", width - padding - 36f - pttLabelW, padding + 64f, subPaint)
        canvas.drawText(pttText, width - padding - 36f - pttLabelW, padding + 148f, bigPttPaint)

        // Draw cards
        val startY = padding + headerH + 36f
        report.best50.forEachIndexed { index, item ->
            val row = index / cols
            val col = index % cols
            val left = padding + col * (cardW + gap)
            val top = startY + row * (cardH + gap)
            drawChartCard(
                canvas,
                item,
                index + 1,
                RectF(left, top, left + cardW, top + cardH),
                jackets[item.chart.jacketFileName]
            )
        }

        return bitmap
    }

    private fun drawChartCard(
        canvas: Canvas,
        item: ScoredChart,
        rank: Int,
        rect: RectF,
        jacket: Bitmap?
    ) {
        val isB10 = rank <= 10
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isB10) Color.parseColor("#2B224C") else Color.parseColor("#1D1B35")
        }
        canvas.drawRoundRect(rect, 18f, 18f, cardPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (isB10) 3f else 1.5f
            color = if (isB10) Color.parseColor("#FFD166") else Color.parseColor("#433C6B")
        }
        canvas.drawRoundRect(rect, 18f, 18f, strokePaint)

        val diffColor = when (item.chart.diff) {
            "PST" -> Color.parseColor("#38B2CE")
            "PRS" -> Color.parseColor("#7CB342")
            "FTR" -> Color.parseColor("#9C27B0")
            "BYD" -> Color.parseColor("#C62828")
            "ETR" -> Color.parseColor("#7E6BC4")
            "INS" -> Color.parseColor("#D4A017")
            else -> Color.GRAY
        }

        // Left cover thumbnail
        val jacketSize = 112f
        val jacketRect = RectF(
            rect.left + 16f,
            rect.top + (rect.height() - jacketSize) / 2f,
            rect.left + 16f + jacketSize,
            rect.top + (rect.height() + jacketSize) / 2f
        )
        if (jacket != null) {
            canvas.save()
            val clipPath = Path().apply { addRoundRect(jacketRect, 14f, 14f, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(jacket, Rect(0, 0, jacket.width, jacket.height), jacketRect, null)
            canvas.restore()
        } else {
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#17152B") }
            canvas.drawRoundRect(jacketRect, 14f, 14f, placeholderPaint)
        }
        val jacketBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = diffColor
        }
        canvas.drawRoundRect(jacketRect, 14f, 14f, jacketBorder)

        val rankPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isB10) Color.parseColor("#FFD166") else Color.parseColor("#9E98C2")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 21f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val diffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = diffColor
            textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#ACA5D1")
            textSize = 17f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val pttPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7CE8FF")
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val x = jacketRect.right + 14f
        val rightEdge = rect.right - 14f

        // Row 1: #rank + Title + [DIFF CC]
        val rankStr = "#$rank "
        val rankW = rankPaint.measureText(rankStr)
        val diffStr = " [${item.chart.diff} ${item.chart.constant}]"
        val diffW = diffPaint.measureText(diffStr)
        val availTitleW = (rightEdge - x - rankW - diffW).coerceAtLeast(40f)
        val title = ellipsize(item.chart.displayTitle, titlePaint, availTitleW)
        val titleW = titlePaint.measureText(title)

        canvas.drawText(rankStr, x, rect.top + 42f, rankPaint)
        canvas.drawText(title, x + rankW, rect.top + 42f, titlePaint)
        canvas.drawText(diffStr, x + rankW + titleW, rect.top + 42f, diffPaint)

        // Row 2: Score (prominent)
        canvas.drawText(PttCalculator.formatScore(item.score), x, rect.top + 88f, scorePaint)

        // Row 3: Judgements + 3-decimal PTT
        val pfl = "P:${item.perfect} F:${item.far} L:${item.lost}"
        canvas.drawText(pfl, x, rect.bottom - 20f, metaPaint)

        val pttStr = PttCalculator.floorTruncate(item.playPotential, 3)
        val pttW = pttPaint.measureText(pttStr)
        canvas.drawText(pttStr, rightEdge - pttW, rect.bottom - 20f, pttPaint)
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

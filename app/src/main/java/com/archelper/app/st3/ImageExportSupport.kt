package com.archelper.app.st3

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.archelper.app.core.data.ThemeMode
import com.archelper.app.core.model.ChartRecord
import com.archelper.app.ui.theme.isDarkThemeActive
import com.archelper.app.ui.theme.resolveColorScheme
import com.archelper.app.ui.theme.resolveExtraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ExportedImage(
    val shareUri: Uri,
    val cacheFile: File,
    val gallerySaved: Boolean
)

internal data class ExportPalette(
    val isDark: Boolean,
    val bgStart: Int,
    val bgEnd: Int,
    val headerStart: Int,
    val headerEnd: Int,
    val headerBorder: Int,
    val headerTileBg: Int,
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
    val successColor: Int,
    val goldColor: Int
)

internal object ImageExportSupport {

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 24
            maxRequestsPerHost = 12
        })
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    val mediumTypeface: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val regularTypeface: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val boldTypeface: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    fun buildPalette(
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
            successColor = extra.success.toArgb(),
            goldColor = extra.gold.toArgb()
        )
    }

    suspend fun cacheJacketsToDisk(
        context: Context,
        charts: List<ChartRecord>,
        maxConcurrency: Int = 12
    ): Map<String, File> = coroutineScope {
        val cacheDir = File(context.cacheDir, "jacket_export_cache").apply { mkdirs() }
        val semaphore = Semaphore(maxConcurrency)
        charts.distinctBy { it.jacketFileName }
            .map { chart ->
                async(Dispatchers.IO) {
                    val file = File(cacheDir, chart.jacketFileName)
                    if (file.exists() && file.length() > 100L) {
                        return@async chart.jacketFileName to file
                    }
                    semaphore.withPermit {
                        if (downloadJacketToFile(chart, file)) {
                            chart.jacketFileName to file
                        } else {
                            null
                        }
                    }
                }
            }
            .awaitAll()
            .filterNotNull()
            .toMap()
    }

    fun decodeSampledBitmap(file: File, targetSizePx: Int): Bitmap? {
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null

            var inSampleSize = 1
            while ((width / inSampleSize) >= targetSizePx * 2 && (height / inSampleSize) >= targetSizePx * 2) {
                inSampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun downloadJacketToFile(chart: ChartRecord, targetFile: File): Boolean {
        for (url in listOf(chart.jacketUrl, chart.jacketFallbackUrl)) {
            val ok = runCatching {
                val req = Request.Builder().url(url).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val bytes = resp.body?.bytes() ?: return@use false
                    if (bytes.size < 100) return@use false
                    val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                    tmp.writeBytes(bytes)
                    if (tmp.renameTo(targetFile)) {
                        true
                    } else {
                        targetFile.writeBytes(bytes)
                        tmp.delete()
                        true
                    }
                }
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    fun publishBitmap(
        context: Context,
        bitmap: Bitmap,
        filePrefix: String
    ): ExportedImage {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "${filePrefix}_$stamp.png"
        val file = File(exportsDir, filename)
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
        val gallerySaved = saveToGallery(context, bitmap, filename)
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return ExportedImage(shareUri = shareUri, cacheFile = file, gallerySaved = gallerySaved)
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

    fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}

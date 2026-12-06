package com.archelper.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

@Serializable
data class DeepSeekOcrPage(
    val index: Int = 0,
    val text: String = "",
    val finish_reason: String = ""
)

@Serializable
data class DeepSeekOcrResponse(
    val id: String = "",
    val `object`: String = "",
    val purpose: String = "",
    val page_count: Int = 0,
    val pages: List<DeepSeekOcrPage> = emptyList()
)

class DeepSeekOcrClient(
    private val client: OkHttpClient = defaultClient()
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun okHttpClient(): OkHttpClient = client

    suspend fun recognizeImage(
        context: Context,
        imageUri: Uri,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "请先在设置中填写 DeepSeek API Key。" }

            val rawBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                ?: error("无法读取图片文件：$imageUri")
            val imageBytes = prepareJpegBytes(rawBytes)
            recognizeJpegBytes(imageBytes, trimmedKey, "result.jpg")
        }
    }

    suspend fun recognizeFile(
        fileBytes: ByteArray,
        fileName: String = "result.jpg",
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedKey = apiKey.trim()
            require(trimmedKey.isNotEmpty()) { "请先在设置中填写 DeepSeek API Key。" }

            val jpegBytes = prepareJpegBytes(fileBytes)
            val normalizedName = if (
                fileName.endsWith(".jpg", ignoreCase = true) ||
                fileName.endsWith(".jpeg", ignoreCase = true)
            ) {
                fileName
            } else {
                "result.jpg"
            }
            recognizeJpegBytes(jpegBytes, trimmedKey, normalizedName)
        }
    }

    internal fun recognizeJpegBytes(
        jpegBytes: ByteArray,
        apiKey: String,
        fileName: String = "result.jpg"
    ): String {
        var lastEmptyDiagnostic = ""
        repeat(MAX_EMPTY_RETRY_ATTEMPTS) { attempt ->
            val responseResult = executeSingleOcrRequest(jpegBytes, apiKey, fileName)
            if (responseResult.text.isNotEmpty()) {
                return responseResult.text
            }
            lastEmptyDiagnostic = responseResult.diagnostic
            if (attempt + 1 < MAX_EMPTY_RETRY_ATTEMPTS) {
                Thread.sleep(EMPTY_RETRY_DELAY_MS)
            }
        }
        error("OCR 未能从图片中识别出任何文字（$lastEmptyDiagnostic）。请确认截图清晰且未裁切关键信息。")
    }

    private data class SingleOcrAttempt(
        val text: String,
        val diagnostic: String
    )

    private fun executeSingleOcrRequest(
        jpegBytes: ByteArray,
        apiKey: String,
        fileName: String
    ): SingleOcrAttempt {
        // DeepSeek OCR requires EXACTLY two multipart fields: `purpose` and `file`.
        // `purpose` MUST be `text_recognition` (rich_layout_recognition collapses screenshots into a single image box).
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("purpose", "text_recognition")
            .addFormDataPart(
                "file",
                fileName,
                jpegBytes.toRequestBody("image/jpeg".toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url(OCR_ENDPOINT)
            .header("Authorization", "Bearer $apiKey")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string()?.trim().orEmpty()
            if (!response.isSuccessful) {
                val hint = when (response.code) {
                    400 -> "请求参数错误 (400)"
                    401 -> "API Key 无效或未授权 (401)"
                    402 -> "DeepSeek 账户余额不足 (402)"
                    408 -> "上传超时 (408)"
                    413 -> "图片体积超过限制 (413)"
                    429 -> "并发识别请求过多，请稍后重试 (429)"
                    else -> "DeepSeek 服务返回 HTTP ${response.code}"
                }
                error("$hint: $rawBody")
            }

            if (rawBody.isEmpty()) {
                error("DeepSeek OCR 返回空响应。")
            }

            val element = json.parseToJsonElement(rawBody)
            if (element is JsonObject && element.containsKey("error")) {
                val errObj = element["error"]
                val msg = (errObj as? JsonObject)?.get("message")?.jsonPrimitive?.content
                    ?: errObj.toString()
                error("DeepSeek OCR 识别失败：$msg")
            }

            val parsed = json.decodeFromString(DeepSeekOcrResponse.serializer(), rawBody)
            val combined = parsed.pages.joinToString("\n") { it.text }.trim()
            val reasons = parsed.pages.mapNotNull { it.finish_reason.takeIf(String::isNotBlank) }
                .distinct()
                .joinToString(",")
                .ifEmpty { "none" }
            return SingleOcrAttempt(
                text = combined,
                diagnostic = "pages=${parsed.pages.size}, page_count=${parsed.page_count}, finish_reason=$reasons"
            )
        }
    }

    private fun prepareJpegBytes(rawBytes: ByteArray): ByteArray {
        if (rawBytes.isEmpty()) return rawBytes

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return rawBytes
        }

        val maxDim = 2048
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            ?: return rawBytes

        val oriented = applyExifOrientation(decoded, rawBytes)

        val scaled = if (oriented.width > maxDim || oriented.height > maxDim) {
            val scale = minOf(maxDim.toFloat() / oriented.width, maxDim.toFloat() / oriented.height)
            val w = (oriented.width * scale).toInt().coerceAtLeast(1)
            val h = (oriented.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(oriented, w, h, true).also {
                if (it !== oriented) oriented.recycle()
            }
        } else {
            oriented
        }

        val opaque = if (scaled.hasAlpha()) {
            Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888).apply {
                val canvas = Canvas(this)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(scaled, 0f, 0f, null)
                scaled.recycle()
            }
        } else {
            scaled
        }

        return ByteArrayOutputStream().use { baos ->
            opaque.compress(Bitmap.CompressFormat.JPEG, 92, baos)
            opaque.recycle()
            baos.toByteArray()
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ByteArrayInputStream(rawBytes).use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }

        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                if (it !== bitmap) bitmap.recycle()
            }
        }.getOrDefault(bitmap)
    }

    companion object {
        private const val OCR_ENDPOINT = "https://api.deepseek.com/v1/tools/ocr"
        private const val MAX_EMPTY_RETRY_ATTEMPTS = 2
        private const val EMPTY_RETRY_DELAY_MS = 350L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }
}

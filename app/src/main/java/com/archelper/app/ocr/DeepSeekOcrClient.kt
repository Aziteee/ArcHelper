package com.archelper.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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

            val imageBytes = prepareJpegBytes(context, imageUri)
            recognizeJpegBytes(imageBytes, trimmedKey)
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
            recognizeJpegBytes(fileBytes, trimmedKey, fileName)
        }
    }

    private fun recognizeJpegBytes(
        jpegBytes: ByteArray,
        apiKey: String,
        fileName: String = "result.jpg"
    ): String {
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
            if (combined.isEmpty()) {
                error("OCR 未能从图片中识别出任何文字。")
            }
            return combined
        }
    }

    private fun prepareJpegBytes(context: Context, uri: Uri): ByteArray {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取图片文件：$uri")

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

        val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
            val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height)
            val w = (decoded.width * scale).toInt().coerceAtLeast(1)
            val h = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, w, h, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        return ByteArrayOutputStream().use { baos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 92, baos)
            scaled.recycle()
            baos.toByteArray()
        }
    }

    companion object {
        private const val OCR_ENDPOINT = "https://api.deepseek.com/v1/tools/ocr"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }
}

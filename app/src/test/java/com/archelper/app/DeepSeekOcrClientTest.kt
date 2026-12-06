package com.archelper.app

import com.archelper.app.ocr.DeepSeekOcrClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DeepSeekOcrClientTest {

    @Test
    fun `retries once when first ocr response has empty text`() {
        val calls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val attempt = calls.incrementAndGet()
                val bodyJson = if (attempt == 1) {
                    """{"id":"ocr-1","object":"ocr.result","purpose":"text_recognition","page_count":1,"pages":[{"index":0,"text":"","finish_reason":"stop"}]}"""
                } else {
                    """{"id":"ocr-2","object":"ocr.result","purpose":"text_recognition","page_count":1,"pages":[{"index":0,"text":"Seclusion\n09'837'577","finish_reason":"stop"}]}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val ocr = DeepSeekOcrClient(client)
        val result = ocr.recognizeJpegBytes(byteArrayOf(1, 2, 3), "test-key", "test.jpg")

        assertEquals(2, calls.get())
        assertEquals("Seclusion\n09'837'577", result)
    }

    @Test
    fun `throws diagnostic error when all attempts return empty text`() {
        val calls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls.incrementAndGet()
                val bodyJson =
                    """{"id":"ocr-empty","object":"ocr.result","purpose":"text_recognition","page_count":1,"pages":[{"index":0,"text":"   ","finish_reason":"length"}]}"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val ocr = DeepSeekOcrClient(client)
        try {
            ocr.recognizeJpegBytes(byteArrayOf(1, 2, 3), "test-key", "test.jpg")
            fail("Expected IllegalStateException")
        } catch (e: IllegalStateException) {
            assertEquals(2, calls.get())
            val msg = e.message.orEmpty()
            assertTrue(msg.contains("pages=1"))
            assertTrue(msg.contains("page_count=1"))
            assertTrue(msg.contains("finish_reason=length"))
        }
    }
}

package com.gng.gateway.slack

import com.gng.gateway.domain.model.SendResult
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

interface Poster {
    fun post(url: String, json: String): SendResult
}

class SlackClient(private val http: OkHttpClient = defaultClient()) : Poster {

    /** Blocking; gọi trên background dispatcher. Không bao giờ đưa URL webhook vào lỗi/log. */
    override fun post(url: String, json: String): SendResult {
        val req = try {
            Request.Builder().url(url).post(json.toRequestBody("application/json; charset=utf-8".toMediaType())).build()
        } catch (e: IllegalArgumentException) {
            return SendResult.Permanent("Webhook URL không hợp lệ")
        }
        return try {
            http.newCall(req).execute().use { classify(it) }
        } catch (e: SocketTimeoutException) {
            SendResult.Retryable("Timeout khi gọi Slack")
        } catch (e: UnknownHostException) {
            SendResult.Retryable("Không có Internet / không phân giải được DNS")
        } catch (e: IOException) {
            SendResult.Retryable("Lỗi mạng: ${e.javaClass.simpleName}")
        }
    }

    private fun classify(r: Response): SendResult {
        val body = r.body?.string()?.trim().orEmpty()
        val code = r.code
        return when {
            code in 200..299 ->
                if (body.equals("ok", ignoreCase = true)) SendResult.Success
                else SendResult.Permanent("HTTP $code nhưng phản hồi không hợp lệ: ${body.take(80)}")
            code == 429 -> SendResult.Retryable(
                "HTTP 429 (Slack giới hạn tốc độ)",
                r.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1L, 3600L)?.times(1000L)
            )
            code == 408 || code >= 500 -> SendResult.Retryable("HTTP $code ${body.take(80)}".trim())
            else -> SendResult.Permanent("HTTP $code: ${body.take(80)}")
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}

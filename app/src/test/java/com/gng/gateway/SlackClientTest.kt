package com.gng.gateway

import com.gng.gateway.domain.model.SendResult
import com.gng.gateway.slack.SlackClient
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class SlackClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: SlackClient
    private fun url() = server.url("/services/T/B/x").toString()

    @Before fun setUp() {
        server = MockWebServer(); server.start()
        client = SlackClient(OkHttpClient.Builder().readTimeout(300, TimeUnit.MILLISECONDS).connectTimeout(300, TimeUnit.MILLISECONDS).retryOnConnectionFailure(false).build())
    }
    @After fun tearDown() { runCatching { server.shutdown() } }

    @Test fun `HTTP 200 ok là thành công và gửi đúng body UTF-8`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        assertEquals(SendResult.Success, client.post(url(), """{"text":"Chào 🎉"}"""))
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertTrue(req.getHeader("Content-Type")!!.startsWith("application/json"))
        assertEquals("""{"text":"Chào 🎉"}""", req.body.readUtf8())
    }

    @Test fun `HTTP 200 nhưng body lạ là lỗi vĩnh viễn`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>captive portal</html>"))
        assertTrue(client.post(url(), "{}") is SendResult.Permanent)
    }

    @Test fun `HTTP 429 kèm Retry-After`() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "7"))
        val r = client.post(url(), "{}") as SendResult.Retryable
        assertEquals(7_000L, r.retryAfterMs)
    }

    @Test fun `HTTP 429 không có Retry-After`() {
        server.enqueue(MockResponse().setResponseCode(429))
        assertNull((client.post(url(), "{}") as SendResult.Retryable).retryAfterMs)
    }

    @Test fun `HTTP 500 là retryable`() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("oops"))
        assertTrue(client.post(url(), "{}") is SendResult.Retryable)
    }

    @Test fun `HTTP 404 và 400 là lỗi vĩnh viễn`() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("no_service"))
        server.enqueue(MockResponse().setResponseCode(400).setBody("invalid_payload"))
        assertTrue(client.post(url(), "{}") is SendResult.Permanent)
        assertTrue(client.post(url(), "{}") is SendResult.Permanent)
    }

    @Test fun `timeout là retryable`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertTrue(client.post(url(), "{}") is SendResult.Retryable)
    }

    @Test fun `mất Internet (server không tới được) là retryable`() {
        val u = url(); server.shutdown()
        assertTrue(client.post(u, "{}") is SendResult.Retryable)
    }

    @Test fun `URL sai là lỗi vĩnh viễn và không lộ URL`() {
        val r = client.post("không-phải-url", "{}") as SendResult.Permanent
        assertFalse(r.reason.contains("không-phải-url"))
    }
}

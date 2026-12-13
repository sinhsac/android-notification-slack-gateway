package com.gng.gateway

import com.gng.gateway.domain.RetryPolicy
import com.gng.gateway.domain.RetryPolicy.Decision
import com.gng.gateway.domain.model.SendResult
import org.junit.Assert.*
import org.junit.Test

class RetryPolicyTest {
    private val p = RetryPolicy(maxRetries = 3, baseDelayMs = 30_000, maxDelayMs = 100_000)
    private val now = 1_000L

    @Test fun `backoff tăng gấp đôi và có trần`() {
        assertEquals(30_000L, p.backoff(1)); assertEquals(60_000L, p.backoff(2)); assertEquals(100_000L, p.backoff(3))
        assertEquals(100_000L, p.backoff(50))
    }

    @Test fun `thành công`() = assertEquals(Decision.Sent, p.decide(SendResult.Success, 0, now))

    @Test fun `lỗi tạm thời được retry và tăng retryCount`() {
        val d = p.decide(SendResult.Retryable("HTTP 500"), 0, now) as Decision.Retry
        assertEquals(1, d.retryCount); assertEquals(now + 30_000, d.nextAt)
    }

    @Test fun `429 tôn trọng Retry-After lớn hơn backoff`() {
        val d = p.decide(SendResult.Retryable("429", 90_000), 0, now) as Decision.Retry
        assertEquals(now + 90_000, d.nextAt)
    }

    @Test fun `Retry-After nhỏ hơn backoff thì dùng backoff`() {
        val d = p.decide(SendResult.Retryable("429", 1_000), 0, now) as Decision.Retry
        assertEquals(now + 30_000, d.nextAt)
    }

    @Test fun `vượt số lần retry thì FAILED`() {
        assertTrue(p.decide(SendResult.Retryable("x"), 3, now) is Decision.Fail)
    }

    @Test fun `lỗi vĩnh viễn thì FAILED ngay`() {
        val d = p.decide(SendResult.Permanent("HTTP 404"), 0, now) as Decision.Fail
        assertEquals("HTTP 404", d.error)
    }
}

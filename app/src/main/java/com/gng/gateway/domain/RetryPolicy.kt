package com.gng.gateway.domain

import com.gng.gateway.domain.model.SendResult

class RetryPolicy(
    val maxRetries: Int = 8,
    val baseDelayMs: Long = 30_000L,
    val maxDelayMs: Long = 6 * 3_600_000L,
) {
    sealed interface Decision {
        data object Sent : Decision
        data class Retry(val retryCount: Int, val nextAt: Long, val error: String) : Decision
        data class Fail(val error: String) : Decision
    }

    /** retryCount bắt đầu từ 1: 30s, 60s, 120s, ... tối đa maxDelayMs. */
    fun backoff(retryCount: Int): Long {
        val exp = (retryCount - 1).coerceIn(0, 20)
        return minOf(maxDelayMs, baseDelayMs shl exp)
    }

    fun decide(result: SendResult, currentRetryCount: Int, now: Long): Decision = when (result) {
        SendResult.Success -> Decision.Sent
        is SendResult.Permanent -> Decision.Fail(result.reason)
        is SendResult.Retryable -> {
            val next = currentRetryCount + 1
            if (next > maxRetries) {
                Decision.Fail("Vượt quá $maxRetries lần retry. Lỗi cuối: ${result.reason}")
            } else {
                val delay = maxOf(backoff(next), result.retryAfterMs ?: 0L)
                Decision.Retry(next, now + delay, result.reason)
            }
        }
    }
}

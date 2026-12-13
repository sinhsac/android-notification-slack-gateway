package com.gng.gateway.worker

import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.RetryPolicy
import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.SendResult
import com.gng.gateway.slack.Poster
import com.gng.gateway.slack.SlackMessageFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface EventStore {
    suspend fun due(now: Long, limit: Int): List<NotificationEventEntity>
    suspend fun claim(id: String, now: Long): Boolean
    suspend fun markSent(id: String, at: Long)
    suspend fun markRetry(id: String, count: Int, next: Long, error: String)
    suspend fun markFailed(id: String, error: String)
    suspend fun resetStuck(before: Long): Int
    suspend fun nextWakeAfter(now: Long): Long?
}

class DeliveryProcessor(
    private val store: EventStore,
    private val poster: Poster,
    private val formatter: SlackMessageFormatter,
    private val retry: RetryPolicy,
    private val settings: () -> AppSettings,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Outcome(val sent: Int, val failed: Int, val nextWakeAt: Long?)

    suspend fun drain(): Outcome {
        val s = settings()
        if (!s.forwardingEnabled || !s.hasWebhook) return Outcome(0, 0, null)

        store.resetStuck(clock() - STUCK_MS) // event kẹt SENDING do process bị kill giữa chừng
        var sent = 0
        var failed = 0
        var wake: Long? = null

        loop@ while (true) {
            val batch = store.due(clock(), BATCH)
            if (batch.isEmpty()) break
            for (e in batch) {
                if (!store.claim(e.id, clock())) continue
                val result: SendResult = try {
                    withContext(Dispatchers.IO) { poster.post(s.webhookUrl, formatter.format(e, s.deviceName)) }
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    SendResult.Retryable(t.javaClass.simpleName)
                }
                when (val d = retry.decide(result, e.retryCount, clock())) {
                    RetryPolicy.Decision.Sent -> { store.markSent(e.id, clock()); sent++ }
                    is RetryPolicy.Decision.Retry -> {
                        store.markRetry(e.id, d.retryCount, d.nextAt, d.error)
                        wake = d.nextAt
                        break@loop // mạng/Slack đang lỗi: dừng, các event khác chờ lượt sau
                    }
                    is RetryPolicy.Decision.Fail -> { store.markFailed(e.id, d.error); failed++ }
                }
            }
        }
        val later = store.nextWakeAfter(clock())
        return Outcome(sent, failed, listOfNotNull(wake, later).minOrNull())
    }

    companion object {
        const val BATCH = 20
        const val STUCK_MS = 120_000L
    }
}

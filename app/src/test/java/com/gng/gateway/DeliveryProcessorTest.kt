package com.gng.gateway

import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.RetryPolicy
import com.gng.gateway.domain.model.EventStatus
import com.gng.gateway.domain.model.SendResult
import com.gng.gateway.slack.Poster
import com.gng.gateway.slack.SlackMessageFormatter
import com.gng.gateway.worker.DeliveryProcessor
import com.gng.gateway.worker.EventStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId

class FakeStore : EventStore {
    val rows = linkedMapOf<String, NotificationEventEntity>()
    val transitions = mutableMapOf<String, MutableList<EventStatus>>()
    private fun set(id: String, f: (NotificationEventEntity) -> NotificationEventEntity) {
        val n = f(rows.getValue(id)); rows[id] = n; transitions.getOrPut(id) { mutableListOf() }.add(n.status)
    }
    fun add(e: NotificationEventEntity) { rows[e.id] = e }
    override suspend fun due(now: Long, limit: Int) =
        rows.values.filter { it.status == EventStatus.PENDING && it.nextRetryAt <= now }.sortedBy { it.occurredAt }.take(limit)
    override suspend fun claim(id: String, now: Long): Boolean {
        if (rows[id]?.status != EventStatus.PENDING) return false
        set(id) { it.copy(status = EventStatus.SENDING, nextRetryAt = now) }; return true
    }
    override suspend fun markSent(id: String, at: Long) = set(id) { it.copy(status = EventStatus.SENT, sentAt = at, lastError = null) }
    override suspend fun markRetry(id: String, count: Int, next: Long, error: String) =
        set(id) { it.copy(status = EventStatus.PENDING, retryCount = count, nextRetryAt = next, lastError = error) }
    override suspend fun markFailed(id: String, error: String) = set(id) { it.copy(status = EventStatus.FAILED, lastError = error) }
    override suspend fun resetStuck(before: Long): Int {
        val ids = rows.values.filter { it.status == EventStatus.SENDING && it.nextRetryAt < before }.map { it.id }
        ids.forEach { set(it) { e -> e.copy(status = EventStatus.PENDING) } }; return ids.size
    }
    override suspend fun nextWakeAfter(now: Long) =
        rows.values.filter { it.status == EventStatus.PENDING && it.nextRetryAt > now }.minOfOrNull { it.nextRetryAt }
}

class FakePoster(var result: () -> SendResult) : Poster {
    var calls = 0
    override fun post(url: String, json: String): SendResult { calls++; return result() }
}

class DeliveryProcessorTest {
    private var now = 1_000_000L
    private val store = FakeStore()
    private val poster = FakePoster { SendResult.Success }
    private var cfg = settings()
    private val proc = DeliveryProcessor(store, poster, SlackMessageFormatter(ZoneId.of("UTC")), RetryPolicy(), { cfg }, { now })

    @Test fun `gửi thành công PENDING sang SENDING sang SENT`() = runTest {
        store.add(event("a"))
        val out = proc.drain()
        assertEquals(1, out.sent)
        assertEquals(EventStatus.SENT, store.rows["a"]!!.status)
        assertNotNull(store.rows["a"]!!.sentAt)
        assertEquals(listOf(EventStatus.SENDING, EventStatus.SENT), store.transitions["a"])
    }

    @Test fun `mất mạng giữ event, tăng retry, rồi gửi lại khi có mạng`() = runTest {
        store.add(event("a")); store.add(event("b", occurred = 1_700_000_000_001L))
        poster.result = { SendResult.Retryable("Không có Internet") }
        val out1 = proc.drain()
        assertEquals(1, poster.calls) // dừng sau lỗi đầu tiên
        assertEquals(EventStatus.PENDING, store.rows["a"]!!.status)
        assertEquals(1, store.rows["a"]!!.retryCount)
        assertEquals(now + 30_000, store.rows["a"]!!.nextRetryAt)
        assertEquals(now + 30_000, out1.nextWakeAt)

        // "a" chưa tới hạn retry, nhưng "b" chưa từng thử nên vẫn due -> lần drain sau thử "b"
        proc.drain()
        assertEquals(2, poster.calls)
        assertEquals(1, store.rows["b"]!!.retryCount)
    }

    @Test fun `có mạng lại thì gửi hết và không mất event`() = runTest {
        store.add(event("a"))
        poster.result = { SendResult.Retryable("offline") }
        proc.drain()
        assertEquals(EventStatus.PENDING, store.rows["a"]!!.status)

        poster.result = { SendResult.Success }
        now += 10_000; proc.drain()
        assertEquals(EventStatus.PENDING, store.rows["a"]!!.status) // chưa tới hạn backoff

        now += 25_000; val out = proc.drain()
        assertEquals(1, out.sent); assertEquals(EventStatus.SENT, store.rows["a"]!!.status)
    }

    @Test fun `lỗi vĩnh viễn thì FAILED và lưu lỗi`() = runTest {
        store.add(event("a"))
        poster.result = { SendResult.Permanent("HTTP 404: no_service") }
        val out = proc.drain()
        assertEquals(1, out.failed)
        assertEquals(EventStatus.FAILED, store.rows["a"]!!.status)
        assertEquals("HTTP 404: no_service", store.rows["a"]!!.lastError)
    }

    @Test fun `quá số lần retry thì FAILED`() = runTest {
        store.add(event("a", retry = 8))
        poster.result = { SendResult.Retryable("HTTP 500") }
        proc.drain()
        assertEquals(EventStatus.FAILED, store.rows["a"]!!.status)
    }

    @Test fun `forwarding tắt thì không đụng vào event`() = runTest {
        cfg = settings(forwarding = false)
        store.add(event("a")); proc.drain()
        assertEquals(0, poster.calls); assertEquals(EventStatus.PENDING, store.rows["a"]!!.status)
    }

    @Test fun `event kẹt SENDING sau process death được trả về PENDING và gửi lại`() = runTest {
        store.add(event("a", status = EventStatus.SENDING, next = now - 10 * 60_000))
        val out = proc.drain()
        assertEquals(1, out.sent)
    }

    @Test fun `429 Retry-After dời lịch đúng`() = runTest {
        store.add(event("a"))
        poster.result = { SendResult.Retryable("429", 120_000) }
        val out = proc.drain()
        assertEquals(now + 120_000, out.nextWakeAt)
    }

    @Test fun `retry thủ công đưa FAILED về PENDING và gửi được`() = runTest {
        store.add(event("a", status = EventStatus.FAILED, retry = 3))
        assertEquals(0, proc.drain().sent)
        store.rows["a"] = store.rows["a"]!!.copy(status = EventStatus.PENDING, retryCount = 0, nextRetryAt = 0)
        assertEquals(1, proc.drain().sent)
    }
}

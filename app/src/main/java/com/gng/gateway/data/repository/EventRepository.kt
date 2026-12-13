package com.gng.gateway.data.repository

import com.gng.gateway.data.local.EventDao
import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.model.EventStatus
import com.gng.gateway.domain.usecase.EventSink
import com.gng.gateway.worker.EventStore

class EventRepository(private val dao: EventDao) : EventStore, EventSink {
    override suspend fun existsSame(key: String, hash: String) = dao.countSame(key, hash) > 0
    override suspend fun insert(e: NotificationEventEntity) = dao.insert(e)

    override suspend fun due(now: Long, limit: Int) = dao.due(now, limit)
    override suspend fun claim(id: String, now: Long) = dao.claim(id, now) == 1
    override suspend fun markSent(id: String, at: Long) = dao.markSent(id, at)
    override suspend fun markRetry(id: String, count: Int, next: Long, error: String) = dao.markRetry(id, count, next, error)
    override suspend fun markFailed(id: String, error: String) = dao.markFailed(id, error)
    override suspend fun resetStuck(before: Long) = dao.resetStuck(before)
    override suspend fun nextWakeAfter(now: Long) = dao.nextWakeAfter(now)

    fun observe(status: EventStatus?) = dao.observe(status?.name)
    fun count(status: EventStatus) = dao.count(status.name)
    fun lastSent() = dao.lastSent()
    fun lastError() = dao.lastError()

    suspend fun retry(id: String) = dao.retry(id)
    suspend fun retryAllFailed() = dao.retryAllFailed()
    suspend fun delete(id: String) = dao.delete(id)
    suspend fun clearQueue() = dao.deleteQueue()
    suspend fun clearHistory() = dao.deleteHistory()
    suspend fun cleanupSentBefore(ts: Long) = dao.deleteSentBefore(ts)
}

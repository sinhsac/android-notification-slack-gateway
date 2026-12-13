package com.gng.gateway.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(e: NotificationEventEntity)

    @Query("SELECT COUNT(*) FROM notification_events WHERE notificationKey = :key AND contentHash = :hash")
    suspend fun countSame(key: String, hash: String): Int

    @Query("SELECT * FROM notification_events WHERE status = 'PENDING' AND nextRetryAt <= :now ORDER BY occurredAt ASC LIMIT :limit")
    suspend fun due(now: Long, limit: Int): List<NotificationEventEntity>

    /** Claim nguyên tử: trả về 1 nếu giành được event. nextRetryAt được dùng làm mốc thời gian claim. */
    @Query("UPDATE notification_events SET status = 'SENDING', nextRetryAt = :now WHERE id = :id AND status = 'PENDING'")
    suspend fun claim(id: String, now: Long): Int

    @Query("UPDATE notification_events SET status = 'SENT', sentAt = :at, lastError = NULL WHERE id = :id")
    suspend fun markSent(id: String, at: Long)

    @Query("UPDATE notification_events SET status = 'PENDING', retryCount = :count, nextRetryAt = :next, lastError = :error WHERE id = :id")
    suspend fun markRetry(id: String, count: Int, next: Long, error: String)

    @Query("UPDATE notification_events SET status = 'FAILED', lastError = :error WHERE id = :id")
    suspend fun markFailed(id: String, error: String)

    @Query("UPDATE notification_events SET status = 'PENDING' WHERE status = 'SENDING' AND nextRetryAt < :before")
    suspend fun resetStuck(before: Long): Int

    @Query("SELECT MIN(nextRetryAt) FROM notification_events WHERE status = 'PENDING' AND nextRetryAt > :now")
    suspend fun nextWakeAfter(now: Long): Long?

    @Query("UPDATE notification_events SET status = 'PENDING', retryCount = 0, nextRetryAt = 0, lastError = NULL WHERE id = :id AND status = 'FAILED'")
    suspend fun retry(id: String)

    @Query("UPDATE notification_events SET status = 'PENDING', retryCount = 0, nextRetryAt = 0, lastError = NULL WHERE status = 'FAILED'")
    suspend fun retryAllFailed()

    @Query("DELETE FROM notification_events WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM notification_events WHERE status = 'SENT' AND sentAt < :before")
    suspend fun deleteSentBefore(before: Long)

    @Query("DELETE FROM notification_events WHERE status IN ('PENDING', 'SENDING')")
    suspend fun deleteQueue()

    @Query("DELETE FROM notification_events WHERE status IN ('SENT', 'FAILED')")
    suspend fun deleteHistory()

    @Query("SELECT * FROM notification_events WHERE (:status IS NULL OR status = :status) ORDER BY occurredAt DESC LIMIT 500")
    fun observe(status: String?): Flow<List<NotificationEventEntity>>

    @Query("SELECT COUNT(*) FROM notification_events WHERE status = :status")
    fun count(status: String): Flow<Int>

    @Query("SELECT MAX(sentAt) FROM notification_events")
    fun lastSent(): Flow<Long?>

    @Query("SELECT lastError FROM notification_events WHERE lastError IS NOT NULL ORDER BY createdAt DESC LIMIT 1")
    fun lastError(): Flow<String?>
}

package com.gng.gateway.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.gng.gateway.domain.model.EventStatus

@Entity(
    tableName = "notification_events",
    indices = [Index(value = ["status", "nextRetryAt"]), Index(value = ["notificationKey", "contentHash"])]
)
data class NotificationEventEntity(
    @PrimaryKey val id: String,
    val notificationKey: String,
    val notificationId: Int,
    val packageName: String,
    val appName: String,
    val title: String?,
    val content: String?,
    val bigText: String?,
    val subText: String?,
    val category: String?,
    val groupKey: String?,
    val isOngoing: Boolean,
    val isClearable: Boolean,
    val contentHash: String,
    val occurredAt: Long,
    val createdAt: Long,
    val status: EventStatus,
    val retryCount: Int,
    val lastError: String?,
    val nextRetryAt: Long,
    val sentAt: Long?,
)

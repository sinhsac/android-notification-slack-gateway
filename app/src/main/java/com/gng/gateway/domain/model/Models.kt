package com.gng.gateway.domain.model

enum class EventStatus { PENDING, SENDING, SENT, FAILED }

/** Dữ liệu thô lấy từ StatusBarNotification (đã chuyển sang String, có thể null). */
data class RawNotification(
    val packageName: String,
    val appName: String,
    val key: String?,
    val notificationId: Int,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    val textLines: List<String> = emptyList(),
    val category: String?,
    val groupKey: String?,
    val isOngoing: Boolean,
    val isClearable: Boolean,
    val isGroupSummary: Boolean,
    val postTime: Long,
)

data class ParsedNotification(
    val packageName: String,
    val appName: String,
    val key: String,
    val notificationId: Int,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    val category: String?,
    val groupKey: String?,
    val isOngoing: Boolean,
    val isClearable: Boolean,
    val postTime: Long,
)

sealed interface SendResult {
    data object Success : SendResult
    data class Retryable(val reason: String, val retryAfterMs: Long? = null) : SendResult
    data class Permanent(val reason: String) : SendResult
}

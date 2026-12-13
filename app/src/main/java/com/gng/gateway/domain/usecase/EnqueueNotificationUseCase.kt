package com.gng.gateway.domain.usecase

import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.PrivacyFilter
import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.EventStatus
import com.gng.gateway.domain.model.RawNotification
import com.gng.gateway.notification.NotificationParser
import java.security.MessageDigest
import java.util.UUID

interface EventSink {
    suspend fun existsSame(key: String, hash: String): Boolean
    suspend fun insert(e: NotificationEventEntity)
}

class EnqueueNotificationUseCase(
    private val settings: () -> AppSettings,
    private val sink: EventSink,
    private val parser: NotificationParser,
    private val ownPackage: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGen: () -> String = { UUID.randomUUID().toString() },
) {
    /** @return true nếu đã lưu event mới vào Room (caller sẽ enqueue WorkManager). */
    suspend operator fun invoke(raw: RawNotification): Boolean {
        val s = settings()
        if (!s.forwardingEnabled || !s.hasWebhook) return false
        if (raw.packageName == ownPackage || !s.shouldForwardPackage(raw.packageName)) return false
        if (raw.isGroupSummary) return false
        if (s.ignoreOngoing && raw.isOngoing) return false

        val p = PrivacyFilter.apply(parser.parse(raw), s)
        if (!s.hideContent && p.title == null && p.text == null && p.bigText == null && p.subText == null) return false

        // Dedup theo (key + nội dung): update có nội dung mới vẫn được gửi, update y hệt thì bỏ qua.
        val hash = sha256("${p.packageName}\u0000${p.title}\u0000${p.text}\u0000${p.bigText}\u0000${p.subText}")
        if (sink.existsSame(p.key, hash)) return false

        val now = clock()
        sink.insert(
            NotificationEventEntity(
                id = idGen(), notificationKey = p.key, notificationId = p.notificationId,
                packageName = p.packageName, appName = p.appName, title = p.title, content = p.text,
                bigText = p.bigText, subText = p.subText, category = p.category, groupKey = p.groupKey,
                isOngoing = p.isOngoing, isClearable = p.isClearable, contentHash = hash,
                occurredAt = p.postTime, createdAt = now, status = EventStatus.PENDING,
                retryCount = 0, lastError = null, nextRetryAt = 0L, sentAt = null,
            )
        )
        return true
    }

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

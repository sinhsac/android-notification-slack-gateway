package com.gng.gateway

import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.EventStatus
import com.gng.gateway.domain.model.FilterMode
import com.gng.gateway.domain.model.RawNotification

const val HOOK = "https://hooks.slack.com/services/T0000000/B0000000/XXXXXXXXXXXXXXXXXXXXXXXX"

fun settings(
    forwarding: Boolean = true, hide: Boolean = false, otp: Boolean = true, contact: Boolean = false,
    ongoing: Boolean = true, filterMode: FilterMode = FilterMode.BLACKLIST,
    blacklist: Set<String> = emptySet(), whitelist: Set<String> = emptySet(),
) = AppSettings(
    webhookUrl = HOOK, forwardingEnabled = forwarding, hideContent = hide, maskOtp = otp,
    maskContact = contact, ignoreOngoing = ongoing, filterMode = filterMode,
    blacklist = blacklist, whitelist = whitelist,
)

fun raw(
    pkg: String = "com.zing.zalo", app: String = "Zalo", key: String? = "k1", title: String? = "Nguyen Van A",
    text: String? = "Xin chào!", big: String? = null, sub: String? = null, lines: List<String> = emptyList(),
    ongoing: Boolean = false, summary: Boolean = false, post: Long = 1_700_000_000_000L,
) = RawNotification(
    packageName = pkg, appName = app, key = key, notificationId = 1, title = title, text = text,
    bigText = big, subText = sub, textLines = lines, category = "msg", groupKey = null,
    isOngoing = ongoing, isClearable = true, isGroupSummary = summary, postTime = post,
)

fun event(
    id: String = "e1", status: EventStatus = EventStatus.PENDING, retry: Int = 0, next: Long = 0L,
    title: String? = "Tiêu đề", content: String? = "Nội dung", big: String? = null, app: String = "Zalo",
    category: String? = "msg", occurred: Long = 1_700_000_000_000L,
) = NotificationEventEntity(
    id = id, notificationKey = "k", notificationId = 1, packageName = "com.zing.zalo", appName = app,
    title = title, content = content, bigText = big, subText = null, category = category, groupKey = null,
    isOngoing = false, isClearable = true, contentHash = "h$id", occurredAt = occurred, createdAt = occurred,
    status = status, retryCount = retry, lastError = null, nextRetryAt = next, sentAt = null,
)

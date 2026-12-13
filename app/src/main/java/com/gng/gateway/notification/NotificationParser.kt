package com.gng.gateway.notification

import com.gng.gateway.domain.model.ParsedNotification
import com.gng.gateway.domain.model.RawNotification
import com.gng.gateway.domain.truncateText

class NotificationParser(
    private val maxTitle: Int = 200,
    private val maxText: Int = 1000,
    private val maxBig: Int = 4000,
) {
    private val control = Regex("""[\p{Cc}&&[^\n\t]]""")

    fun parse(raw: RawNotification): ParsedNotification {
        val text = clean(raw.text)
        val linesJoined = raw.textLines.mapNotNull { clean(it) }.joinToString("\n").takeIf { it.isNotEmpty() }
        val big = (clean(raw.bigText) ?: linesJoined)?.takeIf { it != text }
        return ParsedNotification(
            packageName = raw.packageName,
            appName = raw.appName.ifBlank { raw.packageName },
            key = raw.key ?: "${raw.packageName}:${raw.notificationId}",
            notificationId = raw.notificationId,
            title = clean(raw.title)?.let { truncateText(it, maxTitle) },
            text = text?.let { truncateText(it, maxText) },
            bigText = big?.let { truncateText(it, maxBig) },
            subText = clean(raw.subText)?.let { truncateText(it, maxTitle) },
            category = raw.category?.takeIf { it.isNotBlank() },
            groupKey = raw.groupKey?.takeIf { it.isNotBlank() },
            isOngoing = raw.isOngoing,
            isClearable = raw.isClearable,
            postTime = raw.postTime,
        )
    }

    private fun clean(s: String?): String? =
        s?.replace("\r\n", "\n")?.replace('\r', '\n')
            ?.replace(control, " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
}

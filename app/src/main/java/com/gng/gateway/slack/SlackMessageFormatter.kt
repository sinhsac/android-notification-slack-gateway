package com.gng.gateway.slack

import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.truncateText
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SlackMessageFormatter(zone: ZoneId = ZoneId.systemDefault()) {
    private val timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(zone)

    /** Slack mrkdwn: chỉ cần escape & < > để nội dung không tạo link/mention (<!channel>, <url|text>). */
    fun escape(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun format(e: NotificationEventEntity, deviceName: String): String {
        val body = (e.bigText?.takeIf { it.isNotBlank() } ?: e.content)?.takeIf { it.isNotBlank() }
        val sb = StringBuilder("*[ANDROID NOTIFICATION]*")
        fun line(label: String, v: String?) {
            if (!v.isNullOrBlank()) sb.append('\n').append('*').append(label).append(":* ").append(escape(v))
        }
        line("Device", truncateText(deviceName, 60))
        line("App", e.appName)
        line("Package", e.packageName)
        line("Title", e.title)
        line("Subtext", e.subText)
        line("Content", body?.let { truncateText(it, MAX_BODY) })
        line("Category", e.category)
        line("Received", timeFmt.format(Instant.ofEpochMilli(e.occurredAt)))

        // "text" là nội dung hiện ở push iPhone, nên đưa app + title + nội dung ngắn vào đây.
        val preview = truncateText(listOfNotNull(e.title?.takeIf { it.isNotBlank() }, body).joinToString(": "), 180)
        val fallback = buildString {
            append('[').append(escape(e.appName)).append(']')
            if (preview.isNotEmpty()) append(' ').append(escape(preview))
        }

        val block = JSONObject()
            .put("type", "section")
            .put("text", JSONObject().put("type", "mrkdwn").put("text", sb.toString()))
        return JSONObject().put("text", fallback).put("blocks", JSONArray().put(block)).toString()
    }

    companion object { const val MAX_BODY = 2500 }
}

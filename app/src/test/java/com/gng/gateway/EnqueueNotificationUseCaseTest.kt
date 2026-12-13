package com.gng.gateway

import com.gng.gateway.data.local.NotificationEventEntity
import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.FilterMode
import com.gng.gateway.domain.usecase.EnqueueNotificationUseCase
import com.gng.gateway.domain.usecase.EventSink
import com.gng.gateway.notification.NotificationParser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class EnqueueNotificationUseCaseTest {
    private class Sink : EventSink {
        val rows = mutableListOf<NotificationEventEntity>()
        override suspend fun existsSame(key: String, hash: String) = rows.any { it.notificationKey == key && it.contentHash == hash }
        override suspend fun insert(e: NotificationEventEntity) { rows += e }
    }

    private var cfg: AppSettings = settings()
    private val sink = Sink()
    private var n = 0
    private val uc = EnqueueNotificationUseCase({ cfg }, sink, NotificationParser(), "com.gng.gateway", { 5L }, { "id${n++}" })

    @Test fun `lưu event PENDING với UUID và dữ liệu đúng`() = runTest {
        assertTrue(uc(raw()))
        val e = sink.rows.single()
        assertEquals("PENDING", e.status.name); assertEquals("Zalo", e.appName); assertEquals("Xin chào!", e.content)
    }

    @Test fun `update y hệt không gửi lại`() = runTest {
        assertTrue(uc(raw())); assertFalse(uc(raw())); assertEquals(1, sink.rows.size)
    }

    @Test fun `update cùng key nhưng đổi nội dung thì vẫn gửi`() = runTest {
        assertTrue(uc(raw(text = "Đang gõ…"))); assertTrue(uc(raw(text = "Xin chào!")))
        assertEquals(2, sink.rows.size)
    }

    @Test fun `forwarding tắt thì bỏ qua`() = runTest { cfg = settings(forwarding = false); assertFalse(uc(raw())) }

    @Test fun `blacklist`() = runTest {
        cfg = settings(blacklist = setOf("com.zing.zalo")); assertFalse(uc(raw())); assertTrue(uc(raw(pkg = "com.fb")))
    }

    @Test fun `bỏ qua notification của chính app, group summary và ongoing`() = runTest {
        assertFalse(uc(raw(pkg = "com.gng.gateway"))); assertFalse(uc(raw(summary = true))); assertFalse(uc(raw(ongoing = true)))
        cfg = settings(ongoing = false); assertTrue(uc(raw(ongoing = true)))
    }

    @Test fun `notification trống hoàn toàn bị bỏ qua nhưng chế độ ẩn nội dung vẫn gửi tên app`() = runTest {
        assertFalse(uc(raw(title = null, text = null)))
        cfg = settings(hide = true); assertTrue(uc(raw()))
        val e = sink.rows.single(); assertNull(e.title); assertNull(e.content); assertEquals("Zalo", e.appName)
    }

    @Test fun `OTP được ẩn trước khi lưu vào Room`() = runTest {
        uc(raw(title = "Ngân hàng", text = "Mã OTP 654321"))
        assertFalse(sink.rows.single().content!!.contains("654321"))
    }

    @Test fun `whitelist chỉ chuyển tiếp app được chọn và vẫn bỏ qua ownPackage`() = runTest {
        cfg = settings(filterMode = FilterMode.WHITELIST, whitelist = emptySet())
        assertFalse(uc(raw(pkg = "com.zing.zalo")))

        cfg = settings(filterMode = FilterMode.WHITELIST, whitelist = setOf("com.zing.zalo", "com.gng.gateway"))
        assertTrue(uc(raw(pkg = "com.zing.zalo")))
        assertFalse(uc(raw(pkg = "com.fb")))
        assertFalse(uc(raw(pkg = "com.gng.gateway")))
    }

    @Test fun `AppSettings toString che webhook và kiểm tra webhook hợp lệ`() {
        val s = settings()
        assertFalse(s.toString().contains("hooks.slack.com"))
        assertTrue(s.hasWebhook)
        assertFalse(AppSettings.isValidWebhook("https://example.com/hook"))
        assertFalse(AppSettings.isValidWebhook("https://hooks.slack.com/services/short"))
    }
}

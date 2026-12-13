package com.gng.gateway

import com.gng.gateway.domain.PrivacyFilter
import com.gng.gateway.notification.NotificationParser
import org.junit.Assert.*
import org.junit.Test

class PrivacyFilterTest {
    private val parser = NotificationParser()
    private fun p(title: String?, text: String?) = parser.parse(raw(title = title, text = text))

    @Test fun `ẩn OTP khi có từ khóa`() {
        val r = PrivacyFilter.apply(p("Vietcombank", "Ma OTP cua ban la 123456"), settings())
        assertEquals("Ma OTP cua ban la [OTP đã ẩn]", r.text)
    }

    @Test fun `ẩn OTP với từ khóa tiếng Việt có dấu`() {
        val r = PrivacyFilter.apply(p("Ngân hàng", "Mã xác thực: 8842"), settings())
        assertEquals("Mã xác thực: [OTP đã ẩn]", r.text)
    }

    @Test fun `không ẩn số khi không có từ khóa OTP`() {
        assertEquals("Hẹn 1234 nhé", PrivacyFilter.apply(p("A", "Hẹn 1234 nhé"), settings()).text)
    }

    @Test fun `tắt maskOtp thì giữ nguyên`() {
        assertEquals("OTP 123456", PrivacyFilter.apply(p("A", "OTP 123456"), settings(otp = false)).text)
    }

    @Test fun `che số điện thoại và email`() {
        val r = PrivacyFilter.apply(p("A", "Gọi 0901 234 567 hoặc a.b@mail.com"), settings(contact = true))
        assertEquals("Gọi [SĐT đã ẩn] hoặc [email đã ẩn]", r.text)
    }

    @Test fun `che số +84`() {
        assertEquals("[SĐT đã ẩn]", PrivacyFilter.apply(p("A", "+84901234567"), settings(contact = true)).text)
    }

    @Test fun `không che liên lạc khi tắt`() {
        assertEquals("0901234567", PrivacyFilter.apply(p("A", "0901234567"), settings(contact = false)).text)
    }

    @Test fun `chế độ ẩn nội dung xóa toàn bộ text`() {
        val r = PrivacyFilter.apply(p("Bí mật", "Nội dung"), settings(hide = true))
        assertNull(r.title); assertNull(r.text); assertNull(r.bigText); assertEquals("Zalo", r.appName)
    }
}

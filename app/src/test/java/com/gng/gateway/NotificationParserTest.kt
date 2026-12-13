package com.gng.gateway

import com.gng.gateway.notification.NotificationParser
import org.junit.Assert.*
import org.junit.Test

class NotificationParserTest {
    private val parser = NotificationParser()

    @Test fun `thiếu title`() {
        val p = parser.parse(raw(title = null))
        assertNull(p.title); assertEquals("Xin chào!", p.text)
    }

    @Test fun `thiếu text`() {
        val p = parser.parse(raw(text = null))
        assertEquals("Nguyen Van A", p.title); assertNull(p.text)
    }

    @Test fun `chuỗi rỗng và khoảng trắng thành null`() {
        val p = parser.parse(raw(title = "   ", text = ""))
        assertNull(p.title); assertNull(p.text)
    }

    @Test fun `có bigText`() {
        val p = parser.parse(raw(text = "Ngắn", big = "Nội dung rất dài hơn nhiều"))
        assertEquals("Nội dung rất dài hơn nhiều", p.bigText)
    }

    @Test fun `bigText trùng text thì bỏ`() {
        assertNull(parser.parse(raw(text = "abc", big = "abc")).bigText)
    }

    @Test fun `inbox lines được gộp thành bigText`() {
        val p = parser.parse(raw(text = "2 tin", lines = listOf("a", " ", "b")))
        assertEquals("a\nb", p.bigText)
    }

    @Test fun `tiếng Việt có dấu giữ nguyên`() {
        val p = parser.parse(raw(title = "Nguyễn Thị Hồng", text = "Chúc mừng năm mới, ăn Tết vui vẻ"))
        assertEquals("Nguyễn Thị Hồng", p.title); assertEquals("Chúc mừng năm mới, ăn Tết vui vẻ", p.text)
    }

    @Test fun `emoji giữ nguyên và cắt không vỡ surrogate`() {
        val p = parser.parse(raw(text = "Hi 😀🎉"))
        assertEquals("Hi 😀🎉", p.text)
        val long = NotificationParser(maxText = 5).parse(raw(text = "abc😀😀😀"))
        assertTrue(long.text!!.endsWith("…"))
        assertFalse(Character.isHighSurrogate(long.text!![long.text!!.length - 2]))
    }

    @Test fun `ký tự điều khiển bị loại`() {
        assertEquals("a b", parser.parse(raw(text = "a\u0000b".replace("\u0000", "\u0007"))).text)
    }

    @Test fun `key null thì tạo từ package và id`() {
        assertEquals("com.zing.zalo:1", parser.parse(raw(key = null)).key)
    }

    @Test fun `appName rỗng thì dùng package`() {
        assertEquals("com.x", parser.parse(raw(pkg = "com.x", app = "")).appName)
    }
}

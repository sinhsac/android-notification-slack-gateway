package com.gng.gateway

import com.gng.gateway.slack.SlackMessageFormatter
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId

class SlackMessageFormatterTest {
    private val f = SlackMessageFormatter(ZoneId.of("UTC"))
    private fun blockText(json: String) =
        JSONObject(json).getJSONArray("blocks").getJSONObject(0).getJSONObject("text").getString("text")

    @Test fun `định dạng đầy đủ các trường`() {
        val t = blockText(f.format(event(occurred = 1_765_534_532_000L), "Samsung Galaxy A50s"))
        assertTrue(t.startsWith("*[ANDROID NOTIFICATION]*"))
        assertTrue(t.contains("*Device:* Samsung Galaxy A50s"))
        assertTrue(t.contains("*App:* Zalo"))
        assertTrue(t.contains("*Package:* com.zing.zalo"))
        assertTrue(t.contains("*Title:* Tiêu đề"))
        assertTrue(t.contains("*Content:* Nội dung"))
        assertTrue(t.contains("*Category:* msg"))
        assertTrue(t.contains("*Received:* 2025-12-12 10:15:32"))
    }

    @Test fun `escape ký tự đặc biệt của mrkdwn`() {
        val t = blockText(f.format(event(content = "<!channel> a & b <http://x|y>"), "D"))
        assertTrue(t.contains("&lt;!channel&gt; a &amp; b &lt;http://x|y&gt;"))
        assertFalse(t.contains("<!channel>"))
    }

    @Test fun `không gửi trường rỗng`() {
        val t = blockText(f.format(event(title = null, content = null, category = null), "D"))
        assertFalse(t.contains("*Title:*")); assertFalse(t.contains("*Content:*")); assertFalse(t.contains("*Category:*"))
    }

    @Test fun `ưu tiên bigText`() {
        val t = blockText(f.format(event(content = "ngắn", big = "dài hơn"), "D"))
        assertTrue(t.contains("*Content:* dài hơn")); assertFalse(t.contains("ngắn"))
    }

    @Test fun `nội dung dài bị cắt`() {
        val t = blockText(f.format(event(big = "x".repeat(10_000)), "D"))
        assertTrue(t.length < 3000); assertTrue(t.contains("…"))
    }

    @Test fun `tiếng Việt và emoji sống sót qua JSON`() {
        val json = f.format(event(title = "Nguyễn Văn Ánh", content = "Chúc mừng 🎉😀"), "Điện thoại")
        val t = blockText(json)
        assertTrue(t.contains("Nguyễn Văn Ánh")); assertTrue(t.contains("Chúc mừng 🎉😀"))
    }

    @Test fun `text fallback cho push iPhone có app và nội dung`() {
        val fb = JSONObject(f.format(event(title = "A", content = "B"), "D")).getString("text")
        assertEquals("[Zalo] A: B", fb)
    }

    @Test fun `fallback khi ẩn nội dung chỉ có tên app`() {
        val fb = JSONObject(f.format(event(title = null, content = null), "D")).getString("text")
        assertEquals("[Zalo]", fb)
    }

    @Test fun `hiển thị subText khi có`() {
        val t = blockText(f.format(event().copy(subText = "Tài khoản chính"), "D"))
        assertTrue(t.contains("*Subtext:* Tài khoản chính"))
    }
}

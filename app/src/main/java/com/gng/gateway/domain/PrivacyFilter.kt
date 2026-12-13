package com.gng.gateway.domain

import com.gng.gateway.domain.model.AppSettings
import com.gng.gateway.domain.model.ParsedNotification

/** Lọc nội dung nhạy cảm TRƯỚC khi lưu vào Room, nên dữ liệu gốc không nằm trong queue. */
object PrivacyFilter {
    private val email = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val phone = Regex("""(?<!\d)(?:\+84|0)(?:[\s.\-]?\d){9}(?!\d)""")
    private val digits = Regex("""(?<!\d)\d{4,8}(?!\d)""")
    private val otpKeyword = Regex(
        """(?iu)\b(otp|code|passcode|password|pin|verification)\b|mã|xác\s*thực|xac\s*thuc|mật\s*khẩu|mat\s*khau"""
    )

    fun apply(p: ParsedNotification, s: AppSettings): ParsedNotification {
        if (s.hideContent) return p.copy(title = null, text = null, bigText = null, subText = null)
        val all = listOfNotNull(p.title, p.text, p.bigText, p.subText).joinToString(" ")
        val otpActive = s.maskOtp && otpKeyword.containsMatchIn(all)
        fun mask(x: String?): String? = x?.let {
            var r = it
            if (s.maskContact) {
                r = email.replace(r, "[email đã ẩn]")
                r = phone.replace(r, "[SĐT đã ẩn]")
            }
            if (otpActive) r = digits.replace(r, "[OTP đã ẩn]")
            r
        }
        return p.copy(title = mask(p.title), text = mask(p.text), bigText = mask(p.bigText), subText = mask(p.subText))
    }
}

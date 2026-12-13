package com.gng.gateway.domain

/** Cắt chuỗi an toàn với emoji (không cắt đôi surrogate pair). */
fun truncateText(s: String, max: Int): String {
    if (s.length <= max) return s
    return s.take(max - 1).dropLastWhile { Character.isHighSurrogate(it) } + "…"
}

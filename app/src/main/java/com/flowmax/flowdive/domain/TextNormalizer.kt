package com.flowmax.flowdive.domain

object TextNormalizer {
    private val diacritics = Regex("[\\u064B-\\u065F\\u0670\\u0640]")

    fun normalize(text: String): String = text.lowercase()
        .replace(diacritics, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ة', 'ه').replace('ى', 'ي')
        .trim()
}

package com.flowmax.flowdive.domain

/** Offline command understanding: fixed phrases only, no cloud AI. */
object LocalCommandParser {
    private val openVerbs = listOf("افتح لي ", "افتح ", "شغل لي ", "شغل ", "open ", "launch ")

    fun parse(input: String): Action? {
        val text = TextNormalizer.normalize(input).trimEnd('.', '!', '؟', '?', '،')
        fun has(vararg phrases: String) = phrases.any { TextNormalizer.normalize(it) == text }
        return when {
            has("ارجع", "رجوع", "ارجع للصفحة السابقة", "ارجع ورا", "back", "go back") -> Action.Back
            has("الرئيسية", "الشاشة الرئيسية", "home", "go home") -> Action.Home
            has("انزل", "انزل تحت", "انزل تحت في الصفحة", "scroll down") -> Action.Scroll(Action.Direction.DOWN)
            has("اطلع", "اطلع فوق", "scroll up") -> Action.Scroll(Action.Direction.UP)
            has("يمين", "scroll right") -> Action.Scroll(Action.Direction.RIGHT)
            has("شمال", "يسار", "scroll left") -> Action.Scroll(Action.Direction.LEFT)
            has("اقرأ الشاشة", "اقرأ لي الشاشة", "اقرأ لي الكلام الظاهر في الشاشة", "read screen") -> Action.ReadScreen
            has("افتح الإعدادات", "الإعدادات", "open settings") -> Action.OpenSettings()
            else -> openVerbs.map { TextNormalizer.normalize(it) + " " }
                .firstOrNull { text.startsWith(it) }
                ?.let { text.removePrefix(it).trim() }
                ?.takeIf { it.isNotEmpty() }
                ?.let { Action.OpenApp(it) }
        }
    }
}

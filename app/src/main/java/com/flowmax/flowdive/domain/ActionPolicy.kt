package com.flowmax.flowdive.domain

/** Safety rules enforced in code, independent of what the model asks. */
object ActionPolicy {
    enum class Verdict { ALLOW, CONFIRM, BLOCK }

    private val sensitiveWords = listOf(
        "send", "pay", "buy", "purchase", "order", "delete", "remove", "uninstall", "install",
        "transfer", "confirm", "submit", "post", "publish", "call", "reset", "erase", "allow",
        "ارسال", "ارسل", "دفع", "ادفع", "شراء", "اشتر", "طلب", "حذف", "احذف", "ازاله",
        "الغاء التثبيت", "تثبيت", "تحويل", "حول", "تاكيد", "نشر", "اتصال", "اتصل", "مسح", "سماح",
    )

    private val blockedPackages = listOf(
        "com.flowmax.flowdive", "permissioncontroller", "packageinstaller",
    )

    private val searchApps = listOf("chrome", "browser", "youtube", "googlequicksearchbox", "vending")

    private val safeSearchUrls = listOf(
        "https://www.google.com/search?", "https://www.youtube.com/results?",
    )

    private val bankingHints = listOf("bank", "wallet", "bankak", "mbok", "fawry")

    /** [label] is the visible text of the element about to be clicked. */
    fun evaluate(action: Action, foregroundPackage: String, label: String = ""): Verdict {
        val touchesScreen = action is Action.Click || action is Action.TypeText ||
            action is Action.Scroll || action == Action.PressEnter
        val pkg = foregroundPackage.lowercase()
        if (touchesScreen && blockedPackages.any { it in pkg }) return Verdict.BLOCK
        return when {
            action is Action.ShareText -> Verdict.CONFIRM
            action is Action.OpenUrl && safeSearchUrls.none { action.url.startsWith(it) } -> Verdict.CONFIRM
            touchesScreen && action !is Action.Scroll && bankingHints.any { it in pkg } -> Verdict.CONFIRM
            // Enter can send a message; in browsers and video search it only searches.
            action == Action.PressEnter && searchApps.none { it in pkg } -> Verdict.CONFIRM
            action is Action.Click && isSensitive("${action.target} $label") -> Verdict.CONFIRM
            else -> Verdict.ALLOW
        }
    }

    fun isSensitive(text: String): Boolean {
        val normalized = TextNormalizer.normalize(text)
        return sensitiveWords.any { TextNormalizer.normalize(it) in normalized }
    }
}

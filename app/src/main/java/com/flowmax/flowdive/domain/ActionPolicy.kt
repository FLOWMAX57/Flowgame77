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

    private val bankingHints = listOf("bank", "wallet", "bankak", "mbok", "fawry")

    /** [label] is the visible text of the element about to be clicked. */
    fun evaluate(action: Action, foregroundPackage: String, label: String = ""): Verdict {
        val touchesScreen = action is Action.Click || action is Action.TypeText || action is Action.Scroll
        val pkg = foregroundPackage.lowercase()
        if (touchesScreen && blockedPackages.any { it in pkg }) return Verdict.BLOCK
        return when {
            action is Action.ShareText || action is Action.TypeText || action is Action.OpenUrl -> Verdict.CONFIRM
            touchesScreen && bankingHints.any { it in pkg } -> Verdict.CONFIRM
            action is Action.Click && isSensitive("${action.target} $label") -> Verdict.CONFIRM
            // An icon-only or id-only target cannot be judged, so ask.
            action is Action.Click && label.isBlank() -> Verdict.CONFIRM
            else -> Verdict.ALLOW
        }
    }

    fun isSensitive(text: String): Boolean {
        val normalized = TextNormalizer.normalize(text)
        return sensitiveWords.any { TextNormalizer.normalize(it) in normalized }
    }
}

package com.flowmax.flowdive.domain

/** A structured phone action, produced by Gemini or by the offline parser. */
sealed interface Action {
    data class OpenApp(val name: String) : Action
    data class OpenUrl(val url: String) : Action
    data class ShareText(val text: String) : Action
    data class OpenSettings(val section: String = "") : Action
    data class Click(val target: String) : Action
    data class TypeText(val text: String, val field: String = "") : Action
    data class Scroll(val direction: Direction) : Action
    data object PressEnter : Action
    data object Back : Action
    data object Home : Action
    data object ReadScreen : Action
    data object LookAtScreen : Action

    enum class Direction { UP, DOWN, LEFT, RIGHT }
}

object ActionFactory {
    /** Returns null for unknown or malformed requests so they are never executed. */
    fun create(name: String, args: Map<String, String>): Action? {
        fun arg(key: String) = args[key]?.trim()?.takeIf { it.isNotEmpty() }
        return when (name) {
            "open_app" -> arg("name")?.let { Action.OpenApp(it) }
            "open_url" -> arg("url")?.takeIf { it.startsWith("https://") }?.let { Action.OpenUrl(it) }
            "share_text" -> arg("text")?.let { Action.ShareText(it) }
            "open_settings" -> Action.OpenSettings(arg("section").orEmpty())
            "click" -> arg("target")?.let { Action.Click(it) }
            "type_text" -> arg("text")?.let { Action.TypeText(it, arg("field").orEmpty()) }
            "scroll" -> Action.Direction.entries
                .firstOrNull { it.name.equals(arg("direction"), ignoreCase = true) }
                ?.let { Action.Scroll(it) }
            "press_enter" -> Action.PressEnter
            "go_back" -> Action.Back
            "go_home" -> Action.Home
            "read_screen" -> Action.ReadScreen
            "look_at_screen" -> Action.LookAtScreen
            else -> null
        }
    }
}

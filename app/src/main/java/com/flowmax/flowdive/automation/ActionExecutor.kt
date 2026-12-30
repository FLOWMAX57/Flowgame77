package com.flowmax.flowdive.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import com.flowmax.flowdive.domain.Action
import com.flowmax.flowdive.domain.ActionPolicy
import com.flowmax.flowdive.domain.AppMatcher
import com.flowmax.flowdive.domain.InstalledApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/** status: verified | unverified | failed | rejected | blocked | sent */
data class Result(val status: String, val detail: String)

data class ActivityEntry(
    val action: String,
    val status: String,
    val detail: String,
    val time: Long = System.currentTimeMillis(),
)

/** Validate, confirm, execute, verify. Call on the main thread. */
class ActionExecutor(private val context: Context) {
    private val service get() = FlowAccessibilityService.instance

    private val entries = MutableStateFlow(emptyList<ActivityEntry>())

    /** Newest first. Kept in memory only, because screen text must not be stored. */
    val log = entries.asStateFlow()

    suspend fun execute(action: Action): Result {
        val entry = ActivityEntry(describe(action), "running", "")
        entries.update { (listOf(entry) + it).take(50) }
        fun finish(result: Result) = entries.update { list ->
            val detail = if (action == Action.ReadScreen && result.status == "verified") "" else result.detail
            list.map { if (it === entry) entry.copy(status = result.status, detail = detail) else it }
        }
        return try {
            run(action).also { finish(it) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            finish(Result("rejected", "Cancelled"))
            throw e
        } catch (e: Exception) {
            Result("failed", e.message ?: e.javaClass.simpleName).also { finish(it) }
        }
    }

    private fun describe(action: Action) = when (action) {
        is Action.OpenApp -> "فتح ${action.name}"
        is Action.OpenUrl -> "فتح رابط"
        is Action.ShareText -> "مشاركة نص"
        is Action.OpenSettings -> "فتح الإعدادات"
        is Action.Click -> "ضغط ${action.target}"
        is Action.TypeText -> "كتابة نص"
        is Action.Scroll -> "تمرير ${action.direction}"
        Action.PressEnter -> "إدخال"
        Action.Back -> "رجوع"
        Action.Home -> "الشاشة الرئيسية"
        Action.ReadScreen -> "قراءة الشاشة"
        Action.LookAtScreen -> "لقطة للشاشة"
    }

    private suspend fun run(action: Action): Result {
        val svc = service
        val needsService = action !is Action.OpenApp && action !is Action.OpenUrl &&
            action !is Action.ShareText && action !is Action.OpenSettings
        if (svc == null && needsService) return Result("failed", "Accessibility service is not enabled")

        val pkg = svc?.foregroundPackage.orEmpty()
        val node = if (action is Action.Click) {
            svc!!.find(action.target) ?: return Result("failed", "No element matching '${action.target}'")
        } else null
        val label = node?.let { svc!!.fullLabel(it) }.orEmpty()

        when (ActionPolicy.evaluate(action, pkg, label)) {
            ActionPolicy.Verdict.BLOCK -> return Result("blocked", "Automation is not allowed on this screen")
            ActionPolicy.Verdict.CONFIRM -> {
                if (svc == null) return Result("blocked", "Confirmation needs the accessibility service")
                val approved = withTimeoutOrNull(30_000) { svc.confirm(question(action, label)) }
                if (approved != true) return Result("rejected", "The user did not approve")
                if (svc.foregroundPackage != pkg && pkg.isNotEmpty()) {
                    return Result("failed", "The screen changed while waiting for approval")
                }
            }
            ActionPolicy.Verdict.ALLOW -> Unit
        }

        val before = svc?.describe().orEmpty()
        return when (action) {
            is Action.OpenApp -> openApp(action.name)
            is Action.OpenUrl -> launch(Intent(Intent.ACTION_VIEW, Uri.parse(action.url)))
            is Action.ShareText -> launch(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, action.text), null
                )
            )
            is Action.OpenSettings -> launch(
                Intent(
                    when (action.section.lowercase()) {
                        "wifi" -> Settings.ACTION_WIFI_SETTINGS
                        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                        "display" -> Settings.ACTION_DISPLAY_SETTINGS
                        "sound" -> Settings.ACTION_SOUND_SETTINGS
                        else -> Settings.ACTION_SETTINGS
                    }
                )
            )
            is Action.Click -> changed(svc!!.click(node!!), before, "Clicked $label")
            is Action.TypeText -> type(svc!!, action)
            Action.PressEnter -> changed(svc!!.pressEnter(), before, "Pressed enter")
            is Action.Scroll -> changed(svc!!.swipe(action.direction), before, "Scrolled ${action.direction}")
            Action.Back -> changed(
                svc!!.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK),
                before, "Went back",
            )
            Action.Home -> changed(
                svc!!.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME),
                before, "Went home",
            )
            Action.ReadScreen -> svc!!.describe(remember = true).let {
                if (it.isBlank()) Result("failed", "No readable elements on this screen")
                else Result("verified", it)
            }
            Action.LookAtScreen -> Result("failed", "Needs a live session")
        }
    }

    private fun question(action: Action, label: String) = when (action) {
        is Action.Click -> "FLOWDIVE يريد الضغط على: ${label.ifBlank { action.target }}"
        is Action.TypeText -> "FLOWDIVE يريد كتابة: ${action.text}"
        is Action.ShareText -> "FLOWDIVE يريد مشاركة: ${action.text}"
        is Action.OpenUrl -> "FLOWDIVE يريد فتح الرابط: ${action.url}"
        else -> "تأكيد الإجراء؟"
    }

    fun installedApps(): List<InstalledApp> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
    }

    /** Android limits background launches; an enabled accessibility service lifts that limit. */
    private fun start(intent: Intent) =
        (service ?: context).startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private suspend fun launch(intent: Intent): Result {
        val before = service?.foregroundPackage
        start(intent)
        delay(1200)
        val after = service?.foregroundPackage
        return if (after != null && after != before) Result("verified", "Opened $after")
        else Result("unverified", "Request sent; could not confirm the screen changed")
    }

    private suspend fun openApp(name: String): Result {
        val app = AppMatcher.find(name, installedApps()) ?: return Result("failed", "No installed app named '$name'")
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: return Result("failed", "${app.label} cannot be launched")
        start(intent)
        repeat(10) {
            delay(300)
            if (service?.foregroundPackage == app.packageName) return Result("verified", "${app.label} is open")
        }
        return Result("unverified", "Asked Android to open ${app.label}; could not confirm")
    }

    private suspend fun type(svc: FlowAccessibilityService, action: Action.TypeText): Result {
        val field = svc.inputField(action.field) ?: return Result("failed", "No single text field found")
        if (field.isPassword) return Result("blocked", "Passwords are never typed")
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.text)
        }
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return Result("failed", "The field refused the text")
        }
        delay(500)
        field.refresh()
        return if (field.text?.toString() == action.text) Result("verified", "Text entered (not sent)")
        else Result("unverified", "Text may not have been entered")
    }

    private suspend fun changed(performed: Boolean, before: String, what: String): Result {
        if (!performed) return Result("failed", "Android refused: $what")
        delay(900)
        return if (service?.describe() != before) Result("verified", "$what; the screen changed")
        else Result("unverified", "$what, but the screen did not visibly change")
    }
}

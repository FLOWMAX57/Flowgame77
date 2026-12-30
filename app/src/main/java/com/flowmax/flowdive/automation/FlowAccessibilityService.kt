package com.flowmax.flowdive.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.util.Base64
import android.view.Display
import java.io.ByteArrayOutputStream
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import kotlin.math.abs
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.flowmax.flowdive.domain.Action
import com.flowmax.flowdive.domain.TextNormalizer
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class FlowAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    private var bubble: TextView? = null

    /** Floating button shown while a conversation is running. Drag to move, tap to use. */
    fun showBubble(label: String, color: Int, onTap: () -> Unit) {
        val windows = getSystemService(WindowManager::class.java)
        val view = bubble ?: TextView(this).also { created ->
            val size = (64 * resources.displayMetrics.density).toInt()
            val params = WindowManager.LayoutParams(
                size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, -3,
            ).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                x = resources.displayMetrics.widthPixels - size
                y = resources.displayMetrics.heightPixels / 3
            }
            created.gravity = Gravity.CENTER
            created.textSize = 24f
            var startX = 0f
            var startY = 0f
            var originX = 0
            var originY = 0
            var moved = false
            created.setOnTouchListener { view, event ->
                val dx = event.rawX - startX
                val dy = event.rawY - startY
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.rawX
                        startY = event.rawY
                        originX = params.x
                        originY = params.y
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> if (moved || abs(dx) > 20 || abs(dy) > 20) {
                        moved = true
                        params.x = originX + dx.toInt()
                        params.y = originY + dy.toInt()
                        windows.updateViewLayout(view, params)
                    }
                    MotionEvent.ACTION_UP -> if (!moved) view.performClick()
                }
                true
            }
            windows.addView(created, params)
            bubble = created
        }
        view.text = label
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        view.setOnClickListener { onTap() }
    }

    fun hideBubble() {
        bubble?.let { getSystemService(WindowManager::class.java).removeView(it) }
        bubble = null
    }

    override fun onDestroy() {
        hideBubble()
        instance = null
        super.onDestroy()
    }

    val foregroundPackage: String get() = rootInActiveWindow?.packageName?.toString().orEmpty()

    fun nodes(): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || result.size >= 600) return
            if (node.isVisibleToUser) result += node
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(rootInActiveWindow)
        return result
    }

    /** Password fields are never read. */
    fun label(node: AccessibilityNodeInfo): String =
        if (node.isPassword) "" else (node.text ?: node.contentDescription ?: node.hintText)?.toString().orEmpty()

    private var numbered = emptyList<AccessibilityNodeInfo>()

    /** Lists the screen as numbered elements. [remember] makes "#n" clickable afterwards. */
    fun describe(remember: Boolean = false): String {
        val listed = mutableListOf<AccessibilityNodeInfo>()
        val text = StringBuilder()
        for (node in nodes()) {
            val kind = when {
                node.isPassword -> "password-field(hidden)"
                node.isEditable -> "input"
                node.isClickable -> "button"
                node.isScrollable -> "scrollable"
                else -> "text"
            }
            // Web links and list rows often carry their text in child elements.
            val label = (if (node.isClickable) fullLabel(node) else label(node)).take(160)
            if (label.isBlank() && kind == "text") continue
            text.append('#').append(listed.size).append(" [").append(kind).append("] ").append(label).append('\n')
            listed += node
            if (text.length > 9000) break
        }
        if (remember) numbered = listed
        return text.toString()
    }

    fun pressEnter(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val field = inputField("") ?: return false
        return field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }

    /** A half-size JPEG of the screen, without a separate screen-sharing dialog (Android 11+). */
    suspend fun screenshot(): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        return suspendCancellableCoroutine { continuation ->
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val buffer = screenshot.hardwareBuffer
                    val full = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                        ?.copy(Bitmap.Config.ARGB_8888, false)
                    buffer.close()
                    val jpeg = full?.let {
                        val small = Bitmap.createScaledBitmap(it, it.width / 2, it.height / 2, true)
                        val out = ByteArrayOutputStream()
                        small.compress(Bitmap.CompressFormat.JPEG, 70, out)
                        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    }
                    continuation.resume(jpeg)
                }

                override fun onFailure(errorCode: Int) = continuation.resume(null)
            })
        }
    }

    fun find(target: String): AccessibilityNodeInfo? {
        if (target.startsWith("#")) {
            val index = target.drop(1).trim().toIntOrNull() ?: return null
            return numbered.getOrNull(index)?.takeIf { it.refresh() }
        }
        val wanted = TextNormalizer.normalize(target)
        if (wanted.isEmpty()) return null
        val all = nodes().map { it to TextNormalizer.normalize(label(it)) }
        return all.firstOrNull { it.second == wanted }?.first
            ?: all.firstOrNull { wanted in it.second }?.first
    }

    /** Text of the element and its children, used to judge how sensitive a click is. */
    fun fullLabel(node: AccessibilityNodeInfo): String {
        val parts = mutableListOf(label(clickable(node) ?: node), label(node))
        val parent = clickable(node) ?: node
        for (i in 0 until parent.childCount) parent.getChild(i)?.let { parts += label(it) }
        return parts.filter { it.isNotBlank() }.distinct().joinToString(" ")
    }

    private fun clickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        while (current != null && !current.isClickable) current = current.parent
        return current
    }

    fun click(node: AccessibilityNodeInfo): Boolean =
        clickable(node)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true

    fun inputField(hint: String): AccessibilityNodeInfo? {
        val inputs = nodes().filter { it.isEditable }
        val wanted = TextNormalizer.normalize(hint)
        return inputs.firstOrNull { wanted.isNotEmpty() && wanted in TextNormalizer.normalize(label(it)) }
            ?: inputs.firstOrNull { it.isFocused }
            ?: inputs.singleOrNull()
    }

    suspend fun swipe(direction: Action.Direction): Boolean {
        val w = resources.displayMetrics.widthPixels.toFloat()
        val h = resources.displayMetrics.heightPixels.toFloat()
        // "Down" means reveal content below, so the finger moves up.
        val path = Path().apply {
            when (direction) {
                Action.Direction.DOWN -> { moveTo(w / 2, h * 0.75f); lineTo(w / 2, h * 0.3f) }
                Action.Direction.UP -> { moveTo(w / 2, h * 0.3f); lineTo(w / 2, h * 0.75f) }
                Action.Direction.RIGHT -> { moveTo(w * 0.85f, h / 2); lineTo(w * 0.15f, h / 2) }
                Action.Direction.LEFT -> { moveTo(w * 0.15f, h / 2); lineTo(w * 0.85f, h / 2) }
            }
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 300))
            .build()
        return suspendCancellableCoroutine { continuation ->
            val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) = continuation.resume(true)
                override fun onCancelled(g: GestureDescription?) = continuation.resume(false)
            }, null)
            if (!accepted) continuation.resume(false)
        }
    }

    /** Asks the user on top of whatever app is open. */
    suspend fun confirm(question: String): Boolean = suspendCancellableCoroutine { continuation ->
        val windows = getSystemService(WindowManager::class.java)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 18, 40))
            setPadding(48, 48, 48, 48)
        }
        var shown = true
        fun dismiss() {
            if (shown) windows.removeView(panel)
            shown = false
        }
        fun answer(value: Boolean) {
            dismiss()
            if (continuation.isActive) continuation.resume(value)
        }
        panel.addView(TextView(this).apply {
            text = question
            textSize = 18f
            setTextColor(Color.WHITE)
        })
        panel.addView(Button(this).apply {
            text = "نعم، نفّذ"
            setOnClickListener { answer(true) }
        })
        panel.addView(Button(this).apply {
            text = "لا، ألغِ"
            setOnClickListener { answer(false) }
        })
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, -3,
        ).apply { gravity = Gravity.BOTTOM }
        windows.addView(panel, params)
        continuation.invokeOnCancellation { panel.post { dismiss() } }
    }

    companion object {
        var instance: FlowAccessibilityService? = null
            private set
    }
}

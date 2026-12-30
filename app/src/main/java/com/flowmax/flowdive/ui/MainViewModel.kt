package com.flowmax.flowdive.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import com.flowmax.flowdive.automation.FlowAccessibilityService
import com.flowmax.flowdive.capture.CaptureService
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.flowmax.flowdive.FlowApp
import com.flowmax.flowdive.data.Command
import com.flowmax.flowdive.data.export
import com.flowmax.flowdive.domain.Action
import com.flowmax.flowdive.domain.LocalCommandParser
import com.flowmax.flowdive.gemini.Backend
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val app = application as FlowApp
    private val dao = app.database.dao()
    val messages = dao.messages()
    val commands = dao.commands()
    val status = MutableStateFlow("")
    val language = MutableStateFlow(app.settings.language)

    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(application) { ttsReady = it == TextToSpeech.SUCCESS }

    fun setLanguage(value: String) {
        app.settings.language = value
        language.value = value
    }

    fun testConnection() {
        status.value = "…"
        viewModelScope.launch {
            status.value = runCatching {
                "✅ ${Backend(app.settings).test()}"
            }.getOrElse { "❌ ${it.message}" }
        }
    }

    val snapshot = MutableStateFlow<String?>(null)

    fun run(action: Action) {
        viewModelScope.launch {
            val result = app.executor.execute(action)
            status.value = "${result.status}: ${result.detail}"
        }
    }

    /**
     * Leaves FLOWDIVE, waits for the app behind it, then runs [action] there.
     * A null action takes a snapshot. Reading and snapshots bring FLOWDIVE back.
     */
    fun quick(action: Action?, leave: () -> Unit) {
        if (FlowAccessibilityService.instance == null) {
            status.value = "فعّل خدمة الوصول أولاً / Enable accessibility first"
            return
        }
        status.value = "…"
        viewModelScope.launch {
            leave()
            delay(2500)
            if (action == null) {
                snapshot.value = FlowAccessibilityService.instance?.screenshot() ?: CaptureService.latestFrame()
                status.value = if (snapshot.value != null) "تم أخذ اللقطة / Snapshot taken"
                else "تعذرت اللقطة / Snapshot failed"
            } else {
                val result = app.executor.execute(action)
                status.value = "${result.status}: ${result.detail}"
            }
            if (action == null || action == Action.ReadScreen) comeBack()
        }
    }

    private fun comeBack() {
        val intent = Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        FlowAccessibilityService.instance?.startActivity(intent)
    }

    /** Offline path: no network, fixed phrases only. */
    fun runLocal(text: String) {
        val action = LocalCommandParser.parse(text)
        if (action == null) {
            status.value = "أمر غير معروف دون اتصال / Unknown offline command"
            return
        }
        viewModelScope.launch {
            dao.save(Command(text.trim(), (dao.uses(text.trim()) ?: 0) + 1))
            // Screen actions target the app behind this one, so give the user time to switch.
            if (action is Action.Scroll || action == Action.ReadScreen) {
                status.value = "انتقل للشاشة المطلوبة خلال 4 ثوان…"
                delay(4000)
            }
            val result = app.executor.execute(action)
            status.value = "${result.status}: ${result.detail}"
            if (ttsReady && action == Action.ReadScreen && result.status == "verified") {
                tts.language = Locale(app.settings.language)
                val spoken = result.detail.replace(Regex("\\[[^]]*]"), "").take(3500)
                tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "screen")
            }
        }
    }

    fun deleteMessage(id: Long) = viewModelScope.launch { dao.deleteMessage(id) }
    fun deleteCommand(text: String) = viewModelScope.launch { dao.deleteCommand(text) }
    fun clearHistory() = viewModelScope.launch { dao.clearMessages() }
    fun clearAll() = viewModelScope.launch {
        dao.clearMessages()
        dao.clearCommands()
        app.settings.instructions = ""
    }

    fun export(target: Uri) = viewModelScope.launch {
        status.value = runCatching {
            val json = dao.export(app.settings)
            withContext(Dispatchers.IO) {
                app.contentResolver.openOutputStream(target)!!.use { it.write(json.toByteArray()) }
            }
            "تم التصدير / Exported"
        }.getOrElse { "❌ ${it.message}" }
    }

    override fun onCleared() = tts.shutdown()
}

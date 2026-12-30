package com.flowmax.flowdive.ui

import android.app.Application
import android.net.Uri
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
                val backend = Backend(app.settings)
                val health = backend.health()
                backend.credentials(null)
                "✅ $health"
            }.getOrElse { "❌ ${it.message}" }
        }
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

package com.flowmax.flowdive.voice

import android.graphics.Color
import android.util.Base64
import com.flowmax.flowdive.automation.FlowAccessibilityService
import com.flowmax.flowdive.FlowApp
import com.flowmax.flowdive.capture.CaptureService
import com.flowmax.flowdive.data.Message
import com.flowmax.flowdive.domain.Action
import com.flowmax.flowdive.domain.ActionFactory
import com.flowmax.flowdive.gemini.Backend
import com.flowmax.flowdive.gemini.LiveClient
import com.flowmax.flowdive.gemini.LiveEvent
import com.flowmax.flowdive.gemini.Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class Phase { IDLE, CONNECTING, LISTENING, THINKING, SPEAKING, ERROR }

data class VoiceState(
    val phase: Phase = Phase.IDLE,
    val level: Float = 0f,
    val userText: String = "",
    val modelText: String = "",
    val error: String = "",
)

/** Owns the live conversation: audio, socket, tool calls and reconnection. */
class SessionController(private val app: FlowApp) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(VoiceState())
    val state = mutableState.asStateFlow()

    private var job: Job? = null
    @Volatile private var client: LiveClient? = null
    private var speaker: Speaker? = null
    private val microphone = Microphone()
    private val actions = Mutex()
    private var toolJobs = mutableListOf<Job>()
    private var muteUntilTurnEnds = false

    val active get() = job?.isActive == true

    init {
        // Keep the floating bubble in step with the conversation.
        scope.launch {
            state.map { it.phase }.distinctUntilChanged().collect { phase ->
                val service = FlowAccessibilityService.instance ?: return@collect
                when (phase) {
                    Phase.IDLE, Phase.ERROR -> service.hideBubble()
                    Phase.CONNECTING -> service.showBubble("…", Color.GRAY) { stop() }
                    Phase.LISTENING -> service.showBubble("🎙", Color.rgb(34, 211, 238)) { stop() }
                    Phase.THINKING -> service.showBubble("⏳", Color.rgb(99, 102, 241)) { stop() }
                    Phase.SPEAKING -> service.showBubble("✋", Color.rgb(59, 130, 246)) { interrupt() }
                }
            }
        }
    }

    fun start() {
        if (active) return
        mutableState.value = VoiceState(Phase.CONNECTING)
        speaker = Speaker()
        job = scope.launch { run() }
    }

    fun stop(error: String = "") {
        job?.cancel()
        job = null
        release()
        mutableState.update {
            it.copy(phase = if (error.isEmpty()) Phase.IDLE else Phase.ERROR, level = 0f, error = error)
        }
        VoiceService.stop(app)
    }

    private fun release() {
        microphone.stop()
        client?.close()
        client = null
        toolJobs.forEach { it.cancel() }
        toolJobs.clear()
        speaker?.release()
        speaker = null
    }

    /** Silences the current answer; the microphone stays open. */
    fun interrupt() {
        muteUntilTurnEnds = true
        speaker?.flush()
        mutableState.update { it.copy(phase = Phase.LISTENING) }
    }

    fun sendFrame(jpeg: String): Boolean = client?.let { it.send(Protocol.image(jpeg)); true } ?: false

    private suspend fun run() {
        val backend = Backend(app.settings)
        var handle: String? = null
        var failures = 0
        while (scope.isActive) {
            var reason = ""
            var ready = false
            muteUntilTurnEnds = false
            try {
                val live = LiveClient(backend.credentials(handle))
                client = live
                live.connect()
                for (event in live.events) {
                    when (event) {
                        LiveEvent.Ready -> {
                            ready = true
                            failures = 0
                            mutableState.update { it.copy(phase = Phase.LISTENING, error = "") }
                            microphone.start { chunk, level ->
                                live.send(Protocol.audio(Base64.encodeToString(chunk, Base64.NO_WRAP)))
                                mutableState.update { it.copy(level = level) }
                            }
                        }
                        is LiveEvent.ResumeHandle -> handle = event.handle
                        is LiveEvent.Closed -> { reason = event.reason; break }
                        LiveEvent.GoAway -> { reason = "server rotation"; break }
                        else -> handle(event, live)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                // Missing or invalid settings: retrying cannot help.
                stop(e.message.orEmpty())
                return
            } catch (e: Exception) {
                reason = e.message ?: e.javaClass.simpleName
            }
            microphone.stop()
            client?.close()
            client = null
            flushTurn()
            // A handle that never reaches Ready is probably expired: start a fresh session.
            if (!ready) handle = null
            if (++failures > 4) {
                stop(reason)
                return
            }
            mutableState.update { it.copy(phase = Phase.CONNECTING, error = reason, level = 0f) }
            delay(1000L * (1 shl (failures - 1)))
        }
    }

    private fun handle(event: LiveEvent, live: LiveClient) {
        when (event) {
            is LiveEvent.Audio -> if (!muteUntilTurnEnds) {
                speaker?.play(Base64.decode(event.base64, Base64.DEFAULT))
                mutableState.update { it.copy(phase = Phase.SPEAKING) }
            }
            is LiveEvent.UserText -> mutableState.update { it.copy(userText = it.userText + event.text) }
            is LiveEvent.ModelText -> mutableState.update { it.copy(modelText = it.modelText + event.text) }
            LiveEvent.Interrupted -> {
                speaker?.flush()
                mutableState.update { it.copy(phase = Phase.LISTENING) }
            }
            LiveEvent.TurnComplete -> {
                muteUntilTurnEnds = false
                flushTurn()
                mutableState.update { it.copy(phase = Phase.LISTENING) }
            }
            is LiveEvent.ToolCall -> {
                mutableState.update { it.copy(phase = Phase.THINKING) }
                toolJobs += scope.launch { runTool(event, live) }
            }
            else -> Unit
        }
    }

    private suspend fun runTool(call: LiveEvent.ToolCall, live: LiveClient) = actions.withLock {
        val action = ActionFactory.create(call.name, call.args)
        val result = when {
            action == null -> com.flowmax.flowdive.automation.Result("rejected", "Unknown or invalid action")
            action == Action.LookAtScreen -> {
                val frame = FlowAccessibilityService.instance?.screenshot() ?: CaptureService.latestFrame()
                if (frame == null) {
                    com.flowmax.flowdive.automation.Result("failed", "Could not capture the screen")
                } else {
                    live.send(Protocol.image(frame))
                    com.flowmax.flowdive.automation.Result("sent", "Current screen image sent")
                }
            }
            else -> app.executor.execute(action)
        }
        live.send(Protocol.toolResponse(call.id, call.name, result.status, result.detail))
    }

    /** Stores the finished turn in local history. */
    private fun flushTurn() {
        val current = mutableState.value
        if (current.userText.isBlank() && current.modelText.isBlank()) return
        mutableState.update { it.copy(userText = "", modelText = "") }
        if (!app.settings.saveHistory) return
        scope.launch {
            val dao = app.database.dao()
            if (current.userText.isNotBlank()) dao.insert(Message(role = "user", text = current.userText))
            if (current.modelText.isNotBlank()) dao.insert(Message(role = "assistant", text = current.modelText))
        }
    }
}

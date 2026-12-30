package com.flowmax.flowdive.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmax.flowdive.R
import com.flowmax.flowdive.automation.FlowAccessibilityService
import com.flowmax.flowdive.voice.Phase
import com.flowmax.flowdive.voice.VoiceService
import com.flowmax.flowdive.voice.VoiceState
import java.util.Calendar

private fun online(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    return manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
}

private val VoiceState.running get() = phase != Phase.IDLE && phase != Phase.ERROR

@Composable
private fun phaseName(phase: Phase) = when (phase) {
    Phase.IDLE -> tr("جاهز", "Ready")
    Phase.CONNECTING -> tr("جاري الاتصال…", "Connecting…")
    Phase.LISTENING -> tr("أسمعك", "Listening")
    Phase.THINKING -> tr("أفكر وأنفذ…", "Thinking…")
    Phase.SPEAKING -> tr("أتحدث", "Speaking")
    Phase.ERROR -> tr("تعذر الاتصال", "Connection failed")
}

/** Starts a session, asking for the microphone first when needed. */
@Composable
private fun rememberStarter(beforeStart: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted(context, Manifest.permission.RECORD_AUDIO)) {
            beforeStart()
            VoiceService.start(context)
        }
    }
    return {
        if (granted(context, Manifest.permission.RECORD_AUDIO)) {
            beforeStart()
            VoiceService.start(context)
        } else {
            permissions.launch(
                if (Build.VERSION.SDK_INT >= 33) {
                    arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                } else arrayOf(Manifest.permission.RECORD_AUDIO)
            )
        }
    }
}

@Composable
private fun MicButton(running: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(84.dp)
            .shadow(24.dp, CircleShape, ambientColor = Cyan, spotColor = Cyan)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    if (!enabled) listOf(Color(0xFF26324A), Color(0xFF1A2337))
                    else if (running) listOf(Color(0xFFF87171), Color(0xFFB91C1C))
                    else listOf(Cyan, Blue)
                )
            )
            .testTag("mic"),
        contentAlignment = Alignment.Center,
    ) {
        Button(
            onClick, Modifier.fillMaxSize(), enabled = enabled, shape = CircleShape,
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
                contentColor = Color.White,
            ),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) {
            if (running) Text("■", style = MaterialTheme.typography.headlineMedium)
            else Icon(painterResource(R.drawable.ic_mic), tr("تشغيل", "Start"), Modifier.size(38.dp))
        }
    }
}

/** Orb, greeting and one button. Starting from here leaves the app so FLOW can work on the phone. */
@Composable
fun HomeScreen(model: MainViewModel, open: (Screen) -> Unit) {
    val context = LocalContext.current
    val settings = model.app.settings
    val state by model.app.session.state.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    var key by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val connected = remember(refresh) { online(context) }
    val control = remember(refresh) { FlowAccessibilityService.instance != null }
    var saved by remember { mutableStateOf(settings.geminiKey.isNotEmpty() || settings.backendUrl.isNotEmpty()) }
    var leaveWhenReady by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.phase) {
        if (leaveWhenReady && state.phase == Phase.LISTENING) {
            leaveWhenReady = false
            (context as? Activity)?.moveTaskToBack(true)
        }
    }
    val start = rememberStarter { leaveWhenReady = true }
    val hour = remember(refresh) { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val dot = when {
                !connected -> Color(0xFFF87171)
                state.running -> Color(0xFF34D399)
                else -> Cyan
            }
            Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
            Text(
                when {
                    !connected -> tr("بدون إنترنت: الأوامر المحلية فقط", "Offline: local commands only")
                    state.running -> phaseName(state.phase)
                    else -> tr("متصل بالإنترنت", "Online")
                },
                color = Muted,
            )
        }
        Orb(state.phase, state.level, 230.dp)
        Text(
            if (hour < 12) tr("صباح الخير، أنا FLOW", "Good morning, I'm FLOW")
            else tr("مساء الخير، أنا FLOW", "Good evening, I'm FLOW"),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        )
        Text(tr("مساعدك الخاص. قل لي أعمل شنو.", "Your private assistant. Tell me what to do."), color = Muted)
        MicButton(state.running, enabled = state.running || (saved && control)) {
            if (state.running) model.app.session.stop() else start()
        }
        if (state.error.isNotEmpty()) Text(state.error, textAlign = TextAlign.Center)
        if (!saved) FlowCard(tr("مفتاح Gemini", "Gemini key")) {
            OutlinedTextField(
                key, { key = it }, Modifier.fillMaxWidth(), label = { Text("API key") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
            )
            Button(onClick = {
                settings.geminiKey = key
                saved = key.isNotBlank()
                model.testConnection()
            }, enabled = key.isNotBlank()) { Text(tr("حفظ", "Save")) }
        }
        if (status.isNotEmpty()) Text(status, color = Muted)
        if (!control) FlowCard(tr("السماح بالتحكم", "Allow control")) {
            Text(tr("مرة واحدة: فعّل FLOWDIVE من إعدادات الوصول.", "Once: enable FLOWDIVE in accessibility."))
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text(tr("فعّل", "Enable"))
            }
            TextButton(onClick = { open(Screen.PERMISSIONS) }) { Text(tr("ظهر «إعداد مقيّد»؟", "Restricted setting?")) }
        }
    }
}

/** Full-screen conversation with transcript. Stays in the app. */
@Composable
fun VoiceScreen(model: MainViewModel) {
    val state by model.app.session.state.collectAsStateWithLifecycle()
    val history by model.messages.collectAsStateWithLifecycle(emptyList())
    val start = rememberStarter()
    val list = rememberLazyListState()
    // History arrives newest first; show this conversation oldest first.
    val since = rememberSaveable { System.currentTimeMillis() }
    val turns = history.filter { it.time >= since }.asReversed()
    LaunchedEffect(turns.size, state.userText, state.modelText) {
        val count = list.layoutInfo.totalItemsCount
        if (count > 0) list.animateScrollToItem(count - 1)
    }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Orb(state.phase, state.level, 140.dp)
        Text(phaseName(state.phase), color = Cyan, style = MaterialTheme.typography.titleLarge)
        Waveform(state.level, state.phase)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(turns, key = { it.id }) { Bubble(it.role == "user", it.text) }
            if (state.userText.isNotEmpty()) item { Bubble(true, state.userText) }
            if (state.modelText.isNotEmpty()) item { Bubble(false, state.modelText) }
        }
        if (state.error.isNotEmpty()) Text(state.error, textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            OutlinedButton(
                onClick = { model.app.session.interrupt() },
                enabled = state.phase == Phase.SPEAKING,
            ) { Text(tr("قاطع", "Interrupt")) }
            MicButton(state.running, enabled = true) {
                if (state.running) model.app.session.stop() else start()
            }
            OutlinedButton(onClick = { model.app.session.stop() }, enabled = state.running) {
                Text(tr("إنهاء", "End"))
            }
        }
    }
}

@Composable
private fun Bubble(user: Boolean, text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (user) Alignment.CenterStart else Alignment.CenterEnd) {
        FlowCard(if (user) tr("أنت", "You") else "FLOW", Modifier.padding(if (user) 0.dp else 4.dp)) { Text(text) }
    }
}

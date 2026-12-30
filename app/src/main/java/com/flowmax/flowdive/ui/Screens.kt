package com.flowmax.flowdive.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmax.flowdive.automation.FlowAccessibilityService
import com.flowmax.flowdive.capture.CaptureService
import com.flowmax.flowdive.voice.Phase
import com.flowmax.flowdive.voice.VoiceService
import kotlin.math.sin

private fun online(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    return manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
}

private fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

/** Everything needed on one page: key, save, allow control, start. */
@Composable
fun HomeScreen(model: MainViewModel, open: (Screen) -> Unit) {
    val context = LocalContext.current
    val settings = model.app.settings
    var key by remember { mutableStateOf(settings.geminiKey) }
    var more by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val control = remember(refresh) { FlowAccessibilityService.instance != null }
    val state by model.app.session.state.collectAsStateWithLifecycle()
    val status by model.status.collectAsStateWithLifecycle()
    val running = state.phase != Phase.IDLE && state.phase != Phase.ERROR
    var leaveWhenReady by remember { mutableStateOf(false) }
    LaunchedEffect(state.phase) {
        if (leaveWhenReady && state.phase == Phase.LISTENING) {
            leaveWhenReady = false
            (context as? android.app.Activity)?.moveTaskToBack(true)
        }
    }
    fun begin() {
        leaveWhenReady = true
        VoiceService.start(context)
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted(context, Manifest.permission.RECORD_AUDIO)) begin()
    }
    Page {
        FlowCard(tr("١. المفتاح", "1. Key")) {
            OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(),
                label = { Text("Gemini API key") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            Button(onClick = { settings.geminiKey = key; model.testConnection() }) { Text(tr("حفظ", "Save")) }
            if (status.isNotEmpty()) Text(status)
        }
        FlowCard(tr("٢. السماح بالتحكم", "2. Allow control") + if (control) " ✅" else "") {
            if (!control) {
                Text(tr("مرة واحدة: فعّل FLOWDIVE من إعدادات الوصول.", "Once: enable FLOWDIVE in accessibility."))
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                    Text(tr("فعّل", "Enable"))
                }
                TextButton(onClick = { open(Screen.PERMISSIONS) }) {
                    Text(tr("ظهر «إعداد مقيّد»؟", "Restricted setting?"))
                }
            }
        }
        Button(
            onClick = {
                if (running) model.app.session.stop()
                else if (granted(context, Manifest.permission.RECORD_AUDIO)) begin()
                else permissions.launch(
                    if (Build.VERSION.SDK_INT >= 33) {
                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                    } else arrayOf(Manifest.permission.RECORD_AUDIO)
                )
            },
            enabled = running || (control && key.isNotBlank()),
            modifier = Modifier.fillMaxWidth().height(72.dp),
        ) {
            Text(if (running) tr("إيقاف", "Stop") else tr("▶ تشغيل", "▶ Start"), fontSize = 24.sp)
        }
        if (state.phase == Phase.CONNECTING) Text(tr("جاري الاتصال…", "Connecting…"))
        if (state.error.isNotEmpty()) Text(state.error)
        TextButton(onClick = { more = !more }) { Text(tr("المزيد", "More")) }
        if (more) Screen.entries.drop(1).forEach { screen ->
            TextButton(onClick = { open(screen) }) { Text(tr(screen.ar, screen.en)) }
        }
    }
}

@Composable
private fun Waveform(level: Float, speaking: Boolean, active: Boolean) {
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        0f, 6.283f, infiniteRepeatable(tween(1200), RepeatMode.Restart), label = "phase",
    )
    Canvas(Modifier.fillMaxWidth().height(90.dp)) {
        val bars = 32
        val step = size.width / bars
        val strength = when {
            !active -> 0.05f
            speaking -> 0.7f
            else -> 0.1f + level
        }
        for (i in 0 until bars) {
            val h = (size.height * strength * (0.35f + 0.65f * kotlin.math.abs(sin(phase + i * 0.5f))))
                .coerceIn(4f, size.height)
            drawRoundRect(
                if (speaking) Blue else Cyan,
                Offset(i * step, (size.height - h) / 2), Size(step * 0.55f, h), CornerRadius(8f),
            )
        }
    }
}

@Composable
fun VoiceScreen(model: MainViewModel) {
    val context = LocalContext.current
    val state by model.app.session.state.collectAsStateWithLifecycle()
    val running = state.phase != Phase.IDLE && state.phase != Phase.ERROR
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted(context, Manifest.permission.RECORD_AUDIO)) VoiceService.start(context)
    }
    var leaveWhenReady by remember { mutableStateOf(false) }
    LaunchedEffect(state.phase) {
        if (leaveWhenReady && state.phase == Phase.LISTENING) {
            leaveWhenReady = false
            if (FlowAccessibilityService.instance != null) (context as? android.app.Activity)?.moveTaskToBack(true)
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            when (state.phase) {
                Phase.IDLE -> tr("اضغط للتحدث", "Tap to talk")
                Phase.CONNECTING -> tr("جاري الاتصال…", "Connecting…")
                Phase.LISTENING -> tr("أسمعك", "Listening")
                Phase.SPEAKING -> tr("أتحدث", "Speaking")
                Phase.ERROR -> tr("تعذر الاتصال", "Connection failed")
            },
            color = Cyan, fontSize = 22.sp,
        )
        if (FlowAccessibilityService.instance == null) {
            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text(tr(
                    "فعّل خدمة الوصول لتظهر الأيقونة العائمة ويتحكم بالهاتف",
                    "Enable accessibility for the floating button and phone control",
                ))
            }
        }
        Waveform(state.level, state.phase == Phase.SPEAKING, running)
        Button(
            onClick = {
                leaveWhenReady = !running
                if (running) model.app.session.stop()
                else if (granted(context, Manifest.permission.RECORD_AUDIO)) VoiceService.start(context)
                else permissions.launch(
                    if (Build.VERSION.SDK_INT >= 33) {
                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                    } else arrayOf(Manifest.permission.RECORD_AUDIO)
                )
            },
            modifier = Modifier.size(150.dp), shape = CircleShape,
        ) { Text(if (running) "■" else "🎙", fontSize = 44.sp) }
        if (state.phase == Phase.SPEAKING) {
            OutlinedButton(onClick = { model.app.session.interrupt() }) { Text(tr("قاطع الرد", "Interrupt")) }
        }
        if (state.error.isNotEmpty()) Text(state.error)
        if (state.userText.isNotEmpty()) FlowCard(tr("أنت", "You")) { Text(state.userText) }
        if (state.modelText.isNotEmpty()) FlowCard("FLOWDIVE") { Text(state.modelText) }
    }
}

@Composable
fun ScreenShareScreen(model: MainViewModel) {
    val context = LocalContext.current
    val sharing by CaptureService.sharing.collectAsStateWithLifecycle()
    var note by remember { mutableStateOf("") }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.takeIf { result.resultCode == android.app.Activity.RESULT_OK }
            ?.let { CaptureService.start(context, it) }
    }
    val sent = tr("أُرسلت لقطة، اسأل عنها بصوتك", "Frame sent; ask about it by voice")
    val noSession = tr("ابدأ المحادثة الصوتية أولاً", "Start a voice session first")
    Page {
        FlowCard(tr("مشاركة الشاشة", "Screen sharing")) {
            Text(tr("تُرسل لقطة إلى Gemini فقط عند طلبك.", "A frame goes to Gemini only when you ask."))
            Button(onClick = {
                if (sharing) CaptureService.stop(context)
                else consent.launch(
                    context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()
                )
            }) { Text(if (sharing) tr("أوقف المشاركة", "Stop sharing") else tr("ابدأ المشاركة", "Start sharing")) }
            if (sharing) {
                OutlinedButton(onClick = {
                    val frame = CaptureService.latestFrame()
                    note = if (frame != null && model.app.session.sendFrame(frame)) sent else noSession
                }) { Text(tr("أرسل الشاشة الآن", "Send screen now")) }
            }
            if (note.isNotEmpty()) Text(note)
        }
    }
}

@Composable
fun AutomationScreen(model: MainViewModel) {
    var command by remember { mutableStateOf("") }
    val status by model.status.collectAsStateWithLifecycle()
    val frequent by model.commands.collectAsStateWithLifecycle(emptyList())
    Page {
        FlowCard(tr("أوامر دون إنترنت", "Offline commands")) {
            Text(tr(
                "مثال: افتح واتساب، ارجع، انزل تحت، اقرأ الشاشة",
                "e.g. open whatsapp, back, scroll down, read screen",
            ))
            OutlinedTextField(command, { command = it }, Modifier.fillMaxWidth())
            Button(onClick = { model.runLocal(command) }) { Text(tr("نفّذ", "Run")) }
            if (status.isNotEmpty()) Text(status)
        }
        if (frequent.isNotEmpty()) FlowCard(tr("الأكثر استخداماً", "Frequent")) {
            frequent.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { model.runLocal(item.text) }, Modifier.weight(1f)) { Text(item.text) }
                    TextButton(onClick = { model.deleteCommand(item.text) }) { Text(tr("حذف", "Delete")) }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(model: MainViewModel) {
    val messages by model.messages.collectAsStateWithLifecycle(emptyList())
    val status by model.status.collectAsStateWithLifecycle()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) model.export(it)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { export.launch("flowdive-memory.json") }) { Text(tr("تصدير", "Export")) }
        OutlinedButton(onClick = { model.clearHistory() }) { Text(tr("مسح المحادثات", "Clear history")) }
    }
    if (status.isNotEmpty()) Text(status)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(messages, key = { it.id }) { message ->
            FlowCard(if (message.role == "user") tr("أنت", "You") else "FLOWDIVE") {
                Text(message.text)
                TextButton(onClick = { model.deleteMessage(message.id) }) { Text(tr("حذف", "Delete")) }
            }
        }
    }
}

@Composable
fun AiSettingsScreen(model: MainViewModel) {
    val settings = model.app.settings
    var modelName by remember { mutableStateOf(settings.model) }
    var voice by remember { mutableStateOf(settings.voice) }
    var instructions by remember { mutableStateOf(settings.instructions) }
    Page {
        FlowCard(tr("اللغة", "Language")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { model.setLanguage("ar") }) { Text("العربية") }
                OutlinedButton(onClick = { model.setLanguage("en") }) { Text("English") }
            }
        }
        OutlinedTextField(modelName, { modelName = it; settings.model = it }, Modifier.fillMaxWidth(),
            label = { Text(tr("النموذج", "Model")) })
        OutlinedTextField(voice, { voice = it; settings.voice = it }, Modifier.fillMaxWidth(),
            label = { Text(tr("الصوت", "Voice")) })
        OutlinedTextField(instructions, { instructions = it; settings.instructions = it }, Modifier.fillMaxWidth(),
            label = { Text(tr("تعليمات خاصة", "Custom instructions")) }, minLines = 3)
        Text(tr("تُطبق التغييرات في المحادثة القادمة.", "Changes apply to the next session."))
    }
}

@Composable
fun ApiScreen(model: MainViewModel) {
    val settings = model.app.settings
    var key by remember { mutableStateOf(settings.geminiKey) }
    var url by remember { mutableStateOf(settings.backendUrl) }
    var token by remember { mutableStateOf(settings.appToken) }
    var advanced by remember { mutableStateOf(settings.backendUrl.isNotEmpty()) }
    val status by model.status.collectAsStateWithLifecycle()
    Page {
        FlowCard(tr("مفتاح Gemini", "Gemini key")) {
            Text(tr("خذ المفتاح من aistudio.google.com والصقه هنا.", "Get a key at aistudio.google.com and paste it."))
            OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(),
                label = { Text("API key") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
            Text(tr("يُحفظ مشفراً على هاتفك فقط.", "Stored encrypted on this phone only."))
        }
        TextButton(onClick = { advanced = !advanced }) { Text(tr("خيار متقدم: خادم خاص", "Advanced: own server")) }
        if (advanced) {
            Text(tr("اترك المفتاح فارغاً لاستخدام الخادم.", "Leave the key empty to use the server."))
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(),
                label = { Text(tr("رابط الخادم", "Backend URL")) }, singleLine = true)
            OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(),
                label = { Text("APP_TOKEN") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation())
        }
        Button(onClick = {
            settings.geminiKey = key
            settings.backendUrl = url
            settings.appToken = token
            model.testConnection()
        }) { Text(tr("حفظ واختبار", "Save and test")) }
        if (status.isNotEmpty()) Text(status)
    }
}

@Composable
fun PermissionsScreen() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val mic = remember(refresh) { granted(context, Manifest.permission.RECORD_AUDIO) }
    val accessibility = remember(refresh) { FlowAccessibilityService.instance != null }
    Page {
        FlowCard(tr("الميكروفون", "Microphone") + if (mic) " ✅" else " ❌") {
            Button(onClick = { request.launch(Manifest.permission.RECORD_AUDIO) }) { Text(tr("اسمح", "Grant")) }
        }
        if (Build.VERSION.SDK_INT >= 33) FlowCard(tr("الإشعارات", "Notifications")) {
            Button(onClick = { request.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(tr("اسمح", "Grant")) }
        }
        FlowCard(tr("خدمة الوصول", "Accessibility") + if (accessibility) " ✅" else " ❌") {
            Text(tr(
                "إذا ظهر «إعداد مقيّد»: افتح معلومات التطبيق ← ⋮ ← السماح بالإعدادات المقيدة.",
                "If you see 'Restricted setting': App info → ⋮ → Allow restricted settings.",
            ))
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text(tr("إعدادات الوصول", "Accessibility settings"))
            }
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                )
            }) { Text(tr("معلومات التطبيق", "App info")) }
        }
    }
}

@Composable
fun PrivacyScreen(model: MainViewModel, open: (Screen) -> Unit) {
    var save by remember { mutableStateOf(model.app.settings.saveHistory) }
    Page {
        FlowCard(tr("ما الذي يغادر هاتفك", "What leaves your phone")) {
            Text(tr(
                "أثناء المحادثة: صوتك، ونص عناصر الشاشة عند طلب قراءتها، ولقطات الشاشة عند المشاركة، تذهب إلى Google Gemini.",
                "During a session your voice, screen text when read, and shared frames go to Google Gemini.",
            ))
            Text(tr("حقول كلمات السر لا تُقرأ كنص.", "Password fields are never read as text."))
            Text(tr(
                "لقطة الشاشة صورة: أوقف المشاركة قبل عرض معلومات حساسة.",
                "A screen frame is an image: stop sharing before showing sensitive data.",
            ))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(save, { save = it; model.app.settings.saveHistory = it })
            Text(tr("حفظ المحادثات على الهاتف", "Save history on device"))
        }
        OutlinedButton(onClick = { model.clearAll() }) { Text(tr("مسح كل الذاكرة", "Erase all memory")) }
        TextButton(onClick = { open(Screen.HISTORY) }) { Text(tr("عرض الذاكرة", "View memory")) }
    }
}

@Composable
fun AboutScreen() {
    Page {
        FlowCard("FLOWDIVE AI 0.1.0") {
            Text(tr("مساعد صوتي شخصي يتحكم في هاتفك بإذنك.", "A personal voice assistant that acts with your permission."))
        }
    }
}

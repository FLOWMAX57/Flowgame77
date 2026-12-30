package com.flowmax.flowdive.ui

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.provider.Settings
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmax.flowdive.automation.ActivityEntry
import com.flowmax.flowdive.automation.FlowAccessibilityService
import com.flowmax.flowdive.capture.CaptureService
import com.flowmax.flowdive.domain.Action
import java.text.DateFormat
import java.util.Date

@Composable
private fun Entry(entry: ActivityEntry) {
    val mark = when (entry.status) {
        "verified" -> "✅"
        "running" -> "⏳"
        "unverified", "sent" -> "❔"
        else -> "❌"
    }
    Text("$mark ${entry.action}")
    Text(
        "${DateFormat.getTimeInstance().format(Date(entry.time))} · ${entry.detail.take(160)}",
        color = Muted, style = MaterialTheme.typography.bodySmall,
    )
}

/** Sharing status, permissions, the running action and what happened before it. */
@Composable
fun ScreenShareScreen(model: MainViewModel) {
    val context = LocalContext.current
    val sharing by CaptureService.sharing.collectAsStateWithLifecycle()
    val log by model.app.executor.log.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val control = remember(refresh) { FlowAccessibilityService.instance != null }
    var note by remember { mutableStateOf("") }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.takeIf { result.resultCode == Activity.RESULT_OK }?.let { CaptureService.start(context, it) }
    }
    val sent = tr("أُرسلت لقطة، اسأل عنها بصوتك", "Frame sent; ask about it by voice")
    val noSession = tr("ابدأ المحادثة الصوتية أولاً", "Start a voice session first")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowCard(tr("التحكم بالهاتف", "Phone control")) {
            Text(if (control) tr("✅ خدمة الوصول مفعّلة", "✅ Accessibility on") else tr("❌ خدمة الوصول متوقفة", "❌ Accessibility off"))
            if (!control) Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text(tr("فعّل", "Enable"))
            }
        }
        FlowCard(tr("مشاركة الشاشة", "Screen sharing")) {
            Text(if (sharing) tr("🟢 المشاركة تعمل", "🟢 Sharing") else tr("⚪ متوقفة", "⚪ Off"))
            Button(onClick = {
                if (sharing) CaptureService.stop(context)
                else consent.launch(context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
            }) { Text(if (sharing) tr("أوقف المشاركة", "Stop sharing") else tr("ابدأ المشاركة", "Start sharing")) }
            if (sharing) OutlinedButton(onClick = {
                val frame = CaptureService.latestFrame()
                note = if (frame != null && model.app.session.sendFrame(frame)) sent else noSession
            }) { Text(tr("أرسل الشاشة الآن", "Send screen now")) }
            if (note.isNotEmpty()) Text(note)
        }
        FlowCard(tr("الإجراء الحالي", "Current action")) {
            val current = log.firstOrNull()?.takeIf { it.status == "running" }
            if (current != null) Entry(current) else Text(tr("لا يوجد إجراء قيد التنفيذ", "Nothing running"), color = Muted)
        }
        FlowCard(tr("سجل الأتمتة", "Automation history")) {
            val done = log.filter { it.status != "running" }
            if (done.isEmpty()) Text(tr("لم يُنفذ شيء بعد", "Nothing yet"), color = Muted)
            else done.take(20).forEach { Entry(it) }
        }
    }
}

private enum class Quick(val icon: String, val ar: String, val en: String) {
    OPEN("🚀", "فتح تطبيق", "Open app"),
    READ("📖", "قراءة الشاشة", "Read screen"),
    CLICK("👆", "ضغط عنصر", "Click element"),
    SCROLL("↕", "تمرير الشاشة", "Scroll"),
    TYPE("⌨", "كتابة نص", "Type text"),
    BACK("↩", "رجوع", "Go back"),
    SNAP("📸", "لقطة للشاشة", "Snapshot"),
}

/** Manual versions of the assistant's tools. They act on the app behind FLOWDIVE. */
@Composable
fun AutomationScreen(model: MainViewModel) {
    var command by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf<Quick?>(null) }
    var input by remember { mutableStateOf("") }
    val status by model.status.collectAsStateWithLifecycle()
    val snapshot by model.snapshot.collectAsStateWithLifecycle()
    val frequent by model.commands.collectAsStateWithLifecycle(emptyList())
    val activity = LocalContext.current as? Activity
    fun behind(action: Action?) = model.quick(action) { activity?.moveTaskToBack(true) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            tr("الأوامر على الشاشة تعمل على التطبيق الذي خلف FLOWDIVE.", "Screen actions work on the app behind FLOWDIVE."),
            color = Muted,
        )
        Quick.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { quick ->
                    FlowCard(modifier = Modifier.weight(1f).clickable {
                        when (quick) {
                            Quick.OPEN, Quick.CLICK, Quick.TYPE, Quick.SCROLL -> { input = ""; asking = quick }
                            Quick.READ -> behind(Action.ReadScreen)
                            Quick.BACK -> behind(Action.Back)
                            Quick.SNAP -> behind(null)
                        }
                    }) {
                        Text(quick.icon, style = MaterialTheme.typography.headlineMedium)
                        Text(tr(quick.ar, quick.en))
                    }
                }
                if (row.size == 1) Column(Modifier.weight(1f)) {}
            }
        }
        if (status.isNotEmpty()) FlowCard(tr("النتيجة", "Result")) { Text(status.take(2000)) }
        snapshot?.let { jpeg ->
            val image = remember(jpeg) {
                val bytes = Base64.decode(jpeg, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
            if (image != null) FlowCard(tr("آخر لقطة", "Last snapshot")) {
                Image(image, null, Modifier.fillMaxWidth().heightIn(max = 420.dp))
            }
        }
        FlowCard(tr("أوامر دون إنترنت", "Offline commands")) {
            Text(tr("مثال: افتح واتساب، ارجع، انزل تحت", "e.g. open whatsapp, back, scroll down"), color = Muted)
            OutlinedTextField(command, { command = it }, Modifier.fillMaxWidth())
            Button(onClick = { model.runLocal(command) }) { Text(tr("نفّذ", "Run")) }
        }
        if (frequent.isNotEmpty()) FlowCard(tr("الأكثر استخداماً", "Frequent")) {
            frequent.forEach { item ->
                Row {
                    TextButton(onClick = { model.runLocal(item.text) }, Modifier.weight(1f)) { Text(item.text) }
                    TextButton(onClick = { model.deleteCommand(item.text) }) { Text(tr("حذف", "Delete")) }
                }
            }
        }
    }

    asking?.let { quick ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(tr(quick.ar, quick.en)) },
            text = {
                if (quick == Quick.SCROLL) Column {
                    listOf(
                        Action.Direction.DOWN to tr("تحت", "Down"), Action.Direction.UP to tr("فوق", "Up"),
                        Action.Direction.LEFT to tr("يسار", "Left"), Action.Direction.RIGHT to tr("يمين", "Right"),
                    ).forEach { (direction, label) ->
                        TextButton(onClick = { asking = null; behind(Action.Scroll(direction)) }) { Text(label) }
                    }
                } else OutlinedTextField(input, { input = it }, label = {
                    Text(
                        when (quick) {
                            Quick.OPEN -> tr("اسم التطبيق", "App name")
                            Quick.CLICK -> tr("نص العنصر", "Element text")
                            else -> tr("النص", "Text")
                        }
                    )
                })
            },
            confirmButton = {
                if (quick != Quick.SCROLL) TextButton(enabled = input.isNotBlank(), onClick = {
                    asking = null
                    when (quick) {
                        Quick.OPEN -> model.run(Action.OpenApp(input))
                        Quick.CLICK -> behind(Action.Click(input))
                        else -> behind(Action.TypeText(input))
                    }
                }) { Text(tr("نفّذ", "Run")) }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }
}

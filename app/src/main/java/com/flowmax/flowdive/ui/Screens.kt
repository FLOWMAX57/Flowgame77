package com.flowmax.flowdive.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmax.flowdive.automation.FlowAccessibilityService

internal fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
fun SettingsScreen(open: (Screen) -> Unit) {
    Page {
        listOf(Screen.API, Screen.AI, Screen.HISTORY, Screen.PERMISSIONS, Screen.PRIVACY, Screen.ABOUT).forEach { screen ->
            FlowCard(modifier = Modifier.clickable { open(screen) }) { Text(tr(screen.ar, screen.en), fontSize = 17.sp) }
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
        FlowCard("FLOWDIVE AI 0.2.0") {
            Text(tr("مساعد صوتي شخصي يتحكم في هاتفك بإذنك.", "A personal voice assistant that acts with your permission."))
        }
    }
}

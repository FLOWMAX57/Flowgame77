package com.flowmax.flowdive.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

enum class Screen(val ar: String, val en: String) {
    HOME("الرئيسية", "Home"),
    VOICE("المساعد الصوتي", "Live voice"),
    SCREEN("فهم الشاشة", "Screen understanding"),
    AUTOMATION("التحكم بالهاتف", "Phone automation"),
    HISTORY("المحادثات والذاكرة", "History & memory"),
    AI("إعدادات الذكاء", "AI settings"),
    API("إعدادات الخادم", "API configuration"),
    PERMISSIONS("الأذونات", "Permissions"),
    PRIVACY("الخصوصية", "Privacy"),
    ABOUT("حول FLOWDIVE", "About"),
}

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val language by model.language.collectAsStateWithLifecycle()
            val arabic = language == "ar"
            CompositionLocalProvider(
                LocalArabic provides arabic,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                MaterialTheme(colorScheme = FlowColors) { Surface(Modifier.fillMaxSize()) { Root(model) } }
            }
        }
    }
}

@Composable
private fun Root(model: MainViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    BackHandler(screen != Screen.HOME) { screen = Screen.HOME }
    Column(
        Modifier.safeDrawingPadding().imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (screen != Screen.HOME) TextButton(onClick = { screen = Screen.HOME }) { Text(tr("رجوع", "Back")) }
            Text(
                if (screen == Screen.HOME) "FLOWDIVE AI" else tr(screen.ar, screen.en),
                style = MaterialTheme.typography.headlineSmall, color = Cyan,
            )
        }
        Content(screen, model) { screen = it }
    }
}

@Composable
private fun Content(screen: Screen, model: MainViewModel, open: (Screen) -> Unit) {
    when (screen) {
        Screen.HOME -> HomeScreen(model, open)
        Screen.VOICE -> VoiceScreen(model)
        Screen.SCREEN -> ScreenShareScreen(model)
        Screen.AUTOMATION -> AutomationScreen(model)
        Screen.HISTORY -> HistoryScreen(model)
        Screen.AI -> AiSettingsScreen(model)
        Screen.API -> ApiScreen(model)
        Screen.PERMISSIONS -> PermissionsScreen()
        Screen.PRIVACY -> PrivacyScreen(model, open)
        Screen.ABOUT -> AboutScreen()
    }
}

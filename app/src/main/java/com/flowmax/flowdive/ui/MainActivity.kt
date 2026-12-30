package com.flowmax.flowdive.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.flowmax.flowdive.R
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
import androidx.compose.material3.MaterialTheme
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
    VOICE("المحادثة", "Live"),
    SCREEN("الشاشة", "Screen"),
    AUTOMATION("الإجراءات", "Actions"),
    SETTINGS("الإعدادات", "Settings"),
    HISTORY("المحادثات والذاكرة", "History & memory"),
    AI("إعدادات الذكاء", "AI settings"),
    API("إعدادات المفتاح", "API key"),
    PERMISSIONS("الأذونات", "Permissions"),
    PRIVACY("الخصوصية", "Privacy"),
    ABOUT("حول FLOWDIVE", "About"),
}

private val tabs = listOf(
    Screen.HOME to R.drawable.ic_home,
    Screen.VOICE to R.drawable.ic_chat,
    Screen.SCREEN to R.drawable.ic_screen,
    Screen.AUTOMATION to R.drawable.ic_bolt,
    Screen.SETTINGS to R.drawable.ic_settings,
)

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent {
            val language by model.language.collectAsStateWithLifecycle()
            val arabic = language == "ar"
            CompositionLocalProvider(
                LocalArabic provides arabic,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                MaterialTheme(colorScheme = FlowColors, typography = FlowType) { Root(model) }
            }
        }
    }
}

@Composable
private fun Root(model: MainViewModel) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    val isTab = tabs.any { it.first == screen }
    val selected = if (isTab) screen else Screen.SETTINGS
    BackHandler(screen != Screen.HOME) { screen = if (isTab) Screen.HOME else Screen.SETTINGS }
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { (tab, icon) ->
                    NavigationBarItem(
                        selected = selected == tab,
                        onClick = { screen = tab },
                        icon = { Icon(painterResource(icon), null) },
                        label = { Text(tr(tab.ar, tab.en), maxLines = 1) },
                        modifier = Modifier.testTag("tab-${tab.name}"),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF07112A), Navy, Navy)))
                .padding(padding).imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isTab) TextButton(onClick = { screen = Screen.SETTINGS }) { Text(tr("رجوع", "Back")) }
                Text(
                    if (screen == Screen.HOME) "FLOWDIVE AI" else tr(screen.ar, screen.en),
                    style = MaterialTheme.typography.headlineSmall, color = Cyan,
                    modifier = Modifier.testTag("title"),
                )
            }
            Crossfade(screen, label = "screen") { Content(it, model) { next -> screen = next } }
        }
    }
}

@Composable
private fun Content(screen: Screen, model: MainViewModel, open: (Screen) -> Unit) {
    when (screen) {
        Screen.HOME -> HomeScreen(model, open)
        Screen.VOICE -> VoiceScreen(model)
        Screen.SCREEN -> ScreenShareScreen(model)
        Screen.AUTOMATION -> AutomationScreen(model)
        Screen.SETTINGS -> SettingsScreen(open)
        Screen.HISTORY -> HistoryScreen(model)
        Screen.AI -> AiSettingsScreen(model)
        Screen.API -> ApiScreen(model)
        Screen.PERMISSIONS -> PermissionsScreen()
        Screen.PRIVACY -> PrivacyScreen(model, open)
        Screen.ABOUT -> AboutScreen()
    }
}

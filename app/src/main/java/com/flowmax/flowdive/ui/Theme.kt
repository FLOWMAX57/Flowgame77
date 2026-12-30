package com.flowmax.flowdive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Cyan = Color(0xFF22D3EE)
val Blue = Color(0xFF3B82F6)
val Navy = Color(0xFF020409)
val Muted = Color(0xFF8EA3C7)

val FlowColors = darkColorScheme(
    primary = Cyan, secondary = Blue, onPrimary = Navy,
    background = Navy, surface = Navy, surfaceVariant = Color(0xFF0B1428),
    surfaceContainer = Color(0xFF070D1C), secondaryContainer = Color(0xFF10294A),
    onBackground = Color(0xFFEAF2FF), onSurface = Color(0xFFEAF2FF), onSurfaceVariant = Muted,
)

private val base = Typography()
val FlowType = base.copy(
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

val LocalArabic = compositionLocalOf { true }

@Composable
fun tr(ar: String, en: String) = if (LocalArabic.current) ar else en

/** Translucent navy panel with a soft glowing edge. No blur, to stay light on 4 GB phones. */
@Composable
fun FlowCard(title: String = "", modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xE6101D38), Color(0xCC081022))))
            .border(1.dp, Brush.linearGradient(listOf(Cyan.copy(alpha = 0.45f), Blue.copy(alpha = 0.08f))), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium, color = Cyan)
        content()
    }
}

package com.flowmax.flowdive.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Cyan = Color(0xFF22D3EE)
val Blue = Color(0xFF3B82F6)
val Navy = Color(0xFF050B18)

val FlowColors = darkColorScheme(
    primary = Cyan, secondary = Blue, onPrimary = Navy,
    background = Navy, surface = Navy, surfaceVariant = Color(0xFF0E1A33),
    surfaceContainerHighest = Color(0xFF0E1A33),
)

val LocalArabic = compositionLocalOf { true }

@Composable
fun tr(ar: String, en: String) = if (LocalArabic.current) ar else en

@Composable
fun FlowCard(title: String = "", modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium, color = Cyan)
            content()
        }
    }
}

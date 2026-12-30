package com.flowmax.flowdive.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flowmax.flowdive.voice.Phase
import kotlin.math.abs
import kotlin.math.sin

@Composable
private fun clock(millis: Int) = rememberInfiniteTransition(label = "clock").animateFloat(
    0f, 1f, infiniteRepeatable(tween(millis, easing = LinearEasing)), label = "tick",
)

/** The FLOW orb: breathes when idle, swells with the voice, spins while thinking. */
@Composable
fun Orb(phase: Phase, level: Float, diameter: Dp, modifier: Modifier = Modifier) {
    val tick by clock(if (phase == Phase.THINKING || phase == Phase.CONNECTING) 1400 else 4200)
    val voice by animateFloatAsState(if (phase == Phase.LISTENING) level else 0f, tween(120), label = "voice")
    Canvas(modifier.size(diameter)) {
        val wave = sin(tick * 6.2832f)
        val pulse = when (phase) {
            Phase.SPEAKING -> 0.07f * sin(tick * 6.2832f * 6)
            Phase.LISTENING -> 0.12f * voice
            else -> 0.025f * wave
        }
        val core = size.minDimension * (0.30f + pulse)
        val tint = if (phase == Phase.ERROR) Color(0xFFF87171) else Cyan
        drawCircle(
            Brush.radialGradient(listOf(tint.copy(alpha = 0.40f), Blue.copy(alpha = 0.12f), Color.Transparent), center, size.minDimension / 2),
            size.minDimension / 2,
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White, tint, Blue, Color(0xFF0B1B4D)),
                center = center + Offset(-core * 0.3f, -core * 0.35f), radius = core * 1.6f,
            ),
            core,
        )
        repeat(3) { ring ->
            val radius = size.minDimension * (0.37f + ring * 0.045f)
            val direction = if (ring % 2 == 0) 360f else -360f
            rotate(tick * direction + ring * 110f) {
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, tint, Blue, Color.Transparent)),
                    0f, 250f - ring * 50f, false,
                    topLeft = center - Offset(radius, radius), size = Size(radius * 2, radius * 2),
                    style = Stroke((3 - ring).dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
fun Waveform(level: Float, phase: Phase) {
    val tick by clock(1200)
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val bars = 40
        val step = size.width / bars
        val strength = when (phase) {
            Phase.SPEAKING -> 0.8f
            Phase.LISTENING -> 0.1f + level
            Phase.THINKING -> 0.25f
            else -> 0.05f
        }
        for (i in 0 until bars) {
            val height = (size.height * strength * (0.3f + 0.7f * abs(sin(tick * 6.2832f + i * 0.45f))))
                .coerceIn(4f, size.height)
            drawRoundRect(
                if (i % 2 == 0) Cyan else Blue,
                Offset(i * step, (size.height - height) / 2), Size(step * 0.5f, height), CornerRadius(8f),
            )
        }
    }
}

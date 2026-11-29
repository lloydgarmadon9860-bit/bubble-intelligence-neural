package com.bubble.intelligence

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

internal enum class VisualMode(val cs: String, val en: String, val tint: Int) {
    Idle("Připravená", "Ready", 0xff00ffe1.toInt()),
    Listening("Poslouchám", "Listening", 0xff00ffe1.toInt()),
    Thinking("Zpracovávám", "Processing", 0xff72b0ff.toInt()),
    Speaking("Mluvím", "Speaking", 0xff91f6ff.toInt()),
    Vision("Čtu obraz", "Reading image", 0xff6af4c4.toInt()),
    Agent("Spouštím kroky", "Running steps", 0xff6bb9fa.toInt()),
    Success("Hotovo", "Done", 0xff67ffa2.toInt()),
    Error("Chyba", "Error", 0xffff6b8b.toInt())
}

internal enum class EdgeStyle { Fluid, Electric, Particles, Hybrid }

internal enum class GraphicsQuality(val fps: Int, val particles: Int) {
    Eco(30, 16), Balanced(60, 48), Performance(90, 82), Ultra(120, 120)
}

@Composable internal fun NeuralEdge(state: BubbleState, modifier: Modifier = Modifier.fillMaxSize()) {
    val target = if (state.visualMode == VisualMode.Idle) 0f else state.neon / 100f
    val strength by animateFloatAsState(target, label = "Edge strength")
    if (strength < .002f) return
    var angle by remember { mutableStateOf(0f) }
    LaunchedEffect(state.reducedMotion, state.quality) {
        while (!state.reducedMotion) {
            angle = (angle + .09f) % 6.283185f
            delay(33)
        }
    }
    val primary = if (state.light) MaterialTheme.colorScheme.primary else Color(state.visualMode.tint)
    Canvas(modifier) {
        val inset = 3.dp.toPx()
        val border = Size((size.width - 2 * inset).coerceAtLeast(0f), (size.height - 2 * inset).coerceAtLeast(0f))
        val glow = strength * (.7f + state.speechLevel * .3f)
        val phase = if (state.reducedMotion) 0f else angle
        val brush = Brush.linearGradient(
            listOf(primary.copy(alpha = glow * .22f), primary.copy(alpha = glow),
                Color(0xff358bde).copy(alpha = glow * .38f), primary.copy(alpha = glow * .18f)),
            start = Offset(size.width * (.5f + .48f * cos(phase)), 0f),
            end = Offset(size.width * (.5f + .48f * sin(phase)), size.height)
        )
        if (state.edgeStyle != EdgeStyle.Particles) {
            for (width in listOf(7f, 3.5f, 1.25f)) {
                drawRoundRect(brush, Offset(inset, inset), border, CornerRadius(27.dp.toPx()),
                    style = Stroke(width.dp.toPx()), alpha = if (width > 2f) .26f else 1f)
            }
        }
        if (state.edgeStyle == EdgeStyle.Electric || state.edgeStyle == EdgeStyle.Hybrid) {
            for (i in 0..9) {
                val y = size.height * ((i / 10f + phase / 6.283185f) % 1f)
                val side = if (i % 2 == 0) inset else size.width - inset
                drawLine(primary.copy(alpha = glow * .9f), Offset(side, y),
                    Offset(side, y + size.height * .025f), 2.5.dp.toPx())
            }
        }
        if (state.edgeStyle == EdgeStyle.Particles || state.edgeStyle == EdgeStyle.Hybrid) {
            for (i in 0..31) {
                val y = size.height * ((i / 32f + phase / 6.283185f) % 1f)
                val side = inset + (1 + i % 5).dp.toPx()
                drawCircle(primary.copy(alpha = glow * (.36f + .44f * (i % 3) / 2f)), (1 + i % 2).dp.toPx(),
                    Offset(if (i % 2 == 0) side else size.width - side, y))
            }
        }
    }
}

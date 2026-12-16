package com.akira.island.voice

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

internal enum class VoicePalette(val colors: List<Color>) {
    MONO(listOf(Color(0xFF91A0BA), Color(0xFFF5F8FF))),
    RAINBOW(listOf(Color(0xFFFF79AE), Color(0xFFFF9B63), Color(0xFFF9DA75),
        Color(0xFF84EFAD), Color(0xFF66CFFF), Color(0xFFA396FF))),
    WARM(listOf(Color(0xFFEF7991), Color(0xFFF5B06F), Color(0xFFF6E6B0))),
    COOL(listOf(Color(0xFF8AABFC), Color(0xFF7FEBF4), Color(0xFFB1B6FF))),
    NEON(listOf(Color(0xFFD780FF), Color(0xFF79FFD1), Color(0xFFC8FA92), Color(0xFFFF8AE6))),
}

private const val SPARK_CAPACITY = 20

private class VoiceLight {
    var phase = 0f
    var amplitude = 0f
    var elapsed = 0f
    var lastEmission = 0f
    var cursor = 0
    val birth = FloatArray(SPARK_CAPACITY) { -1f }
    val position = FloatArray(SPARK_CAPACITY)
    val direction = FloatArray(SPARK_CAPACITY)
}

@Composable
internal fun VoiceField(
    phase: VoicePhase,
    palette: VoicePalette,
    reduced: Boolean,
    level: () -> Float,
    modifier: Modifier = Modifier,
    miniature: Boolean = false,
) {
    val field = remember { VoiceLight() }
    val latestPhase by rememberUpdatedState(phase)
    val latestLevel by rememberUpdatedState(level)
    val moving = !reduced && !miniature && phase in setOf(VoicePhase.LISTENING, VoicePhase.TRANSCRIBING, VoicePhase.THINKING)
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(moving) {
        if (!moving) {
            field.birth.fill(-1f)
            field.amplitude = 0f
            return@LaunchedEffect
        }
        var previous = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - previous) / 1_000_000_000f).coerceIn(0f, .05f)
                previous = now
                val listening = latestPhase == VoicePhase.LISTENING
                val target = if (listening) latestLevel().coerceIn(0f, 1f) else .13f
                val tau = if (target > field.amplitude) .045f else .155f
                field.amplitude += (target - field.amplitude) * (1f - exp(-dt / tau))
                field.elapsed += dt
                field.phase = (field.phase + dt * if (listening) 3.1f else .85f) % (2f * PI.toFloat())
                if (listening && field.amplitude > .47f && field.elapsed - field.lastEmission > .08f) {
                    val i = field.cursor
                    field.birth[i] = field.elapsed
                    field.position[i] = .5f + sin(field.phase) * .23f
                    field.direction[i] = if (i % 2 == 0) -.035f else .035f
                    field.cursor = (i + 1) % SPARK_CAPACITY
                    field.lastEmission = field.elapsed
                }
                if (!listening) field.birth.fill(-1f)
                frame++
            }
        }
    }
    val colors = remember(palette) {
        List(96) { index ->
            val p = index / 95f * (palette.colors.size - 1)
            val i = p.toInt().coerceAtMost(palette.colors.lastIndex - 1)
            lerp(palette.colors[i], palette.colors[i + 1], p - i)
        }
    }
    val glow = remember(palette) {
        Brush.horizontalGradient(listOf(Color.Transparent) + palette.colors.map { it.copy(alpha = .13f) } + Color.Transparent)
    }

    Canvas(modifier) {
        if (phase == VoicePhase.IDLE || phase == VoicePhase.ERROR || size.width <= 1f) return@Canvas
        val step = if (miniature) 3.dp.toPx() else 3.1.dp.toPx()
        val columns = (size.width / step).toInt().coerceIn(8, 96)
        val xPad = 3.dp.toPx()
        val spacing = (size.width - 2 * xPad).coerceAtLeast(0f) / (columns - 1)
        val yBase = size.height - 2.dp.toPx()
        val energy = if (moving && frame > 0) field.amplitude else if (miniature || reduced) .24f else .08f
        val t = if (moving) field.phase else 0f
        drawOval(glow, topLeft = Offset(0f, yBase - 8.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width, 9.dp.toPx()), alpha = (.45f + energy * .55f))
        for (column in 0 until columns) {
            val x = column.toFloat() / (columns - 1)
            val window = .22f + .78f * sin(x * PI.toFloat())
            val lobe = .52f + .28f * sin(16f * x - t) + .17f * sin(27f * x + t * 2f)
            val height = 1f + window * (.85f + 8f * energy) * lobe
            val tint = colors[(x * colors.lastIndex).toInt()]
            for (row in 0..height.toInt().coerceAtMost(if (miniature) 3 else 8)) {
                val fade = (height - row).coerceIn(.16f, 1f)
                drawCircle(tint, radius = (if (miniature) .66.dp else .85.dp).toPx(),
                    center = Offset(xPad + spacing * column, yBase - row * 2.8.dp.toPx()),
                    alpha = (.66f + energy * .34f) * fade)
            }
        }
        if (moving && phase == VoicePhase.LISTENING) {
            for (i in field.birth.indices) {
                val elapsed = field.elapsed - field.birth[i]
                if (field.birth[i] < 0f || elapsed !in 0f.. .32f) continue
                val life = elapsed / .32f
                val x = (field.position[i] + field.direction[i] * life).coerceIn(0f, 1f)
                val tint = colors[(x * colors.lastIndex).toInt()]
                drawCircle(tint, (.9f - .38f * life).dp.toPx(),
                    Offset(x * size.width, yBase - (9f + life * 16f).dp.toPx()), alpha = (1f - life) * .8f)
            }
        }
    }
}

package com.akira.island.voice

import android.graphics.Canvas as NativeCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.akira.island.data.SettingsRepo
import com.akira.island.ui.LocalReactions
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.sin

internal enum class VoicePalette(val colors: List<Color>) {
    MONO(listOf(Color(0xFFA3B3C7), Color(0xFFF6FAFF), Color(0xFFB6C6DA))),
    RAINBOW(listOf(Color(0xFFFF72B2), Color(0xFFFF995D), Color(0xFFFFE275),
        Color(0xFF77F1A7), Color(0xFF5FC9FF), Color(0xFFB294FF))),
    WARM(listOf(Color(0xFFFF768F), Color(0xFFFFA05A), Color(0xFFFFE9A2))),
    COOL(listOf(Color(0xFF779DFF), Color(0xFF88D6FF), Color(0xFF71F6DD))),
    NEON(listOf(Color(0xFFFF64E3), Color(0xFF9981FF), Color(0xFF54FFE6), Color(0xFFC6FF67))),
}

internal val VoicePhase.hasField: Boolean
    get() = this == VoicePhase.LISTENING || this == VoicePhase.TRANSCRIBING || this == VoicePhase.THINKING

private const val MAX_COLUMNS = 96
private const val ROWS = 9
private const val SPARK_CAPACITY = 10
private const val PI_F = 3.1415927f

/** Coordinates are in grid cells. Only the renderer converts to pixels. */
internal class VoiceWave {
    private var angle = 0f
    private var elapsed = 0f
    private var speed = 2f
    private var nextSpark = 0f
    private var cursor = 0
    var amplitude = 0f
        private set

    class Spark {
        var birth = -1f
        var x = 0f
        var y = 0f
        var drift = 0f
        var reach = 0f
        var lifetime = .3f
    }

    val sparks = Array(SPARK_CAPACITY) { Spark() }

    fun advance(dt: Float, listening: Boolean, level: Float) {
        val step = dt.coerceIn(0f, .05f)
        val target = when {
            !listening -> .115f
            level.isFinite() -> level.coerceIn(0f, 1f)
            else -> 0f
        }
        val tau = if (target > amplitude) .043f else .16f
        amplitude += (target - amplitude) * (1f - exp(-step / tau))
        speed += ((if (listening) 2.5f + amplitude * 2.6f else .82f) - speed) * (1f - exp(-step / .14f))
        angle += step * speed
        elapsed += step
        if (!listening) for (spark in sparks) spark.birth = -1f
    }

    // The low floor is decorative when a recognizer omits RMS. Only energy raises the large lobes.
    fun height(x: Float, energy: Float = amplitude): Float {
        val taper = .16f + .84f * sin(PI_F * x)
        val swell = .52f + .25f * sin(17f * x - angle) + .15f * sin(32f * x + angle * 1.6f) +
            .08f * sin(54f * x - angle * 2.1f)
        return .92f + taper * (1.48f + 7.2f * energy) * swell
    }

    fun emit(heights: FloatArray, count: Int) {
        if (amplitude < .38f || elapsed < nextSpark) return
        // Rotate through local crests so a long loud vowel doesn't become one fixed fountain.
        var best = -1
        var score = 2f
        for (i in 1 until count - 1) {
            val h = heights[i]
            if (h < heights[i - 1] || h <= heights[i + 1]) continue
            val priority = h * (.82f + .18f * sin(i * 3.4f + cursor * 2.3f))
            if (priority > score) {
                score = priority
                best = i
            }
        }
        if (best < 0) return
        val spark = sparks[cursor]
        spark.x = best.toFloat() / (count - 1)
        spark.y = heights[best] - .3f
        spark.birth = elapsed
        spark.reach = 2.2f + amplitude * 2.4f
        spark.drift = (if (cursor % 2 == 0) 1f else -1f) * (1.2f + cursor % 3)
        spark.lifetime = .26f + .038f * (cursor % 4)
        nextSpark = elapsed + .16f - .095f * amplitude
        cursor = (cursor + 1) % sparks.size
    }

    fun progress(spark: Spark) = if (spark.birth < 0f) 1f else (elapsed - spark.birth) / spark.lifetime
}

/**
 * Four drawPoints batches share one horizontal shader. The small radial washes sit under the
 * points, with no bitmap, blur pass, per-dot color objects or API 33 shader requirement.
 */
private class WavePainter(palette: VoicePalette, private val dp: Float, private val miniature: Boolean) {
    private val colors = IntArray(palette.colors.size) { palette.colors[it].toArgb() }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp * if (miniature) 1.24f else 1.62f
    }
    private val blooms = Array(colors.size) { i ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(0f, 0f, 1f, colors[i], colors[i] and 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
    }
    private val heights = FloatArray(MAX_COLUMNS)
    private val points = Array(4) { FloatArray(MAX_COLUMNS * ROWS * 2) }
    private val counts = IntArray(points.size)
    private var lastWidth = 0f

    fun draw(canvas: NativeCanvas, width: Float, height: Float, wave: VoiceWave,
             moving: Boolean, listening: Boolean, accents: Boolean) {
        val inset = 4f * dp
        val span = width - 2f * inset
        if (span <= 0f || height <= 2f * dp) return
        if (lastWidth != width) {
            lastWidth = width
            ink.shader = LinearGradient(inset, 0f, width - inset, 0f, colors, null, Shader.TileMode.CLAMP)
        }
        val columns = (span / (dp * if (miniature) 2.8f else 3.12f)).toInt().coerceIn(2, MAX_COLUMNS)
        val step = span / (columns - 1)
        val base = height - dp * 1.85f
        val pitch = minOf(dp * if (miniature) 2.25f else 2.67f, base / if (miniature) 4f else 9f)
        val energy = when {
            moving -> wave.amplitude
            miniature -> .29f
            listening -> .49f
            else -> .12f
        }
        val washWidth = span / (colors.size - 1)
        val washHeight = pitch * (3.7f + energy * 2.9f)
        val washAlpha = (21f + energy * 32f).toInt()
        for (i in blooms.indices) {
            val glow = blooms[i]
            glow.alpha = washAlpha
            canvas.save()
            canvas.translate(inset + washWidth * i, height)
            canvas.scale(washWidth, washHeight)
            canvas.drawCircle(0f, 0f, 1f, glow)
            canvas.restore()
        }

        counts.fill(0)
        for (column in 0 until columns) {
            val x = column.toFloat() / (columns - 1)
            val h = wave.height(x, energy).coerceAtMost(if (miniature) 3.9f else ROWS.toFloat())
            heights[column] = h
            val cx = inset + step * column
            for (row in 0 until ROWS) {
                val fraction = h - row
                if (fraction <= .03f) break
                // Fade the fractional top cell and gently brighten the crest.
                val light = fraction.coerceAtMost(1f) * (.66f + .19f * energy + .15f * row / h)
                val band = (light * 4f).toInt().coerceIn(0, 3)
                val offset = counts[band]
                points[band][offset] = cx
                points[band][offset + 1] = base - row * pitch
                counts[band] = offset + 2
            }
        }
        for (band in points.indices) {
            if (counts[band] == 0) continue
            ink.alpha = 51 + band * 67
            canvas.drawPoints(points[band], 0, counts[band], ink)
        }
        if (!listening || !moving) return
        wave.emit(heights, columns)
        for (i in wave.sparks.indices) {
            val spark = wave.sparks[i]
            val age = wave.progress(spark)
            if (age >= 1f) continue
            val life = 1f - age
            val x = inset + spark.x * span + pitch * spark.drift * age
            val y = base - pitch * (spark.y + spark.reach * (1f - life * life))
            if (y < dp || x <= dp || x >= width - dp) continue
            ink.alpha = (240f * life).toInt()
            canvas.drawCircle(x, y, dp * (.48f + .55f * life), ink)
            // A brief Sakuga-style four-point glint, reserved for occasional strong crests.
            if (accents && i % 3 == 0 && spark.reach > 3.8f) {
                val r = dp * 2.1f * sin(PI_F * age)
                ink.strokeWidth = .68f * dp
                canvas.drawLine(x - r * .72f, y, x + r * .72f, y, ink)
                canvas.drawLine(x, y - r, x, y + r, ink)
                ink.strokeWidth = dp * 1.62f
            }
        }
    }
}

@Composable
internal fun VoiceField(
    phase: VoicePhase,
    palette: VoicePalette,
    reduced: Boolean,
    level: () -> Float,
    modifier: Modifier = Modifier,
    miniature: Boolean = false,
    preview: Boolean = false,
) {
    if (!phase.hasField && !miniature) return
    val density = LocalDensity.current.density
    val painter = remember(palette, density, miniature) { WavePainter(palette, density, miniature) }
    val moving = !reduced && !miniature && phase.hasField
    val accents = LocalReactions.current
    val wave = remember(moving, preview) {
        VoiceWave().also { field -> if (preview) repeat(5) { field.advance(.05f, true, .94f) } }
    }
    val latestPhase by rememberUpdatedState(phase)
    val latestLevel by rememberUpdatedState(level)
    // Reuse the same small buffer. A new sample invalidates just the Canvas draw pass.
    var frame by remember(wave) { mutableStateOf(wave, neverEqualPolicy()) }
    if (moving) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle, wave) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var previous = withFrameNanos { it }
                while (true) {
                    val fps = SettingsRepo.current.fxRate.fps
                    val interval = if (fps > 0) 1000L / fps else 0L
                    if (interval > 6) delay(interval - 6)
                    withFrameNanos { now ->
                        if (now - previous < (interval - 3) * 1_000_000L) return@withFrameNanos
                        val listening = latestPhase == VoicePhase.LISTENING
                        wave.advance((now - previous) / 1_000_000_000f, listening, if (listening) latestLevel() else 0f)
                        previous = now
                        frame = wave
                    }
                }
            }
        }
    }
    Canvas(modifier) {
        // Observe only during drawing. Keep the same clock through palette and phase changes.
        painter.draw(drawContext.canvas.nativeCanvas, size.width, size.height, frame,
            moving, phase == VoicePhase.LISTENING, accents)
    }
}

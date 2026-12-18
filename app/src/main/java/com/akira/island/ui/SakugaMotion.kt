package com.akira.island.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.akira.island.data.SettingsRepo
import com.akira.island.voice.rememberReducedIslandMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val LocalReactions = staticCompositionLocalOf { true }

@Composable
internal fun ReactionPolicy(content: @Composable () -> Unit) {
    val settings = SettingsRepo.state.collectAsState().value
    val quiet = rememberReducedIslandMotion(settings.reduceEffects)
    CompositionLocalProvider(LocalReactions provides (!quiet && settings.sakugaAccents), content = content)
}

// Geometry stays outside the gesture recognizer. The collector only lives while this control is visible.
@Composable
internal fun Modifier.islandPress(
    source: MutableInteractionSource, reduced: Boolean = false, amount: Float = .075f,
): Modifier {
    if (reduced || !LocalReactions.current) return this
    val squeeze = remember(source) { Animatable(0f) }
    val glint = remember(source) { Animatable(1f) }
    LaunchedEffect(source) {
        var active: PressInteraction.Press? = null
        var shapeJob: Job? = null
        var flashJob: Job? = null
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    active = event
                    shapeJob?.cancel()
                    flashJob?.cancel()
                    flashJob = launch { glint.snapTo(1f) }
                    shapeJob = launch { squeeze.animateTo(1f, tween(85)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val released = event is PressInteraction.Release
                    val press = if (event is PressInteraction.Release) event.press else (event as PressInteraction.Cancel).press
                    if (press !== active) return@collect
                    active = null
                    shapeJob?.cancel()
                    shapeJob = launch {
                        if (released && squeeze.value < .42f) squeeze.animateTo(.42f, tween(34))
                        squeeze.animateTo(0f, spring(if (released) .54f else 1f, 640f))
                    }
                    if (released) {
                        flashJob?.cancel()
                        flashJob = launch {
                            glint.snapTo(0f)
                            glint.animateTo(1f, tween(295, easing = LinearOutSlowInEasing))
                        }
                    }
                }
            }
        }
    }
    return graphicsLayer {
        scaleX = 1f - amount * squeeze.value * .77f
        scaleY = 1f - amount * squeeze.value
    }.drawWithContent {
        drawContent()
        val t = glint.value
        if (t < 1f) {
            val r = size.minDimension * .5f
            for (i in -1..1 step 2) for (j in -1..1 step 2) {
                val pivot = Offset(if (i == 1) size.width - r else r, r)
                val v = Offset(i * .7071f, j * .7071f)
                val start = pivot + v * (r - 3.dp.toPx() + t * 9.dp.toPx())
                drawLine(Color(0xFFA9E4FF), start, start + v * (5.dp.toPx() * (1 - t)),
                    1.5.dp.toPx(), StrokeCap.Round, alpha = .84f * (1 - t))
            }
        }
    }
}

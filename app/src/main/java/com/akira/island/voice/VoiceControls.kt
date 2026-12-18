package com.akira.island.voice

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import com.akira.island.island.IslandType
import com.akira.island.island.Text
import com.akira.island.ui.LocalReactions
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlin.math.cos
import kotlin.math.sin

internal object VoiceInk {
    val Shell = Color(0xFF191C21)
    val Pearl = Color(0xFFF3F6FB)
    val Muted = Color(0xFFBCC3CC)
    val Aqua get() = IslandType.actionAccent ?: Color(0xFF88D6FF)
    val Edge = Brush.verticalGradient(0f to Color(0x4AE8F4FF), .36f to Color(0x0AF1F6FF),
        .77f to Color(0x04D7E7FF), 1f to Color(0x1B9CCDF0))
}

internal fun VoicePalette.label() = when (this) {
    VoicePalette.MONO -> tr("Моно", "Mono")
    VoicePalette.RAINBOW -> tr("Радуга", "Rainbow")
    VoicePalette.WARM -> tr("Тёплая", "Warm")
    VoicePalette.COOL -> tr("Холодная", "Cool")
    VoicePalette.NEON -> tr("Неон", "Neon")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WaveOptions(palette: VoicePalette, onPalette: (VoicePalette) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        VoicePalette.entries.forEach { item ->
            val selected = item == palette
            val colors = remember(item) { Brush.horizontalGradient(item.colors) }
            Column(Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
                .testTag("voice-palette-" + item.name.lowercase())
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) VoiceInk.Aqua.copy(alpha = .12f) else Color.Transparent)
                .selectable(selected, role = Role.RadioButton) { onPalette(item) }
                .padding(horizontal = 7.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(item.label(), color = if (selected) VoiceInk.Aqua else VoiceInk.Muted, fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                Spacer(Modifier.height(4.dp))
                Spacer(Modifier.width(25.dp).height(3.dp).background(colors, CircleShape))
            }
        }
    }
}

@Composable
internal fun VoiceControl(
    icon: ImageVector,
    label: String,
    reduced: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = false,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    // Sakuga's squashy button: compress vertically and spread sideways from the same spring.
    // The touch target is fixed. Only a successful release emits the short directional ticks.
    val motion = !reduced && LocalReactions.current
    val squash by animateFloatAsState(if (motion && pressed) .86f else 1f,
        if (motion) spring(.56f, 670f) else snap(), label = "Voice button")
    val ticks = remember(motion) { Animatable(1f) }
    var origin by remember { mutableFloatStateOf(0f) }
    if (motion) LaunchedEffect(interaction) {
        interaction.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
            when (event) {
                is PressInteraction.Release -> {
                    origin = event.press.pressPosition.x
                    ticks.snapTo(0f)
                    ticks.animateTo(1f, tween(260))
                }
                is PressInteraction.Press, is PressInteraction.Cancel -> ticks.snapTo(1f)
                else -> Unit
            }
        }
    }
    val accent = VoiceInk.Aqua
    val active = enabled && primary
    val face = when {
        active -> accent.copy(alpha = if (pressed) .80f else 1f)
        pressed || selected || focused -> accent.copy(alpha = .20f)
        else -> VoiceInk.Pearl.copy(alpha = if (enabled) .085f else .04f)
    }
    Box(modifier.size(48.dp)
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .drawBehind {
            val p = ticks.value
            if (p >= 1f || !motion) return@drawBehind
            val side = if (origin < center.x) -1f else 1f
            val tail = 17.dp.toPx() + 7.dp.toPx() * p * p
            val head = 18.dp.toPx() + 6.dp.toPx() * (1f - (1f - p) * (1f - p))
            for (i in -1..1) {
                val angle = -1.57f + side * .55f + i * .31f
                val normal = Offset(cos(angle), sin(angle))
                drawLine(accent, center + normal * tail, center + normal * head,
                    1.35.dp.toPx(), StrokeCap.Round, alpha = 1f - p)
            }
        }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(if (active) 36.dp else 33.dp).graphicsLayer {
            scaleY = squash
            scaleX = 1f + (1f - squash) * .42f
        }.background(face, CircleShape)
            .then(if (focused) Modifier.border(1.dp, VoiceInk.Pearl, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            Icon(icon, label, modifier = Modifier.size(if (primary) 20.dp else 18.dp), tint = when {
                !enabled -> VoiceInk.Muted.copy(alpha = .55f)
                active && face.luminance() > .35f -> VoiceInk.Shell
                selected -> accent
                else -> VoiceInk.Pearl
            })
        }
    }
}

/** Observe the initial pass without consuming taps, scrolling or the island's drag gesture. */
internal fun Modifier.voiceSurface(demo: Boolean, reduced: Boolean): Modifier {
    val shape = RoundedCornerShape(20.dp)
    val surface = Modifier.clip(shape).background(if (demo) Color(0xFF1C1C1E) else VoiceInk.Shell.copy(alpha = .82f))
        .border(.8.dp, VoiceInk.Edge, shape)
    if (reduced) return then(surface)
    return composed {
        var x by remember { mutableFloatStateOf(0f) }
        var y by remember { mutableFloatStateOf(0f) }
        var active by remember { mutableStateOf(false) }
        val degrees = if (demo) 4f else .85f
        val pitch by animateFloatAsState(y * degrees, spring(.82f, 640f), label = "Voice pitch")
        val yaw by animateFloatAsState(x * degrees, spring(.82f, 640f), label = "Voice yaw")
        val light by animateFloatAsState(if (active) 1f else 0f, tween(140), label = "Voice light")
        pointerInput(demo) {
            awaitPointerEventScope {
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointer = event.changes.firstOrNull()
                        if (pointer != null && size.width > 0 && size.height > 0 &&
                            event.type != PointerEventType.Exit &&
                            (pointer.pressed || demo && pointer.type == PointerType.Mouse)) {
                            x = (pointer.position.x / size.width * 2f - 1f).coerceIn(-1f, 1f)
                            y = (1f - pointer.position.y / size.height * 2f).coerceIn(-1f, 1f)
                            active = true
                        } else {
                            x = 0f
                            y = 0f
                            active = false
                        }
                    }
                } finally {
                    x = 0f
                    y = 0f
                    active = false
                }
            }
        }.graphicsLayer {
            rotationX = pitch
            rotationY = yaw
            cameraDistance = 18f * density
        }.then(surface).drawWithCache {
            val radius = 94.dp.toPx()
            val pool = Brush.radialGradient(listOf(Color(0x1988D6FF), Color.Transparent), Offset.Zero, radius)
            onDrawBehind {
                if (light > 0f) {
                    translate(center.x * (1f + yaw / degrees), center.y * (1f - pitch / degrees)) {
                        drawCircle(pool, radius, Offset.Zero, alpha = light)
                    }
                }
            }
        }
    }
}

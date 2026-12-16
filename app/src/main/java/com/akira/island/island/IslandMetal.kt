package com.akira.island.island

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private val aluminum = listOf(
    Color(0xFFACB5C7), Color(0xFFFCFDFF), Color(0xFF404756),
    Color(0xFFCBD7EC), Color(0xFF656E81), Color(0xFFE8EEFD), Color(0xFFACB5C7),
)

@Composable
internal fun IslandMetalSend(
    label: String,
    enabled: Boolean,
    reduced: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    staticRim: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    var touch by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Press) touch = it.pressPosition }
    }
    val active = enabled && (pressed || hovered)
    val light by animateFloatAsState(if (active) 1f else 0f, if (reduced) snap() else spring(stiffness = 550f), label = "Metal light")
    val scale by animateFloatAsState(
        if (reduced || !enabled) 1f else if (pressed) .94f else if (hovered) 1.02f else 1f,
        if (reduced) snap() else spring(dampingRatio = .78f, stiffness = 650f), label = "Metal compression",
    )
    val shader = remember(staticRim) {
        if (Build.VERSION.SDK_INT >= 33 && !staticRim) runCatching { ChromeRim() }.getOrNull() else null
    }

    Box(
        modifier.size(48.dp).hoverable(interaction, enabled)
            .then(if (enabled && !reduced) Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointer = event.changes.firstOrNull() ?: continue
                        if (pointer.type == PointerType.Mouse || pointer.pressed) touch = pointer.position
                    }
                }
            } else Modifier)
            .clip(CircleShape).clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale }
                .background(if (enabled) Color(0xFF17191E) else Color(0xFF25272C), CircleShape)
                .drawWithCache {
                    val gradient = Brush.sweepGradient(aluminum, Offset(size.width / 2f, size.height / 2f))
                    val stroke = Stroke(1.3.dp.toPx())
                    val radius = (size.minDimension - stroke.width) / 2f
                    val apiSupportsShader = Build.VERSION.SDK_INT >= 33 && shader != null
                    if (Build.VERSION.SDK_INT >= 33 && apiSupportsShader) shader!!.geometry(size, 1.dp.toPx())
                    onDrawBehind {
                        val intensity = if (enabled) light.coerceIn(0f, 1f) else 0f
                        if (Build.VERSION.SDK_INT >= 33 && shader != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                            val location = if (touch == Offset.Unspecified || reduced) center else touch -
                                Offset(3.dp.toPx(), 3.dp.toPx())
                            shader.light(location, if (reduced) 0f else intensity, if (enabled) 1f else .38f,
                                if (pressed && enabled && !reduced) 1f else 0f)
                            drawRect(shader)
                        } else {
                            drawCircle(gradient, radius = radius, alpha = if (enabled) .84f else .42f, style = stroke)
                        }
                        if (intensity > 0f) drawCircle(
                            Color(0xFFBBD6FF).copy(alpha = intensity * .13f), radius = radius - stroke.width,
                            style = stroke,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Ios.arrowUp, label, Modifier.size(19.dp), tint = Color.White.copy(alpha = if (enabled) 1f else .65f))
        }
    }
}

@RequiresApi(33)
private class ChromeRim : ShaderBrush() {
    private val runtime = RuntimeShader(CHROME)
    override fun createShader(size: Size): Shader = runtime

    fun geometry(size: Size, dp: Float) {
        runtime.setFloatUniform("bounds", size.width, size.height)
        runtime.setFloatUniform("unit", dp)
    }

    fun light(touch: Offset, energy: Float, opacity: Float, press: Float) {
        runtime.setFloatUniform("touch", touch.x, touch.y)
        runtime.setFloatUniform("energy", energy)
        runtime.setFloatUniform("opacity", opacity)
        runtime.setFloatUniform("press", press)
    }
}

private const val CHROME = """
uniform float2 bounds;
uniform float2 touch;
uniform float unit;
uniform float energy;
uniform float opacity;
uniform float press;

half4 main(float2 p) {
    float2 d = p - bounds * 0.5;
    float r = length(d);
    float edge = r - min(bounds.x, bounds.y) * 0.5;
    float rim = (1.0 - smoothstep(-0.8, 0.0, edge / unit)) *
        smoothstep(-2.2, -1.2, edge / unit);
    float2 normal = d / max(r, 0.001);
    float response = (1.0 - smoothstep(0.0, 43.0 * unit, length(touch - p))) * energy;
    float2 toTouch = touch - bounds * 0.5;
    float2 direction = toTouch / max(length(toTouch), 1.0);
    float facing = max(0.0, dot(normal, direction));
    float angle = normal.y * 0.90 + normal.x * 0.32 + response * facing * (0.4 - press * 0.22);
    float bands = 0.17 + 0.70 * pow(abs(cos(angle * 5.6 + 0.8)), 2.5);
    float glow = 0.34 * response * pow(facing, 7.0 + press * 8.0);
    half3 chrome = min(half3(1.0), half3(0.82, 0.88, 0.98) * half(bands + glow + 0.12));
    half a = half(rim * opacity);
    return half4(chrome * a, a);
}
"""

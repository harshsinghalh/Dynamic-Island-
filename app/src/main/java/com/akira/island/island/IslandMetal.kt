package com.akira.island.island

import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.akira.island.data.SettingsRepo
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val steel = listOf(
    Color(0xFF626D80), Color(0xFFE7F2FF), Color(0xFF677990), Color(0xFF343844),
    Color(0xFF8597B1), Color(0xFFFCFDFF), Color(0xFF71839A), Color(0xFF393F4B),
    Color(0xFFF6FAFF), Color(0xFFACDFFF), Color(0xFF525D70), Color(0xFF30343B),
    Color(0xFF626D80),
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
    val focused by interaction.collectIsFocusedAsState()
    val accents by remember { SettingsRepo.state.map { it.sakugaAccents }.distinctUntilChanged() }
        .collectAsState(initial = SettingsRepo.current.sakugaAccents)
    val motion = enabled && !reduced && !staticRim
    val active = enabled && (pressed || hovered)
    var touch by remember(motion) { mutableStateOf(Offset.Zero) }
    // Read the animations only in drawing. Removing these groups cancels any remaining
    // movement immediately if Reduce effects is turned on or a submission disables the action.
    val pressure = if (motion && accents) animateFloatAsState(
        if (pressed) 1f else if (hovered) -.5f else 0f,
        spring(dampingRatio = .73f, stiffness = 740f), label = "Metal pressure",
    ) else null
    val light = if (motion) animateFloatAsState(
        if (active) 1f else 0f, spring(dampingRatio = .92f, stiffness = 860f), label = "Metal light",
    ) else null

    // Only clickable commits a reaction. A cancelled drag merely relaxes the spring.
    // A newer click replaces the one short-lived impulse. No success state is inferred.
    var commit by remember(motion, accents) { mutableIntStateOf(0) }
    var impactOrigin by remember { mutableStateOf(Offset.Zero) }
    val impact = if (motion && accents) remember { Animatable(1f) } else null
    if (impact != null && commit != 0) {
        LaunchedEffect(commit) {
            impact.snapTo(0f)
            impact.animateTo(1f, tween(285, easing = LinearEasing))
        }
    }
    val shader = remember(staticRim, reduced) {
        if (!staticRim && !reduced && LensMaterial.supportsShaders()) LensProgram { ChromeRim() } else null
    }

    // The whole 48dp square is the keyboard, accessibility and pointer target. The smaller
    // drawn face can deform inside it without moving the glyph or modifying the hit region.
    Box(
        modifier.size(48.dp)
            .semantics { contentDescription = label }
            .then(if (motion) Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointer = event.changes.firstOrNull { it.pressed } ?: event.changes.firstOrNull {
                            it.type == PointerType.Mouse || it.type == PointerType.Stylus
                        } ?: continue
                        val p = pointer.position
                        if (p.x.isFinite() && p.y.isFinite()) {
                            touch = Offset(p.x - size.width * .5f, p.y - size.height * .5f)
                        }
                    }
                }
            } else Modifier)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button) {
                if (enabled) {
                    if (impact != null) {
                        impactOrigin = touch
                        commit++
                    }
                    onClick()
                }
            }
            .graphicsLayer()
            .drawWithCache {
                val limit = size.minDimension * .5f
                val radius = limit * .875f
                val width = 1.35.dp.toPx().coerceAtLeast(1.25f).coerceAtMost(radius)
                val stroke = Stroke(width)
                val focus = Stroke(1.25.dp.toPx())
                val face = Brush.verticalGradient(listOf(Color(0xFF242932), Color(0xFF111319), Color(0xFF171B22)))
                val chrome = Brush.sweepGradient(steel)
                val aqua = LensMaterial.aqua
                val halo = Brush.radialGradient(
                    .83f to aqua.copy(alpha = 0f), .88f to aqua.copy(alpha = .19f),
                    1f to aqua.copy(alpha = 0f), radius = limit.coerceAtLeast(1f),
                )
                val wedges = Path()
                if (LensMaterial.supportsShaders() && radius > 0f) {
                    shader?.draw { it.geometry(size, radius, width) }
                }
                onDrawBehind {
                    if (radius <= 0f) return@onDrawBehind
                    val k = impact?.value ?: 1f
                    val pulse = (1f - k) * (1f - k)
                    val force = (pressure?.value ?: 0f).coerceIn(-.55f, 1.05f)
                    val press = maxOf(force, pulse * .72f)
                    val hover = (-force * 2f).coerceIn(0f, 1f)
                    val energy = maxOf(light?.value ?: if (active) 1f else 0f, pulse).coerceIn(0f, 1f)
                    val point = if (motion && energy > 0f) touch else Offset.Zero
                    val sx = 1f + hover * .02f + press * .009f
                    val sy = 1f + hover * .02f - press * .038f

                    if (enabled && focused && limit > focus.width) drawCircle(aqua, limit - focus.width * .5f, style = focus)
                    if (motion && energy > 0f) drawCircle(halo, limit, alpha = energy)
                    scale(sx, sy, center) {
                        if (enabled) drawCircle(face, radius) else drawCircle(Color(0xFF22262E), radius)
                        if (energy > 0f) drawCircle(aqua, radius, alpha = .105f * energy)
                        val ring = radius - width * .5f
                        val shaded = enabled && LensMaterial.supportsShaders() &&
                            drawContext.canvas.nativeCanvas.isHardwareAccelerated && shader?.draw {
                                it.light(Offset(point.x / sx, point.y / sy), energy, press, k)
                                drawCircle(it, ring, style = stroke)
                            } == true
                        if (!shaded) {
                            drawCircle(chrome, ring, alpha = if (enabled) .90f else .36f, style = stroke)
                            if (energy > 0f) drawCircle(aqua, ring, alpha = .54f * energy, style = stroke)
                        }
                    }
                    if (k < 1f) impactTicks(wedges, impactOrigin, k, limit)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Ios.arrowUp, null, Modifier.size(20.dp),
            tint = if (enabled) LensMaterial.pearl else Color(0xFF9EA6B4))
    }
}

/** Sakuga button wedges: a fast leading tip and a late tail that catches up and thins. */
private fun DrawScope.impactTicks(path: Path, point: Offset, phase: Float, limit: Float) {
    val t = (1f - phase * 2f).coerceAtLeast(0f)
    val tail = ((phase - .40f) / .60f).coerceIn(0f, 1f)
    val head = 1f - t * t * t
    val base = tail * tail * tail
    if (head - base < .01f) return
    val angle = if (point.getDistanceSquared() < limit * limit * .035f) -.89f else atan2(point.y, point.x)
    for (i in 0..1) {
        val a = angle + if (i == 0) -.14f else .14f
        val axis = Offset(cos(a), sin(a))
        val span = if (i == 0) .24f else .18f
        val start = center + axis * (limit * (.74f + span * base))
        val end = center + axis * (limit * (.74f + span * head))
        val side = Offset(-axis.y, axis.x) * (limit * .044f * (head - base))
        path.reset()
        path.moveTo(start.x, start.y)
        path.lineTo(end.x + side.x, end.y + side.y)
        path.lineTo(end.x - side.x, end.y - side.y)
        path.close()
        drawPath(path, if (i == 0) LensMaterial.aqua else LensMaterial.pearl)
    }
}

@RequiresApi(33)
private class ChromeRim : ShaderBrush() {
    private val runtime = RuntimeShader(CHROME)
    override fun createShader(size: Size): Shader = runtime
    private var resting = false
    private var lastSize = Size.Zero
    private var lastWidth = 0f

    fun geometry(size: Size, radius: Float, width: Float) {
        if (lastSize == size && lastWidth == width) return
        lastSize = size
        lastWidth = width
        runtime.setFloatUniform("geometry", size.width * .5f, size.height * .5f, radius, width)
    }

    fun light(touch: Offset, energy: Float, press: Float, phase: Float) {
        val idle = energy == 0f && press == 0f && phase == 1f
        if (idle && resting) return
        resting = idle
        runtime.setFloatUniform("contact", touch.x, touch.y, energy, press)
        runtime.setFloatUniform("phase", phase)
    }
}

// Canvas antialiases the outside of this narrow circle stroke. The signed depth inside
// the circle rolls its normal through a bevel, reflecting horizontal strips of sky and ink.
private const val CHROME = """
uniform float4 geometry;
uniform float4 contact;
uniform float phase;

half4 main(float2 p) {
    float2 d = p - geometry.xy;
    float r = length(d);
    float2 outward = d / max(r, 0.001);
    float depth = geometry.z - r;
    float width = geometry.w * (1.0 - 0.17 * contact.w);
    float bevel = clamp(depth / max(width, 0.001), 0.0, 1.0);
    float mask = 1.0 - smoothstep(width - 0.55, width + 0.55, depth);
    float reach = max(geometry.z * 2.3, 1.0);
    float dist = length(contact.xy - d);
    float influence = contact.z * (1.0 - smoothstep(0.0, reach, dist));
    float2 direction = contact.xy / max(length(contact.xy), geometry.z * 0.17);
    float facing = max(0.0, dot(outward, direction));
    float pinch = smoothstep(0.58 + 0.27 * contact.w, 1.0, facing);
    float ripple = 0.0;
    if (phase < 1.0) {
        ripple = 0.12 * (1.0 - phase) * sin(15.0 * phase - dist * 10.0 / reach);
    }
    float2 tangent = float2(-outward.y, outward.x);
    float bend = influence * (0.48 * dot(tangent, direction) + 0.14 * contact.w) + ripple;
    float3 normal = normalize(float3(outward + tangent * bend, 0.42 + 1.20 * bevel));
    float3 ray = reflect(float3(0.0, 0.0, -1.0), normal);
    float y = ray.y * 0.94 + ray.x * 0.34 + ray.z * 0.17 + influence * (0.34 - 0.22 * contact.w);
    float sky = 1.0 - smoothstep(0.02, 0.32, abs(y + 0.82));
    float strip = 1.0 - smoothstep(0.0, 0.14, abs(y + 0.16));
    float floorLight = 1.0 - smoothstep(0.02, 0.36, abs(y - 0.74));
    float3 metal = float3(0.20, 0.23, 0.29) + float3(0.78, 0.80, 0.83) * sky
        + float3(0.53, 0.60, 0.66) * strip + float3(0.45, 0.56, 0.71) * floorLight;
    metal += float3(0.53, 0.84, 1.0) * influence * (0.19 + 0.92 * pinch);
    return half4(min(metal, float3(1.0)) * mask, mask);
}
"""

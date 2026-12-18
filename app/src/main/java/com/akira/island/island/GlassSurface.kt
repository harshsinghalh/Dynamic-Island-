package com.akira.island.island

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader.TileMode
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.akira.island.core.GlassOptics
import com.akira.island.core.GlassTilt
import kotlin.math.sqrt

internal val LocalGlassTilt = staticCompositionLocalOf<GlassTilt?> { null }

/** Keep Android's shadow occluder out of translucent interiors. */
internal fun Modifier.outsideSurfaceShadow(shape: Shape, elevation: Dp): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = when (outline) {
        is Outline.Generic -> outline.path
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    }
    val radius = elevation.toPx().coerceAtLeast(0f)
    val alpha = floatArrayOf(.010f, .018f, .032f, .050f, .072f)
    val strokes = Array(alpha.size) { Stroke(width = radius * 2f * (1f - it / alpha.size.toFloat())) }
    onDrawWithContent {
        if (radius > 0f && size.width > 0f && size.height > 0f) {
            clipPath(path, clipOp = ClipOp.Difference) {
                translate(top = radius * .22f) {
                    for (i in strokes.indices) drawOutline(outline, Color.Black, alpha = alpha[i], style = strokes[i])
                }
            }
        }
        drawContent()
    }
}

/** Standalone surfaces own their clip. The overlay shares one clip across all five layers. */
fun Modifier.frostedSurface(shape: Shape, base: Color, opacity: Float): Modifier {
    val body = LensMaterial.body(base, opacity, overlay = false, fallback = false)
    return clip(shape).glassWash(body, body, frosted = true).frostedEdge(shape, 1f)
}

fun Modifier.glassSurface(
    shape: Shape,
    base: Color,
    opacity: Float,
    tilt: () -> GlassTilt = { GlassTilt.Zero },
    sheen: () -> Float = { -1f },
): Modifier {
    val body = LensMaterial.body(base, opacity, overlay = false, fallback = false)
    return clip(shape).glassWash(body, body, frosted = false)
        .glassEdge(shape, tilt, sheen, reduced = false, contact = null, rim = 1f)
}

/** One pigment pass for both backends. The fallback is ready even before the dialog attaches. */
internal fun Modifier.glassWash(body: Color, safe: Color, frosted: Boolean, transmission: State<Float>? = null) =
    drawWithCache {
        val milk = if (frosted) .052f else 0f
        val ink = body.copy(alpha = 1f)
        val wash = Brush.verticalGradient(
            0f to LensMaterial.wash(ink, .077f + milk),
            .34f to LensMaterial.wash(ink, .044f + milk),
            .82f to LensMaterial.wash(ink, .029f + milk),
            1f to LensMaterial.wash(ink, .050f + milk),
        )
        onDrawBehind {
            if (size.width > 0f && size.height > 0f) {
                val amount = transmission?.value ?: 1f
                drawRect(wash, alpha = safe.alpha + (body.alpha - safe.alpha) * amount)
            }
        }
    }

internal fun Modifier.frostedEdge(shape: Shape, rim: Float): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val brush = Brush.verticalGradient(listOf(LensMaterial.pearl.copy(alpha = .19f), LensMaterial.pearl.copy(alpha = .075f)))
    val stroke = Stroke(width = 1.dp.toPx().coerceAtLeast(1f))
    onDrawBehind { drawOutline(outline, brush, alpha = rim, style = stroke) }
}

internal class LensContact {
    var position by mutableStateOf(Offset.Zero)
    var pressed by mutableStateOf(false)
}

/** Observe, never consume. The existing control or drag recognizer owns the action. */
internal fun Modifier.lensContact(contact: LensContact) = pointerInput(contact) {
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.firstOrNull { it.pressed }
                if (finger != null) contact.position = finger.position
                contact.pressed = finger != null
            }
        }
    } finally {
        contact.pressed = false
    }
}

// The analytic model assumes full bounds and a circular radius in each quadrant.
// Asymmetric notches can legitimately extend past the midline. Follow the exact path there.
private fun Outline.supportsLens(size: Size): Boolean {
    if (this is Outline.Generic || bounds.left != 0f || bounds.top != 0f ||
        bounds.right != size.width || bounds.bottom != size.height) return false
    if (this !is Outline.Rounded) return true
    fun circular(r: androidx.compose.ui.geometry.CornerRadius) =
        r.x == r.y && r.x >= 0f && r.x <= size.minDimension * .5f
    return circular(roundRect.topLeftCornerRadius) && circular(roundRect.topRightCornerRadius) &&
        circular(roundRect.bottomLeftCornerRadius) && circular(roundRect.bottomRightCornerRadius)
}

/** Stroke only the narrow optical zone. No lens shader runs over the broad flat card interior. */
internal fun Modifier.glassEdge(
    shape: Shape,
    tilt: () -> GlassTilt,
    sheen: () -> Float,
    reduced: Boolean,
    contact: LensContact?,
    rim: Float,
): Modifier = composed {
    val lens = remember(reduced) {
        if (!reduced && LensMaterial.supportsShaders()) LensProgram { GlassLensShader() } else null
    }
    val finger = if (contact != null) animateFloatAsState(
        if (contact.pressed) 1f else 0f, if (contact.pressed) snap() else tween(190), label = "Glass contact",
    ) else null
    // A single set of movable native gradients survives shape changes as well as tilt frames.
    val canvas = remember { CanvasRim() }
    drawWithCache {
        val optics = GlassOptics(size.width, size.height, density)
        val outline = shape.createOutline(size, layoutDirection, this)
        val bevel = minOf(optics.lensWidth, 4.25.dp.toPx(), size.minDimension * .20f).coerceAtLeast(1f)
        val lip = minOf(bevel, optics.lip.coerceAtLeast(1.18f))
        val band = Stroke(width = 2f * bevel)
        val edge = Stroke(width = lip)
        val inner = Stroke(width = minOf(optics.innerRim, bevel * 2f))
        val reaches = 54.dp.toPx()
        val analytic = lens != null && outline.supportsLens(size)
        if (analytic && LensMaterial.supportsShaders()) {
            lens?.draw { it.configure(size, outline, bevel, lip) }
        }
        onDrawBehind {
            if (!optics.valid) return@onDrawBehind
            if (!reduced) {
                val direction = tilt()
                optics.update(direction.x, direction.y, sheen())
            }
            val shaded = analytic && LensMaterial.supportsShaders() && drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                lens?.draw {
                    it.update(optics)
                    drawOutline(outline, it, alpha = rim, style = band)
                } == true
            if (!shaded) {
                canvas.rim.linear(optics.rimX, optics.rimY, optics.rimDx, optics.rimDy)
                drawOutline(outline, canvas.rim, alpha = .16f * rim, style = inner)
                drawOutline(outline, canvas.rim, alpha = .83f * rim, style = edge)
                if (optics.sheenStrength > 0f) {
                    canvas.sweep.linear(optics.sheenX, 0f, optics.sheenDx, optics.sheenDy)
                    drawOutline(outline, canvas.sweep, alpha = optics.sheenStrength * rim, style = inner)
                }
            }
            val energy = finger?.value ?: 0f
            if (contact != null && energy > 0f) {
                val p = contact.position
                if (p.x.isFinite() && p.y.isFinite()) {
                    canvas.touch.radial(p.x, p.y, reaches)
                    drawOutline(outline, canvas.touch, alpha = energy * rim, style = inner)
                }
            }
        }
    }
}

/**
 * Edge-normal lighting over the real translucent window. No sampler or clock. A tight
 * pearl lip, a darker shoulder and a weaker blue return share one light direction.
 * The final alpha is coverage of the reflection/shade only, over the existing wash and art.
 */
@RequiresApi(33)
internal class GlassLensShader : ShaderBrush() {
    private val lens = RuntimeShader(SOURCE)
    override fun createShader(size: Size): Shader = lens

    private var lastDx = Float.NaN
    private var lastDy = Float.NaN
    private var lastX = Float.NaN
    private var lastStrength = Float.NaN
    private var lastOutline: Outline? = null
    private var lastBevel = 0f
    private var lastLip = 0f

    fun configure(size: Size, outline: Outline, bevel: Float, lip: Float) {
        // Only full-bounds outlines enter this path, so their bounds include size.
        if (lastOutline == outline && lastBevel == bevel && lastLip == lip) return
        lastOutline = outline
        lastBevel = bevel
        lastLip = lip
        lens.setFloatUniform("bounds", size.width, size.height)
        val r = (outline as? Outline.Rounded)?.roundRect
        lens.setFloatUniform("corners", r?.topLeftCornerRadius?.x ?: 0f, r?.topRightCornerRadius?.x ?: 0f,
            r?.bottomRightCornerRadius?.x ?: 0f, r?.bottomLeftCornerRadius?.x ?: 0f)
        lens.setFloatUniform("profile", bevel, lip)
        lastX = Float.NaN
    }

    fun update(optics: GlassOptics) {
        if (lastDx != optics.rimDx || lastDy != optics.rimDy) {
            lastDx = optics.rimDx
            lastDy = optics.rimDy
            val span = sqrt(lastDx * lastDx + lastDy * lastDy).coerceAtLeast(.001f)
            lens.setFloatUniform("lightAxis", -lastDx / span, -lastDy / span)
        }
        if (lastX != optics.sheenX || lastStrength != optics.sheenStrength) {
            lastX = optics.sheenX
            lastStrength = optics.sheenStrength
            lens.setFloatUniform("sweep", lastX, optics.sheenDx, optics.sheenDy, lastStrength)
        }
    }

    private companion object {
        const val SOURCE = """
            uniform float2 bounds;
            uniform float4 corners;
            uniform float2 profile;
            uniform float2 lightAxis;
            uniform float4 sweep;
            half4 main(float2 xy) {
                float2 p = xy - bounds * 0.5;
                float radius = p.x < 0.0 ? (p.y < 0.0 ? corners.x : corners.w)
                                         : (p.y < 0.0 ? corners.y : corners.z);
                float2 q = abs(p) - bounds * 0.5 + radius;
                float2 arc = max(q, 0.0);
                float len = length(arc);
                float depth = max(0.0, radius - len - min(max(q.x, q.y), 0.0));
                float2 n = len > 0.001 ? arc / max(len, 0.001)
                    : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
                n *= sign(p);
                float wall = 1.0 - smoothstep(0.0, profile.x, depth);
                float lip = 1.0 - smoothstep(0.05, profile.y, depth);
                float side = dot(n, lightAxis);
                float key = max(side, 0.0);
                float fill = max(-side, 0.0);
                float field = clamp(0.5 + dot(p / bounds, lightAxis) * 0.74, 0.0, 1.0);
                float catchLight = key * key * (0.14 + field * field * 0.64);
                float returnLight = fill * fill * (0.065 + (1.0 - field) * 0.26);
                float slope = wall * 0.94;
                float grazing = 1.0 - sqrt(max(0.0, 1.0 - slope * slope));
                float fresnel = grazing * grazing * grazing;
                float caustic = 1.0 - smoothstep(0.0, 0.38, abs(wall - 0.54));
                float2 axis = sweep.yz;
                float t = dot(xy - float2(sweep.x, 0.0), axis) / max(dot(axis, axis), 1.0);
                float streak = (1.0 - smoothstep(0.0, 0.5, abs(t - 0.5))) * sweep.w;
                float reflection = clamp(lip * (0.076 + catchLight + returnLight)
                    + fresnel * (0.075 + catchLight * 0.34)
                    + caustic * returnLight * 0.22 + wall * streak * 0.29, 0.0, 0.82);
                float shade = wall * (1.0 - lip) * (0.13 - 0.06 * fill);
                float3 spec = mix(float3(0.95, 0.977, 1.0), float3(0.57, 0.85, 1.0), fill);
                return half4(spec * reflection, reflection + (1.0 - reflection) * shade);
            }
        """
    }
}

private class CanvasRim {
    val rim = GlassGradient(LinearGradient(0f, 0f, 1f, 0f,
        intArrayOf(0xB3F3F6FB.toInt(), 0x55E6F0FF, 0x13DBE6F5, 0x23C0DCFA, 0x7888D6FF),
        floatArrayOf(0f, .22f, .50f, .78f, 1f), TileMode.CLAMP))
    val sweep = GlassGradient(LinearGradient(0f, 0f, 1f, 0f,
        intArrayOf(0x00F3F6FB, 0x62F3F6FB, 0x00F3F6FB), null, TileMode.CLAMP))
    val touch = GlassGradient(RadialGradient(0f, 0f, 1f,
        LensMaterial.aqua.copy(alpha = .54f).toArgb(), LensMaterial.aqua.copy(alpha = 0f).toArgb(), TileMode.CLAMP))
}

private class GlassGradient(private val shader: Shader) : ShaderBrush() {
    private val transform = Matrix()
    private val values = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    override fun createShader(size: Size): Shader = shader

    fun linear(x: Float, y: Float, dx: Float, dy: Float) {
        if (values[0] == dx && values[3] == dy && values[2] == x && values[5] == y) return
        values[0] = dx
        values[1] = -dy
        values[2] = x
        values[3] = dy
        values[4] = dx
        values[5] = y
        transform.setValues(values)
        shader.setLocalMatrix(transform)
    }

    fun radial(x: Float, y: Float, radius: Float) {
        linear(x, y, radius, 0f)
    }
}

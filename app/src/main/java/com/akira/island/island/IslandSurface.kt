package com.akira.island.island

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.akira.island.core.GlassTilt
import com.akira.island.core.IslandBus
import com.akira.island.core.glassBodyDensity
import com.akira.island.data.IslandMaterial
import com.akira.island.data.IslandSettings
import com.akira.island.data.resolveOutline
import com.akira.island.service.IslandBackdropBlur
import com.akira.island.voice.rememberReducedIslandMotion

/** Shared by the overlay and local previews. All optics are below sharp foreground content. */
fun Modifier.islandSurface(
    s: IslandSettings,
    card: Boolean,
    shape: Shape,
    accent: Color? = null,
    tilt: () -> GlassTilt = { GlassTilt.Zero },
    sheen: () -> Float = { -1f },
    artworkBackdrop: Modifier = Modifier,
    touchHighlight: Modifier = Modifier,
    rotation: Int = 0,
    readableFallback: Boolean = false,
): Modifier {
    val outline = s.resolveOutline(card)
    val base = Color(if (card && s.expandedColorEnabled) s.expandedColor else s.color)
    val fill = base.copy(alpha = base.alpha * s.islandOpacity.coerceIn(20, 100) / 100f)
    val balance = if (outline.fromActivity && accent != null && s.glowBalance) glowBalance(accent, compact = !card) else 1f
    val color = (if (outline.fromActivity) accent ?: Color(outline.color) else Color(outline.color)).let {
        it.copy(alpha = it.alpha * outline.opacity / 100f * balance)
    }
    val edgeShift = when (rotation) {
        -90 -> 3
        90 -> 1
        else -> 0
    }
    fun widthAt(edge: Int) = outline.edges[(edge + edgeShift) % 4].dp
    val opacity = s.glassOpacity / 100f
    val shadow = if ((s.shadow || s.usesBackdropBlur) && !s.reduceEffects) {
        val elevation = if (s.usesBackdropBlur) 6.dp else 10.dp
        val alpha = if (s.usesBackdropBlur) base.alpha * glassBodyDensity(opacity) else fill.alpha
        if (alpha < 1f) Modifier.outsideSurfaceShadow(shape, elevation)
        else Modifier.shadow(elevation, shape, clip = false)
    } else Modifier
    val artwork = artworkBackdrop
        .then(if (s.bottomGradient > 0) Modifier.background(screenVerticalGradient(rotation,
            0f to Color.Transparent, 1f to Color.Black.copy(alpha = s.bottomGradient.coerceIn(0, 80) / 100f))) else Modifier)
        .then(touchHighlight)

    val material = if (s.material == IslandMaterial.PLAIN) {
        Modifier.background(fill).then(artwork)
    } else Modifier.composed {
        val view = LocalView.current
        val preview = LocalIslandPreview.current
        val overlay = !preview && view.rootView.context is AccessibilityService
        val main = shape is AnimatedIslandShape
        val frame = if (overlay) remember(view, main) { LensFrame(view, main) } else null
        val frosted = s.material == IslandMaterial.FROSTED
        val reduced = when {
            frosted || s.reduceEffects -> true
            overlay -> {
                val visible by IslandBus.overlayVisible.collectAsState()
                val screenOn by IslandBus.screenOn.collectAsState()
                val locked by IslandBus.locked.collectAsState()
                // IslandOverlay has already merged the platform's motion policy into s.
                !visible || !screenOn || locked
            }
            else -> preview && rememberReducedIslandMotion(false)
        }
        // The media player already owns the finger light. Never create a second gesture target
        // on a passive bubble, and never install input on an appearance preview.
        val contact = if (overlay && main && !reduced && s.sakugaAccents && touchHighlight === Modifier) {
            remember { LensContact() }
        } else null
        val fallback = readableFallback || (overlay && (s.reduceEffects || s.glassBlurStrength <= 0))
        val body = LensMaterial.body(base, opacity, overlay || preview, fallback && !overlay)
        val safe = if (frame == null) body else LensMaterial.body(base, opacity, true, true)
        // Restore the veil immediately on loss. Ease it away only after this particular
        // sub-window has aligned. No alpha change is applied to the foreground layer.
        val transmission = if (frame != null && body != safe) {
            val ready = !fallback && frame.hasBlur
            animateFloatAsState(
                if (ready) 1f else 0f, if (ready && !reduced) tween(140) else snap(),
                label = "Backdrop transmission",
            )
        } else null
        val rim = if (outline.visible && color.alpha > 0f) .36f else 1f

        this.then(if (frame == null) Modifier else Modifier.onGloballyPositioned(frame::position))
            .then(if (contact != null) Modifier.lensContact(contact) else Modifier)
            .glassWash(body, safe, frosted, transmission)
            .then(artwork)
            .then(if (main && !preview) Modifier.cameraAnchor(s, card, base, frame) else Modifier)
            .then(if (frosted) Modifier.frostedEdge(shape, rim)
                else Modifier.glassEdge(shape, tilt, sheen, reduced, contact, rim))
    }

    return this.then(shadow)
        .clip(shape)
        .then(material)
        .then(if (outline.visible) Modifier.islandEdgeOutline(shape, color, widthAt(0), widthAt(1), widthAt(2), widthAt(3)) else Modifier)
}

/** Both the cutout and the native blur are in window coordinates, even on a rotated island. */
private class LensFrame(private val view: View, private val main: Boolean) {
    private var center by mutableStateOf(Offset.Unspecified)
    val hasBlur by derivedStateOf {
        val p = center
        p != Offset.Unspecified && IslandBackdropBlur.covers(view, p.x, p.y)
    }
    var cutout by mutableStateOf<Rect?>(null)
        private set

    fun position(c: LayoutCoordinates) {
        if (!c.isAttached) return
        center = c.localToWindow(Offset(c.size.width * .5f, c.size.height * .5f))
        if (!main || Build.VERSION.SDK_INT < 28) return
        val bounds = view.rootWindowInsets?.displayCutout?.boundingRects
        cutout = bounds?.firstNotNullOfOrNull { rect ->
            if (rect.isEmpty) return@firstNotNullOfOrNull null
            // The outer transform only uses axis scaling and quarter turns.
            val a = c.windowToLocal(Offset(rect.left.toFloat(), rect.top.toFloat()))
            val b = c.windowToLocal(Offset(rect.right.toFloat(), rect.bottom.toFloat()))
            Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
                .takeIf { it.width > 0f && it.height > 0f && it.left < c.size.width &&
                    it.top < c.size.height && it.right > 0f && it.bottom > 0f }
        }
    }
}

/**
 * One feathered pool of black at the glass's camera end. Use the calibrated compact slot
 * when the service receives no cutout insets. Its depth stays fixed as the card grows.
 */
private fun Modifier.cameraAnchor(s: IslandSettings, card: Boolean, base: Color, frame: LensFrame?) =
    drawWithCache {
        val centerY = s.heightDp.dp.toPx() * .5f
        val halfGap = compactGap(s).toPx() * .5f
        val depth = (cameraInset(s).toPx() - if (s.notch) 0f else centerY).coerceAtLeast(1f)
        val feather = 24.dp.toPx()
        val dark = base.luminance() < .18f
        val ink = LensMaterial.anchor
        val pool = Brush.radialGradient(
            0f to ink, .40f to ink, .56f to ink.copy(alpha = .84f),
            .78f to ink.copy(alpha = .26f), 1f to ink.copy(alpha = 0f),
            center = Offset.Zero, radius = feather,
        )
        onDrawBehind {
            val hole = frame?.cutout
            if (hole == null && (!dark || card && s.expandBelowStatusBar)) return@onDrawBehind
            val focus = hole?.center ?: Offset(size.width * .5f, if (s.notch) 0f else centerY)
            if (!focus.x.isFinite() || !focus.y.isFinite()) return@onDrawBehind
            val rx = maxOf(halfGap, (hole?.width ?: 0f) * .71f) * 2.5f
            val ry = maxOf(depth, (hole?.height ?: 0f) * .71f) * 2.5f
            translate(focus.x, focus.y) {
                scale(rx / feather, ry / feather, Offset.Zero) {
                    drawCircle(pool, radius = feather, center = Offset.Zero)
                }
            }
        }
    }

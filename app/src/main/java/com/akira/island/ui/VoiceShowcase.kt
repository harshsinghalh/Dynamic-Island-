package com.akira.island.ui

import android.content.Intent
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import com.akira.island.data.SettingsRepo
import com.akira.island.island.rememberHaptic
import com.akira.island.voice.*
import kotlin.math.sin

/** A static light study. The artwork and the sample share one measured coordinate space. */
internal fun Modifier.silk() = drawWithCache {
    val w = size.width
    val h = size.height
    val sky = Brush.linearGradient(listOf(Color(0xFF061627), Color(0xFF10456B), Color(0xFF071628)))
    val mist = Brush.radialGradient(listOf(Color(0xA068A1DE), Color.Transparent),
        Offset(w * .78f, h * .1f), w * .54f)
    val ribbons = List(3) { band ->
        val a = band * .29f
        val arc = Path().apply {
            moveTo(-w * .1f, h * (.32f + a))
            cubicTo(w * .22f, h * (1.38f - a), w * .71f, h * (-.64f + a), w * 1.1f, h * (.08f + a))
            lineTo(w * 1.1f, h * 1.3f)
            lineTo(-w * .1f, h * 1.3f)
            close()
        }
        val tones = when (band) {
            0 -> listOf(0xFF097895, 0xFF72E8F7, 0xFF507CC9, 0xFF074487)
            1 -> listOf(0xFF0E346B, 0xFF1698AC, 0xFF39C7E1, 0xFF284DA9)
            else -> listOf(0xFF091735, 0xFF183A6A, 0xFF104684, 0xFF88A2ED)
        }.map { Color(it) }
        Triple(arc, Brush.linearGradient(tones, Offset(w * .1f, h * .05f), Offset(w * .92f, h)),
            Brush.horizontalGradient(listOf(Color.Transparent, Color(0xBEC1FAFF), Color(0x449AD8FF), Color(0xAA7FE6FF))))
    }
    val filaments = List(28) { i ->
        val t = i / 27f
        Path().apply {
            moveTo(-w * .1f, h * (.29f + .75f * t))
            cubicTo(w * .27f, h * (1.52f - .29f * t), w * .71f, h * (-.68f + .64f * t), w * 1.1f, h * (.06f + .6f * t))
        }
    }
    val vignette = Brush.verticalGradient(listOf(Color(0x32010611),Color.Transparent, Color(0x84020D22)))
    val hairline = Stroke(.55.dp.toPx())
    onDrawBehind {
        drawRect(sky)
        drawRect(mist)
        ribbons.forEach { (path, face, edge) ->
            drawPath(path, face)
            drawPath(path, edge, style = hairline)
        }
        filaments.forEachIndexed { i, p ->
            drawPath(p, Color.White, .035f + .11f * (1f - i / 27f), hairline)
        }
        drawRect(vignette)
    }
}

/** The input is this composable's own artwork. Text and controls are separate siblings. */
@RequiresApi(33)
private fun refract(lens: Size, scene: Size, radius: Float, depth: Float): androidx.compose.ui.graphics.RenderEffect? =
    runCatching {
        val shader = RuntimeShader("""
            uniform shader scene;
            uniform float2 origin;
            uniform float2 extent;
            uniform float corner;
            uniform float depth;
            half4 main(float2 xy) {
                float2 p = xy - origin;
                float2 a = abs(p) - extent + corner;
                float2 q = max(a, float2(0.0));
                float d = length(q) + min(max(a.x, a.y), 0.0) - corner;
                if (d >= 0.0) return scene.eval(xy);
                float2 n = sign(p) * q / max(length(q), 0.001);
                float t = clamp(1.0 + d / depth, 0.0, 1.0);
                float bend = (1.0 - sqrt(max(0.0, 1.0 - t*t))) * depth;
                float2 uv = xy - n * bend;
                half4 liquid = scene.eval(uv);
                liquid.r = scene.eval(uv - n * t * 1.25).r;
                liquid.b = scene.eval(uv + n * t * 1.25).b;
                return liquid;
            }
        """.trimIndent())
        shader.setFloatUniform("origin", scene.width * .5f, scene.height * .5f)
        shader.setFloatUniform("extent", lens.width * .5f, lens.height * .5f)
        shader.setFloatUniform("corner", radius)
        shader.setFloatUniform("depth", depth)
        RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
    }.getOrNull()

@Composable
internal fun VoiceShowcase(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val s by SettingsRepo.state.collectAsState()
    val density = LocalDensity.current
    val hw = LocalView.current.isHardwareAccelerated
    val reduced = rememberReducedIslandMotion(s.reduceEffects)
    val level = remember { Animatable(0f) }
    val source = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val palette = VoicePalette.entries.firstOrNull { it.name == s.voicePalette } ?: VoicePalette.RAINBOW
    // A finite preview settles into a static field, including when the setup screen is left idle.
    LaunchedEffect(reduced) {
        level.snapTo(0f)
        if (!reduced) level.animateTo(1f, tween(3600, easing = androidx.compose.animation.core.LinearEasing))
    }
    val finished by remember { derivedStateOf { level.value >= 1f } }
    val shell = RoundedCornerShape(28.dp)
    BoxWithConstraints(modifier.fillMaxWidth().height(168.dp).clip(shell)
        .border(.7.dp, Color.White.copy(.15f), shell), contentAlignment = Alignment.Center) {
        val width = (maxWidth - 44.dp).coerceIn(1.dp, 314.dp)
        val height = (94.dp * density.fontScale.coerceIn(1f, 1.32f))
        val radius = 29.dp
        val scene = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val lens = with(density) { Size(width.toPx(), height.toPx()) }
        val effect = remember(scene, lens, hw, reduced, s.liquidGlass) {
            if (!reduced && hw && s.liquidGlass && Build.VERSION.SDK_INT >= 33) with(density) {
                refract(lens, scene, radius.toPx(), 13.dp.toPx())
            } else null
        }
        Box(Modifier.matchParentSize().graphicsLayer { renderEffect = effect }.silk())
        val card = RoundedCornerShape(radius)
        val rim = remember { Brush.linearGradient(listOf(Color(0xBDDEF6FF), Color(0x2A84B2C4),
            Color(0x0DFFFFFF), Color(0x799BDAEC))) }
        Column(Modifier.size(width, height).shadow(10.dp, card)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = {
                haptic()
                context.startActivity(Intent(context, VoiceDemoActivity::class.java))
            })
            .islandPress(source, reduced || !s.sakugaAccents, .035f)
            .clip(card).background(if (s.liquidGlass) Color(0xC50A101B) else Color(0xFF111820))
            .border(1.dp, rim, card).padding(horizontal = 18.dp, vertical = 13.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, null, Modifier.size(22.dp), tint = Color(0xFFBFEAFF))
                Text(tr("Демо голоса", "Voice preview"), Modifier.weight(1f).padding(horizontal = 10.dp),
                    color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ArrowOutward, null, Modifier.size(19.dp), tint = Color(0xFFCCDEE9))
            }
            VoiceField(VoicePhase.LISTENING, palette, reduced || finished,
                { .65f + .24f * sin(level.value * 28f) + .10f * sin(level.value * 91f) },
                Modifier.fillMaxWidth().weight(1f), preview = true)
        }
    }
}

package com.akira.island.ui

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import com.akira.island.service.glassBlurRadiusDp

/** Local sample only: the effect touches the background, never the foreground text. */
@Composable
internal fun BlurStrengthPreview(strength: Int, enabled: Boolean, edgeRefraction: Boolean = false) {
    val density = LocalDensity.current
    val radius = with(density) { glassBlurRadiusDp(strength).dp.toPx() }
    val corner = with(density) { 10.dp.toPx() }
    val displacement = with(density) { 5.dp.toPx() }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val lens = remember(edgeRefraction) {
        if (edgeRefraction && Build.VERSION.SDK_INT >= 33) runCatching { OwnedPreviewLens() }.getOrNull()
        else null
    }
    val effect = remember(viewport, corner, displacement, radius, enabled, lens) {
        when {
            Build.VERSION.SDK_INT >= 33 && lens != null && viewport != IntSize.Zero ->
                lens.effect(viewport, corner, displacement, if (enabled) radius else 0f)
            Build.VERSION.SDK_INT >= 31 && enabled && radius > 0f -> BlurEffect(radius, radius, TileMode.Clamp)
            else -> null
        }
    }
    Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF242532))
        .testTag("glass-blur-preview"), contentAlignment=Alignment.Center) {
        Canvas(Modifier.matchParentSize().onSizeChanged { viewport = it }.graphicsLayer { renderEffect = effect }) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF6861DB),Color(0xFF2D9AA9),Color(0xFF463C7B))))
            for(i in 0..5) drawCircle(if(i%2==0) Color(0xFFF2C681) else Color(0xFFBDEBE5),
                size.height*.26f, Offset(size.width*(i+.5f)/6f, size.height*(if(i%2==0) .25f else .8f)))
        }
        Text(tr("Чёткий текст", "Sharp text"), color=Color.White, style = MaterialTheme.typography.bodySmall,
            modifier=Modifier.background(Color.Black.copy(alpha=.4f),RoundedCornerShape(5.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}


/** The shader receives only the explicitly drawn layer in this settings sample. */
@RequiresApi(33)
private class OwnedPreviewLens {
    private val shader = RuntimeShader(PREVIEW_LENS)

    fun effect(viewport: IntSize, corner: Float, displacement: Float, blur: Float): androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("extent", viewport.width.toFloat(), viewport.height.toFloat())
        shader.setFloatUniform("corner", corner)
        shader.setFloatUniform("bend", displacement)
        val refraction = AndroidRenderEffect.createRuntimeShaderEffect(shader, "owned")
        val output = if (blur > 0f) AndroidRenderEffect.createChainEffect(refraction,
            AndroidRenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)) else refraction
        return output.asComposeRenderEffect()
    }
}

private const val PREVIEW_LENS = """
uniform shader owned;
uniform float2 extent;
uniform float corner;
uniform float bend;

half4 main(float2 p) {
    float2 halfSize = extent * 0.5;
    float2 relative = p - halfSize;
    float2 q = abs(relative) - max(halfSize - corner, 0.0);
    float distance = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - corner;
    float band = 1.0 - smoothstep(0.0, corner, abs(distance));
    float2 nearest = max(q, 0.0) * sign(relative);
    float2 normal = nearest / max(length(nearest), 0.001);
    float2 sampleAt = clamp(p - normal * bend * band, 0.0, extent - 1.0);
    return owned.eval(sampleAt);
}
"""

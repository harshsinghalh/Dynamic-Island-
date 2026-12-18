package com.akira.island.island

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.akira.island.core.glassBodyDensity

/** Window blur, local shader support and animation are independent capabilities. */
internal object LensMaterial {
    val pearl = Color(0xFFF3F6FB)
    val aqua = Color(0xFF88D6FF)
    val anchor = Color(0xFF050507)

    @ChecksSdkIntAtLeast(api = 33)
    fun supportsShaders(): Boolean = Build.VERSION.SDK_INT >= 33

    // The overlay has no sample of the background. Reserve contrast even over a blurred
    // white page. Keep the full density curve on owned backgrounds and in the editor.
    fun body(base: Color, opacity: Float, overlay: Boolean, fallback: Boolean): Color {
        val requested = base.alpha * glassBodyDensity(opacity)
        val alpha = when {
            fallback -> .90f + .10f * requested
            overlay -> maxOf(requested, .72f + .15f * requested)
            else -> requested
        }
        return base.copy(alpha = alpha.coerceIn(0f, 1f))
    }

    // Tint the pigment, not the transmission. In particular 100% stays opaque.
    fun wash(pigment: Color, amount: Float): Color =
        Color(0xFFD8E9FF).copy(alpha = amount).compositeOver(pigment)
}

/**
 * One program per displayed element. A failed compile, uniform upload or hardware draw
 * permanently selects Canvas for this instance. Software snapshots don't poison it.
 */
internal class LensProgram<T : Any>(create: () -> T) {
    internal var program: T? = try {
        create()
    } catch (_: RuntimeException) {
        null
    } catch (_: LinkageError) {
        null
    }

    inline fun draw(block: (T) -> Unit): Boolean {
        val shader = program ?: return false
        return try {
            block(shader)
            true
        } catch (_: RuntimeException) {
            program = null
            false
        } catch (_: LinkageError) {
            program = null
            false
        }
    }
}

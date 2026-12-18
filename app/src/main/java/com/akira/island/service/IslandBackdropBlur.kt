package com.akira.island.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.akira.island.R
import com.akira.island.core.IslandBus
import com.akira.island.core.glassBodyDensity
import com.akira.island.data.IslandSettings
import java.util.function.Consumer
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private fun WindowManager.blurEnabled(): Boolean = Build.VERSION.SDK_INT >= 31 &&
    runCatching { isCrossWindowBlurEnabled }.getOrDefault(false)

@Composable
internal fun rememberBackdropAvailability(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(WindowManager::class.java) }
    var available by remember(context) { mutableStateOf(manager.blurEnabled()) }
    DisposableEffect(context, manager) {
        var live = true
        val listener = Consumer<Boolean> { if (live) available = it }
        val registered = Build.VERSION.SDK_INT >= 31 && runCatching {
            manager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        }.isSuccess
        if (!registered) available = false
        onDispose {
            live = false
            if (Build.VERSION.SDK_INT >= 31 && registered) runCatching {
                manager.removeCrossWindowBlurEnabledListener(listener)
            }
        }
    }
    return available
}

internal fun backdropAllowed(requested: Boolean, enabled: Boolean, visible: Boolean,
    screenOn: Boolean, locked: Boolean, saving: Boolean, reduced: Boolean, shape: Boolean): Boolean =
    requested && enabled && visible && screenOn && !locked && !saving && !reduced && shape

internal fun backdropTransmits(s: IslandSettings, card: Boolean = true): Boolean {
    val color = if (card && s.expandedColorEnabled) s.expandedColor else s.color
    val alpha = ((color ushr 24) and 255).toFloat() / 255f
    val density = if (s.usesBackdropBlur) glassBodyDensity(s.glassOpacity / 100f)
        else s.islandOpacity.coerceIn(20, 100) / 100f
    return alpha * density < 1f
}

/**
 * Public negative media sub-layer, behind the service's sharp drawing window. Each island
 * owns its own small round rect. No screen capture, foreground blur or full-screen blur flag.
 * All window operations and coverage publication run on the main thread.
 */
@SuppressLint("RtlHardcoded") // Physical window coordinates, independent of locale.
internal class IslandBackdropBlur(private val context: Context, private val parent: View) : AutoCloseable {
    private class Coverage {
        val area = Rect()
        var token: IBinder? = null
    }

    companion object {
        private val rejection = MutableStateFlow(false)
        val windowRejected = rejection.asStateFlow()
        private var rejections = 0

        // Publish only changes of availability, not every pixel of a spring. A second
        // bubble must neither clear a rejection nor borrow the card's native backing.
        private val active = mutableStateListOf<Coverage>()

        fun covers(view: View, x: Float, y: Float): Boolean {
            val token = view.windowToken ?: return false
            for (i in active.indices) {
                val layer = active[i]
                val r = layer.area
                if (layer.token == token && x >= r.left && x < r.right && y >= r.top && y < r.bottom) return true
            }
            return false
        }
    }

    private val manager = context.getSystemService(WindowManager::class.java)
    private val background = GradientDrawable().apply { setColor(Color.argb(1, 5, 5, 7)) }
    private val bounds = Rect()
    private val coverage = Coverage()
    private val screen = IntArray(2)
    private val local = IntArray(2)
    private val actual = IntArray(2)
    private var dialog: Dialog? = null
    private var corner = 0f
    private var radius = 0
    private var appliedRadius = 0
    private var wanted = false
    private var failed = false
    private var rejected = false
    private var closed = false
    private var listening = false
    private var enabledBySystem = manager.blurEnabled()
    private var corrections = 0
    private var positionBiasX = 0
    private var positionBiasY = 0
    private var originX = 0
    private var originY = 0

    private fun publish(aligned: Boolean) {
        val token = if (aligned) parent.windowToken else null
        if (aligned) coverage.area.set(bounds)
        if (coverage.token == token) return
        if (coverage.token != null) active.remove(coverage)
        coverage.token = token
        if (token != null) active.add(coverage)
    }

    private fun reject(value: Boolean) {
        if (rejected == value) return
        rejected = value
        rejections += if (value) 1 else -1
        rejection.value = rejections > 0
    }

    private fun setRadius(window: Window, value: Int) {
        if (Build.VERSION.SDK_INT >= 31 && appliedRadius != value) {
            window.setBackgroundBlurRadius(value)
            appliedRadius = value
        }
    }

    private fun readOrigin() {
        parent.getLocationOnScreen(screen)
        parent.getLocationInWindow(local)
        originX = screen[0] - local[0]
        originY = screen[1] - local[1]
    }

    private val align = ViewTreeObserver.OnPreDrawListener {
        val window = dialog?.window
        if (window == null || closed || !wanted || !showing || Build.VERSION.SDK_INT < 31) {
            true
        } else try {
            verifyFrame(window)
        } catch (_: RuntimeException) {
            // Dismiss outside the traversal. A rejected sub-window must not kill the service.
            publish(false)
            failed = true
            reject(true)
            parent.post { if (failed) disposeWindow() }
            false
        }
    }

    @RequiresApi(31)
    private fun verifyFrame(window: Window): Boolean {
        val decor = window.decorView
        readOrigin()
        decor.getLocationOnScreen(actual)
        val attrs = window.attributes
        val dx = originX + bounds.left - actual[0]
        val dy = originY + bounds.top - actual[1]
        val sized = decor.width == bounds.width() && decor.height == bounds.height()
        if (!sized || dx != 0 || dy != 0) {
            publish(false)
            setRadius(window, 0)
            if (corrections++ < 2) {
                // Some OEMs use the parent content origin, others the screen origin.
                positionBiasX = actual[0] - originX - attrs.x
                positionBiasY = actual[1] - originY - attrs.y
                attrs.x = bounds.left - positionBiasX
                attrs.y = bounds.top - positionBiasY
                attrs.width = bounds.width()
                attrs.height = bounds.height()
                window.attributes = attrs
                decor.postInvalidateOnAnimation()
            } else {
                reject(true)
            }
            return true
        }

        corrections = 0
        reject(false)
        val starting = appliedRadius == 0
        setRadius(window, radius)
        if (starting) {
            // DecorView installs its own pre-draw hook for the background's rounded outline.
            // Give that hook a traversal before submitting the first blurred frame.
            decor.postInvalidateOnAnimation()
            return false
        }
        publish(true)
        return true
    }

    private val listener = Consumer<Boolean> { enabled ->
        if (!closed && enabledBySystem != enabled) {
            enabledBySystem = enabled
            render()
        }
    }
    private val attach = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            failed = false
            reject(false)
            render()
        }

        override fun onViewDetachedFromWindow(v: View) {
            disposeWindow()
            reject(false)
        }
    }

    init {
        parent.addOnAttachStateChangeListener(attach)
        if (Build.VERSION.SDK_INT >= 31) {
            listening = runCatching {
                manager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
            }.isSuccess
            if (!listening) enabledBySystem = false
        }
    }

    val supported: Boolean get() = !closed && !failed && enabledBySystem
    val showing: Boolean get() = dialog?.isShowing == true && dialog?.window?.decorView?.visibility == View.VISIBLE

    fun update(area: Rect, cornerPx: Float, enabled: Boolean, topCornerPx: Float = cornerPx, strengthPercent: Int = 50) {
        if (closed) return
        if (!enabled || area.isEmpty || strengthPercent <= 0 || !cornerPx.isFinite() || !topCornerPx.isFinite()) {
            hide()
            return
        }
        val bottom = cornerPx.coerceAtLeast(0f)
        val top = topCornerPx.coerceAtLeast(0f)
        val rotated = context is AccessibilityService && IslandBus.contentRotation.value != 0
        val width = if (rotated) area.height() else area.width()
        val height = if (rotated) area.width() else area.height()
        val largest = maxOf(bottom, top)
        val strip = backdropHorizontalInset(width, height, bottom, top)
        // A circular corner cannot exceed half the native window height. Inset only by
        // the excess when possible: the smaller arc is then tangent inside the larger one.
        // This avoids losing the whole curved end when rounding changes by just one pixel.
        val inscribe = strip > 0 && largest * 2f <= width
        val trim = if (inscribe) ceil(largest - height * .5f).toInt().coerceAtLeast(0) else strip
        if (2 * trim >= width) {
            hide()
            return
        }
        val x = if (rotated) 0 else trim
        val y = if (rotated) trim else 0
        val nextCorner = if (strip > 0 && !inscribe) 0f else minOf(largest, (width - 2 * trim) * .5f, height * .5f)
        val px = (glassBlurRadiusDp(strengthPercent) * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        val oldX = originX
        val oldY = originY
        if (parent.isAttachedToWindow) readOrigin()
        if (wanted && oldX == originX && oldY == originY && corner == nextCorner && radius == px &&
            bounds.left == area.left + x && bounds.right == area.right - x &&
            bounds.top == area.top + y && bounds.bottom == area.bottom - y) return

        bounds.set(area.left + x, area.top + y, area.right - x, area.bottom - y)
        // A jump (e.g. a rotation or instant expansion) invalidates the old backing.
        // Ordinary overlapping spring frames keep their readiness until verified below.
        if (coverage.token != null && !coverage.area.contains(bounds.centerX(), bounds.centerY())) {
            publish(false)
        }
        corner = nextCorner
        radius = px
        wanted = true
        render()
    }

    @RequiresApi(31)
    private fun createWindow(): Dialog {
        val d = Dialog(context, R.style.IslandBackdrop)
        dialog = d
        val w = checkNotNull(d.window)
        w.setType(WindowManager.LayoutParams.TYPE_APPLICATION_MEDIA)
        w.setBackgroundDrawable(background)
        w.setDecorFitsSystemWindows(false)
        w.decorView.setPadding(0, 0, 0, 0)
        w.decorView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        w.attributes = w.attributes.apply {
            gravity = Gravity.TOP or Gravity.LEFT
            format = PixelFormat.TRANSLUCENT
            title = "DynamicIslandBackdrop"
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        d.setContentView(View(context))
        w.decorView.viewTreeObserver.addOnPreDrawListener(align)
        return d
    }

    private fun render() {
        if (closed || Build.VERSION.SDK_INT < 31) return
        try {
            if (!wanted || !supported || !parent.isAttachedToWindow || parent.windowToken == null) {
                publish(false)
                dialog?.window?.let { setRadius(it, 0) }
                if (showing) dialog?.hide()
                return
            }
            val d = dialog ?: createWindow()
            val w = checkNotNull(d.window)
            if (background.cornerRadius != corner) background.cornerRadius = corner
            corrections = 0
            val attrs = w.attributes
            val targetX = bounds.left - positionBiasX
            val targetY = bounds.top - positionBiasY
            if (attrs.token != parent.windowToken || attrs.width != bounds.width() ||
                attrs.height != bounds.height() || attrs.x != targetX || attrs.y != targetY) {
                attrs.token = parent.windowToken
                attrs.width = bounds.width()
                attrs.height = bounds.height()
                attrs.x = targetX
                attrs.y = targetY
                w.attributes = attrs
            }
            if (!showing) d.show()
            // A strength, radius or parent-origin change alone also requires validation.
            w.decorView.invalidate()
        } catch (_: RuntimeException) {
            failed = true
            reject(true)
            disposeWindow()
        }
    }

    fun hide() {
        if (closed || !wanted) return
        wanted = false
        if (!failed) reject(false)
        render()
    }

    private fun disposeWindow() {
        publish(false)
        val d = dialog
        dialog = null
        appliedRadius = 0
        positionBiasX = 0
        positionBiasY = 0
        val observer = d?.window?.decorView?.viewTreeObserver
        if (observer?.isAlive == true) observer.removeOnPreDrawListener(align)
        runCatching { d?.dismiss() }
    }

    override fun close() {
        if (closed) return
        closed = true
        parent.removeOnAttachStateChangeListener(attach)
        if (Build.VERSION.SDK_INT >= 31 && listening) runCatching {
            manager.removeCrossWindowBlurEnabledListener(listener)
        }
        disposeWindow()
        reject(false)
    }
}

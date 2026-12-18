package com.akira.island.island

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.delay

/** Keyboard and TalkBack use the same commit path as a finger lift. */
@Composable
internal fun Modifier.shelfAdjustment(
    label: String,
    description: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    increment: Float,
    enabled: Boolean,
    commit: (Float) -> Unit,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    fun change(request: Float): Boolean {
        if (!request.isFinite()) return false
        val next = request.coerceIn(range)
        if (next == value) return false
        commit(next)
        return true
    }
    return semantics {
        contentDescription = label
        stateDescription = description
        progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range, steps)
        if (enabled) setProgress { change(it) } else disabled()
    }.onKeyEvent { event ->
        if (!enabled || event.type != KeyEventType.KeyDown) return@onKeyEvent false
        when (event.key) {
            Key.DirectionLeft -> change(value + if (rtl) increment else -increment)
            Key.DirectionRight -> change(value + if (rtl) -increment else increment)
            Key.DirectionUp -> change(value + increment)
            Key.DirectionDown -> change(value - increment)
            Key.MoveHome -> change(range.start)
            Key.MoveEnd -> change(range.endInclusive)
            else -> false
        }
    }.focusable(enabled)
}

private const val TrackInset = 10

/**
 * The overlay also listens for taps and vertical swipes. Claim the down so a tap
 * cannot collapse it, then wait for a direction before changing a device setting.
 * A vertical scroll, second finger or cancelled gesture must never dispatch a seek.
 */
private fun Modifier.shelfDrag(
    enabled: Boolean,
    rtl: Boolean,
    pressed: (Boolean) -> Unit,
    move: (fraction: Float, speed: Float) -> Unit,
    finish: (fraction: Float?, speed: Float) -> Unit,
): Modifier = pointerInput(enabled, rtl) {
    if (!enabled) return@pointerInput
    val inset = TrackInset.dp.toPx()
    val tracker = VelocityTracker()
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        val width = (size.width - inset * 2).coerceAtLeast(1f)
        fun fraction(x: Float): Float {
            val physical = (x - inset) / width
            return if (rtl) 1f - physical else physical
        }
        var dragging = false
        tracker.resetTracking()
        tracker.addPosition(down.uptimeMillis, down.position)
        pressed(true)
        var result: Float? = null
        var speed = 0f
        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                val delta = change.position - down.position
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!dragging && delta.getDistance() > viewConfiguration.touchSlop) {
                    if (abs(delta.y) > abs(delta.x)) break
                    dragging = true
                }
                if (!change.pressed) {
                    change.consume()
                    result = fraction(change.position.x).coerceIn(0f, 1f)
                    if (dragging) speed = (tracker.calculateVelocity().x / width).coerceIn(-7f, 7f)
                    break
                }
                if (dragging) {
                    change.consume()
                    move(fraction(change.position.x), (tracker.calculateVelocity().x / width).coerceIn(-7f, 7f))
                }
            }
        } finally {
            pressed(false)
            finish(result, speed)
        }
    }
}

/**
 * Sakuga slider: the value has no spring. Only the glass trailing edge stretches
 * with measured speed and yields at the end stops. A fast release kicks two ticks.
 * Read the playback clock only in draw. No frame clock is needed at rest.
 */
@Composable
internal fun ShelfSlider(
    label: String,
    description: String,
    value: Float,
    enabled: Boolean,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    increment: Float = .05f,
    color: Color = ShelfAccent,
    liveFraction: (() -> Float)? = null,
    waveTime: State<Long>? = null,
    onPreview: (Float) -> Unit,
    onCancel: () -> Unit,
    onCommit: (Float) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val span = range.endInclusive - range.start
    var pressed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var finger by remember { mutableStateOf<Float?>(null) }
    var motion by remember { mutableFloatStateOf(0f) }
    var release by remember { mutableFloatStateOf(0f) }
    val impulse = remember(reduced) { Animatable(0f) }
    val weight by animateFloatAsState(if (pressed && !reduced) 1f else 0f,
        if (reduced) snap() else spring(.68f, 850f), label = "shelf grip")
    val trail by animateFloatAsState(if (reduced) 0f else motion,
        if (reduced) snap() else spring(.78f, 1150f), label = "shelf trail")
    LaunchedEffect(motion) {
        if (motion != 0f) {
            delay(58)
            motion = 0f
        }
    }
    LaunchedEffect(pressed, reduced) {
        val speed = release
        release = 0f
        if (reduced || pressed) impulse.snapTo(0f)
        else if (abs(speed) > .25f) {
            impulse.animateTo(0f, spring(.53f, 790f), initialVelocity = speed * 10f)
        }
    }
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    val cancel by rememberUpdatedState(onCancel)
    val quiet by rememberUpdatedState(reduced)
    Canvas(modifier.fillMaxWidth().heightIn(min = 48.dp)
        .drawWithContent { clipRect { this@drawWithContent.drawContent() } }
        .onFocusChanged { focused = it.isFocused }
        .shelfAdjustment(label, description, value, range, steps, increment, enabled, onCommit)
        .shelfDrag(enabled, rtl, pressed = { pressed = it }, move = { raw, speed ->
            finger = raw
            if (!quiet) motion = speed
            preview(range.start + raw.coerceIn(0f, 1f) * span)
        }, finish = { result, speed ->
            release = if (result != null && !quiet) speed else 0f
            motion = 0f
            finger = null
            if (result == null) cancel() else commit(range.start + result * span)
        })) {
        val raw = finger ?: liveFraction?.invoke() ?: ((value - range.start) / span)
        val shown = raw.coerceIn(0f, 1f)
        val tint = if (enabled) color else color.copy(alpha = .58f)
        if (focused) drawRoundRect(color, cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(2.dp.toPx()))
        val pad = minOf(TrackInset.dp.toPx(), size.width / 2f)
        val length = size.width - 2f * pad
        if (length <= 0f) return@Canvas
        val axis = if (rtl) -1f else 1f
        val start = Offset(if (rtl) size.width - pad else pad, center.y)
        val thumb = start.copy(x = start.x + length * shown * axis)
        val grip = if (reduced) 0f else weight
        val thickness = (4f + 1.8f * grip).dp.toPx()
        if (waveTime != null) {
            inset(horizontal = pad, vertical = 0f) {
                scale(axis, 1f, center) { drawPlayerWave(shown, tint, pressed, waveTime.value) }
            }
        } else {
            val cap = thickness / 2f
            val railY = center.y - cap
            drawRoundRect(ShelfInk.copy(alpha = .28f), Offset(pad - cap, railY),
                Size(length + thickness, thickness), CornerRadius(cap))
            if (shown > 0f) drawRoundRect(tint,
                Offset(minOf(start.x, thumb.x) - cap, railY),
                Size(length * shown + thickness, thickness), CornerRadius(cap))
            if (steps in 1..29 && pressed && length / (steps + 1) > 6.dp.toPx()) {
                for (i in 1..steps) {
                    val step = i.toFloat() / (steps + 1)
                    drawCircle(if (step <= shown) Color.Black.copy(alpha = .42f) else ShelfInk,
                        .8.dp.toPx(), start.copy(x = start.x + step * length * axis))
                }
            }
        }
        if (!enabled) return@Canvas
        val kick = if (reduced) 0f else impulse.value.coerceIn(-1f, 1f)
        val pull = if (reduced) 0f else ((raw - shown) * axis * 5).coerceIn(-1f, 1f)
        val velocity = if (reduced) 0f else (trail * .18f + kick).coerceIn(-1f, 1f)
        val radius = (6f + grip * 1.8f).dp.toPx()
        val stretch = 1f + .52f * abs(velocity) + .24f * abs(pull)
        val rx = radius * stretch
        val ry = radius / stretch
        val x = (thumb.x - velocity * radius * .34f + pull * 2.dp.toPx()).coerceIn(
            minOf(rx, center.x), maxOf(size.width - rx, center.x))
        val top = Offset(x - rx, thumb.y - ry)
        val oval = Size(2 * rx, 2 * ry)
        drawOval(Color.Black.copy(alpha = .48f), top + Offset(0f, 1.dp.toPx()), oval, style = Stroke(2.dp.toPx()))
        drawOval(ShelfInk, top, oval)
        if (pressed) drawCircle(color, 2.2.dp.toPx(), Offset(x, thumb.y))
        if (abs(kick) > .18f) {
            val behind = -sign(kick)
            val tail = x + behind * (rx + 3.dp.toPx())
            val extent = behind * 10.dp.toPx() * abs(kick)
            val gap = 5.dp.toPx()
            drawLine(tint, Offset(tail, thumb.y - gap), Offset(tail + extent, thumb.y - gap),
                1.5.dp.toPx() * abs(kick), StrokeCap.Round)
            drawLine(tint, Offset(tail, thumb.y + gap), Offset(tail + extent * .64f, thumb.y + gap),
                1.5.dp.toPx() * abs(kick), StrokeCap.Round)
        }
    }
}

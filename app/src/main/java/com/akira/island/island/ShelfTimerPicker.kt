package com.akira.island.island

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.Controls
import com.akira.island.core.tr
import com.akira.island.core.trf
import com.akira.island.data.IslandSettings
import com.akira.island.data.SettingsRepo
import com.akira.island.ui.LocalReactions
import kotlin.math.abs
import kotlin.math.roundToInt

/** The minute ruler is continuous under the finger. Only a settled integer is saved. */
@Composable
internal fun IdleTimerPicker(s: IslandSettings, compact: Boolean = false) {
    val preview = LocalIslandPreview.current
    val accent = ShelfAccent
    val reduced = s.reduceEffects || !s.sakugaAccents || !LocalReactions.current
    val haptic = rememberHaptic()
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    var minutes by remember(s.timerMinutes) { mutableIntStateOf(s.timerMinutes.coerceIn(1, 99)) }
    var drag by remember { mutableStateOf<Float?>(null) }
    fun save(value: Int) {
        if (preview) return
        minutes = value.coerceIn(1, 99)
        SettingsRepo.update { copy(timerMinutes = minutes) }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val value = drag?.roundToInt() ?: minutes
    val mark = animateFloatAsState(drag ?: minutes.toFloat(),
        if (reduced || drag != null) snap() else spring(.76f, 520f), label = "minutes")
    val counter: @Composable (Modifier) -> Unit = { modifier ->
        val text = trf("{0} мин", "{0} min", value)
        Column(modifier.heightIn(min = 48.dp).testTag("idle-timer-minutes")
            .shelfAdjustment(tr("Время таймера", "Timer duration"), text, value.toFloat(),
                1f..99f, 97, 1f, !preview) { save(it.roundToInt()) }
            .pointerInput(rtl, preview, s.timerMinutes) {
                if (preview) return@pointerInput
                val unit = 8.dp.toPx() * if (rtl) -1 else 1
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val start = minutes
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.singleOrNull() ?: break
                            if (change.id != down.id || change.isConsumed) break
                            val delta = change.position - down.position
                            if (!change.pressed) {
                                change.consume()
                                drag?.roundToInt()?.takeIf { it != start }?.let {
                                    save(it)
                                    haptic()
                                }
                                break
                            }
                            if (drag == null) {
                                if (delta.getDistance() <= viewConfiguration.touchSlop) continue
                                if (abs(delta.y) > abs(delta.x)) break
                            }
                            change.consume()
                            drag = (start + delta.x / unit).coerceIn(1f, 99f)
                        }
                    } finally {
                        drag = null
                    }
                }
            }.padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(text, color = ShelfInk, fontSize = 16.sp, lineHeight = 20.sp, style = Digits)
            Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val current = if (reduced) value.toFloat() else mark.value
                val step = 8.dp.toPx() * if (rtl) -1 else 1
                val middle = current.roundToInt()
                for (i in maxOf(1, middle - 4)..minOf(99, middle + 4)) {
                    val x = center.x + (i - current) * step
                    if (x < 1.dp.toPx() || x > size.width - 1.dp.toPx()) continue
                    val len = if (i % 5 == 0) 4.dp.toPx() else 2.dp.toPx()
                    drawLine(ShelfSecondary.copy(alpha = .55f), Offset(x, center.y), Offset(x, center.y + len),
                        1.dp.toPx(), StrokeCap.Round)
                }
                drawLine(accent, center.copy(y = 2.dp.toPx()), center.copy(y = size.height - 1.dp.toPx()),
                    2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
    @Composable fun step(delta: Int) {
        val icon = if (delta < 0) Ios.remove else Ios.add
        val label = if (delta < 0) tr("Убавить минуту", "Subtract one minute") else tr("Добавить минуту", "Add one minute")
        if (minutes + delta in 1..99) {
            RoundButton(icon, size = 48.dp, bg = Color.Transparent, fg = ShelfInk, iconScale = .42f,
                label = label, reduced = reduced) { save(minutes + delta) }
        } else Box(Modifier.size(48.dp).semantics { disabled() }, contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = ShelfSecondary.copy(alpha = .4f), modifier = Modifier.size(20.dp))
        }
    }
    val start: @Composable (Modifier) -> Unit = { modifier ->
        PillButton(Ios.play, tr("Таймер", "Timer"), modifier.heightIn(min = 48.dp),
            bg = accent, fg = if (accent.luminance() > .18f) Color(0xFF0D151B) else ShelfInk, compact = compact) {
            if (!preview) {
                Controls.startTimer(minutes)
                Controls.expand("timer")
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = if (compact) 6.dp else 9.dp
        val stepperWidth = 96.dp + 70.dp * scale
        val below = maxWidth < stepperWidth + 106.dp * scale + gap
        val narrow = maxWidth < stepperWidth
        val stepper: @Composable (Modifier) -> Unit = { modifier ->
            if (narrow) Column(modifier) {
                counter(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().background(ShelfInk.copy(alpha = .075f), CircleShape),
                    horizontalArrangement = Arrangement.SpaceAround) {
                    step(-1)
                    step(1)
                }
            } else Row(modifier.background(ShelfInk.copy(alpha = .075f), CircleShape),
                verticalAlignment = Alignment.CenterVertically) {
                step(-1)
                counter(Modifier.weight(1f))
                step(1)
            }
        }
        if (below) Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            stepper(Modifier.fillMaxWidth())
            start(Modifier.fillMaxWidth())
        } else Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            stepper(Modifier.weight(1f))
            start(Modifier.width(106.dp * scale))
        }
    }
}

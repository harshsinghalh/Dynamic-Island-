package com.akira.island.island

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch

// Keep the neutrals inside IslandTextTheme's tintable range.
internal val ShelfInk = Color(0xFFF3F6FB)
internal val ShelfSecondary = Color(0xFFBCC3CC)
internal val ShelfAccent: Color get() = IslandType.actionAccent ?: Color(0xFF88D6FF)

internal enum class IdlePanel { BRIEF, CONTROLS, VOICE }

@Composable
internal fun IdlePanelTabs(
    panel: IdlePanel,
    canControl: Boolean,
    canSpeak: Boolean,
    reduced: Boolean,
    select: (IdlePanel) -> Unit,
) {
    val tabs = buildList {
        add(IdlePanel.BRIEF to tr("Сводка", "Brief"))
        if (canControl) add(IdlePanel.CONTROLS to tr("Управление", "Controls"))
        if (canSpeak) add(IdlePanel.VOICE to tr("Голос", "Voice"))
    }
    if (tabs.size < 2) return
    val index = tabs.indexOfFirst { it.first == panel }.coerceAtLeast(0)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val accent = ShelfAccent
    val haptic = rememberHaptic()
    val travel = remember(tabs, reduced) { Animatable(index.toFloat(), visibilityThreshold = .001f) }
    val hit = remember(tabs, reduced) { Animatable(0f) }
    // Sakuga tabs: one moving face. Carry signed velocity through a reversal, leave
    // the trailing edge behind, then kick the rim as the leading edge lands.
    val carriedSpeed = remember(tabs, reduced) { mutableFloatStateOf(0f) }
    LaunchedEffect(travel, index) {
        if (reduced) {
            travel.snapTo(index.toFloat())
            return@LaunchedEffect
        }
        hit.snapTo(0f)
        if (travel.value == index.toFloat() && carriedSpeed.floatValue == 0f) return@LaunchedEffect
        var landed = false
        travel.animateTo(index.toFloat(), spring(.76f, 510f), initialVelocity = carriedSpeed.floatValue) {
            carriedSpeed.floatValue = this.velocity
            if (!landed && abs(value - index) < .044f) {
                landed = true
                launch { hit.animateTo(0f, spring(.58f, 880f), initialVelocity = 53f) }
            }
        }
        carriedSpeed.floatValue = 0f
    }

    val style = LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium.island)
    val measurer = rememberTextMeasurer()
    val widest = remember(tabs, measurer, style) {
        tabs.maxOf { measurer.measure(it.second, style, maxLines = 1).size.width }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxOf(maxWidth, 48.dp * tabs.size)
        val density = LocalDensity.current
        val icons = with(density) { widest.toDp() + 10.dp > width / tabs.size }
        val scroll = rememberScrollState()
        LaunchedEffect(index, width, maxWidth) {
            if (width > maxWidth) scroll.scrollTo(with(density) { (width / tabs.size * index).roundToPx() })
        }
        Row(Modifier.horizontalScroll(scroll).width(width).heightIn(min = 48.dp).selectableGroup()
            .drawBehind {
                val cell = size.width / tabs.size
                val direction = if (rtl) -1 else 1
                val x = if (reduced) index.toFloat() else travel.value
                val middle = (if (rtl) tabs.size - x - .5f else x + .5f) * cell
                val speed = if (reduced) 0f else carriedSpeed.floatValue * direction
                val stretch = minOf(cell * .28f, abs(speed) * cell * .024f)
                val impact = if (reduced) 0f else hit.value.coerceIn(0f, 1f)
                val half = cell / 2 - 2.dp.toPx()
                val left = (middle - half - if (speed > 0) stretch else 0f).coerceAtLeast(1.dp.toPx())
                val right = (middle + half + if (speed < 0) stretch else 0f).coerceAtMost(size.width - 1.dp.toPx())
                val h = size.height - 12.dp.toPx() - stretch * .12f + impact * 3.dp.toPx()
                val y = (size.height - h) / 2
                val corner = CornerRadius(h / 2)
                val face = Size(right - left, h)
                val edge = Offset(left, y)
                drawRoundRect(Color(0xB32B3540), edge, face, corner)
                drawRoundRect(accent.copy(alpha = .08f), edge, face, corner)
                drawRoundRect(Brush.verticalGradient(
                    listOf(ShelfInk.copy(alpha = .28f), ShelfInk.copy(alpha = .055f), accent.copy(alpha = .20f)),
                    y, y + h), edge, face, corner, style = Stroke(.8.dp.toPx()))
                if (impact > .02f) {
                    val cx = middle + sign(speed) * stretch * .1f
                    val span = half * impact * .52f
                    drawLine(accent, Offset(cx - span, y), Offset(cx + span, y), 1.4.dp.toPx(), StrokeCap.Round)
                }
            }, verticalAlignment = Alignment.CenterVertically) {
            for ((item, title) in tabs) {
                val active = item == panel
                val ink = if (active) ShelfInk else ShelfSecondary
                Box(Modifier.weight(1f).heightIn(min = 48.dp).testTag("idle-tab-${item.name.lowercase()}")
                    .selectable(active, remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                        if (!active) {
                            haptic()
                            select(item)
                        }
                    }.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                    if (icons) {
                        val icon = when (item) {
                            IdlePanel.BRIEF -> Icons.Rounded.Schedule
                            IdlePanel.CONTROLS -> Icons.Rounded.Tune
                            IdlePanel.VOICE -> Icons.Rounded.Mic
                        }
                        Icon(icon, title, tint = if (active) accent else ink, modifier = Modifier.size(20.dp))
                    } else Text(title, color = ink, style = style, maxLines = 1)
                }
            }
        }
    }
}

/** Only one page is alive, including during a switch. A departing mic, slider or
 * private item must immediately relinquish its resources, input and semantics. */
@Composable
internal fun ShelfPage(panel: IdlePanel, reduced: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val previous = remember { mutableStateOf(panel) }
    val direction = remember(panel) { (panel.ordinal - previous.value.ordinal).sign }
    SideEffect { previous.value = panel }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reveal = remember(panel, reduced) { Animatable(if (reduced || direction == 0) 1f else 0f) }
    LaunchedEffect(reveal) {
        if (reveal.value < 1f) reveal.animateTo(1f, spring(.88f, 540f))
    }
    Box(Modifier.fillMaxWidth().clipToBounds()
        .then(if (reduced) Modifier else Modifier.animateContentSize(tween(210)))) {
        key(panel) {
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxWidth().verticalScroll(scroll, enabled = scroll.maxValue > 0)
                .graphicsLayer {
                    val remaining = 1f - reveal.value
                    translationX = direction * (if (rtl) -1 else 1) * 14.dp.toPx() * remaining
                    alpha = (1f - .78f * remaining * remaining).coerceIn(0f, 1f)
                }.padding(top = 4.dp), content = content)
        }
    }
}

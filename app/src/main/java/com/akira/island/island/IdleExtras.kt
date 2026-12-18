package com.akira.island.island

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.Controls
import com.akira.island.core.IslandBus
import com.akira.island.core.Tints
import com.akira.island.core.tr
import com.akira.island.data.IslandSettings
import com.akira.island.service.WeatherInfo
import com.akira.island.ui.LocalReactions
import com.akira.island.ui.islandPress
import kotlin.math.roundToInt

@Composable
internal fun IdleControls(s: IslandSettings) {
    val context = LocalContext.current
    val preview = LocalIslandPreview.current
    val reduced = s.reduceEffects || !LocalReactions.current
    val volume = rememberShelfLevel(context, volume = true, preview = preview)
    val brightness = rememberShelfLevel(context, volume = false, preview = preview)
    if (!volume.loaded) Spacer(Modifier.height(48.dp))
    else if (volume.reading != null) {
        ControlSlider(volume, tr("Громкость мультимедиа", "Media volume"),
            if (volume.shown == 0) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
            "idle-volume", reduced, preview)
    }
    when {
        !brightness.loaded -> Spacer(Modifier.height(48.dp))
        brightness.reading != null -> ControlSlider(brightness, tr("Яркость экрана", "Screen brightness"),
            Icons.Rounded.WbSunny, "idle-brightness", reduced, preview)
        else -> {
            val haptic = rememberHaptic()
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .clickable(enabled = !preview, role = Role.Button) {
                    haptic()
                    openShelfActivity(context, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:${context.packageName}")))
                }.heightIn(min = 48.dp).padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.WbSunny, null, tint = ShelfSecondary, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Разрешить управление яркостью", "Allow brightness controls"),
                        color = ShelfInk, fontWeight = FontWeight.Medium.island, fontSize = 14.sp, lineHeight = 18.sp)
                    Text(tr("Для ручной настройки яркости устройства нужен доступ к системным настройкам.",
                        "Allow system changes to set device brightness manually."),
                        color = ShelfSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                }
                Icon(Icons.Rounded.OpenInNew, null, tint = ShelfAccent, modifier = Modifier.size(16.dp))
            }
        }
    }
    if (volume.failed || brightness.failed) {
        Text(tr("Не удалось изменить системную настройку", "Couldn’t change the system setting"),
            color = ShelfInk, fontSize = 13.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun ControlSlider(
    level: ShelfLevel, label: String, icon: ImageVector, tag: String, reduced: Boolean, preview: Boolean,
) {
    val reading = level.reading ?: return
    val range = reading.range
    val value = (level.shown ?: reading.value).coerceIn(range)
    val span = range.last - range.first
    val percent = "${((value - range.first) * 100f / span).roundToInt()}%"
    val enabled = reading.adjustable && !preview
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val counterWidth = 44.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val stacked = maxWidth < counterWidth + 122.dp
        val slider: @Composable (Modifier) -> Unit = { modifier ->
            key(level, range) {
                ShelfSlider(label, percent, value.toFloat(), enabled, reduced,
                    modifier.testTag(tag), range.first.toFloat()..range.last.toFloat(),
                    steps = span - 1, increment = 1f,
                    onPreview = { level.change(it.roundToInt(), moving = true) },
                    onCancel = level::endDrag,
                    onCommit = { level.change(it.roundToInt(), moving = false) })
            }
        }
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, null, tint = ShelfSecondary, modifier = Modifier.size(20.dp))
                if (stacked) Spacer(Modifier.weight(1f)) else slider(Modifier.weight(1f))
                Text(percent, Modifier.width(counterWidth).clearAndSetSemantics { }, color = ShelfInk,
                    fontSize = 13.sp, textAlign = TextAlign.End, style = Digits, maxLines = 1)
            }
            if (stacked) slider(Modifier.fillMaxWidth())
        }
    }
}

private fun openShelfActivity(context: android.content.Context, intent: Intent) {
    if (IslandBus.locked.value) return
    if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
        Controls.collapse()
    } else Toast.makeText(context, tr("Не удалось открыть приложение", "Couldn’t open the app"), Toast.LENGTH_SHORT).show()
}

/** Unlike a single-line fitted pill, this retains the full label at large font scales. */
@Composable
internal fun ShelfAction(
    icon: ImageVector, label: String, modifier: Modifier, active: Boolean = false, onClick: () -> Unit,
) {
    val preview = LocalIslandPreview.current
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val tint = if (active) ShelfAccent else ShelfInk
    Row(modifier.heightIn(min = 48.dp)
        .clickable(interaction, indication = null, enabled = !preview, role = Role.Button) {
            haptic()
            onClick()
        }.islandPress(interaction, amount = .055f)
        .background(tint.copy(alpha = if (active) .20f else .075f), RoundedCornerShape(18.dp))
        .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium.island,
            lineHeight = 17.sp, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ShelfLinks() {
    val context = LocalContext.current
    val preview = LocalIslandPreview.current
    val haptic = rememberHaptic()
    @Composable fun link(text: String, icon: ImageVector, modifier: Modifier, intent: () -> Intent) {
        Row(modifier.clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !preview, role = Role.Button) { haptic(); openShelfActivity(context, intent()) }
            .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            Icon(icon, null, tint = ShelfSecondary, modifier = Modifier.size(17.dp))
            Text(text, color = ShelfSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val history: @Composable (Modifier) -> Unit = { modifier ->
            link(tr("Журнал звонков", "Call history"), Icons.Rounded.History, modifier) {
                Intent(Intent.ACTION_VIEW, android.provider.CallLog.Calls.CONTENT_URI)
            }
        }
        val settings: @Composable (Modifier) -> Unit = { modifier ->
            link(tr("Настройки", "Settings"), Icons.Rounded.Settings, modifier) {
                Intent(context, com.akira.island.ui.MainActivity::class.java)
            }
        }
        if (maxWidth < 242.dp * LocalDensity.current.fontScale) Column {
            history(Modifier.fillMaxWidth())
            settings(Modifier.fillMaxWidth())
        } else Row {
            history(Modifier.weight(1.12f))
            settings(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun WeatherGlyph(weather: WeatherInfo, modifier: Modifier, announce: Boolean = true) {
    val icon = when (weather.code) {
        0 -> if (weather.isDay == false) Ios.moon else Icons.Rounded.WbSunny
        45, 48 -> Icons.Rounded.Air
        in 51..67, in 80..82 -> Icons.Rounded.WaterDrop
        in 71..77, 85, 86 -> Icons.Rounded.AcUnit
        in 95..99 -> Icons.Rounded.Thunderstorm
        else -> Icons.Rounded.Cloud
    }
    val tint = when (weather.code) {
        0 -> if (weather.isDay == false) Tints.Lavender else Tints.Yellow
        in 51..67, in 80..82 -> Tints.Blue
        in 95..99 -> Tints.Purple
        else -> Color.LightGray
    }
    Icon(icon, if (announce) weather.summary() else null, tint = tint, modifier = modifier)
}

@Composable
internal fun AnalogClock(now: Long, modifier: Modifier) {
    val calendar = remember(now / 60_000) { java.util.Calendar.getInstance().apply { timeInMillis = now } }
    val accent = ShelfAccent
    Canvas(modifier) {
        val radius = size.minDimension / 2 - 2.dp.toPx()
        if (radius <= 0f) return@Canvas
        fun point(degrees: Float, length: Float): Offset {
            val angle = Math.toRadians((degrees - 90).toDouble())
            return center + Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * (radius * length)
        }
        drawCircle(ShelfInk.copy(alpha = .065f), radius)
        drawCircle(ShelfInk.copy(alpha = .17f), radius, style = androidx.compose.ui.graphics.drawscope.Stroke(.8.dp.toPx()))
        for (i in 0 until 12) {
            val cardinal = i % 3 == 0
            val angle = i * 30f
            drawLine(if (cardinal) ShelfInk else ShelfSecondary.copy(alpha = .54f),
                point(angle, if (cardinal) .72f else .80f), point(angle, .88f),
                (if (cardinal) 1.8.dp else 1.dp).toPx(), StrokeCap.Round)
        }
        val minute = calendar.get(java.util.Calendar.MINUTE)
        val hour = calendar.get(java.util.Calendar.HOUR)
        drawLine(ShelfInk, center, point(hour * 30f + minute / 2f, .45f), 2.8.dp.toPx(), StrokeCap.Round)
        drawLine(accent, center, point(minute * 6f, .67f), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(ShelfInk, 2.3.dp.toPx())
    }
}

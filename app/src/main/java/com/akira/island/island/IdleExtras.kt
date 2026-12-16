package com.akira.island.island

import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.Controls
import com.akira.island.core.IslandBus
import com.akira.island.core.Tints
import com.akira.island.core.tr
import com.akira.island.data.ExtrasRepo
import com.akira.island.data.IslandSettings
import com.akira.island.service.StepRepo
import com.akira.island.service.WeatherInfo
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
internal fun IdleStandaloneInfo() {
    val extras by ExtrasRepo.state.collectAsState()
    val locked by IslandBus.locked.collectAsState()
    val steps by StepRepo.count.collectAsState()
    if (extras.briefEnabled) return
    if (extras.analogClock) AnalogClock(rememberWallNow(1000), Modifier.fillMaxWidth().height(84.dp))
    if (extras.steps && !locked) {
        Text(tr("Шаги сегодня", "Steps today") + ": " + (steps?.toString() ?: "…"),
            color = Color.LightGray, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IdleControls(s: IslandSettings) {
    val context = LocalContext.current
    val preview = LocalIslandPreview.current
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    val maximum = remember(audio) {
        runCatching { audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0 }.getOrDefault(0)
    }
    val canWrite = Settings.System.canWrite(context)
    var volume by remember(audio) { mutableIntStateOf(0) }
    var brightness by remember(context) { mutableIntStateOf(1) }

    LaunchedEffect(audio, canWrite) {
        while (true) {
            volume = runCatching { audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0 }.getOrDefault(volume)
            if (canWrite) brightness = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, brightness)
            delay(750)
        }
    }

    fun open(intent: Intent) {
        if (preview) return
        if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
            Controls.collapse()
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (maximum > 0) ControlSlider(
            label = tr("Громкость мультимедиа", "Media volume"),
            value = volume.coerceIn(0, maximum), range = 0..maximum, reduced = s.reduceEffects, enabled = !preview,
        ) { value ->
            if (value != volume && runCatching { audio?.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0) }.isSuccess) {
                volume = value
            }
        }
        if (canWrite) ControlSlider(
            label = tr("Яркость экрана", "Screen brightness"),
            value = brightness.coerceIn(1, 255), range = 1..255, reduced = s.reduceEffects, enabled = !preview,
        ) { value ->
            if (value != brightness && runCatching {
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) &&
                        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
                }.getOrDefault(false)) brightness = value
        } else TextButton(onClick = { open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))) }) {
            Text(tr("Разрешить управление яркостью", "Allow brightness controls"), color = Color.White)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { open(Intent(Intent.ACTION_VIEW, android.provider.CallLog.Calls.CONTENT_URI)) }) {
                Text(tr("Журнал звонков", "Call history"), color = Color.LightGray)
            }
            TextButton(onClick = { open(Intent(context, com.akira.island.ui.MainActivity::class.java)) }) {
                Text(tr("Настройки", "Settings"), color = Color.LightGray)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlSlider(label: String, value: Int, range: IntRange, reduced: Boolean, enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    val pressing by interaction.collectIsPressedAsState()
    val thumb by animateDpAsState(if (enabled && (dragging || pressing) && !reduced) 16.dp else 12.dp,
        if (reduced) snap() else spring(dampingRatio = .72f, stiffness = 650f), label = "Control thumb")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val fraction = (value - range.first).toFloat() / (range.last - range.first)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
            Text("${(fraction * 100).roundToInt()}%", color = Color.LightGray, fontSize = 12.sp, style = Digits)
        }
        Slider(value = value.toFloat(), onValueChange = { onChange(it.roundToInt()) }, enabled = enabled,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = label },
            interactionSource = interaction,
            thumb = {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(thumb).background(Color(0xFFE8ECF4), CircleShape))
                }
            },
            track = {
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    val start = Offset(if (rtl) size.width else 0f, center.y)
                    val end = Offset(if (rtl) 0f else size.width, center.y)
                    val active = Offset(start.x + (end.x - start.x) * fraction, center.y)
                    drawLine(Color.White.copy(alpha = .16f), start, end, 4.dp.toPx(), StrokeCap.Round)
                    if (fraction > 0f) drawLine(Color(0xFFC6D2E7), start, active, 4.dp.toPx(), StrokeCap.Round)
                }
            })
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
    val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
    androidx.compose.foundation.Canvas(modifier) {
        val radius = size.minDimension / 2 - 6.dp.toPx()
        val middle = center
        drawCircle(Color.White.copy(alpha = 0.15f), radius)
        fun hand(degrees: Float, length: Float, width: Float) {
            val angle = Math.toRadians((degrees - 90).toDouble())
            drawLine(Color.White, middle, androidx.compose.ui.geometry.Offset(middle.x + kotlin.math.cos(angle).toFloat() * radius * length, middle.y + kotlin.math.sin(angle).toFloat() * radius * length), width.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        for (i in 0 until 12) {
            val a = Math.toRadians((i * 30 - 90).toDouble())
            drawCircle(Color.White, 1.5.dp.toPx(), androidx.compose.ui.geometry.Offset(middle.x + kotlin.math.cos(a).toFloat() * radius * 0.85f, middle.y + kotlin.math.sin(a).toFloat() * radius * 0.85f))
        }
        val minute = calendar.get(java.util.Calendar.MINUTE)
        hand(calendar.get(java.util.Calendar.HOUR) * 30f + minute / 2f, 0.5f, 3f)
        hand(minute * 6f, 0.75f, 2f)
        drawCircle(Color.White, 3.dp.toPx())
    }
}

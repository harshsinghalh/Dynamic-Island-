@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.akira.island.island

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.akira.island.core.AlarmInfo
import com.akira.island.core.BatteryInfo
import com.akira.island.core.IslandBus
import com.akira.island.core.Lang
import com.akira.island.core.Tints
import com.akira.island.core.tr
import com.akira.island.core.trf
import com.akira.island.data.BriefClockStyle
import com.akira.island.data.ExtraSettings
import com.akira.island.data.IslandSettings
import com.akira.island.service.StepRepo
import com.akira.island.service.WeatherRepo
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.abs
import kotlinx.coroutines.launch

/** A bounded horizontal pager; the expanded island remains the only vertical scroll container. */
@Composable
internal fun BriefPanel(
    s: IslandSettings,
    extras: ExtraSettings,
    battery: BatteryInfo,
    now: Long,
    time: String,
    date: String,
    alarm: AlarmInfo?,
) {
    val locked by IslandBus.locked.collectAsState()
    val steps by StepRepo.count.collectAsState()
    val weather by WeatherRepo.state.collectAsState()
    val weatherLoading by WeatherRepo.loading.collectAsState()
    val weatherError by WeatherRepo.error.collectAsState()
    val details = briefDetails(extras, locked, steps, weather, now, weatherLoading, weatherError)
    val pager = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val preview = LocalIslandPreview.current
    val haptic = rememberHaptic()
    fun turnPage(delta: Int) {
        val target = (pager.targetPage + delta).coerceIn(0, 2)
        haptic()
        scope.launch {
            if (s.reduceEffects) pager.scrollToPage(target)
            else pager.animateScrollToPage(target, animationSpec = androidx.compose.animation.core.spring(.92f, 520f))
        }
    }
    val pageTitles = listOf(tr("Дата и время", "Date and time"), tr("Шаги сегодня", "Steps today"), tr("Погода", "Weather"))
    val current = pager.currentPage
    val pageDescription = trf("Страница {0} из {1}: {2}", "Page {0} of {1}: {2}", current + 1, 3, pageTitles[current])
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.2.em)) {
        BoxWithConstraints(Modifier.fillMaxWidth().testTag("brief-panel")) {
            val compact = maxWidth < 116.dp + 130.dp * scale
            val title = if (current == 0) date else pageTitles[current]
            Column {
                Row(Modifier.fillMaxWidth().semantics { stateDescription = pageDescription },
                    verticalAlignment = Alignment.CenterVertically) {
                    if (!compact) {
                        Text(title, Modifier.weight(1f), color = ShelfSecondary, fontSize = 14.sp,
                            lineHeight = 18.sp, fontWeight = FontWeight.Medium.island)
                    }
                    IconButton(onClick = { turnPage(-1) }, enabled = current > 0,
                        modifier = Modifier.size(48.dp).testTag("brief-previous")) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, tr("Предыдущая страница", "Previous page"),
                            tint = ShelfInk.copy(alpha = if (current > 0) .92f else .26f), modifier = Modifier.size(19.dp))
                    }
                    val accent = ShelfAccent
                    Canvas((if (compact) Modifier.weight(1f) else Modifier.width(30.dp)).height(12.dp)) {
                        val axis = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
                        val spacing = minOf(10.dp.toPx(), size.width / 3)
                        val offset = if (s.reduceEffects) 0f else pager.currentPageOffsetFraction
                        val x = center.x + (pager.currentPage + offset - 1) * spacing * axis
                        for (i in -1..1) drawCircle(ShelfSecondary.copy(alpha = .52f), 1.7.dp.toPx(),
                            Offset(center.x + i * spacing, center.y))
                        val span = (2f + 3f * abs(offset)).dp.toPx()
                        drawLine(accent, Offset(x - span, center.y), Offset(x + span, center.y),
                            4.dp.toPx(), StrokeCap.Round)
                    }
                    IconButton(onClick = { turnPage(1) }, enabled = current < 2,
                        modifier = Modifier.size(48.dp).testTag("brief-next")) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, tr("Следующая страница", "Next page"),
                            tint = ShelfInk.copy(alpha = if (current < 2) .92f else .26f), modifier = Modifier.size(19.dp))
                    }
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp * scale).testTag("brief-pages"),
                    key = { it }, verticalAlignment = Alignment.Top,
                ) { page ->
                    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp).testTag("brief-page-$page")
                        .graphicsLayer {
                            if (!s.reduceEffects) {
                                val distance = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f)
                                alpha = 1f - distance * .60f
                                translationY = 6.dp.toPx() * distance
                            }
                        }, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (compact && page != 0) Text(pageTitles[page], color = ShelfSecondary, fontSize = 14.sp)
                        when (page) {
                            0 -> ClockAndStatus(extras.briefClockStyle, battery, now, time,
                                if (compact) date else null, alarm, locked, brief = true)
                            1 -> BriefStepsPage(details)
                            2 -> BriefWeatherPage(details) { if (!preview) scope.launch { WeatherRepo.refresh() } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BriefSummary(
    extras: ExtraSettings, battery: BatteryInfo, now: Long, time: String,
    date: String, alarm: AlarmInfo?, locked: Boolean,
) {
    val style = if (extras.analogClock) BriefClockStyle.ANALOG else BriefClockStyle.DIGITAL
    ClockAndStatus(style, battery, now, time, date, alarm, locked, brief = false)
}

@Composable
private fun ClockAndStatus(
    style: BriefClockStyle, battery: BatteryInfo, now: Long, time: String, date: String?,
    alarm: AlarmInfo?, locked: Boolean, brief: Boolean,
) {
    val context = LocalContext.current
    val preview = LocalIslandPreview.current
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val analog = style == BriefClockStyle.ANALOG
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inlineClock = !analog || maxWidth >= 64.dp + 120.dp * scale
        val stackBattery = maxWidth < (if (analog && inlineClock) 64.dp else 0.dp) + 214.dp * scale
        val charge: @Composable () -> Unit = {
            if (battery.level in 0..100) {
                Row(if (brief) Modifier.testTag("brief-battery") else Modifier,
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    BatteryGlyph(battery.level, when {
                        battery.charging -> Tints.Green
                        battery.level <= 15 -> Tints.Red
                        else -> ShelfInk
                    }, Modifier.size(24.dp, 12.dp).testTag(if (brief) "expanded-brief-battery-icon" else "expanded-idle-battery-icon"))
                    Text("${battery.level}%", color = ShelfInk, fontSize = 14.sp, style = Digits,
                        maxLines = 1, softWrap = false)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!inlineClock) AnalogClock(now, Modifier.size(64.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (analog && inlineClock) AnalogClock(now, Modifier.size(56.dp))
                if (style == BriefClockStyle.SPLIT) SplitDigits(now, time, Modifier.weight(1f))
                else FitText(time, ShelfInk, if (analog) 23.sp else 29.sp, 14.sp,
                    FontWeight.Medium.island, Modifier.weight(1f).testTag("brief-clock"), Digits.copy(lineHeight = 1.2.em))
                if (!stackBattery) charge()
            }
            if (date != null) Text(date, color = ShelfSecondary, fontSize = 14.sp, lineHeight = 18.sp)
            if (stackBattery) charge()
        }
    }
    alarm?.takeIf { it.triggerAt - now in 1..86_400_000L }?.let { next ->
        val alarmTime = wakeTime(context, next.triggerAt)
        val remaining = durationWords(next.triggerAt - now)
        val description = trf("{0} · через {1}", "{0} · in {1}", alarmTime, remaining)
        val haptic = rememberHaptic()
        Row(Modifier.fillMaxWidth().testTag("brief-alarm").clip(RoundedCornerShape(12.dp))
            .then(if (!locked && !preview) Modifier.heightIn(min = 48.dp).clickable(
                role = Role.Button, onClickLabel = tr("Открыть будильник", "Open alarm")) {
                haptic()
                openAlarm(context, next)
            } else Modifier.padding(vertical = 5.dp)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Ios.alarm, tr("Будильник", "Alarm"), tint = ShelfAccent, modifier = Modifier.size(17.dp))
            Text(description, Modifier.weight(1f), color = ShelfSecondary,
                fontSize = 13.sp, lineHeight = 17.sp, style = Digits.copy(fontWeight = FontWeight.Normal.island))
        }
    }
    PinnedShortcutRow()
}

@Composable
private fun SplitDigits(now: Long, time: String, modifier: Modifier) {
    val is24 = DateFormat.is24HourFormat(LocalContext.current)
    val parts = remember(now / 60_000, is24, time) {
        listOf(if (is24) "HH" else "h", "mm", "a").map {
            SimpleDateFormat(it, Lang.locale).format(Date(now))
        }
    }
    Column(modifier.testTag("brief-clock").clearAndSetSemantics { contentDescription = time }) {
        Row(Modifier.widthIn(max = 132.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            parts.take(2).forEach { part ->
                Box(Modifier.weight(1f).background(ShelfInk.copy(alpha = .085f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 3.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                    FitText(part, ShelfInk, 25.sp, 14.sp, FontWeight.Medium.island, style = Digits)
                }
            }
        }
        if (!is24) Text(parts.last(), color = ShelfSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun ColumnScope.BriefStepsPage(details: BriefDetails) {
    when (details.stepsStatus) {
        BriefDataStatus.HIDDEN -> BriefMessage(tr("Разблокируйте телефон для просмотра", "Unlock your phone to view"))
        BriefDataStatus.DISABLED -> BriefMessage(tr("Включите шагомер в дополнительной панели", "Enable the step counter in Extra controls"))
        BriefDataStatus.UNAVAILABLE -> BriefMessage(tr("Ожидание данных датчика шагов", "Waiting for step sensor data"))
        BriefDataStatus.READY -> {
            FitText(NumberFormat.getIntegerInstance(Lang.locale).format(details.steps), ShelfInk, 30.sp, 15.sp,
                FontWeight.Medium.island, Modifier.fillMaxWidth().testTag("brief-step-count"), Digits)
            Text(tr("Шаги за день с момента включения", "Daily steps since enabling"), color = ShelfSecondary,
                fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun ColumnScope.BriefWeatherPage(details: BriefDetails, refresh: () -> Unit) {
    val enabled = details.weatherStatus != BriefDataStatus.HIDDEN && details.weatherStatus != BriefDataStatus.DISABLED
    if (enabled) {
        val haptic = rememberHaptic()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                details.weatherCity?.let { city ->
                    Text(city, Modifier.testTag("brief-weather-city"), color = ShelfInk, fontSize = 16.sp,
                        lineHeight = 20.sp, fontWeight = FontWeight.Medium.island, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                details.weather?.let { weather ->
                    val update = DateFormat.getTimeFormat(LocalContext.current).format(Date(weather.updatedAt))
                    val status = if (details.weatherLoading) tr("Загрузка погоды…", "Loading weather…")
                        else tr("Обновлено", "Updated") + " · " + update
                    Text(status, color = ShelfSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
            IconButton(onClick = {
                haptic()
                refresh()
            }, enabled = !details.weatherLoading, modifier = Modifier.size(48.dp).testTag("brief-weather-refresh")) {
                Icon(Icons.Rounded.Refresh, tr("Обновить погоду", "Refresh weather"),
                    tint = if (details.weatherLoading) ShelfSecondary.copy(alpha = .45f) else ShelfAccent,
                    modifier = Modifier.size(19.dp))
            }
        }
    }
    when (details.weatherStatus) {
        BriefDataStatus.HIDDEN -> BriefMessage(tr("Разблокируйте телефон для просмотра", "Unlock your phone to view"))
        BriefDataStatus.DISABLED -> BriefMessage(tr("Выберите город и включите погоду в дополнительной панели", "Choose a city and enable weather in Extra controls"))
        BriefDataStatus.UNAVAILABLE -> BriefMessage(when {
            details.weatherLoading -> tr("Загрузка погоды…", "Loading weather…")
            details.weatherError != null -> details.weatherError
            else -> tr("Погода пока недоступна", "Weather is not available yet")
        })
        BriefDataStatus.READY -> details.weather?.let { weather ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeatherGlyph(weather, Modifier.size(24.dp), announce = false)
                FitText(String.format(Lang.locale, "%.0f°C", weather.temperature), ShelfInk, 28.sp, 14.sp,
                    FontWeight.Normal.island, Modifier.weight(1f), Digits)
            }
            Text(weather.summary(), color = ShelfSecondary, fontSize = 13.sp, lineHeight = 17.sp)
            if (details.weatherError != null) Text(details.weatherError, color = ShelfSecondary,
                fontSize = 13.sp, lineHeight = 17.sp)
        }
    }
    if (enabled) Text("Open-Meteo · CC BY 4.0", color = ShelfSecondary, fontSize = 12.sp, lineHeight = 16.sp)
}

@Composable
private fun ColumnScope.BriefMessage(message: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
        Text(message, color = ShelfSecondary, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@file:OptIn(ExperimentalFoundationApi::class)

package com.akira.island.island

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HeartBroken
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.BatteryInfo
import com.akira.island.core.CallInfo
import com.akira.island.core.ChronoInfo
import com.akira.island.core.Controls
import com.akira.island.core.InboxItem
import com.akira.island.core.IslandBus
import com.akira.island.core.Lang
import com.akira.island.core.LiveInfo
import com.akira.island.core.Lyrics
import com.akira.island.core.LyricsStatus
import com.akira.island.core.MediaInfo
import com.akira.island.core.ProgressInfo
import com.akira.island.core.RecordingKind
import com.akira.island.core.StopwatchState
import com.akira.island.core.TimerState
import com.akira.island.core.Tints
import com.akira.island.core.TorchState
import com.akira.island.core.formatDuration
import com.akira.island.core.tr
import com.akira.island.core.trf
import com.akira.island.data.ExtraSettings
import com.akira.island.data.ExtrasRepo
import com.akira.island.data.IslandSettings
import com.akira.island.data.PlayerStyle
import com.akira.island.data.QuickAction
import com.akira.island.data.SettingsRepo
import com.akira.island.data.VinylStyle
import com.akira.island.service.ClockApps
import com.akira.island.service.ClockControl
import com.akira.island.service.ClockScreenReader
import com.akira.island.service.Inbox
import com.akira.island.service.NotifListener
import com.akira.island.service.SPOTIFY_PACKAGE
import com.akira.island.service.StepRepo
import com.akira.island.ui.LocalReactions
import com.akira.island.voice.VoiceDemoActivity
import com.akira.island.voice.VoicePalette
import com.akira.island.voice.VoicePanel
import com.akira.island.voice.VoiceSession
import com.akira.island.voice.rememberReducedIslandMotion
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Dim = Color.White.copy(alpha = 0.55f)

@Composable
fun ExpandedContent(act: Act, s: IslandSettings, lyrics: Lyrics?, battery: BatteryInfo, width: Dp, sideCamera: Boolean = false) {
    val reduced = rememberReducedIslandMotion(s.reduceEffects)
    val effective = remember(s, reduced) { if (reduced && !s.reduceEffects) s.copy(reduceEffects = true) else s }
    CompositionLocalProvider(LocalReactions provides (LocalReactions.current && !reduced && s.sakugaAccents)) {
        IslandTextTheme(effective) { ExpandedContentBody(act, effective, lyrics, battery, width, sideCamera) }
    }
}

@Composable
private fun ExpandedContentBody(act: Act, s: IslandSettings, lyrics: Lyrics?, battery: BatteryInfo, width: Dp, sideCamera: Boolean) {
    // Фонарик, как в iOS 18, — не широкая плашка, а высокая карточка с лучом
    if (act is Act.TorchA) {
        TorchCard(act.t, s)
        return
    }
    // Сверху — полоса камеры: содержимое начинается ниже выреза, чтобы он ничего не закрывал.
    // Само содержимое — крупнее или мельче по «Размеру содержимого»
    // Leave enough width for the three 48dp voice actions plus their inner inset.
    val scaledRow = 157.dp * (s.contentScale.coerceIn(70, 130) / 100f)
    val gutter = when (act) {
        Act.Idle, is Act.ChargingA, is Act.MediaA -> ((width - scaledRow) / 2).coerceIn(6.dp, if (width < 260.dp) 14.dp else 22.dp)
        else -> 22.dp
    }
    Box(Modifier.width(width).heightIn(max = s.expandedMaxHeight.dp)
        .padding(start = gutter, end = gutter, top = if (sideCamera) 16.dp else cameraInset(s), bottom = 20.dp)) {
        Scaled(s.contentScale) {
            when (act) {
                is Act.HotspotA -> HotspotDetails(act.status)
                is Act.MediaA -> MediaExpanded(act.m, s, lyrics, battery)
                is Act.TimerA -> TimerExpanded(act.t, s)
                is Act.StopwatchA -> StopwatchExpanded(act.w)
                is Act.TorchA -> Unit
                is Act.ChronoA -> ChronoExpanded(act.c, s)
                is Act.ProgressA -> ProgressExpanded(act.p, s)
                is Act.LiveA -> LiveExpanded(act.l)
                is Act.CallA -> CallExpanded(act.c)
                is Act.AlarmA -> AlarmExpanded(act.a, s)
                is Act.InboxA -> InboxExpanded(act.items)
                // Зарядка раскрывается как пустой остров: часы, заряд и кнопки — зарядка не закрывает их собой
                else -> IdleExpanded(s, battery)
            }
        }
    }
}

/**
 * «История уведомлений» раскрытой: последние уведомления, новое сверху. Нажатие открывает уведомление,
 * «Очистить» убирает все. На заблокированном телефоне — как в шторке: скрытые без имени и текста.
 */
@Composable
private fun InboxExpanded(items: List<InboxItem>) {
    val context = LocalContext.current
    val locked by IslandBus.locked.collectAsState()
    val now = rememberWallNow(30_000)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Уведомления", "Notifications"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold.island,
                modifier = Modifier.weight(1f))
            PillButton(Ios.close, tr("Очистить историю", "Clear history")) {
                Inbox.clear()
                Controls.collapse()
            }
        }
        Spacer(Modifier.height(8.dp))
        items.asReversed().take(INBOX_SHOWN).forEach { item ->
            val hidden = locked && item.sensitive
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !locked) {
                        if (Controls.openNotificationTarget(context, item.intent, item.pkg)) {
                            Inbox.remove(item.key)
                            Controls.collapse()
                        }
                    }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val face = if (hidden) item.appIcon else item.avatar ?: item.appIcon
                if (face != null) {
                    Image(face, null, Modifier.size(36.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF2C2C2E)), contentAlignment = Alignment.Center) {
                        Icon(Ios.chatbubble, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (hidden) item.appName else item.title, color = Color.White, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold.island, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(6.dp))
                        Text(ago(now - item.time), color = Dim, fontSize = 12.sp, maxLines = 1)
                    }
                    if (!hidden && item.appName.isNotBlank() && item.appName != item.title) {
                        Text(item.appName, color = Color.LightGray, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val text = if (hidden) tr("Содержимое скрыто", "Content hidden") else item.text
                    if (text.isNotEmpty()) {
                        Text(text, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!locked && NotifListener.canDismiss(item.key)) {
                    RoundButton(Ios.close, size = 48.dp, bg = Color.Transparent, iconScale = 0.35f,
                        label = tr("Скрыть уведомление", "Dismiss notification")) { NotifListener.dismiss(item.key) }
                }
            }
        }
        if (items.size > INBOX_SHOWN) {
            Text(trf("И ещё {0}", "And {0} more", items.size - INBOX_SHOWN), color = Dim, fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** Сколько уведомлений истории видно в раскрытом острове: больше в окно не помещается. */
private const val INBOX_SHOWN = 5

/** «сейчас», «5 мин», «2 ч». */
private fun ago(ms: Long): String {
    val min = ms / 60_000
    return when {
        min < 1 -> tr("сейчас", "now")
        min < 60 -> trf("{0} мин", "{0} min", min)
        else -> trf("{0} ч", "{0} h", min / 60)
    }
}

/** The art, title and transport are independent of the playback and scrub clocks. */
@Composable
private fun MediaExpanded(m: MediaInfo, s: IslandSettings, lyrics: Lyrics?, battery: BatteryInfo) {
    val context = LocalContext.current
    val preview = LocalIslandPreview.current
    val secondaryText = when {
        s.textColorEnabled -> Tints.Gray
        s.playerGradient -> Color.White.copy(alpha = .82f)
        else -> ShelfSecondary
    }
    val scroll = key(m.pkg, m.key) { rememberScrollState() }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val stack = maxWidth < 186.dp * scale
            val narrow = maxWidth < 260.dp * scale
            val label = tr("Открыть плеер", "Open player")
            val art: @Composable () -> Unit = {
                PlayerArt(m, s, Modifier.size(if (narrow) 48.dp else 56.dp)
                    .semantics { contentDescription = label }
                    .clickable(enabled = !preview, role = Role.Button, onClickLabel = label) { Controls.openApp(context, m.pkg) })
            }
            val titles: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(m.title, color = Color.White, fontSize = 17.sp, lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold.island, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (m.artist.isNotBlank()) Text(m.artist, color = secondaryText, fontSize = 14.sp,
                        lineHeight = 18.sp, maxLines = if (stack) 2 else 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val status: @Composable () -> Unit = {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (s.showPlayerBattery && battery.level in 0..100) PlayerBattery(battery, percentOnly = false)
                    PlayerIndicator(m, s, Modifier.size(if (narrow) 22.dp else 28.dp, 22.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (narrow) 7.dp else 11.dp)) {
                    art()
                    if (stack) Spacer(Modifier.weight(1f)) else titles(Modifier.weight(1f))
                    status()
                }
                if (stack) titles(Modifier.fillMaxWidth())
            }
        }
        MediaTimeline(m, s, lyrics, secondaryText)
        if (m.durationMs <= 0) Spacer(Modifier.height(10.dp))
        MediaControls(m, s)
    }
}

/** Only the lyric/timeline subtree ticks; artwork, title and playback controls stay outside it. */
@Composable
private fun MediaTimeline(m: MediaInfo, s: IslandSettings, lyrics: Lyrics?, secondaryText: Color) {
    val clock = rememberNowState(if (s.reduceEffects) 1_000 else 100, active = m.playing)
    MediaLyrics(m, s, lyrics, clock)
    if (m.durationMs > 0 && (m.hasPlaybackPosition || m.canSeek)) {
        // Most players only expose the token through the active controller.
        val token = Controls.mediaController?.takeIf { it.packageName == m.pkg }?.sessionToken
        key(m.pkg, m.key, token, m.sessionToken, m.durationMs, m.canSeek) {
            MediaSeek(m, clock, secondaryText, s, token)
        }
    }
}

@Composable
private fun MediaLyrics(m: MediaInfo, s: IslandSettings, lyrics: Lyrics?, clock: State<Long>) {
    val lines = lyrics?.takeIf { it.key == m.key && s.lyricsEnabled && it.lines.isNotEmpty() }
    val status by IslandBus.lyricsStatus.collectAsState()
    if (lines != null) {
        Spacer(Modifier.height(14.dp))
        KaraokeLine(lines, m.positionAt(clock.value), s, m.playing, m.durationMs)
    } else if (s.lyricsEnabled && status?.first == m.key) {
        Spacer(Modifier.height(12.dp))
        Text(if (status?.second == LyricsStatus.LOADING) tr("Ищу текст песни…", "Looking for lyrics…") else tr("Текст песни не найден", "No lyrics found"),
            color = ShelfSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun MediaSeek(
    m: MediaInfo, clock: State<Long>, secondaryText: Color, s: IslandSettings,
    controllerToken: android.media.session.MediaSession.Token?,
) {
    val preview = LocalIslandPreview.current
    val waves = s.playerStyle == PlayerStyle.WAVES
    val waveTime = rememberFxClock(waves && m.playing && m.hasPlaybackPosition && !s.reduceEffects)
    val duration = m.durationMs
    val pos = if (m.hasPlaybackPosition) m.positionAt(rememberNow(1_000, active = m.playing)) else 0L
    var scrub by remember { mutableStateOf<Long?>(null) }
    var pending by remember { mutableStateOf<Long?>(null) }
    // Keep the target visible across stale playback callbacks, but let a player
    // which rejected the seek take over again after a short, bounded interval.
    LaunchedEffect(pending) {
        if (pending != null) {
            delay(850)
            pending = null
        }
    }
    LaunchedEffect(m.positionTime, m.positionMs, pending) {
        pending?.let { if (abs(m.positionAt(SystemClock.elapsedRealtime()) - it) < 750) pending = null }
    }
    val target = scrub ?: pending
    val shown = target ?: pos
    val unknown = !m.hasPlaybackPosition && target == null
    val timeStyle = Digits.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium.island)
    val measurer = rememberTextMeasurer()
    val stampWidth = remember(measurer, timeStyle, duration) {
        measurer.measure("−" + formatDuration(duration), timeStyle, maxLines = 1).size.width
    }
    val width = with(LocalDensity.current) { stampWidth.toDp() + 3.dp }
    val tint = if (waves) androidx.compose.ui.graphics.lerp(m.accent, ShelfInk, .48f) else ShelfAccent
    val label = tr("Позиция воспроизведения", "Playback position")
    val description = if (unknown) tr("Позиция неизвестна", "Position unknown")
        else trf("{0} из {1}", "{0} of {1}", formatDuration(shown), formatDuration(duration))
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        val track: @Composable (Modifier) -> Unit = { modifier ->
            if ((preview || !m.canSeek) && !waves) {
                // Keep a readable progress indicator in previews and on non-seekable sessions.
                // It has no drag detector and its semantics expose no seek action.
                Box(modifier.height(48.dp).testTag("player-seek").semantics {
                    contentDescription = label
                    stateDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo((shown.toFloat() / duration).coerceIn(0f, 1f), 0f..1f)
                }.padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                        .background(ShelfInk.copy(alpha = .28f)).drawBehind {
                            val at = target ?: if (m.hasPlaybackPosition) m.positionAt(clock.value) else 0L
                            val w = size.width * (at.toFloat() / duration).coerceIn(0f, 1f)
                            val left = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width - w else 0f
                            drawRect(tint, androidx.compose.ui.geometry.Offset(left, 0f), androidx.compose.ui.geometry.Size(w, size.height))
                        })
                }
            } else ShelfSlider(label, description, shown.toFloat() / duration, enabled = m.canSeek && !preview,
                reduced = !LocalReactions.current, modifier = modifier.testTag("player-seek"),
                color = tint, waveTime = if (waves) waveTime else null,
                increment = (5_000f / duration).coerceAtMost(.1f),
                liveFraction = { (target ?: if (m.hasPlaybackPosition) m.positionAt(clock.value) else 0L).toFloat() / duration },
                onPreview = { scrub = (it.toDouble() * duration).toLong() },
                onCancel = { scrub = null },
                onCommit = { fraction ->
                    scrub = null
                    val current = IslandBus.media.value
                    if (current?.key == m.key && current.pkg == m.pkg && current.canSeek &&
                        current.sessionToken == m.sessionToken && current.durationMs == duration &&
                        controllerToken != null && Controls.mediaController?.sessionToken == controllerToken &&
                        (m.sessionToken == null || controllerToken == m.sessionToken)) {
                        val seek = (fraction.toDouble() * duration).toLong().coerceIn(0, duration)
                        pending = seek
                        Controls.seekTo(seek, m.pkg)
                    }
                })
        }
        val elapsed: @Composable (Modifier) -> Unit = { modifier ->
            Text(if (unknown) "–:––" else formatDuration(shown), modifier, color = if (target == null) secondaryText else ShelfInk,
                style = timeStyle, maxLines = 1, softWrap = false)
        }
        val remaining: @Composable (Modifier) -> Unit = { modifier ->
            Text(if (unknown) formatDuration(duration) else "−" + formatDuration(duration - shown), modifier, color = secondaryText,
                style = timeStyle, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
        }
        if (maxWidth >= width * 2 + 112.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                elapsed(Modifier.width(width))
                track(Modifier.weight(1f))
                remaining(Modifier.width(width))
            }
        } else Column {
            track(Modifier.fillMaxWidth())
            if (this@BoxWithConstraints.maxWidth >= width * 2) Row(Modifier.fillMaxWidth()) {
                elapsed(Modifier.weight(1f))
                remaining(Modifier.weight(1f))
            } else {
                elapsed(Modifier.fillMaxWidth())
                remaining(Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/**
 * Кнопки плеера сразу под полосой. Отдельно от полосы и времени: те обновляются 10 раз в секунду,
 * а кнопки при этом не перерисовываются.
 */
@Composable
private fun MediaControls(media: MediaInfo, s: IslandSettings) {
    val context = LocalContext.current
    val pause = media.playing || media.loading
    val controlDim = if (s.playerGradient) Color.White.copy(alpha = .82f) else ShelfSecondary
    val spotify = media.pkg == SPOTIFY_PACKAGE
    val spotifyLocked = spotify && IslandBus.locked.collectAsState().value
    val ratings: @Composable () -> Unit = {
        media.like?.takeUnless { spotifyLocked }?.let { a ->
            RoundButton(if (a.on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, size = 48.dp, reduced = s.reduceEffects, bg = Color.Transparent,
                fg = if (a.on) Tints.Red else controlDim, iconScale = .44f,
                label = if (a.on) tr("Убрать отметку «Нравится»", "Unlike") else tr("Нравится", "Like")) {
                Controls.playerAction(context, a, media)
            }
        }
        if (spotify && !spotifyLocked && media.like == null) {
            RoundButton(Icons.Rounded.FavoriteBorder, size = 48.dp, reduced = s.reduceEffects, bg = Color.Transparent, fg = controlDim,
                iconScale = .44f, label = tr("Открыть Spotify, чтобы сохранить трек", "Open Spotify to save the track")) {
                Controls.openSpotifyForSaving(context, media)
            }
        }
        media.dislike?.let { a ->
            RoundButton(Icons.Rounded.HeartBroken, size = 48.dp, reduced = s.reduceEffects, bg = Color.Transparent, fg = controlDim, iconScale = .42f, label = tr("Не нравится", "Dislike")) {
                Controls.playerAction(context, a, media)
            }
        }
    }
    val output: @Composable () -> Unit = {
        RoundButton(Icons.Rounded.SpeakerGroup, size = 48.dp, reduced = s.reduceEffects, bg = Color.Transparent, fg = controlDim,
            iconScale = .46f, label = tr("Вывод звука", "Audio output")) { Controls.openOutput(context) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val hasLike = !spotifyLocked && (spotify || media.like != null)
        val ratingCount = (if (hasLike) 1 else 0) + (if (media.dislike != null) 1 else 0)
        val singleRow = if (ratingCount > 1) 336.dp else 240.dp
        val separate = maxWidth < singleRow
        val gap = ((maxWidth - if (separate) 144.dp else singleRow) / 4).coerceIn(0.dp, 12.dp)
        val transport: @Composable () -> Unit = {
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.SkipPrevious, size = 48.dp, bg = Color.Transparent,
                    fg = ShelfInk, iconScale = .61f, reduced = s.reduceEffects,
                    label = tr("Предыдущий трек", "Previous track")) { Controls.prev(media.pkg) }
                RoundButton(if (pause) Ios.pause else Ios.play, size = 48.dp, bg = ShelfInk,
                    fg = Color(0xFF131A21), iconScale = .51f, reduced = s.reduceEffects,
                    label = if (pause) tr("Приостановить", "Pause") else tr("Воспроизвести", "Play")) { Controls.playPause(media.pkg) }
                RoundButton(Icons.Rounded.SkipNext, size = 48.dp, bg = Color.Transparent,
                    fg = ShelfInk, iconScale = .61f, reduced = s.reduceEffects,
                    label = tr("Следующий трек", "Next track")) { Controls.next(media.pkg) }
            }
        }
        if (separate) Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { transport() }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ratings()
                Spacer(Modifier.weight(1f))
                output()
            }
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) { ratings() }
            transport()
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { output() }
        }
    }
}

/** Идущий разговор: аватар, имя, длительность и кнопка «завершить». */
@Composable
private fun CallExpanded(c: CallInfo) {
    val context = LocalContext.current
    val now = rememberWallNow(500)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
            if (c.avatar != null) {
                Image(c.avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(c.name.take(1).uppercase(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold.island)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable { Controls.openCall(context, c) }) {
            Text(c.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold.island, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(formatDuration(now - c.base), color = Tints.Green, fontSize = 15.sp, style = Digits)
        }
        RoundButton(Ios.call, size = 48.dp, bg = Tints.Red, iconScale = 0.46f, iconRotation = 135f) {
            Controls.endCall(context, c)
        }
    }
}

/**
 * Мягкая непрерывная подсветка внутри строки и плавная смена по настоящим LRC-меткам.
 */
@Composable
private fun KaraokeLine(lyrics: Lyrics, pos: Long, s: IslandSettings, playing: Boolean, durationMs: Long) {
    if (!lyrics.synced) {
        Text(tr("Текст без синхронизации", "Unsynced lyrics"), color = Dim, fontSize = 11.sp)
        Text(lyrics.lines.joinToString("\n") { it.text }, color = Color.White.copy(alpha = 0.8f),
            fontSize = 14.sp, lineHeight = 19.sp,
            modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp).verticalScroll(rememberScrollState()))
        return
    }
    val index = lyrics.indexAt(pos)
    val text = lyrics.lines.getOrNull(index)?.text?.ifBlank { null } ?: "• • •"
    AnimatedContent(
        // Snapshot the outgoing text too: a new track can have the same line index.
        targetState = Triple(lyrics.key, index, text),
        transitionSpec = {
            val duration = if (s.reduceEffects) 0 else 260
            val transition = if (s.reduceEffects) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (slideInVertically(tween(duration)) { it / 4 } + fadeIn(tween(duration))) togetherWith
                    (slideOutVertically(tween(duration)) { -it / 4 } + fadeOut(tween(180)))
            }
            transition.using(SizeTransform { _, _ -> tween(duration) })
        },
        label = "lyrics",
    ) { line ->
        val interval = remember(line) {
            val start = lyrics.lines.getOrNull(line.second)?.timeMs ?: 0L
            val end = if (line.second < 0) start else lyrics.lines.getOrNull(line.second + 1)?.timeMs ?: durationMs
            start to end
        }
        SmoothKaraokeText(line.third, pos, interval.first, interval.second, playing,
            current = line.first == lyrics.key && line.second == index, settings = s)
    }
}

/** A countdown from the existing timer, with progress and explicit pause and stop controls. */
@Composable
private fun TimerExpanded(t: TimerState, s: IslandSettings) {
    val now = rememberNow(1_000, active = t.pausedLeft == null && !t.ringing)
    if (t.ringing) {
        val angle = if (s.reduceEffects || !s.fxShake) null else {
            rememberInfiniteTransition(label = "bell").animateFloat(-16f, 16f,
                infiniteRepeatable(tween(110), RepeatMode.Reverse), label = "a")
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 260.dp * LocalDensity.current.fontScale
            val message: @Composable (Modifier) -> Unit = { modifier ->
                Row(modifier, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Ios.bell, null, tint = Tints.Orange,
                        modifier = Modifier.size(26.dp).graphicsLayer { rotationZ = angle?.value ?: 0f })
                    Column(Modifier.weight(1f)) {
                        Text(tr("Таймер", "Timer"), color = ShelfSecondary, fontSize = 14.sp, lineHeight = 17.sp)
                        Text(tr("Время вышло", "Time's up"), color = ShelfInk, fontSize = 20.sp,
                            lineHeight = 24.sp, fontWeight = FontWeight.SemiBold.island)
                    }
                }
            }
            val stop: @Composable (Modifier) -> Unit = { modifier ->
                PillButton(Ios.stop, tr("Стоп", "Stop"), modifier.heightIn(min = 48.dp),
                    bg = Tints.Orange, fg = Color.Black) { Controls.cancelTimer() }
            }
            if (narrow) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                message(Modifier.fillMaxWidth())
                stop(Modifier.fillMaxWidth())
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                message(Modifier.weight(1f))
                stop(Modifier)
            }
        }
        return
    }
    val left = t.left(now)
    val color = if (left <= 10_000 && !t.paused) Tints.Red else ShelfAccent
    val fraction = (left.toDouble() / t.totalMs.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
    val reduced = s.reduceEffects
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (t.paused) tr("Таймер на паузе", "Timer paused") else tr("Таймер", "Timer"),
            color = Color.LightGray, fontSize = 14.sp, fontWeight = FontWeight.Medium.island)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val timerText: @Composable (Modifier) -> Unit = { modifier ->
                FitText(formatDuration(left + 999), color, 32.sp, 14.sp,
                    FontWeight.Medium.island, modifier, Digits)
            }
            val buttons: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoundButton(if (t.paused) Ios.play else Ios.pause, size = 48.dp,
                        bg = color.copy(alpha = 0.18f), fg = color, iconScale = 0.45f,
                        label = if (t.paused) tr("Продолжить таймер", "Resume timer") else tr("Приостановить таймер", "Pause timer"),
                        reduced = reduced) {
                        if (t.paused) Controls.resumeTimer() else Controls.pauseTimer()
                    }
                    RoundButton(Ios.close, size = 48.dp, bg = Color.White.copy(alpha = .10f), iconScale = .42f,
                        label = tr("Остановить таймер", "Stop timer"), reduced = reduced) { Controls.cancelTimer() }
                }
            }
            if (maxWidth < 112.dp + 132.dp * LocalDensity.current.fontScale) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    timerText(Modifier.fillMaxWidth())
                    buttons()
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    timerText(Modifier.weight(1f))
                    buttons()
                }
            }
        }
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        Canvas(Modifier.fillMaxWidth().height(4.dp).semantics {
            contentDescription = tr("Оставшееся время", "Timer remaining")
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
        }) {
            val round = CornerRadius(size.height / 2f)
            val width = size.width * fraction
            drawRoundRect(Color.White.copy(alpha = .13f), cornerRadius = round)
            drawRoundRect(color, topLeft = Offset(if (rtl) size.width - width else 0f, 0f),
                size = Size(width, size.height), cornerRadius = round)
        }
    }
}

@Composable
private fun StopwatchExpanded(w: StopwatchState) {
    val now = rememberNow(100, active = w.running)
    val elapsed = w.elapsed(now)
    val accent = ShelfAccent
    val separator = remember(Lang.locale) { java.text.DecimalFormatSymbols.getInstance(Lang.locale).decimalSeparator }
    val text = formatDuration(elapsed) + separator + (elapsed % 1000) / 100
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val counter: @Composable (Modifier) -> Unit = { modifier ->
            FitText(text, ShelfInk, 30.sp, 13.sp, FontWeight.Medium.island, modifier, Digits)
        }
        val buttons: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RoundButton(if (w.running) Ios.pause else Ios.play, size = 48.dp,
                    label = if (w.running) tr("Пауза", "Pause") else tr("Продолжить", "Resume"),
                    bg = accent.copy(alpha = .18f), fg = accent, iconScale = .45f) { Controls.toggleStopwatch() }
                if (w.running) {
                    RoundButton(Ios.close, size = 48.dp, bg = ShelfInk.copy(alpha = .10f), iconScale = .42f,
                        label = tr("Остановить секундомер", "Stop stopwatch")) { Controls.stopStopwatch() }
                } else {
                    RoundButton(Ios.refresh, size = 48.dp, bg = ShelfInk.copy(alpha = .10f), iconScale = .46f,
                        label = tr("Сбросить секундомер", "Reset stopwatch")) {
                        Controls.startStopwatch()
                        Controls.toggleStopwatch()
                    }
                }
            }
        }
        if (maxWidth < 112.dp + 140.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                counter(Modifier.fillMaxWidth())
                buttons()
            }
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            counter(Modifier.weight(1f))
            buttons()
        }
    }
}

/**
 * Фонарик — как в ролике: квадратная карточка, посередине жёлтый фонарик в мягком свечении, под ним
 * «Фонарик · 80%». Провести пальцем вверх или вниз — ярче или тусклее (если телефон это умеет): свечение
 * растёт и вспыхивает на каждом шаге. Нажатие — выключить.
 */
@Composable
private fun TorchCard(t: TorchState, s: IslandSettings) {
    val haptic = rememberHaptic()
    val max = t.maxLevel.coerceAtLeast(1)
    var level by remember { mutableFloatStateOf(t.level.toFloat()) }
    LaunchedEffect(t.level) { level = t.level.toFloat() }
    val share = if (t.on) (if (max > 1) level / max else 1f) else 0f
    val intensity by animateFloatAsState(share, spring(dampingRatio = 0.7f, stiffness = 300f), label = "glow")
    // Свечение «дышит», как в ролике
    val breath = rememberInfiniteTransition(label = "breath")
    val wave = if (s.reduceEffects) null else breath.animateFloat(0f, 1f, infiniteRepeatable(tween(1050, easing = LinearEasing)), label = "w")
    val flare = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val label = if (max > 1 && t.on) trf("Фонарик · {0}%", "Flashlight · {0}%", (share * 100).toInt()) else tr("Фонарик", "Flashlight")

    Box(
        Modifier
            .size(200.dp, 200.dp)
            .pointerInput(max) {
                detectVerticalDragGestures(
                    onDragStart = { IslandBus.lastTouch = SystemClock.elapsedRealtime() },
                ) { change, dy ->
                    change.consume()
                    IslandBus.lastTouch = SystemClock.elapsedRealtime()
                    if (max <= 1) return@detectVerticalDragGestures
                    val before = Math.round(level)
                    level = (level - dy / (size.height * 0.6f) * max).coerceIn(1f, max.toFloat())
                    val after = Math.round(level)
                    if (after != before) {
                        haptic()
                        Controls.torchLevel(after)
                        if (!s.reduceEffects) scope.launch {
                            flare.snapTo(1f)
                            flare.animateTo(0f, tween(480, easing = FastOutSlowInEasing))
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    haptic()
                    Controls.torchOff()
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Жёлтое свечение за фонариком: круг 120 dp, ярче с яркостью фонарика и на каждом шаге
            val pulse = wave?.let { 0.85f + 0.15f * sin(it.value * 2 * Math.PI).toFloat() } ?: 1f
            val glow = (0.35f + 0.65f * intensity) * pulse * (1f + 0.4f * flare.value)
            val r = 60.dp.toPx() * (1f + 0.15f * flare.value)
            val c = Offset(size.width / 2, 40.dp.toPx() + 60.dp.toPx())
            drawCircle(
                Brush.radialGradient(
                    0f to Tints.Yellow.copy(alpha = (0.55f * glow).coerceAtMost(1f)),
                    0.55f to Tints.Yellow.copy(alpha = (0.3f * glow).coerceAtMost(1f)),
                    1f to Tints.Yellow.copy(alpha = 0f),
                    center = c, radius = r,
                ),
                radius = r, center = c,
            )
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Ios.flashlight, null, tint = if (t.on) Tints.Yellow else Color.White.copy(alpha = 0.4f),
                modifier = Modifier.padding(top = 20.dp).size(58.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold.island, maxLines = 1)
        }
    }
}

/** Таймеры Часов и подтверждённая запись: звуковая волна только у диктофона. */
@Composable
private fun ChronoExpanded(c: ChronoInfo, s: IslandSettings) {
    val context = LocalContext.current
    if (c.isRecording) {
        val now = rememberWallNow(1_000, active = c.pausedMs == null)
        val kind = c.recordingKind!!
        fun openRecording() { if (!Controls.send(context, c.open)) Controls.openApp(context, c.pkg) }
        Column {
            Text(if (c.pausedMs != null) "${kind.title} · ${tr("Пауза", "Paused")}" else kind.title,
                color = Tints.Gray, fontSize = 14.sp, modifier = Modifier.clickable { openRecording() })
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (kind == RecordingKind.VOICE) {
                    RecordingWave(Modifier.weight(1f).height(22.dp).semantics { contentDescription = kind.title }, !s.reduceEffects && c.pausedMs == null)
                } else {
                    Icon(kind.icon, kind.title, tint = Tints.Red, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.width(12.dp))
                Text(formatDuration(c.elapsed(now)), color = Tints.Red, fontSize = 22.sp, style = Digits,
                    maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically) {
                val action = if (c.pausedMs == null) c.pause else c.resume
                if (action != null) {
                    val label = if (c.pausedMs == null) tr("Приостановить запись", "Pause recording") else tr("Продолжить запись", "Resume recording")
                    RoundButton(if (c.pausedMs == null) Ios.pause else Ios.play,
                        modifier = Modifier.semantics { contentDescription = label }) {
                        if (!Controls.send(context, action)) android.widget.Toast.makeText(context,
                            if (c.pausedMs == null) tr("Не удалось приостановить запись", "Couldn't pause recording")
                            else tr("Не удалось продолжить запись", "Couldn't resume recording"), android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                if (c.stop != null) {
                    val label = tr("Остановить запись", "Stop recording")
                    Box(Modifier.size(44.dp).clip(CircleShape).border(3.dp, Color.White, CircleShape)
                        .semantics { contentDescription = label }
                        .clickable {
                            if (!Controls.send(context, c.stop)) android.widget.Toast.makeText(context,
                                tr("Не удалось остановить запись", "Couldn't stop recording"), android.widget.Toast.LENGTH_SHORT).show()
                        }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)).background(Tints.Red))
                    }
                } else {
                    RoundButton(
                        Icons.Rounded.OpenInNew,
                        label = tr("Открыть приложение", "Open app"),
                    ) { openRecording() }
                }
            }
        }
        return
    }
    // «Часы» — с кнопками, как свой таймер; другие приложения с отсчётом — просто время, нажатие открывает их
    if (c.key.startsWith(ClockScreenReader.KEY_PREFIX) || c.pause != null || c.resume != null || ClockApps.isClock(context, c.pkg)) {
        ClockChrono(c)
        return
    }
    val now = rememberWallNow(1_000, active = c.pausedMs == null)
    Row(Modifier.clickable { Controls.openApp(context, c.pkg) }, verticalAlignment = Alignment.CenterVertically) {
        AppIcon(c.icon, 46.dp, Ios.timer, Tints.Orange)
        Spacer(Modifier.width(14.dp))
        Text(c.title, color = Tints.Orange, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(top = 12.dp))
        Spacer(Modifier.width(8.dp))
        Text(formatDuration(c.elapsed(now)), color = Tints.Orange, fontSize = 40.sp,
            style = Digits.copy(fontWeight = FontWeight.Normal.island), maxLines = 1)
    }
}

/**
 * Таймер и секундомер «Часов» — с теми же кнопками, что свои: пауза или продолжить и сброс.
 * Кнопки нажимают кнопки «Часов» (см. ClockControl); нажатие на время открывает приложение.
 */
@Composable
private fun ClockChrono(c: ChronoInfo) {
    val context = LocalContext.current
    val paused = c.pausedMs != null
    val now = rememberWallNow(if (c.countDown) 250 else 100, active = !paused)
    val value = c.elapsed(now)
    val color = if (c.countDown && !paused && value <= 10_000) Tints.Red else Tints.Orange
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton(if (paused) Ios.play else Ios.pause, size = 50.dp, bg = color.copy(alpha = 0.25f), fg = color, iconScale = 0.5f) {
            ClockControl.toggle(context, c)
        }
        Spacer(Modifier.width(12.dp))
        RoundButton(if (c.countDown) Ios.close else Ios.refresh, size = 50.dp, bg = Color.White.copy(alpha = 0.2f),
            iconScale = if (c.countDown) 0.44f else 0.46f) {
            ClockControl.reset(context, c)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).clickable { Controls.openApp(context, c.pkg) }, horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(c.icon, 16.dp, Ios.timer, color)
                Spacer(Modifier.width(5.dp))
                Text(if (paused) tr("Пауза", "Paused") else if (c.countDown) tr("Таймер", "Timer") else tr("Секундомер", "Stopwatch"),
                    color = color, fontSize = 14.sp, maxLines = 1)
            }
            val text = if (c.countDown) formatDuration(value + 999) else formatDuration(value) + ",%d".format((value % 1000) / 100)
            Text(text, color = color, fontSize = 40.sp, style = Digits.copy(fontWeight = FontWeight.Normal.island), maxLines = 1, softWrap = false)
        }
    }
}

/** Волна записи: слева идут красные столбики, справа ждёт пунктир — как у диктофона в острове. */
@Composable
private fun RecordingWave(modifier: Modifier, animate: Boolean) {
    val clock = rememberFxClock(animate)
    Canvas(modifier) {
        val step = 4.dp.toPx()
        val n = (size.width / step).toInt()
        val active = (n * 0.55f).toInt()
        for (i in 0 until n) {
            val x = i * step + step / 2
            if (i < active) {
                val k = 0.25f + 0.75f * abs(sin((i * 0.7f + (if (animate) clock.value % 900 / 900f else 0f) * 6.28f).toDouble())).toFloat()
                val h = size.height * k
                drawLine(Tints.Red, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2),
                    strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            } else {
                drawCircle(Tints.Red.copy(alpha = 0.45f), radius = 1.dp.toPx(), center = Offset(x, size.height / 2))
            }
        }
    }
}

@Composable
private fun ProgressExpanded(p: ProgressInfo, s: IslandSettings) {
    val context = LocalContext.current
    Column(Modifier.clickable { Controls.openApp(context, p.pkg) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(p.icon, 44.dp, p.transferIcon, Tints.Blue)
            Spacer(Modifier.width(14.dp))
            Text(p.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold.island, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!p.indeterminate) {
                Spacer(Modifier.width(8.dp))
                Text("${(p.fraction * 100).toInt()}%", color = Tints.Blue, fontSize = 18.sp, style = Digits)
            }
        }
        Spacer(Modifier.height(14.dp))
        val time = if (p.indeterminate && !s.reduceEffects) rememberFxClock(true) else null
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).drawBehind {
            val radius = CornerRadius(size.height / 2)
            drawRoundRect(Color.White.copy(alpha = 0.15f), cornerRadius = radius)
            val width = size.width * if (p.indeterminate) 0.32f else p.fraction
            val offset = if (time != null) (size.width - width) * pingPong(time.value, 1_000) else 0f
            if (width > 0f) drawRoundRect(Tints.Blue, topLeft = Offset(offset, 0f),
                size = Size(width, size.height), cornerRadius = radius)
        })
        TransferRateDetails(p.transferDetails, s.showNetworkRate)
    }
}

/**
 * Навигатор, такси, доставка — как в ролике: слева круг со стрелкой, справа расстояние крупно, подсказка,
 * время прибытия цветом и маленькая кнопка «Открыть».
 */
@Composable
private fun LiveExpanded(l: LiveInfo) {
    val context = LocalContext.current
    val tint = liveTint(l.kind)
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 4.dp).size(62.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            LiveGlyph(l, 34.dp, tint)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (l.distance != null) {
                Text(l.distance, color = Color.White, fontSize = 27.sp, style = Digits.copy(fontWeight = FontWeight.Bold.island), maxLines = 1)
            } else {
                Text(l.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold.island, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (l.text.isNotEmpty()) {
                Text(l.text, color = Tints.Gray, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val line = l.eta ?: l.sub.takeIf { it.isNotEmpty() }
            if (line != null) {
                Text(line, color = tint, fontSize = 14.sp, style = Digits, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                Modifier
                    .padding(top = 6.dp)
                    .clip(CircleShape)
                    .background(tint)
                    .clickable {
                        if (!Controls.send(context, l.open)) Controls.openApp(context, l.pkg)
                        Controls.collapse()
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Ios.navigate, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Открыть", "Open"), color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.SemiBold.island)
            }
        }
    }
}

/** Keep the selector stationary while tall panels scroll below the camera inset. */
@Composable
private fun IdleExpanded(s: IslandSettings, battery: BatteryInfo) {
    val extras by ExtrasRepo.state.collectAsState()
    val locked by IslandBus.locked.collectAsState()
    val keyguard by IslandBus.keyguard.collectAsState()
    val expanded by IslandBus.expanded.collectAsState()
    val preview = LocalIslandPreview.current
    val canControl = !locked && (extras.controls || s.quickActions.isNotEmpty() || s.showAlarmCreator)
    val canSpeak = !locked && !keyguard && !preview
    var selected by remember { mutableStateOf(IdlePanel.BRIEF) }
    val panel = when (selected) {
        IdlePanel.CONTROLS -> if (canControl) selected else IdlePanel.BRIEF
        IdlePanel.VOICE -> if (canSpeak) selected else IdlePanel.BRIEF
        IdlePanel.BRIEF -> selected
    }
    LaunchedEffect(expanded, locked, keyguard, canControl) {
        if ((!preview && (!expanded || locked || keyguard)) || selected != panel) selected = IdlePanel.BRIEF
    }
    val pages = rememberSaveableStateHolder()
    fun show(next: IdlePanel) {
        if (panel == IdlePanel.VOICE && next != panel) VoiceSession.cancel()
        selected = next
    }
    Column(Modifier.fillMaxWidth().testTag("expanded-idle-menu")) {
        IdlePanelTabs(panel, canControl, canSpeak, !LocalReactions.current, ::show)
        ShelfPage(panel, s.reduceEffects) {
            when (panel) {
                IdlePanel.BRIEF -> {
                    pages.SaveableStateProvider(IdlePanel.BRIEF.name) {
                        IdleSummary(s, extras, battery, locked)
                    }
                    // Keep the original single-page layout's shortcuts close at hand.
                    if (!extras.briefEnabled && s.quickActions.isNotEmpty()) {
                        if (locked) ShelfActions(s, alarmCreator = false)
                        else QuickStrip(s) { show(IdlePanel.CONTROLS) }
                    }
                    if (!preview && !locked && !keyguard) {
                        com.akira.island.pocket.PocketShortcut()
                    }
                }
                IdlePanel.CONTROLS -> {
                    if (extras.controls) IdleControls(s)
                    ShelfActions(s, alarmCreator = s.showAlarmCreator)
                    if (extras.controls) ShelfLinks()
                }
                IdlePanel.VOICE -> ShelfVoice(s) { show(IdlePanel.BRIEF) }
            }
        }
    }
}

@Composable
private fun IdleSummary(s: IslandSettings, extras: ExtraSettings, battery: BatteryInfo, locked: Boolean) {
    val context = LocalContext.current
    val alarm by IslandBus.nextAlarm.collectAsState()
    val now = rememberWallNow(1_000)
    val instant = remember(now / 60_000) { Date(now) }
    val time = remember(instant, context) { DateFormat.getTimeFormat(context).format(instant) }
    val date = remember(instant, Lang.code) {
        val pattern = when (Lang.code) {
            "en" -> "EEEE, MMMM d"
            "pt" -> "EEEE, d 'de' MMMM"
            else -> "EEEE, d MMMM"
        }
        SimpleDateFormat(pattern, Lang.locale).format(instant).replaceFirstChar { it.titlecase(Lang.locale) }
    }
    if (extras.briefEnabled) {
        BriefPanel(s, extras, battery, now, time, date, alarm)
    } else {
        BriefSummary(extras, battery, now, time, date, alarm, locked)
        if (extras.steps && !locked) {
            val steps by StepRepo.count.collectAsState()
            Text(tr("Шаги сегодня", "Steps today") + ": " + (steps?.toString() ?: "…"),
                color = ShelfSecondary, fontSize = 14.sp, lineHeight = 18.sp)
        }
        if (extras.weatherEnabled && extras.weatherCity.isNotBlank() && !locked) PanelWeather(s, extras, now)
    }
    if (battery.charging) {
        val measurements = listOfNotNull(
            battery.powerWatts?.let { trf("{0} Вт на батарее", "{0} W at battery", String.format(java.util.Locale.ROOT, "%.1f", it)) },
            battery.currentMa?.let { trf("{0} мА", "{0} mA", it.toInt()) },
            battery.remainingMs?.takeIf { it > 0 && (!battery.remainingApproximate || s.adaptiveChargeEta) }?.let {
                if (battery.remainingApproximate) trf("Примерно до полного заряда: {0}", "Approximately until full: {0}", formatDuration(it))
                else trf("До полного заряда: {0}", "Until full: {0}", formatDuration(it))
            },
        )
        if (measurements.isNotEmpty()) Text(measurements.joinToString(" · "), color = ShelfSecondary, fontSize = 12.sp, lineHeight = 16.sp,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun ShelfVoice(s: IslandSettings, close: () -> Unit) {
    val context = LocalContext.current
    val state by VoiceSession.state.collectAsState()
    val reduced = s.reduceEffects
    val available = remember(context) { VoiceSession.available(context) }
    val palette = VoicePalette.entries.firstOrNull { it.name == s.voicePalette } ?: VoicePalette.RAINBOW
    DisposableEffect(Unit) { onDispose { VoiceSession.cancel() } }
    VoicePanel(state, palette, reduced,
        onPalette = { SettingsRepo.update { copy(voicePalette = it.name) } },
        onMic = { VoiceSession.open(context) },
        onClose = {
            VoiceSession.cancel()
            close()
        },
        level = { VoiceSession.rms },
        modifier = Modifier.padding(top = 2.dp),
        onTimer = state.id?.let { id -> { VoiceSession.confirmTimer(id) } },
        onStop = state.id?.let { id -> { VoiceSession.stop(id) } },
        onSettings = {
            val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) Controls.collapse()
        },
        onDemo = {
            val intent = android.content.Intent(context, VoiceDemoActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) Controls.collapse()
        },
        micAvailable = available,
    )
}

/** A single overflow row for users who opted out of the Brief pager. */
@Composable
private fun QuickStrip(s: IslandSettings, timer: () -> Unit) {
    val context = LocalContext.current
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        s.quickActions.forEach { action ->
            if (action == QuickAction.TIMER) {
                PillButton(Ios.timer, action.short, Modifier.heightIn(min = 48.dp).widthIn(max = 154.dp * scale),
                    bg = ShelfAccent.copy(alpha = .14f), fg = ShelfAccent, compact = true, onClick = timer)
            } else QuickButton(action, context, Modifier.widthIn(max = 196.dp * scale))
        }
    }
}

@Composable
private fun ShelfActions(s: IslandSettings, alarmCreator: Boolean) {
    val context = LocalContext.current
    if (s.quickActions.isEmpty() && !alarmCreator) return
    val actions = s.quickActions.filter { it != QuickAction.TIMER }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 5.dp)) {
        val columns = if (maxWidth < 252.dp * LocalDensity.current.fontScale) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (QuickAction.TIMER in s.quickActions) IdleTimerPicker(s, compact = true)
            actions.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { QuickButton(it, context, Modifier.weight(1f)) }
                }
            }
            if (alarmCreator) ShelfAction(Ios.alarm, tr("Новый будильник", "New alarm"), Modifier.fillMaxWidth()) {
                val intent = android.content.Intent(context, com.akira.island.ui.SystemAlarmActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) Controls.collapse()
                else android.widget.Toast.makeText(context, tr("Не удалось открыть редактор будильника",
                    "Could not open the alarm editor"), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun QuickButton(a: QuickAction, context: Context, modifier: Modifier) {
    val ringer by IslandBus.ringer.collectAsState()
    val dnd by IslandBus.dnd.collectAsState()
    val icon = when (a) {
        QuickAction.STOPWATCH -> Ios.stopwatch
        QuickAction.FLASHLIGHT -> Ios.flashlight
        QuickAction.SCREENSHOT -> Icons.Rounded.Screenshot
        QuickAction.CAMERA -> Icons.Rounded.PhotoCamera
        QuickAction.LOCK -> Ios.lock
        QuickAction.TIMER -> Ios.timer
        QuickAction.RINGER -> when (ringer) {
            AudioManager.RINGER_MODE_SILENT -> Ios.bellOff
            AudioManager.RINGER_MODE_VIBRATE -> Ios.vibrate
            else -> Ios.bell
        }
        QuickAction.DND -> if (dnd) Icons.Rounded.DoNotDisturbOn else Ios.moon
    }
    // У «Режима звука» подпись — сам режим; «Не беспокоить» горит, пока включено
    val label = when (a) {
        QuickAction.RINGER -> when (ringer) {
            AudioManager.RINGER_MODE_SILENT -> tr("Без звука", "Silent")
            AudioManager.RINGER_MODE_VIBRATE -> tr("Вибрация", "Vibrate")
            else -> tr("Звонок", "Ring")
        }
        else -> a.short
    }
    val on = a == QuickAction.DND && dnd
    val state = when (a) {
        QuickAction.DND -> if (on) tr("Включено", "On") else tr("Выключено", "Off")
        QuickAction.RINGER -> a.title
        else -> null
    }
    ShelfAction(icon, label, modifier.then(if (state != null) Modifier.semantics { stateDescription = state } else Modifier),
        active = on) {
        when (a) {
            QuickAction.STOPWATCH -> {
                Controls.startStopwatch()
                Controls.expand("stopwatch")
            }
            QuickAction.FLASHLIGHT -> {
                Controls.torchOn()
                Controls.collapse()
            }
            QuickAction.SCREENSHOT -> Controls.screenshot()
            QuickAction.CAMERA -> {
                Controls.collapse()
                Controls.openCamera(context)
            }
            QuickAction.LOCK -> {
                Controls.collapse()
                Controls.lockScreen()
            }
            QuickAction.TIMER -> Controls.startTimer(SettingsRepo.current.timerMinutes)
            QuickAction.RINGER -> Controls.cycleRinger(context)
            QuickAction.DND -> Controls.toggleDnd(context)
        }
    }
}


/** Disc rotation uses the shared screen-aware effects clock and stops on pause/reduced effects. */
@Composable
private fun PlayerArt(m: MediaInfo, s: IslandSettings, modifier: Modifier = Modifier) {
    if (s.vinylArt && s.vinylStyle == VinylStyle.RECORD) {
        BoxWithConstraints(modifier.size(60.dp), contentAlignment = Alignment.Center) {
            VinylRecord(m, s, minOf(maxWidth, maxHeight))
        }
        return
    }
    val rotating = s.vinylArt && m.playing && !s.reduceEffects
    val clock = rememberFxClock(rotating)
    Box(modifier.size(60.dp), contentAlignment = Alignment.Center) {
        Art(m.art, 60.dp, if (s.vinylArt) 30.dp else 14.4.dp,
            Modifier.graphicsLayer { if (s.vinylArt) rotationZ = clock.value % 20_000L / 20_000f * 360f })
        if (s.vinylArt) Box(Modifier.size(8.dp).clip(CircleShape).background(Color.Black))
    }
}

/**
 * Помещается ли текст с basicMarquee: [full] — его полная ширина (basicMarquee меряет без ограничения),
 * [box] — видимая ширина. Читается только при отрисовке, поэтому не вызывает рекомпозиции.
 */
@androidx.compose.runtime.Stable
internal class MarqueeOverflow {
    var full by androidx.compose.runtime.mutableIntStateOf(0)
    var box by androidx.compose.runtime.mutableIntStateOf(0)
    val overflowing: Boolean get() = box > 0 && full > box + 1
    val onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit = { full = it.size.width }
}

/** Один на текст; сбрасывается при смене текста. */
@Composable
internal fun rememberMarqueeOverflow(text: String): MarqueeOverflow = remember(text) { MarqueeOverflow() }

/**
 * Растворяющиеся края — только когда текст не помещается и бежит строкой: название, которое помещается
 * целиком, видно чётко от края до края. Стоит перед basicMarquee, чтобы мерить видимую ширину.
 */
internal fun Modifier.marqueeFade(overflow: MarqueeOverflow): Modifier = this
    .onSizeChanged { overflow.box = it.width }
    .graphicsLayer { compositingStrategy = if (overflow.overflowing) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (overflow.overflowing) {
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.04f to Color.White,
                0.96f to Color.White, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }
    }

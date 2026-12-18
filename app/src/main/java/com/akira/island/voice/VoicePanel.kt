package com.akira.island.voice

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import com.akira.island.island.Text

internal fun voiceStatus(phase: VoicePhase): String = when (phase) {
    VoicePhase.IDLE -> tr("Скажите что-нибудь…", "Say something…")
    VoicePhase.STARTING -> tr("Запуск микрофона…", "Starting microphone…")
    VoicePhase.PERMISSION -> tr("Нужен доступ к микрофону", "Microphone access needed")
    VoicePhase.LISTENING -> tr("Слушаю…", "Listening…")
    VoicePhase.TRANSCRIBING -> tr("Распознаю речь…", "Transcribing…")
    VoicePhase.THINKING -> tr("Думаю…", "Thinking…")
    VoicePhase.RESULT -> tr("Распознанная речь", "Transcript")
    VoicePhase.ERROR -> tr("Не удалось распознать речь", "Couldn't transcribe speech")
}

internal fun SpeechRoute.label(): String = when (this) {
    SpeechRoute.ON_DEVICE -> tr("Распознавание на устройстве", "On-device speech")
    SpeechRoute.SYSTEM -> tr("Системная служба может использовать интернет", "System speech may use the network")
}

internal fun errorText(error: VoiceError): String = when (error) {
    VoiceError.UNAVAILABLE -> tr("Служба распознавания речи недоступна.", "Speech recognition is unavailable.")
    VoiceError.DENIED -> tr("Разрешите доступ к микрофону в настройках приложения.", "Allow microphone access in app settings.")
    VoiceError.NO_SPEECH -> tr("Речь не распознана. Попробуйте ещё раз.", "No speech was recognized. Try again.")
    VoiceError.CONNECTION -> tr("Проверьте подключение и повторите попытку.", "Check your connection and try again.")
    VoiceError.CAPTURE -> tr("Микрофон недоступен. Проверьте настройки конфиденциальности.", "Microphone unavailable. Check your privacy settings.")
    VoiceError.MODEL -> tr("Для этого языка нет доступной модели речи.", "No speech model is available for this language.")
    VoiceError.BUSY -> tr("Микрофон или служба распознавания заняты.", "The microphone or speech service is busy.")
    VoiceError.TIMEOUT -> tr("Служба распознавания не ответила вовремя.", "The speech service timed out.")
    VoiceError.TIMER_ACTIVE -> tr("Сначала остановите текущий таймер.", "Stop the current timer first.")
    VoiceError.TIMER_FAILED -> tr("Не удалось запустить таймер.", "Couldn't start the timer.")
}

@Composable
internal fun rememberReducedIslandMotion(reduceEffects: Boolean): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun disabled() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var reduced by remember(resolver) { mutableStateOf(disabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = disabled() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduceEffects || reduced
}

@Composable
internal fun VoicePanel(
    state: VoiceUi,
    palette: VoicePalette,
    reduced: Boolean,
    onPalette: (VoicePalette) -> Unit,
    onMic: () -> Unit,
    onClose: () -> Unit,
    level: () -> Float,
    modifier: Modifier = Modifier,
    onTimer: (() -> Unit)? = null,
    onStop: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onDemo: (() -> Unit)? = null,
    micAvailable: Boolean = true,
    demo: Boolean = false,
) {
    var options by remember { mutableStateOf(demo) }
    val context = LocalContext.current
    val preferred = remember(context, demo, micAvailable) {
        if (demo || !micAvailable) null else VoiceSession.preferredRoute(context)
    }
    val phase = state.phase
    val listening = phase == VoicePhase.LISTENING
    val result = phase == VoicePhase.RESULT
    Column(modifier.fillMaxWidth().testTag("voice-panel"), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (demo) AnimatedVisibility(
            visible = result,
            enter = if (reduced) EnterTransition.None else expandVertically(tween(185), expandFrom = Alignment.Bottom),
            exit = ExitTransition.None,
        ) {
            if (result) VoiceResult(state, palette, reduced, demo = true, onTimer = null)
        }
        Column(Modifier.fillMaxWidth().voiceSurface(demo, reduced)) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (listening) {
                        Spacer(Modifier.padding(end = 7.dp).size(7.dp).background(Color(0xFFFF8291), CircleShape))
                    }
                    VoiceStatus(phase, demo, reduced, micAvailable)
                }
                when {
                    phase == VoicePhase.ERROR -> VoiceFailure(state, demo, onSettings)
                    !demo && !micAvailable -> {
                        Secondary(tr("Служба распознавания речи недоступна.", "No speech service is available on this device."))
                        if (onDemo != null) TextButton(onClick = onDemo) {
                            Text(tr("Посмотреть демо", "Try the demo"), color = VoiceInk.Aqua)
                        }
                    }
                    state.partial.isNotEmpty() && (listening || phase == VoicePhase.TRANSCRIBING) -> {
                        // Keep the newest words visible without a scrolling animation or per-word announcements.
                        Box(Modifier.fillMaxWidth().clipToBounds()) {
                            Text(state.partial, Modifier.wrapContentWidth(Alignment.End, unbounded = true)
                                .testTag("voice-partial"), maxLines = 1, softWrap = false,
                                fontSize = 14.sp, color = VoiceInk.Pearl)
                        }
                    }
                    !demo && !result -> (state.route ?: preferred)?.let { Secondary(it.label()) }
                    else -> Unit
                }
            }
            if (!demo && result) VoiceResult(state, palette, reduced, demo = false, onTimer = onTimer)
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                VoiceControl(Icons.Rounded.Add, tr("Варианты волны", "Wave options"), reduced,
                    onClick = { options = !options }, selected = options, modifier = Modifier.testTag("voice-options"))
                Spacer(Modifier.weight(1f))
                val stopping = listening && onStop != null
                val retry = phase == VoicePhase.ERROR
                VoiceControl(
                    icon = when {
                        stopping -> Icons.Rounded.Stop
                        retry -> Icons.Rounded.Refresh
                        else -> Icons.Rounded.Mic
                    },
                    label = when {
                        stopping -> tr("Завершить запись", "Finish speaking")
                        retry -> tr("Повторить голосовой ввод", "Retry voice input")
                        demo -> tr("Начать демонстрацию", "Play voice demo")
                        result -> tr("Записать снова", "Record again")
                        else -> tr("Начать голосовой ввод", "Start voice input")
                    },
                    reduced = reduced, onClick = if (stopping) checkNotNull(onStop) else onMic,
                    enabled = stopping || (micAvailable && !state.capturing && phase != VoicePhase.THINKING),
                    primary = true, modifier = Modifier.testTag(if (stopping) "voice-stop" else "voice-mic"),
                )
                VoiceControl(Icons.Rounded.Close,
                    if (demo) tr("Сбросить демо", "Reset demo") else tr("Закрыть голосовой ввод", "Close voice input"),
                    reduced, onClose, modifier = Modifier.testTag("voice-close"))
            }
            if (phase.hasField) {
                VoiceField(phase, palette, reduced, level, Modifier.fillMaxWidth().height(36.dp))
            }
        }
        if (options) {
            WaveOptions(palette, onPalette)
            if (onDemo != null && micAvailable && !state.capturing) {
                TextButton(onClick = onDemo) { Text(tr("Демо анимаций", "Animation demo"), color = VoiceInk.Aqua) }
            }
        }
    }
}

@Composable
private fun Secondary(text: String) {
    Text(text, color = VoiceInk.Muted, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
private fun VoiceFailure(state: VoiceUi, demo: Boolean, onSettings: (() -> Unit)?) {
    state.error?.let { Secondary(errorText(it)) }
    if (demo) return
    val context = LocalContext.current
    if (state.error == VoiceError.DENIED && onSettings != null) {
        TextButton(onClick = onSettings) { Text(tr("Настройки микрофона", "Microphone settings"), color = VoiceInk.Aqua) }
    } else if (state.route == SpeechRoute.ON_DEVICE && state.id != null &&
        state.error in listOf(VoiceError.MODEL, VoiceError.UNAVAILABLE, VoiceError.TIMEOUT, VoiceError.CONNECTION) &&
        remember(context) { VoiceSession.hasSystemSpeech(context) }) {
        Secondary(SpeechRoute.SYSTEM.label())
        TextButton(onClick = { VoiceSession.retryWithSystem(context, state.id) }) {
            Text(tr("Попробовать системную службу", "Try system speech"), color = VoiceInk.Aqua)
        }
    }
}

@Composable
private fun VoiceStatus(phase: VoicePhase, demo: Boolean, reduced: Boolean, micAvailable: Boolean) {
    val label = when {
        !micAvailable && phase == VoicePhase.IDLE -> tr("Голосовой ввод недоступен", "Voice input unavailable")
        demo && (phase == VoicePhase.IDLE || phase == VoicePhase.RESULT) ->
            tr("Спросите меня о чём угодно…", "Ask me anything…")
        else -> voiceStatus(phase)
    }
    val enter = remember(phase, reduced) { Animatable(if (reduced || phase == VoicePhase.IDLE) 1f else 0f) }
    if (!reduced && phase != VoicePhase.IDLE) LaunchedEffect(enter) { enter.animateTo(1f, tween(145)) }
    val sweep = if (phase == VoicePhase.THINKING && !reduced) {
        val progress by rememberInfiniteTransition(label = "Thinking").animateFloat(0f, 1f,
            infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "Thinking highlight")
        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
            val width = 38.dp.toPx()
            val highlight = Brush.horizontalGradient(listOf(Color.Transparent, Color.White, Color.Transparent), 0f, width)
            onDrawWithContent {
                drawContent()
                translate(left = progress * (size.width + width) - width) {
                    drawRect(highlight, size = Size(width, size.height), blendMode = BlendMode.SrcAtop)
                }
            }
        }
    } else Modifier
    Text(label, Modifier.testTag("voice-status").semantics { liveRegion = LiveRegionMode.Polite }
        .graphicsLayer {
            alpha = enter.value
            translationY = (1f - enter.value) * 3.dp.toPx()
        }.then(sweep),
        color = if (phase == VoicePhase.THINKING || phase == VoicePhase.IDLE) VoiceInk.Muted else VoiceInk.Pearl,
        fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
}

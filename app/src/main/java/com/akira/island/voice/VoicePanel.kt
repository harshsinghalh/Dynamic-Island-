package com.akira.island.voice

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import com.akira.island.core.trf
import com.akira.island.island.IslandMetalSend
import com.akira.island.island.Text

internal fun voiceStatus(phase: VoicePhase): String = when (phase) {
    VoicePhase.IDLE -> tr("Скажите что-нибудь…", "Say something…")
    VoicePhase.STARTING -> tr("Запуск микрофона…", "Starting microphone…")
    VoicePhase.PERMISSION -> tr("Требуется доступ к микрофону", "Microphone access needed")
    VoicePhase.LISTENING -> tr("Слушаю…", "Listening…")
    VoicePhase.TRANSCRIBING -> tr("Распознаю речь…", "Transcribing…")
    VoicePhase.THINKING -> tr("Думаю…", "Thinking…")
    VoicePhase.RESULT -> tr("Распознавание завершено", "Transcription complete")
    VoicePhase.ERROR -> tr("Голосовой ввод недоступен", "Voice input unavailable")
}

private fun errorText(error: VoiceError): String = when (error) {
    VoiceError.UNAVAILABLE -> tr("На устройстве нет доступной службы распознавания речи.", "No speech recognition service is available on this device.")
    VoiceError.DENIED -> tr("Разрешите доступ к микрофону в настройках приложения.", "Allow microphone access in app settings.")
    VoiceError.NO_SPEECH -> tr("Речь не распознана. Попробуйте ещё раз.", "No speech was recognized. Try again.")
    VoiceError.CONNECTION -> tr("Служба распознавания недоступна. Проверьте подключение.", "The speech service is unavailable. Check your connection.")
    VoiceError.CAPTURE -> tr("Микрофон недоступен. Проверьте настройки конфиденциальности.", "Microphone unavailable. Check your privacy settings.")
    VoiceError.TIMER_ACTIVE -> tr("Сначала остановите текущий таймер.", "Stop the current timer first.")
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

@OptIn(ExperimentalLayoutApi::class)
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
    val shape = RoundedCornerShape(20.dp)
    var options by remember { mutableStateOf(false) }
    val result: @Composable () -> Unit = {
        VoiceResult(state, palette, reduced, demo, onTimer)
    }
    Column(modifier.fillMaxWidth().testTag("voice-panel"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (demo) result()
        Column(Modifier.fillMaxWidth().voiceTilt(demo, reduced).clip(shape).background(Color(0xFF1C1C1E))
            .border(1.dp, Color.White.copy(alpha = .11f), shape)) {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                VoiceStatus(state.phase, demo, reduced)
                if (state.phase == VoicePhase.ERROR) {
                    state.error?.let { Text(errorText(it), color = Color.LightGray, fontSize = 13.sp) }
                    if (state.error == VoiceError.DENIED && onSettings != null) {
                        TextButton(onClick = onSettings) { Text(tr("Настройки микрофона", "Microphone settings"), color = Color.White) }
                    }
                } else if (state.phase == VoicePhase.IDLE && !micAvailable) {
                    Text(errorText(VoiceError.UNAVAILABLE), color = Color.LightGray, fontSize = 13.sp)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    VoiceControl(Icons.Rounded.Add, tr("Варианты волны", "Wave options"), reduced, { options = !options })
                    Spacer(Modifier.weight(1f))
                    if (state.phase == VoicePhase.LISTENING) {
                        Box(Modifier.padding(end = 6.dp).size(7.dp)
                            .background(Color(0xFFFC81A4), CircleShape))
                    }
                    if (state.phase == VoicePhase.LISTENING && onStop != null) {
                        VoiceControl(Icons.Rounded.Stop, tr("Завершить запись", "Finish speaking"), reduced, onStop)
                    } else {
                        VoiceControl(Icons.Rounded.Mic, tr("Начать голосовой ввод", "Start voice input"), reduced, onMic,
                            enabled = micAvailable && !state.capturing && state.phase != VoicePhase.THINKING)
                    }
                    VoiceControl(Icons.Rounded.Close, tr("Закрыть голосовой ввод", "Close voice input"), reduced, onClose)
                }
            }
            if (state.phase in setOf(VoicePhase.LISTENING, VoicePhase.TRANSCRIBING, VoicePhase.THINKING)) {
                VoiceField(state.phase, palette, reduced, level, Modifier.fillMaxWidth().height(36.dp))
            }
        }
        if (!demo) result()
        if (options) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VoicePalette.entries.forEach { item ->
                    val selected = item == palette
                    Box(Modifier.heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton) { onPalette(item) }
                        .padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Text(item.name.lowercase().replaceFirstChar { it.uppercaseChar() },
                            color = if (selected) Color(0xFFD5DFEF) else Color.LightGray,
                            fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            if (onDemo != null) TextButton(onClick = onDemo) { Text(tr("Демо анимаций", "Animation demo"), color = Color.White) }
        }
    }
}

@Composable
private fun VoiceResult(state: VoiceUi, palette: VoicePalette, reduced: Boolean, demo: Boolean, onTimer: (() -> Unit)?) {
    AnimatedVisibility(state.phase == VoicePhase.RESULT,
        enter = if (reduced) fadeIn(tween(0)) else fadeIn(tween(145)) + expandVertically(
            animationSpec = spring(dampingRatio = .84f, stiffness = 520f),
            expandFrom = if (demo) Alignment.Bottom else Alignment.Top,
        ),
        exit = if (reduced) fadeOut(tween(0)) else fadeOut(tween(110)) + shrinkVertically(tween(140))) {
        val resultShape = RoundedCornerShape(16.dp)
        Column(Modifier.fillMaxWidth().clip(resultShape).background(Color(0xFF242730))) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (demo) "Agent" else tr("Распознанная речь", "Transcript"),
                    color = Color(0xFFD5DFEF), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(state.transcript, color = Color.White, fontSize = 15.sp,
                    modifier = Modifier.testTag("voice-transcript"))
                if (state.timerStarted) {
                    Text(trf("Таймер запущен · {0} мин", "Timer started · {0} min", state.timerMinutes ?: 0), color = Color.White)
                } else if (state.timerMinutes != null && onTimer != null) {
                    val confirm = trf("Запустить таймер · {0} мин", "Start timer · {0} min", state.timerMinutes)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(confirm, Modifier.weight(1f), fontSize = 14.sp, color = Color.White)
                        IslandMetalSend(confirm, enabled = true, reduced = reduced, onClick = onTimer)
                    }
                }
                state.error?.let { Text(errorText(it), color = Color.LightGray, fontSize = 13.sp) }
            }
            if (demo) VoiceField(VoicePhase.RESULT, palette, reduced, { 0f },
                Modifier.fillMaxWidth().height(16.dp), miniature = true)
        }
    }
}

@Composable
private fun VoiceControl(icon: ImageVector, label: String, reduced: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !reduced) .88f else 1f,
        if (reduced) snap() else spring(dampingRatio = .72f, stiffness = 620f), label = "Voice control press")
    IconButton(onClick, modifier = Modifier.size(48.dp), enabled = enabled, interactionSource = interaction) {
        Box(Modifier.size(34.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .background(Color.White.copy(alpha = if (pressed) .16f else .08f), CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = Color.White.copy(alpha = if (enabled) 1f else .50f), modifier = Modifier.size(18.dp))
        }
    }
}


@Composable
private fun VoiceStatus(phase: VoicePhase, demo: Boolean, reduced: Boolean) {
    val label = if (demo && phase == VoicePhase.IDLE) "Ask me anything…" else voiceStatus(phase)
    val modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("voice-status")
    if (phase == VoicePhase.THINKING && !reduced) {
        val transition = rememberInfiniteTransition(label = "Thinking text")
        val offset by transition.animateFloat(-38f, 140f, infiniteRepeatable(tween(1100)), label = "Light sweep")
        val density = LocalDensity.current
        val brush = Brush.linearGradient(listOf(Color(0xFFA8A9B1), Color.White, Color(0xFFA8A9B1)),
            start = Offset(with(density) { offset.dp.toPx() }, 0f),
            end = Offset(with(density) { (offset + 35f).dp.toPx() }, 0f))
        androidx.compose.material3.Text(label, modifier, style = TextStyle(
            brush = brush, fontSize = 15.sp, fontWeight = FontWeight.Medium))
    } else {
        Text(label, modifier, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

private fun Modifier.voiceTilt(demo: Boolean, reduced: Boolean): Modifier {
    if (reduced) return this
    return composed {
        var x by remember { mutableFloatStateOf(0f) }
        var y by remember { mutableFloatStateOf(0f) }
        val degrees = if (demo) 4f else 1f
        val pitch by animateFloatAsState(y * degrees, spring(stiffness = 720f), label = "Voice pitch")
        val yaw by animateFloatAsState(x * degrees, spring(stiffness = 720f), label = "Voice yaw")
        pointerInput(demo) {
            awaitPointerEventScope {
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointer = event.changes.firstOrNull()
                        if (pointer != null && size.width > 0 && size.height > 0 &&
                            event.type != PointerEventType.Exit &&
                            (pointer.pressed || demo && pointer.type == PointerType.Mouse)) {
                            x = (pointer.position.x / size.width * 2f - 1f).coerceIn(-1f, 1f)
                            y = (1f - pointer.position.y / size.height * 2f).coerceIn(-1f, 1f)
                        } else {
                            x = 0f
                            y = 0f
                        }
                    }
                } finally {
                    x = 0f
                    y = 0f
                }
            }
        }.graphicsLayer {
            rotationX = pitch
            rotationY = yaw
            cameraDistance = 12f * density
        }
    }
}

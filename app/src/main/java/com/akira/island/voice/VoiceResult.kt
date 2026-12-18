package com.akira.island.voice

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.tr
import com.akira.island.core.trf
import com.akira.island.island.IslandMetalSend
import com.akira.island.island.Text
import com.akira.island.pocket.saveToPocket

@Composable
internal fun VoiceResult(
    state: VoiceUi,
    palette: VoicePalette,
    reduced: Boolean,
    demo: Boolean,
    onTimer: (() -> Unit)?,
) {
    // Removing a turn drops its content and handlers synchronously. No outgoing card can still
    // receive a press or be announced during another user's session.
    val arrival = remember(state.id, reduced) { Animatable(if (reduced) 1f else 0f) }
    if (!reduced) LaunchedEffect(arrival) { arrival.animateTo(1f, spring(.78f, 520f)) }
    val reveal = Modifier.graphicsLayer {
        alpha = arrival.value.coerceIn(0f, 1f)
        translationY = (1f - arrival.value) * 9.dp.toPx() * if (demo) 1f else -1f
    }
    if (demo) {
        val shape = RoundedCornerShape(17.dp)
        Column(reveal.fillMaxWidth(.90f).clip(shape).background(Color(0xFF22252B)).border(.8.dp, VoiceInk.Edge, shape)) {
            Column(Modifier.padding(start = 13.dp, end = 13.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Агент", "Agent"), Modifier.background(VoiceInk.Aqua.copy(alpha = .13f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                    color = VoiceInk.Aqua, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                Text(state.transcript, Modifier.testTag("voice-transcript"), color = VoiceInk.Pearl, fontSize = 15.sp)
            }
            VoiceField(VoicePhase.RESULT, palette, reduced, { 0f }, Modifier.fillMaxWidth().height(16.dp), miniature = true)
        }
        return
    }
    val session = state.id ?: return
    key(session) {
        Column(reveal.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 4.dp)) {
            var expanded by remember { mutableStateOf(false) }
            var overflow by remember { mutableStateOf(false) }
            Text(state.transcript, Modifier.testTag("voice-transcript"), color = VoiceInk.Pearl, fontSize = 15.sp,
                lineHeight = 21.sp, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow })
            if (overflow || expanded) TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) tr("Свернуть", "Show less") else tr("Весь текст", "Show full transcript"),
                    color = VoiceInk.Aqua, fontSize = 13.sp)
            }
            if (state.timerStarted) {
                Text(trf("Таймер запущен · {0} мин", "Timer started · {0} min", state.timerMinutes),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = VoiceInk.Aqua, fontSize = 14.sp)
            } else if (state.timerMinutes != null && onTimer != null) {
                val confirm = trf("Запустить таймер · {0} мин", "Start timer · {0} min", state.timerMinutes)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(confirm, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = VoiceInk.Aqua)
                    IslandMetalSend(confirm, enabled = true, reduced = reduced, onClick = onTimer,
                        modifier = Modifier.testTag("voice-confirm-timer"))
                }
            }
            state.error?.let { Message(errorText(it)) }
            TranscriptActions(session, state.transcript, reduced)
        }
    }
}

@Composable
private fun TranscriptActions(session: VoiceSessionId, text: String, reduced: Boolean) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun current(): Boolean {
        val live = VoiceSession.state.value
        return live.id == session && live.phase == VoicePhase.RESULT && live.transcript == text && VoiceSession.allowed()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(modifier = Modifier.weight(1f, fill = false).heightIn(min = 48.dp).testTag("voice-save"),
            enabled = !saved,
            onClick = {
                if (!saved && current()) {
                    saved = runCatching { saveToPocket(context, text) }.getOrDefault(false)
                    problem = if (saved) null else tr("Не удалось сохранить в Карман.", "Couldn't save to Pocket.")
                }
            }) {
            Icon(if (saved) Icons.Rounded.Check else Icons.Rounded.BookmarkBorder, null,
                tint = VoiceInk.Aqua, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text(if (saved) tr("В Кармане", "Saved to Pocket") else tr("В Карман", "Save to Pocket"),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = VoiceInk.Aqua,
                fontSize = 13.sp, lineHeight = 17.sp)
        }
        VoiceControl(if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            if (copied) tr("Скопировано", "Copied") else tr("Скопировать текст", "Copy transcript"),
            reduced, onClick = {
                if (current()) {
                    copied = copyTranscript(context, text)
                    problem = if (copied) null else tr("Не удалось скопировать текст.", "Couldn't copy the transcript.")
                }
            }, modifier = Modifier.testTag("voice-copy"))
    }
    problem?.let { Message(it) }
}

@Composable
private fun Message(message: String) {
    Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = VoiceInk.Muted, fontSize = 13.sp)
}

private fun copyTranscript(context: Context, text: String): Boolean = runCatching {
    val clipboard = checkNotNull(context.getSystemService(ClipboardManager::class.java))
    val clip = ClipData.newPlainText(tr("Речь", "Transcript"), text)
    // ClipDescription.EXTRA_IS_SENSITIVE on API 33+, with the same key for older providers.
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    clipboard.setPrimaryClip(clip)
    true
}.getOrDefault(false)

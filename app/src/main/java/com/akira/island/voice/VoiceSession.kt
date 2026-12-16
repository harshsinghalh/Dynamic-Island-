package com.akira.island.voice

import android.content.Context
import android.content.Intent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.akira.island.core.Controls
import com.akira.island.core.IslandBus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

@JvmInline
internal value class VoiceSessionId(val value: Long)

internal enum class VoicePhase { IDLE, STARTING, PERMISSION, LISTENING, TRANSCRIBING, THINKING, RESULT, ERROR }
internal enum class VoiceError { UNAVAILABLE, DENIED, NO_SPEECH, CONNECTION, CAPTURE, TIMER_ACTIVE }

internal data class VoiceUi(
    val id: VoiceSessionId? = null,
    val phase: VoicePhase = VoicePhase.IDLE,
    val transcript: String = "",
    val timerMinutes: Int? = null,
    val timerStarted: Boolean = false,
    val error: VoiceError? = null,
) {
    val capturing: Boolean get() = when (phase) {
        VoicePhase.STARTING, VoicePhase.PERMISSION, VoicePhase.LISTENING, VoicePhase.TRANSCRIBING -> true
        else -> false
    }
}

/** All mutations are main-thread events. Every recognizer callback is scoped to its session. */
internal object VoiceSession {
    private var revision = 0L
    private var launchTimeout: Job? = null
    private val mutableState = MutableStateFlow(VoiceUi())
    val state = mutableState.asStateFlow()
    private val stopRequest = MutableStateFlow<VoiceSessionId?>(null)
    val requestedStop = stopRequest.asStateFlow()
    var rms by mutableFloatStateOf(0f)
        private set

    fun allowed(): Boolean = IslandBus.serviceRunning.value && IslandBus.overlayVisible.value &&
        IslandBus.expanded.value && IslandBus.screenOn.value && !IslandBus.locked.value &&
        !IslandBus.keyguard.value && IslandBus.calls.value.isEmpty() && IslandBus.reply.value == null

    fun available(context: Context): Boolean =
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    fun open(context: Context) {
        if (!allowed() || mutableState.value.capturing) return
        val id = VoiceSessionId(++revision)
        stopRequest.value = null
        rms = 0f
        mutableState.value = VoiceUi(id = id, phase = VoicePhase.STARTING)
        if (!available(context)) {
            fail(id, VoiceError.UNAVAILABLE)
            return
        }
        val intent = Intent(context, VoiceCaptureActivity::class.java)
            .putExtra(VoiceCaptureActivity.SESSION, id.value)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isFailure) {
            fail(id, VoiceError.UNAVAILABLE)
        } else {
            launchTimeout = IslandBus.scope.launch {
                delay(8_000)
                fail(id, VoiceError.UNAVAILABLE)
            }
        }
    }

    fun hostReady(id: VoiceSessionId) {
        if (owns(id)) stopLaunchTimeout()
    }

    private fun stopLaunchTimeout() {
        launchTimeout?.cancel()
        launchTimeout = null
    }

    fun owns(id: VoiceSessionId): Boolean = mutableState.value.id == id && mutableState.value.capturing

    fun move(id: VoiceSessionId, phase: VoicePhase) {
        if (!owns(id)) return
        val current = mutableState.value.phase
        val followsCurrent = when (phase) {
            VoicePhase.PERMISSION -> current == VoicePhase.STARTING
            VoicePhase.STARTING -> current == VoicePhase.PERMISSION
            VoicePhase.LISTENING -> current == VoicePhase.STARTING
            VoicePhase.TRANSCRIBING -> current == VoicePhase.STARTING || current == VoicePhase.LISTENING
            else -> false
        }
        if (followsCurrent) {
            if (phase != VoicePhase.LISTENING) rms = 0f
            mutableState.value = mutableState.value.copy(phase = phase)
        }
    }

    fun stop(id: VoiceSessionId) {
        if (mutableState.value.id != id || mutableState.value.phase != VoicePhase.LISTENING) return
        move(id, VoicePhase.TRANSCRIBING)
        stopRequest.value = id
    }

    fun level(id: VoiceSessionId, db: Float) {
        if (owns(id) && mutableState.value.phase == VoicePhase.LISTENING && db.isFinite()) {
            rms = ((db - 1f) / 10f).coerceIn(0f, 1f)
        }
    }

    fun deliver(id: VoiceSessionId, text: String) {
        if (!owns(id)) return
        if (!allowed()) {
            cancel(id)
            return
        }
        val clean = text.trim().take(1600)
        if (clean.isEmpty()) {
            fail(id, VoiceError.NO_SPEECH)
            return
        }
        rms = 0f
        mutableState.value = VoiceUi(id, VoicePhase.RESULT, clean, VoiceActions.timerMinutes(clean))
    }

    fun fail(id: VoiceSessionId, error: VoiceError) {
        if (!owns(id)) return
        rms = 0f
        stopLaunchTimeout()
        mutableState.value = VoiceUi(id, VoicePhase.ERROR, error = error)
    }

    fun cancel(id: VoiceSessionId? = null) {
        if (id != null && mutableState.value.id != id) return
        stopLaunchTimeout()
        stopRequest.value = null
        rms = 0f
        mutableState.value = VoiceUi()
    }

    fun confirmTimer(id: VoiceSessionId) {
        val current = mutableState.value
        if (!allowed() || current.id != id || current.phase != VoicePhase.RESULT || current.timerStarted) return
        val minutes = current.timerMinutes ?: return
        if (IslandBus.timer.value != null) {
            mutableState.value = current.copy(error = VoiceError.TIMER_ACTIVE)
            return
        }
        Controls.startTimer(minutes)
        mutableState.value = current.copy(timerStarted = true, error = null)
    }
}

/** A narrow local action resolver. The transcript is always shown before confirmation. */
internal object VoiceActions {
    private val english = Regex("""(?:please )?(?:set|start) (?:a )?(?:timer for ([a-z -]+|[0-9]{1,2}) minutes?|([a-z -]+|[0-9]{1,2})[ -]minutes? timer)(?: please)?""")
    private val russian = Regex("""(?:пожалуйста )?(?:поставь|установи|запусти) таймер на ([0-9]{1,2}) минут(?:у|ы)?""")
    private val units = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
        "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    fun timerMinutes(text: String): Int? {
        val normalized = text.lowercase(Locale.ROOT).trim().trimEnd('.', '!', '?')
            .replace(Regex("[,\\s]+"), " ")
        val number = english.matchEntire(normalized)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
            ?: russian.matchEntire(normalized)?.groupValues?.get(1) ?: return null
        return (number.toIntOrNull() ?: englishNumber(number))?.takeIf { it in 1..99 }
    }

    private fun englishNumber(text: String): Int? {
        units.indexOf(text).takeIf { it >= 0 }?.let { return it }
        val words = text.trim().split(Regex("[ -]+"))
        if (words.size !in 1..2) return null
        val tensIndex = tens.indexOf(words.first())
        if (tensIndex < 0) return null
        val unit = if (words.size == 1) 0 else units.indexOf(words[1]).takeIf { it in 1..9 } ?: return null
        return (tensIndex + 2) * 10 + unit
    }
}

package com.akira.island.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.speech.SpeechRecognizer
import com.akira.island.core.Controls
import com.akira.island.core.IslandBus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@JvmInline
internal value class VoiceSessionId(val value: Long)

internal enum class VoicePhase { IDLE, STARTING, PERMISSION, LISTENING, TRANSCRIBING, THINKING, RESULT, ERROR }
internal enum class VoiceError { UNAVAILABLE, DENIED, NO_SPEECH, CONNECTION, CAPTURE, MODEL, BUSY, TIMEOUT, TIMER_ACTIVE, TIMER_FAILED }
internal enum class SpeechRoute { ON_DEVICE, SYSTEM }

internal data class VoiceUi(
    val id: VoiceSessionId? = null,
    val phase: VoicePhase = VoicePhase.IDLE,
    val transcript: String = "",
    val timerMinutes: Int? = null,
    val timerStarted: Boolean = false,
    val error: VoiceError? = null,
    val partial: String = "",
    val route: SpeechRoute? = null,
    val stopRequested: Boolean = false,
) {
    val capturing: Boolean get() = when (phase) {
        VoicePhase.STARTING, VoicePhase.PERMISSION, VoicePhase.LISTENING, VoicePhase.TRANSCRIBING -> true
        else -> false
    }

    fun owns(session: VoiceSessionId) = id == session && capturing

    fun advance(session: VoiceSessionId, next: VoicePhase): VoiceUi {
        if (!owns(session)) return this
        val valid = when (next) {
            VoicePhase.PERMISSION -> phase == VoicePhase.STARTING
            VoicePhase.STARTING -> phase == VoicePhase.PERMISSION
            VoicePhase.LISTENING -> phase == VoicePhase.STARTING
            VoicePhase.TRANSCRIBING -> phase == VoicePhase.STARTING || phase == VoicePhase.LISTENING
            else -> false
        }
        return if (valid) copy(phase = next) else this
    }

    fun withPartial(session: VoiceSessionId, text: String): VoiceUi {
        if (!owns(session) || phase != VoicePhase.LISTENING) return this
        val draft = text.trim().takeLast(240)
        return if (draft.isEmpty() || draft == partial) this else copy(partial = draft)
    }

    fun requestStop(session: VoiceSessionId): VoiceUi =
        if (owns(session) && phase == VoicePhase.LISTENING) copy(phase = VoicePhase.TRANSCRIBING, stopRequested = true)
        else this

    fun withFinal(session: VoiceSessionId, text: String): VoiceUi {
        if (!owns(session) || phase == VoicePhase.PERMISSION) return this
        val clean = text.trim()
        if (clean.isEmpty()) return failed(session, VoiceError.NO_SPEECH)
        return VoiceUi(id, VoicePhase.RESULT, clean, VoiceActions.timerMinutes(clean), route = route)
    }

    fun failed(session: VoiceSessionId, cause: VoiceError): VoiceUi =
        if (owns(session)) VoiceUi(id, VoicePhase.ERROR, error = cause, route = route) else this

    fun confirmedMinutes(session: VoiceSessionId): Int? =
        timerMinutes?.takeIf { id == session && phase == VoicePhase.RESULT && !timerStarted && it in 1..99 }

    /** Called only by the confirmation gesture. The domain reports whether a timer actually started. */
    fun confirmTimer(session: VoiceSessionId, occupied: Boolean, start: (Int) -> Boolean): VoiceUi {
        val minutes = confirmedMinutes(session) ?: return this
        if (occupied) return copy(error = VoiceError.TIMER_ACTIVE)
        val started = runCatching { start(minutes) }.getOrDefault(false)
        return copy(timerStarted = started, error = if (started) null else VoiceError.TIMER_FAILED)
    }
}

/** Provider RMS is optional and uncalibrated. Learn a range per capture, including negative scales. */
internal class SpeechLevels {
    private var floor = Float.POSITIVE_INFINITY
    private var peak = Float.NEGATIVE_INFINITY
    private var lastSample = -1L
    private var normalized = 0f

    fun sample(db: Float, nowMs: Long) {
        if (!db.isFinite()) return
        val value = db.coerceIn(-120f, 120f)
        // A quiet passage lets a previous outlier decay. A single constant reading isn't a signal.
        val seconds = if (lastSample < 0) 0f else (nowMs - lastSample).coerceIn(0L, 1000L) / 1000f
        floor = minOf(value, floor + seconds * .45f)
        peak = maxOf(value, peak - seconds * 1.2f)
        val span = (peak - floor).coerceAtLeast(1.5f)
        normalized = (((value - floor) / span - .12f) / .88f).coerceIn(0f, 1f)
        lastSample = nowMs
    }

    fun read(nowMs: Long): Float {
        // Never freeze at a loud sample if a provider stops reporting. VoiceField keeps a low,
        // purely decorative listening ripple even at zero. The recording dot is independent.
        if (lastSample < 0) return 0f
        return normalized * (1f - (nowMs - lastSample - 160L).coerceIn(0L, 240L) / 240f)
    }
}

/** Only the foreground activity owns a recognizer. Main-thread events carry their original id. */
internal object VoiceSession {
    private var revision = 0L
    private var launchTimeout: Job? = null
    private val mutableState = MutableStateFlow(VoiceUi())
    val state = mutableState.asStateFlow()
    private var levels = SpeechLevels()
    // Sampled by the draw clock. No recomposition or StateFlow traffic for audio updates.
    val rms: Float get() = if (state.value.phase == VoicePhase.LISTENING) levels.read(SystemClock.elapsedRealtime()) else 0f

    fun allowed(): Boolean = IslandBus.serviceRunning.value && IslandBus.overlayVisible.value &&
        IslandBus.expanded.value && IslandBus.screenOn.value && !IslandBus.locked.value &&
        !IslandBus.keyguard.value && IslandBus.calls.value.isEmpty() && IslandBus.reply.value == null &&
        IslandBus.ringingAlarms.value.isEmpty() && IslandBus.timer.value?.ringing != true

    fun hasSystemSpeech(context: Context): Boolean =
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    fun preferredRoute(context: Context): SpeechRoute? = when {
        Build.VERSION.SDK_INT >= 31 &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false) -> SpeechRoute.ON_DEVICE
        hasSystemSpeech(context) -> SpeechRoute.SYSTEM
        else -> null
    }

    fun available(context: Context): Boolean = preferredRoute(context) != null

    fun open(context: Context) = launch(context, preferredRoute(context))

    /** Do not silently send audio to a different provider when a local model is missing. */
    fun retryWithSystem(context: Context, id: VoiceSessionId) {
        val current = state.value
        if (current.id != id || current.phase != VoicePhase.ERROR || current.route != SpeechRoute.ON_DEVICE) return
        launch(context, SpeechRoute.SYSTEM.takeIf { hasSystemSpeech(context) })
    }

    private fun launch(context: Context, route: SpeechRoute?) {
        if (!allowed() || state.value.capturing) return
        val id = VoiceSessionId(++revision)
        levels = SpeechLevels()
        mutableState.value = VoiceUi(id = id, phase = VoicePhase.STARTING, route = route)
        if (route == null) {
            fail(id, VoiceError.UNAVAILABLE)
            return
        }
        // Some devices block activity launches from an overlay without throwing.
        launchTimeout = IslandBus.scope.launch {
            delay(8_000)
            fail(id, VoiceError.UNAVAILABLE)
        }
        val intent = Intent(context, VoiceCaptureActivity::class.java)
            .putExtra(VoiceCaptureActivity.SESSION, id.value)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isFailure) fail(id, VoiceError.UNAVAILABLE)
    }

    fun claimHost(id: VoiceSessionId): Boolean {
        if (!owns(id) || launchTimeout == null) return false
        stopLaunchTimeout()
        return true
    }

    private fun stopLaunchTimeout() {
        launchTimeout?.cancel()
        launchTimeout = null
    }

    fun owns(id: VoiceSessionId): Boolean = state.value.owns(id)

    fun move(id: VoiceSessionId, phase: VoicePhase) {
        mutableState.value = state.value.advance(id, phase)
    }

    fun stop(id: VoiceSessionId) {
        mutableState.value = state.value.requestStop(id)
    }

    fun partial(id: VoiceSessionId, text: String) {
        mutableState.value = state.value.withPartial(id, text)
    }

    fun level(id: VoiceSessionId, db: Float) {
        if (owns(id) && state.value.phase == VoicePhase.LISTENING) levels.sample(db, SystemClock.elapsedRealtime())
    }

    fun deliver(id: VoiceSessionId, text: String) {
        if (owns(id)) complete(id, state.value.withFinal(id, text))
    }

    fun fail(id: VoiceSessionId, error: VoiceError) {
        if (owns(id)) complete(id, state.value.failed(id, error))
    }

    private fun complete(id: VoiceSessionId, next: VoiceUi) {
        if (!allowed()) {
            cancel(id)
            return
        }
        if (next.capturing) return
        stopLaunchTimeout()
        // Give the user the configured auto-collapse interval to read and act, even after a long turn.
        IslandBus.lastTouch = SystemClock.elapsedRealtime()
        mutableState.value = next
    }

    fun cancel(id: VoiceSessionId? = null) {
        if (id != null && state.value.id != id) return
        stopLaunchTimeout()
        mutableState.value = VoiceUi()
    }

    fun confirmTimer(id: VoiceSessionId) {
        if (!allowed()) return
        val current = state.value
        val next = current.confirmTimer(id, occupied = IslandBus.timer.value != null) { minutes ->
            Controls.startTimer(minutes)
            val timer = IslandBus.timer.value
            timer != null && timer.totalMs == minutes * 60_000L && !timer.paused && !timer.ringing
        }
        mutableState.compareAndSet(current, next)
    }
}

package com.akira.island.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.akira.island.core.IslandBus
import com.akira.island.core.LangScope
import com.akira.island.core.tr
import com.akira.island.data.SettingsRepo
import com.akira.island.island.IslandTheme
import com.akira.island.island.Text
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The visible, user-initiated microphone owner. The accessibility service renders and cancels it. */
class VoiceCaptureActivity : ComponentActivity() {
    private val id by lazy { VoiceSessionId(intent.getLongExtra(SESSION, -1)) }
    private var claimed = false
    private var resumed = false
    private var closed = false
    private var waitingForPermission = false
    private var engine: SpeechCapture? = null
    private var timeout: Job? = null

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        waitingForPermission = false
        when {
            !active() -> close()
            !granted -> fail(VoiceError.DENIED)
            else -> {
                deadline(8_000, VoiceError.TIMEOUT)
                startWhenReady()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated task must never resume a previous user's microphone session.
        if (savedInstanceState != null || !VoiceSession.claimHost(id)) {
            finish()
            return
        }
        claimed = true
        if (!active()) {
            close()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onBackPressedDispatcher.addCallback(this) { close() }
        setContent {
            IslandTheme {
                LangScope {
                    val current by VoiceSession.state.collectAsState()
                    if (current.owns(id)) CaptureStrip(current.phase, current.route,
                        onStop = { VoiceSession.stop(id) }, onCancel = ::close)
                }
            }
        }

        deadline(8_000, VoiceError.TIMEOUT)
        lifecycleScope.launch {
            val visible = combine(IslandBus.expanded, IslandBus.overlayVisible, IslandBus.screenOn,
                IslandBus.locked, IslandBus.keyguard) { expanded, visible, screen, locked, keyguard ->
                expanded && visible && screen && !locked && !keyguard
            }
            val uninterrupted = combine(IslandBus.serviceRunning, IslandBus.calls, IslandBus.reply,
                IslandBus.ringingAlarms, IslandBus.timer) { service, calls, reply, alarms, timer ->
                service && calls.isEmpty() && reply == null && alarms.isEmpty() && timer?.ringing != true
            }
            combine(visible, uninterrupted) { shown, safe -> shown && safe }.collect { if (!it) close() }
        }
        lifecycleScope.launch {
            // Partial text must not restart the timeout or send a second stopListening request.
            VoiceSession.state.map { if (it.owns(id)) it.phase else null }.distinctUntilChanged().collect { phase ->
                when (phase) {
                    null -> finishCapture()
                    VoicePhase.LISTENING -> {
                        timeout?.cancel()
                        timeout = lifecycleScope.launch {
                            delay(35_000)
                            if (active()) VoiceSession.stop(id) else close()
                        }
                    }
                    VoicePhase.TRANSCRIBING -> {
                        deadline(8_000, VoiceError.TIMEOUT)
                        if (VoiceSession.state.value.stopRequested && active()) {
                            if (runCatching { checkNotNull(engine).stop() }.isFailure) fail(VoiceError.CAPTURE)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun active() = claimed && !closed && !isFinishing && VoiceSession.owns(id) && VoiceSession.allowed()

    private fun deadline(ms: Long, error: VoiceError) {
        timeout?.cancel()
        timeout = lifecycleScope.launch {
            delay(ms)
            fail(error)
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        resumed = true
        startWhenReady()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) startWhenReady()
        else if (engine != null && VoiceSession.owns(id)) close()
    }

    private fun startWhenReady() {
        if (!claimed || closed || !resumed || waitingForPermission || engine != null || !hasWindowFocus()) return
        if (!active()) {
            close()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            waitingForPermission = true
            timeout?.cancel()
            VoiceSession.move(id, VoicePhase.PERMISSION)
            runCatching { permission.launch(Manifest.permission.RECORD_AUDIO) }.onFailure { fail(VoiceError.DENIED) }
            return
        }

        // The selected speech service manages audio focus. Never race it with a parallel recorder.
        val audio = getSystemService(AudioManager::class.java)
        if (audio?.mode == AudioManager.MODE_IN_CALL || audio?.mode == AudioManager.MODE_IN_COMMUNICATION) {
            fail(VoiceError.BUSY)
            return
        }
        if (audio?.isMicrophoneMute == true) {
            fail(VoiceError.CAPTURE)
            return
        }
        val route = VoiceSession.state.value.route ?: return fail(VoiceError.UNAVAILABLE)
        VoiceSession.move(id, VoicePhase.STARTING)
        deadline(8_000, VoiceError.TIMEOUT)
        try {
            val capture = AndroidSpeechCapture(this, route)
            engine = capture
            capture.start(listener)
        } catch (_: SecurityException) {
            fail(VoiceError.DENIED)
        } catch (_: RuntimeException) {
            fail(VoiceError.UNAVAILABLE)
        }
    }

    override fun onPause() {
        resumed = false
        if (!waitingForPermission) close()
        super.onPause()
    }

    override fun onStop() {
        if (!waitingForPermission) close()
        super.onStop()
    }

    override fun onDestroy() {
        close()
        super.onDestroy()
    }

    private fun listening() {
        if (!active() || VoiceSession.state.value.phase != VoicePhase.STARTING) return
        VoiceSession.move(id, VoicePhase.LISTENING)
        haptic(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun haptic(effect: Int) {
        if (SettingsRepo.current.haptics) window.decorView.performHapticFeedback(effect)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = listening()
        override fun onBeginningOfSpeech() = listening()
        override fun onRmsChanged(rmsdB: Float) {
            if (!closed) VoiceSession.level(id, rmsdB)
        }
        override fun onEndOfSpeech() {
            if (active()) VoiceSession.move(id, VoicePhase.TRANSCRIBING)
        }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults.bestText()
            if (text.isBlank() || !active()) return
            listening()
            VoiceSession.partial(id, text)
        }
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onResults(results: Bundle?) {
            if (!active()) return close()
            val text = results.bestText()
            if (text.isBlank()) return fail(VoiceError.NO_SPEECH)
            if (Build.VERSION.SDK_INT >= 30) haptic(HapticFeedbackConstants.CONFIRM)
            VoiceSession.deliver(id, text)
            finishCapture()
        }

        override fun onError(error: Int) {
            if (closed) return
            fail(when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceError.DENIED
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceError.NO_SPEECH
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER,
                SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> VoiceError.CONNECTION
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceError.MODEL
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> VoiceError.BUSY
                SpeechRecognizer.ERROR_AUDIO -> VoiceError.CAPTURE
                else -> VoiceError.UNAVAILABLE
            })
        }
    }

    private fun Bundle?.bestText() = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        ?.firstOrNull { !it.isNullOrBlank() }.orEmpty()

    private fun fail(error: VoiceError) {
        if (!active()) return close()
        if (Build.VERSION.SDK_INT >= 30) haptic(HapticFeedbackConstants.REJECT)
        VoiceSession.fail(id, error)
        finishCapture()
    }

    private fun close() {
        if (!claimed || closed) return
        if (VoiceSession.owns(id)) VoiceSession.cancel(id)
        finishCapture()
    }

    private fun finishCapture() {
        if (closed) return
        closed = true
        timeout?.cancel()
        timeout = null
        engine?.close()
        engine = null
        if (!isFinishing) finish()
    }

    companion object {
        internal const val SESSION = "voice_session"
    }
}

@Composable
private fun CaptureStrip(phase: VoicePhase, route: SpeechRoute?, onStop: () -> Unit, onCancel: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.matchParentSize().clearAndSetSemantics {}
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onCancel))
        Row(Modifier.safeDrawingPadding().padding(16.dp).widthIn(max = 420.dp).fillMaxWidth()
            .background(VoiceInk.Shell, RoundedCornerShape(24.dp)).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(voiceStatus(phase), color = VoiceInk.Pearl, fontSize = 15.sp)
                if (route != null) Text(route.label(), color = VoiceInk.Muted, fontSize = 12.sp)
            }
            if (phase == VoicePhase.LISTENING) IconButton(onClick = onStop,
                modifier = Modifier.size(48.dp).background(VoiceInk.Aqua.copy(alpha = .13f), CircleShape)) {
                Icon(Icons.Rounded.Stop, tr("Завершить запись", "Finish speaking"), tint = VoiceInk.Aqua)
            }
            IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, tr("Отмена", "Cancel"), tint = VoiceInk.Pearl)
            }
        }
    }
}

private interface SpeechCapture : AutoCloseable {
    fun start(listener: RecognitionListener)
    fun stop()
}

private class AndroidSpeechCapture(context: Context, private val route: SpeechRoute) : SpeechCapture {
    private val recognizer = if (route == SpeechRoute.ON_DEVICE && Build.VERSION.SDK_INT >= 31) {
        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
    } else {
        check(route == SpeechRoute.SYSTEM)
        SpeechRecognizer.createSpeechRecognizer(context)
    }

    override fun start(listener: RecognitionListener) {
        recognizer.setRecognitionListener(listener)
        recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Keep the recognizer's spoken-language preference independent of the app UI language.
            if (route == SpeechRoute.ON_DEVICE) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        })
    }

    override fun stop() { recognizer.stopListening() }

    override fun close() {
        runCatching { recognizer.cancel() }
        runCatching { recognizer.destroy() }
    }
}

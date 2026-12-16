package com.akira.island.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.akira.island.core.IslandBus
import com.akira.island.core.LangScope
import com.akira.island.core.tr
import com.akira.island.ui.IslandTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The visible, user-initiated microphone owner. The accessibility service renders and cancels it. */
class VoiceCaptureActivity : ComponentActivity() {
    private val id by lazy { VoiceSessionId(intent.getLongExtra(SESSION, -1)) }
    private var engine: SpeechCapture? = null
    private var timeout: Job? = null
    private var waitingForPermission = false

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        waitingForPermission = false
        if (!VoiceSession.owns(id) || !VoiceSession.allowed()) {
            close()
        } else if (!granted) {
            fail(VoiceError.DENIED)
        } else if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && hasWindowFocus()) {
            startWhenReady()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!VoiceSession.owns(id) || !VoiceSession.allowed() || savedInstanceState != null) {
            close()
            return
        }

        VoiceSession.hostReady(id)
        setContent {
            IslandTheme {
                LangScope {
                    val current by VoiceSession.state.collectAsState()
                    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp), contentAlignment = Alignment.BottomCenter) {
                        Row(
                            Modifier.fillMaxWidth().widthIn(max = 440.dp)
                                .background(Color(0xFF191C23), RoundedCornerShape(20.dp)).padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(voiceStatus(current.phase), Modifier.weight(1f), color = Color.White)
                            Button(onClick = { close() }) { Text(tr("Отмена", "Cancel")) }
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            combine(IslandBus.expanded, IslandBus.overlayVisible, IslandBus.screenOn, IslandBus.locked, IslandBus.keyguard) { _, _, _, _, _ -> VoiceSession.allowed() }
                .collect { if (!it) close() }
        }
        lifecycleScope.launch {
            VoiceSession.requestedStop.collect { request ->
                if (request == id && VoiceSession.owns(id)) {
                    if (runCatching { engine?.stop() }.isFailure) fail(VoiceError.CAPTURE)
                }
            }
        }
        lifecycleScope.launch {
            combine(IslandBus.calls, IslandBus.reply, VoiceSession.state) { _, _, state ->
                VoiceSession.allowed() && state.id == id && state.capturing
            }.collect { if (!it) {
                if (VoiceSession.owns(id)) close() else finishCapture()
            } }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        startWhenReady()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) startWhenReady()
    }

    private fun startWhenReady() {
        if (isFinishing || waitingForPermission || engine != null) return
        if (!VoiceSession.owns(id) || !VoiceSession.allowed()) {
            close()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            waitingForPermission = true
            VoiceSession.move(id, VoicePhase.PERMISSION)
            permission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        VoiceSession.move(id, VoicePhase.STARTING)
        val started = runCatching {
            engine = AndroidSpeechCapture(this, listener)
            engine?.start()
        }.isSuccess
        if (!started) fail(VoiceError.UNAVAILABLE)
        else timeout = lifecycleScope.launch {
            delay(35_000)
            fail(VoiceError.NO_SPEECH)
        }
    }

    override fun onPause() {
        super.onPause()
        if (!waitingForPermission && VoiceSession.owns(id)) close()
    }

    override fun onStop() {
        if (!waitingForPermission && VoiceSession.owns(id)) close()
        super.onStop()
    }

    override fun onDestroy() {
        release()
        if (VoiceSession.owns(id)) VoiceSession.cancel(id)
        super.onDestroy()
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!VoiceSession.owns(id) || !VoiceSession.allowed()) return
            VoiceSession.move(id, VoicePhase.LISTENING)
            window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }

        override fun onBeginningOfSpeech() { VoiceSession.move(id, VoicePhase.LISTENING) }
        override fun onRmsChanged(rmsdB: Float) { VoiceSession.level(id, rmsdB) }
        override fun onEndOfSpeech() { VoiceSession.move(id, VoicePhase.TRANSCRIBING) }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onResults(results: Bundle?) {
            if (!VoiceSession.owns(id)) return
            VoiceSession.deliver(id, results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
            finishCapture()
        }

        override fun onError(error: Int) {
            fail(when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceError.DENIED
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceError.NO_SPEECH
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> VoiceError.CONNECTION
                else -> VoiceError.CAPTURE
            })
        }
    }

    private fun fail(error: VoiceError) {
        VoiceSession.fail(id, error)
        finishCapture()
    }

    private fun close() {
        VoiceSession.cancel(id)
        finishCapture()
    }

    private fun finishCapture() {
        release()
        if (!isFinishing) finish()
    }

    private fun release() {
        timeout?.cancel()
        timeout = null
        val capture = engine
        engine = null
        capture?.close()
    }

    companion object {
        internal const val SESSION = "voice_session"
    }
}

private interface SpeechCapture : AutoCloseable {
    fun start()
    fun stop()
}

private class AndroidSpeechCapture(context: Context, listener: RecognitionListener) : SpeechCapture {
    private val recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply { setRecognitionListener(listener) }

    override fun start() {
        recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        })
    }

    override fun stop() { recognizer.stopListening() }

    override fun close() {
        runCatching { recognizer.cancel() }
        runCatching { recognizer.destroy() }
    }
}

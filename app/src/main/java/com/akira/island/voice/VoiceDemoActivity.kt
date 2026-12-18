package com.akira.island.voice

import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.akira.island.core.LangScope
import com.akira.island.core.tr
import com.akira.island.core.trf
import com.akira.island.data.SettingsRepo
import com.akira.island.island.IslandMetalSend
import com.akira.island.island.IslandTheme
import com.akira.island.island.Text
import com.akira.island.island.PreviewScene
import com.akira.island.ui.screens.SettingsPreview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Safe to launch before setup. No service, microphone permission or production action binding. */
class VoiceDemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IslandTheme {
                LangScope {
                    val settings by SettingsRepo.state.collectAsState()
                    val saver = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
                    val reduced = rememberReducedIslandMotion(settings.forPowerSave(saver).reduceEffects)
                    val initial = VoicePalette.entries.firstOrNull { it.name == settings.voicePalette } ?: VoicePalette.RAINBOW
                    AnimationDemo(reduced, initial, onBack = { finish() })
                }
            }
        }
    }
}

private class DemoPlayback(private val scope: CoroutineScope) {
    private var playback: Job? = null
    private var started = 0L
    var state by mutableStateOf(VoiceUi())
        private set

    fun show(phase: VoicePhase) {
        playback?.cancel()
        playback = null
        started = SystemClock.uptimeMillis()
        state = when (phase) {
            VoicePhase.RESULT -> sampleResult()
            VoicePhase.ERROR -> VoiceUi(phase = phase, error = VoiceError.NO_SPEECH)
            else -> VoiceUi(phase = phase)
        }
    }

    private fun sampleResult() = VoiceUi(phase = VoicePhase.RESULT, transcript = tr(
        "Поставь таймер на десять минут и напомни…", "Set a timer for ten minutes and remind…"))

    fun play(skipSpeech: Boolean = false) {
        show(if (skipSpeech) VoicePhase.TRANSCRIBING else VoicePhase.LISTENING)
        playback = scope.launch {
            if (!skipSpeech) {
                delay(3_600)
                state = VoiceUi(phase = VoicePhase.TRANSCRIBING)
            }
            delay(360)
            state = VoiceUi(phase = VoicePhase.THINKING)
            delay(1_200)
            state = sampleResult()
            playback = null
        }
    }

    // Simulated syllables sampled by the same clock as the real field. No synthetic RMS producer,
    // and no state write per sample. Holding the listening stage loops the identical phrase.
    private val envelope = floatArrayOf(
        .01f, .12f, .73f, .87f, .20f, .04f, .64f, .96f, .5f, .27f, .06f, .03f,
        .17f, .77f, .39f, .66f, .29f, .02f, .04f, .42f, .91f, .54f, .12f, .32f,
        .72f, .38f, .22f, .15f, .49f, .89f, .72f, .21f, .08f, .05f, .01f, .01f,
    )
    fun level(): Float {
        val position = (SystemClock.uptimeMillis() - started) % 3_600L / 100f
        val index = position.toInt()
        val from = envelope[index]
        return from + (envelope[(index + 1) % envelope.size] - from) * (position - index)
    }
}

@Composable
private fun AnimationDemo(reduced: Boolean, initial: VoicePalette, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var palette by rememberSaveable { mutableStateOf(initial) }
    Surface(color = Color(0xFF0E0E0F), modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 452.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Демо анимаций", "Animation demo"), Modifier.weight(1f),
                        color = VoiceInk.Pearl, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onBack) { Text(tr("Готово", "Done"), color = VoiceInk.Aqua) }
                }
                Row(Modifier.fillMaxWidth().selectableGroup().background(VoiceInk.Shell, RoundedCornerShape(18.dp)),
                    verticalAlignment = Alignment.CenterVertically) {
                    for (item in 0..2) {
                        val selected = item == tab
                        Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (selected) VoiceInk.Aqua.copy(alpha = .13f) else Color.Transparent)
                            .selectable(selected, role = Role.Tab) { tab = item }.padding(8.dp),
                            contentAlignment = Alignment.Center) {
                            Text(when (item) {
                                0 -> tr("Голос", "Voice")
                                1 -> tr("Остров", "Island")
                                else -> tr("Металл", "Metal")
                            },
                                color = if (selected) VoiceInk.Aqua else VoiceInk.Muted, fontSize = 15.sp)
                        }
                    }
                }
                when (tab) {
                    0 -> VoiceSpecimen(reduced, palette, onPalette = { palette = it })
                    1 -> IslandSpecimen()
                    else -> MetalDemo(reduced)
                }
            }
        }
    }
}

@Composable
internal fun IslandSpecimen(initial: PreviewScene = PreviewScene.MUSIC) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    var scene by rememberSaveable { mutableStateOf(initial) }
    SettingsPreview(card = expanded, scene = scene, onScene = { scene = it },
        onExpand = { expanded = !expanded }, largePreview = true)
    Text(tr("Это пример. Кнопки не управляют телефоном.",
        "Sample activities only. Playback and device controls are disabled here."),
        Modifier.fillMaxWidth(), color = VoiceInk.Muted, fontSize = 13.sp)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceSpecimen(reduced: Boolean, palette: VoicePalette, onPalette: (VoicePalette) -> Unit) {
    val scope = rememberCoroutineScope()
    val demo = remember(scope) { DemoPlayback(scope) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { demo.show(VoicePhase.IDLE) }
    val phase = demo.state.phase
    Text(tr("Имитация речи · микрофон выключен", "Simulated speech · microphone off"),
        Modifier.fillMaxWidth(), color = VoiceInk.Muted, fontSize = 13.sp)
    VoicePanel(demo.state, palette, reduced, onPalette,
        onMic = { demo.play() }, onClose = { demo.show(VoicePhase.IDLE) },
        onStop = { demo.play(skipSpeech = true) },
        level = demo::level, demo = true,
    )
    TextButton(onClick = { demo.play() }, modifier = Modifier.testTag("voice-play-demo")) {
        Icon(Icons.Rounded.PlayArrow, null, tint = VoiceInk.Aqua)
        Spacer(Modifier.width(5.dp))
        Text(if (phase == VoicePhase.IDLE) tr("Запустить демо", "Play demo") else tr("Сначала", "Replay demo"),
            color = VoiceInk.Aqua, fontWeight = FontWeight.Medium)
    }
    Text(tr("Показать этап", "Preview a stage"), Modifier.fillMaxWidth(), color = VoiceInk.Muted, fontSize = 13.sp)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (stage in listOf(VoicePhase.LISTENING, VoicePhase.TRANSCRIBING, VoicePhase.THINKING, VoicePhase.RESULT, VoicePhase.ERROR)) {
            val selected = stage == phase
            val title = when (stage) {
                VoicePhase.RESULT -> tr("Ответ", "Result")
                VoicePhase.ERROR -> tr("Ошибка", "Error")
                else -> voiceStatus(stage).removeSuffix("…")
            }
            Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                .background(if (selected) VoiceInk.Aqua.copy(alpha = .12f) else Color.Transparent)
                .selectable(selected, role = Role.RadioButton) { demo.show(stage) }.padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center) {
                Text(title, color = if (selected) VoiceInk.Aqua else VoiceInk.Pearl, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun MetalDemo(reduced: Boolean) {
    val gradient = remember {
        Brush.verticalGradient(0f to Color(0xFFA7AFBE), .40f to Color(0xFFF7FAFF),
            .48f to Color(0xFF768195), .62f to Color(0xFFDEE8F5), 1f to Color(0xFF98A7BD))
    }
    var menu by remember { mutableStateOf(false) }
    var static by remember { mutableStateOf(false) }
    var fallback by remember { mutableStateOf(false) }
    var pressed by remember { mutableIntStateOf(0) }
    val auto = tr("Авто", "Auto")
    val fixed = tr("Без движения", "Static")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().background(VoiceInk.Shell, RoundedCornerShape(24.dp)).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f, fill = false)) {
                TextButton(onClick = { menu = true }, modifier = Modifier.border(.9.dp, gradient, RoundedCornerShape(50))) {
                    Text((if (static) fixed else auto) + " ⌄", color = VoiceInk.Pearl)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    for (value in listOf(false, true)) {
                        DropdownMenuItem(text = { Text(if (value) fixed else auto) }, onClick = {
                            static = value
                            menu = false
                        })
                    }
                }
            }
            IslandMetalSend(tr("Пробное нажатие", "Send sample"), enabled = true, reduced = reduced,
                onClick = { pressed++ }, staticRim = fallback || static)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Живой режим", "Live mode"), Modifier.weight(1f, fill = false), color = VoiceInk.Muted, fontSize = 17.sp)
            Text(tr("Новое", "New"), Modifier.background(gradient, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
                color = Color(0xFF15181B), fontWeight = FontWeight.Medium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(tr("План", "Plan"), color = Color(0xFF92949B), fontSize = 34.sp)
            androidx.compose.material3.Text("Pro", style = TextStyle(brush = gradient, fontSize = 34.sp, fontWeight = FontWeight.Bold))
        }
        FilterChip(selected = fallback, onClick = { fallback = !fallback }, label = {
            Text(tr("Статичный эффект", "Static fallback"))
        })
        if (pressed > 0) Text(trf("Пробных нажатий · {0}", "Sample presses · {0}", pressed), color = VoiceInk.Muted, fontSize = 13.sp)
    }
}

package com.akira.island.voice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.LangScope
import com.akira.island.core.tr
import com.akira.island.data.SettingsRepo
import com.akira.island.island.IslandMetalSend
import com.akira.island.island.IslandTheme
import com.akira.island.island.Text
import kotlinx.coroutines.delay
import kotlin.math.sin

/** The reference specimens. This screen has no microphone or production action binding. */
class VoiceDemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IslandTheme {
                LangScope {
                    val settings by SettingsRepo.state.collectAsState()
                    val reduced = rememberReducedIslandMotion(settings.reduceEffects)
                    AnimationDemo(reduced, onBack = { finish() })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimationDemo(reduced: Boolean, onBack: () -> Unit) {
    var metal by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf(VoiceUi()) }
    var demoRun by remember { mutableIntStateOf(0) }
    var palette by remember { mutableStateOf(VoicePalette.RAINBOW) }
    val level = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(demoRun, metal) {
        if (demoRun == 0 || metal) return@LaunchedEffect
        when (state.phase) {
            VoicePhase.LISTENING -> {
                if (reduced) delay(3_624) else {
                    for (step in 0..150) {
                        level.floatValue = (.52f + .32f * sin(step * .19f) + .12f * sin(step * .42f)).coerceIn(0f, 1f)
                        delay(24)
                    }
                }
            }
            VoicePhase.TRANSCRIBING -> Unit
            else -> return@LaunchedEffect
        }
        level.floatValue = 0f
        state = VoiceUi(phase = VoicePhase.TRANSCRIBING)
        delay(350)
        state = VoiceUi(phase = VoicePhase.THINKING)
        delay(1_150)
        state = VoiceUi(phase = VoicePhase.RESULT, transcript = "Set a timer for ten minutes and remind me…")
    }

    Surface(color = Color(0xFF0E0E0F), modifier = Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Демо анимаций", "Animation demo"), Modifier.weight(1f),
                    color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onBack) { Text(tr("Готово", "Done"), color = Color.White) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !metal, onClick = { metal = false },
                    label = { Text(tr("Голос", "Voice")) })
                FilterChip(selected = metal, onClick = {
                    state = VoiceUi()
                    metal = true
                }, label = { Text(tr("Металл", "Metal")) })
            }
            if (metal) {
                MetalDemo(reduced, Modifier.widthIn(max = 420.dp))
            } else {
                Text(tr("Демонстрация с синтетическим аудио", "Demo with simulated audio"),
                    Modifier.fillMaxWidth(), color = Color.LightGray, fontSize = 13.sp)
                VoicePanel(state, palette, reduced, onPalette = { palette = it },
                    onMic = {
                        state = VoiceUi(phase = VoicePhase.LISTENING)
                        demoRun++
                    },
                    onClose = {
                        state = VoiceUi()
                        demoRun++
                    },
                    onStop = {
                        state = VoiceUi(phase = VoicePhase.TRANSCRIBING)
                        demoRun++
                    },
                    level = { level.floatValue }, demo = true,
                    modifier = Modifier.widthIn(max = 420.dp),
                )
                TextButton(onClick = {
                    state = VoiceUi(phase = VoicePhase.ERROR, error = VoiceError.NO_SPEECH)
                    demoRun++
                }) { Text(tr("Показать ошибку", "Show error state"), color = Color.LightGray) }
            }
        }
    }
}

@Composable
private fun MetalDemo(reduced: Boolean, modifier: Modifier = Modifier) {
    val gradient = remember {
        Brush.verticalGradient(0f to Color(0xFFA7AFBE), .40f to Color(0xFFF7FAFF),
            .48f to Color(0xFF768195), .62f to Color(0xFFDEE8F5), 1f to Color(0xFF98A7BD))
    }
    var menu by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf("Auto") }
    var fallback by remember { mutableStateOf(false) }
    var pressed by remember { mutableIntStateOf(0) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF18191B), RoundedCornerShape(24.dp)).padding(12.dp),
            horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Box {
                TextButton(onClick = { menu = true }) { Text("$mode ⌄", color = Color.White) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf("Auto", "Static").forEach { value ->
                        DropdownMenuItem(text = { Text(value) }, onClick = {
                            mode = value
                            menu = false
                        })
                    }
                }
            }
            IslandMetalSend("Send sample", enabled = true, reduced = reduced, onClick = { pressed++ },
                staticRim = fallback || mode == "Static")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Live mode", color = Color.LightGray, fontSize = 17.sp)
            Text("New", Modifier.background(gradient, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
                color = Color(0xFF15181B), fontWeight = FontWeight.Medium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("Plan", color = Color(0xFF92949B), fontSize = 34.sp)
            androidx.compose.material3.Text("Pro", style = TextStyle(brush = gradient, fontSize = 34.sp, fontWeight = FontWeight.Bold))
        }
        FilterChip(selected = fallback, onClick = { fallback = !fallback }, label = { Text("Static fallback") })
        if (pressed > 0) Text("Sample presses: $pressed", color = Color.LightGray, fontSize = 13.sp)
    }
}

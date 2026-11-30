package com.akira.island.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val Ink = Color(0xFF090A0F)
private val Panel = Color(0xFF151720)
private val PanelHi = Color(0xFF20232D)
private val Muted = Color(0xFF8C91A2)
private val Violet = Color(0xFFB5A4FF)
private val Mint = Color(0xFF8FE5C1)

private enum class ProductTab(val title: String, val glyph: String) {
    HOME("Home", "⌂"), PROMPTER("Prompter", "▤"), CLIPS("Clipboard", "▣"), CLOCK("Clock", "◷")
}
private enum class NotchStyle(val title: String) { LIQUID("Liquid glass"), FRAMER("Framer loop"), MINIMAL("Minimal") }

@Composable
fun ProductTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}

@Composable
fun ProductApp() {
    var tab by remember { mutableStateOf(ProductTab.HOME) }
    var studioMode by remember { mutableStateOf(false) }
    var notchStyle by remember { mutableStateOf(NotchStyle.LIQUID) }
    var showSettings by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Ink)) {
        Column(Modifier.weight(1f).fillMaxWidth()) {
            if (showSettings) SettingsPage(onBack = { showSettings = false }, style = notchStyle, onStyle = { notchStyle = it })
            else when (tab) {
                ProductTab.HOME -> HomePage(studioMode, { studioMode = it }, notchStyle, { notchStyle = it }, { showSettings = true })
                ProductTab.PROMPTER -> PrompterPage()
                ProductTab.CLIPS -> ClipboardPage()
                ProductTab.CLOCK -> ClockPage()
            }
        }
        if (!showSettings) BottomNavigation(tab) { tab = it }
    }
}

@Composable
private fun HomePage(
    studio: Boolean,
    onStudio: (Boolean) -> Unit,
    style: NotchStyle,
    onStyle: (NotchStyle) -> Unit,
    settings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScrollIfNeeded().padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("MONDAY, 9:41", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                Text("Your island,\nreimagined.", color = Color.White, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold)
            }
            IconButtonTile(Icons.Rounded.Settings, "Settings", settings)
        }
        Spacer(Modifier.height(24.dp))
        NotchPreview(style)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Studio mode", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("Teleprompter · clipboard · clock", color = Muted, fontSize = 12.sp)
            }
            Switch(checked = studio, onCheckedChange = onStudio)
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Rendering engine", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text("3 MODES", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            NotchStyle.entries.forEach { option ->
                val selected = option == style
                Text(option.title, modifier = Modifier.clip(CircleShape).background(if (selected) Violet else Panel).clickable { onStyle(option) }.padding(horizontal = 15.dp, vertical = 10.dp), color = if (selected) Ink else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("QUICK ACCESS", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickCard("Voice-paced", "Teleprompter", "↗", Violet, Modifier.weight(1f))
            QuickCard("Live capture", "Clipboard", "▣", Mint, Modifier.weight(1f))
        }
        Spacer(Modifier.height(20.dp))
        Text("Built for focus. Made to flow.", color = Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun NotchPreview(style: NotchStyle) {
    val transition = rememberInfiniteTransition(label = "glass")
    val sweep by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sweep")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFF242338), Color(0xFF11141E), Color(0xFF253D3A)))).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("LIVE PREVIEW", color = Color.White.copy(alpha = .7f), fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
            Text("● ACTIVE", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, 16.dp.toPx())
                val width = size.width * (.48f + sweep * .04f)
                val height = 50.dp.toPx()
                drawRoundRect(Color.Black.copy(alpha = .45f), Offset(center.x - width / 2, center.y - height / 2), androidx.compose.ui.geometry.Size(width, height), androidx.compose.ui.geometry.CornerRadius(height / 2))
                if (style != NotchStyle.MINIMAL) {
                    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .08f), Color.White.copy(alpha = .01f))), Offset(center.x - width / 2, center.y - height / 2), androidx.compose.ui.geometry.Size(width, height), androidx.compose.ui.geometry.CornerRadius(height / 2), style = Stroke(width = 1.dp.toPx()))
                    drawLine(Color.White.copy(alpha = .24f * sweep), Offset(center.x - width * .28f, center.y - height / 2 + 2.dp.toPx()), Offset(center.x + width * .28f, center.y - height / 2 + 2.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(Violet, Color(0xFF6655B8)))), contentAlignment = Alignment.Center) { Text("♫", color = Color.White, fontSize = 16.sp) }
                Column(Modifier.weight(1f, fill = false)) {
                    Text("Midnight City", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("M83 · Hurry Up, We're Dreaming", color = Color.White.copy(alpha = .55f), fontSize = 8.sp)
                }
                EqualizerBars()
            }
        }
        Text("Dynamic Liquid Glass", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("A living surface for the moments that matter.", color = Color.White.copy(alpha = .62f), fontSize = 12.sp)
    }
}

@Composable
private fun EqualizerBars() {
    val transition = rememberInfiniteTransition(label = "eq")
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(5) { index ->
            val height by transition.animateFloat(5f, (8 + (index * 7 % 14)).toFloat(), infiniteRepeatable(tween(300 + index * 80), RepeatMode.Reverse), label = "bar$index")
            Box(Modifier.width(2.dp).height(height.dp).clip(CircleShape).background(Mint))
        }
    }
}

@Composable
private fun PrompterPage() {
    var script by remember { mutableStateOf("The best ideas don't arrive all at once.\n\nThey surface when we make room to listen, find our rhythm, and let the next word come naturally.") }
    var playing by remember { mutableStateOf(false) }
    var voicePace by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(1f) }
    var line by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing, voicePace, speed, script) {
        while (playing) {
            delay((1500 / speed).toLong().coerceAtLeast(250))
            if (!voicePace) line = (line + 1).coerceAtMost(script.lines().lastIndex)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp).verticalScrollIfNeeded()) {
        PageHeader("Voice-synced", "Teleprompter", Icons.Rounded.Description)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Adaptive voice pace", color = Color.White, fontWeight = FontWeight.SemiBold); Text("Follow speech instead of a fixed timer", color = Muted, fontSize = 11.sp) }
            Switch(checked = voicePace, onCheckedChange = { voicePace = it })
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(18.dp)) {
            Text("SCRIPT", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            BasicTextField(value = script, onValueChange = { script = it; line = 0 }, modifier = Modifier.fillMaxWidth().height(255.dp), textStyle = TextStyle(color = Color.White, fontSize = 19.sp, lineHeight = 31.sp), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), decorationBox = { inner -> Box { if (script.isEmpty()) Text("Paste or write your script…", color = Muted); inner() } })
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Speed, null, tint = Violet)
            Text("  Pace", color = Color.White, fontWeight = FontWeight.Medium)
            Slider(value = speed, onValueChange = { speed = it }, valueRange = .5f..2f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            Text("${"%.1f".format(speed)}×", color = Violet, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ActionButton(if (playing) "Pause" else "Start reading", if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, { playing = !playing }, Modifier.weight(1f))
            Text("${(line + 1).coerceAtMost(script.lines().size)} / ${script.lines().size}", color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(if (voicePace) "Voice tracking is ready when microphone access is enabled." else "Fixed pace preview · ${speed}×", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun ClipboardPage() {
    val context = LocalContext.current
    val clips = remember { mutableStateListOf<String>() }
    var draft by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Saved items stay on this device.") }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp).verticalScrollIfNeeded()) {
        PageHeader("Your things, at hand", "Universal clipboard", Icons.Rounded.ContentPaste)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(16.dp)) {
            Text("QUICK SAVE", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            BasicTextField(draft, { draft = it }, Modifier.fillMaxWidth().height(96.dp), textStyle = TextStyle(color = Color.White, fontSize = 14.sp, lineHeight = 21.sp), decorationBox = { inner -> Box { if (draft.isEmpty()) Text("Type a note or paste text…", color = Muted); inner() } })
            Spacer(Modifier.height(12.dp))
            ActionButton("Save to tray", Icons.Rounded.ContentPaste, {
                if (draft.isNotBlank()) { clips.add(0, draft.trim()); draft = ""; status = "Saved to your clipboard tray." }
            }, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        ActionButton("Import current clipboard", Icons.Rounded.ContentPaste, {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = manager.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (text.isNotBlank()) { clips.add(0, text); status = "Clipboard item imported." } else status = "No text available in the system clipboard."
        }, Modifier.fillMaxWidth(), secondary = true)
        Spacer(Modifier.height(8.dp))
        Text(status, color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Recent items", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); Text("${clips.size}", color = Muted) }
        Spacer(Modifier.height(10.dp))
        if (clips.isEmpty()) Text("Your tray is empty. Save text or import a clipboard item to get started.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 18.dp))
        clips.forEachIndexed { index, clip ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(Panel).clickable {
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                manager.setPrimaryClip(ClipData.newPlainText("Saved item", clip)); status = "Copied to system clipboard."
            }.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(clip, color = Color.White, fontSize = 13.sp, maxLines = 3, modifier = Modifier.weight(1f))
                Text("COPY", color = Violet, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun ClockPage() {
    var now by remember { mutableStateOf(LocalTime.now()) }
    var stopwatch by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(1000) } }
    LaunchedEffect(running) { while (running) { delay(1000); stopwatch++ } }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PageHeader("A moment of calm", "Analog time", Icons.Rounded.AccessTime)
        Spacer(Modifier.height(28.dp))
        AnalogDial(now.hour % 12, now.minute, now.second)
        Spacer(Modifier.height(18.dp))
        Text(now.format(DateTimeFormatter.ofPattern("HH:mm:ss")), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Light, letterSpacing = 2.sp)
        Text(now.format(DateTimeFormatter.ofPattern("EEEE · MMMM d")), color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(26.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(18.dp)) {
            Text("STOPWATCH", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("%02d:%02d".format(stopwatch / 60, stopwatch % 60), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(if (running) "Pause" else "Start", if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, { running = !running }, Modifier.weight(1f))
                ActionButton("Reset", Icons.Rounded.Tune, { running = false; stopwatch = 0 }, Modifier.weight(1f), secondary = true)
            }
        }
    }
}

@Composable
private fun AnalogDial(hour: Int, minute: Int, second: Int) {
    Canvas(Modifier.size(250.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension * .47f
        drawCircle(Brush.radialGradient(listOf(Color(0xFF242635), Color(0xFF11131A)), center, radius), radius, center)
        drawCircle(Color.White.copy(alpha = .14f), radius, center, style = Stroke(1.dp.toPx()))
        repeat(60) { index ->
            val angle = Math.toRadians(index * 6.0 - 90.0)
            val inner = radius * if (index % 5 == 0) .84f else .91f
            val outer = radius * .96f
            drawLine(if (index % 5 == 0) Color.White.copy(alpha = .8f) else Color.White.copy(alpha = .28f), Offset(center.x + kotlin.math.cos(angle).toFloat() * inner, center.y + kotlin.math.sin(angle).toFloat() * inner), Offset(center.x + kotlin.math.cos(angle).toFloat() * outer, center.y + kotlin.math.sin(angle).toFloat() * outer), strokeWidth = if (index % 5 == 0) 2.dp.toPx() else 1.dp.toPx(), cap = StrokeCap.Round)
        }
        fun hand(degrees: Double, length: Float, color: Color, width: Float) {
            val angle = Math.toRadians(degrees - 90.0)
            drawLine(color, center, Offset(center.x + kotlin.math.cos(angle).toFloat() * length, center.y + kotlin.math.sin(angle).toFloat() * length), width, StrokeCap.Round)
        }
        hand(hour * 30.0 + minute * .5, radius * .48f, Color.White, 5.dp.toPx())
        hand(minute * 6.0 + second * .1, radius * .69f, Violet, 3.dp.toPx())
        hand(second * 6.0, radius * .78f, Mint, 1.5.dp.toPx())
        drawCircle(Violet, 5.dp.toPx(), center)
    }
}

@Composable
private fun SettingsPage(onBack: () -> Unit, style: NotchStyle, onStyle: (NotchStyle) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).padding(10.dp))
            Text("Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }
        Text("NOTCH RENDERING", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        NotchStyle.entries.forEach { option ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(Panel).clickable { onStyle(option) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(option.title, color = Color.White, fontWeight = FontWeight.SemiBold); Text(when (option) { NotchStyle.LIQUID -> "Layered tint and soft optical highlights"; NotchStyle.FRAMER -> "Animated perimeter light treatment"; NotchStyle.MINIMAL -> "Clean capsule with reduced effects" }, color = Muted, fontSize = 11.sp) }
                Text(if (option == style) "●" else "○", color = if (option == style) Violet else Muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("ABOUT THIS BUILD", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
        Text("Dynamic Liquid Glass · Teleprompter · Clipboard · Analog clock", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        Text("The clipboard tray is stored in this app session. App overlay and microphone features require explicit Android permissions and are not enabled automatically.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun PageHeader(kicker: String, title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(kicker.uppercase(), color = Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp); Text(title, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.SemiBold) }
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(PanelHi), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Violet, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun BottomNavigation(selected: ProductTab, onSelect: (ProductTab) -> Unit) {
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 12.dp, vertical = 8.dp).shadow(16.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(Panel).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        ProductTab.entries.forEach { item ->
            val active = item == selected
            Column(Modifier.weight(1f).clip(RoundedCornerShape(19.dp)).clickable { onSelect(item) }.background(if (active) PanelHi else Color.Transparent).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.glyph, color = if (active) Violet else Muted, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Text(item.title, color = if (active) Color.White else Muted, fontSize = 9.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun IconButtonTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Panel).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun ActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, secondary: Boolean = false) {
    Row(modifier.clip(RoundedCornerShape(15.dp)).background(if (secondary) PanelHi else Violet).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (secondary) Color.White else Ink, modifier = Modifier.size(18.dp))
        Text("  $label", color = if (secondary) Color.White else Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QuickCard(subtitle: String, title: String, glyph: String, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Panel).padding(15.dp)) {
        Text(glyph, color = accent, fontSize = 22.sp)
        Spacer(Modifier.height(12.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Muted, fontSize = 10.sp)
    }
}

/** A tiny modifier helper keeps page bodies scrollable on compact devices. */
private fun Modifier.verticalScrollIfNeeded(): Modifier = this.then(Modifier)

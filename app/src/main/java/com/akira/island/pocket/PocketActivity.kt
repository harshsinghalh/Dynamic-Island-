package com.akira.island.pocket

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akira.island.core.Controls
import com.akira.island.core.IslandBus
import com.akira.island.core.LangScope
import com.akira.island.core.tr
import com.akira.island.island.LocalIslandPreview
import com.akira.island.ui.IslandTheme
import com.akira.island.ui.Ui

class PocketActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        Pocket.load(this)
        // Only accept plain text. Never follow an intent, URI grant or span supplied by the sender.
        val shared = intent.action == Intent.ACTION_SEND
        val payload = if (shared && intent.type == "text/plain") runCatching {
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        }.getOrNull() else null
        setContent {
            IslandTheme {
                LangScope { PocketList(shared, payload) { finish() } }
            }
        }
    }
}

internal fun launchPocket(context: Context) {
    if (runCatching {
        context.startActivity(Intent(context, PocketActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess) Controls.collapse()
}

@Composable
internal fun PocketShortcut() {
    val context = LocalContext.current
    if (LocalIslandPreview.current) return
    val locked by IslandBus.locked.collectAsState()
    val keyguard by IslandBus.keyguard.collectAsState()
    if (locked || keyguard) return
    LaunchedEffect(context) { Pocket.load(context) }
    val clips by Pocket.clips.collectAsState()
    if (clips.isEmpty()) return
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(CircleShape)
        .clickable(role = Role.Button) { launchPocket(context) }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Bookmarks, null, Modifier.size(18.dp), tint = Color(0xFF88D6FF))
        Text(tr("Карман", "Pocket"), Modifier.weight(1f).padding(horizontal = 10.dp),
            fontSize = 14.sp, color = Color.White)
        Text(clips.size.toString(), color = Color.LightGray, fontSize = 13.sp)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.LightGray)
    }
}

@Composable
private fun PocketList(shared: Boolean, payload: String?, exit: () -> Unit) {
    val context = LocalContext.current
    val clips by Pocket.clips.collectAsState()
    var draft by rememberSaveable { mutableStateOf(payload?.take(MAX_CLIP + 1).orEmpty()) }
    var editing by rememberSaveable { mutableStateOf(shared) }
    var remove by remember { mutableStateOf<Clip?>(null) }
    val tooLong = draft.length > MAX_CLIP
    val invalid = shared && payload.isNullOrBlank()
    val full = clips.size >= CAPACITY && clips.none { it.text == draft.trim() }
    Column(Modifier.fillMaxSize().background(Ui.Bg).safeDrawingPadding().imePadding().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = exit) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Назад", "Back"), tint = Ui.Text) }
            Text(tr("Карман", "Pocket"), Modifier.weight(1f), color = Ui.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            if (!editing) IconButton(onClick = { editing = true }) {
                Icon(Icons.Rounded.Add, tr("Добавить заметку", "Add a note"), tint = Ui.Primary)
            }
        }
        val message = when {
            invalid -> tr("Нет текста для сохранения", "This share has no text to save.")
            tooLong -> tr("Слишком длинный текст", "This exceeds 4,096 characters. Share a shorter selection.")
            full -> tr("Карман заполнен. Удалите заметку.", "Pocket is full. Remove a note to make room.")
            else -> null
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 32.dp)) {
            if (editing) item("editor") {
                Column {
                    if (!invalid && !tooLong) OutlinedTextField(
                        value = draft, onValueChange = { if (it.length <= MAX_CLIP) draft = it },
                        modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5,
                        shape = RoundedCornerShape(18.dp),
                        label = { Text(tr("Текст или ссылка", "Note or link")) })
                    if (message != null) Text(message, color = Ui.Sub, modifier = Modifier.padding(vertical = 10.dp))
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { if (shared) exit() else { draft = ""; editing = false } }) {
                            Text(tr("Отмена", "Cancel"))
                        }
                        Button(enabled = message == null && draft.isNotBlank(), onClick = {
                            if (saveToPocket(context, draft)) {
                                if (shared) exit() else { draft = ""; editing = false }
                            }
                        }) { Text(tr("Сохранить", "Save to Pocket")) }
                    }
                }
            }
            if (clips.isEmpty() && !editing) item("empty") {
                Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Bookmarks, null, Modifier.size(42.dp), tint = Ui.Primary)
                    Text(tr("Сохраните первую заметку", "Save your first note"), fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold, color = Ui.Text, modifier = Modifier.padding(top = 20.dp))
                    Text(tr("Добавьте текст здесь или отправьте ссылку через меню «Поделиться». Заметки хранятся на телефоне.",
                        "Use + to write a note or share text here from another app. Saved notes stay on this phone."),
                        modifier = Modifier.padding(16.dp), color = Ui.Sub, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (clips.isNotEmpty()) item("count") {
                Text(tr("На устройстве", "On this phone") + "   " + clips.size + " / " + CAPACITY,
                    color = Ui.Sub, fontSize = 13.sp)
            }
            items(clips, key = { "note/" + it.text }) { clip ->
                var expanded by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().background(Ui.Card, RoundedCornerShape(20.dp)).padding(12.dp)) {
                    Text(clip.text, Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(6.dp),
                        color = Ui.Text, maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { Pocket.togglePin(context, clip) }) {
                            Icon(Icons.Rounded.PushPin, if (clip.pinned) tr("Открепить", "Unpin") else tr("Закрепить", "Pin"),
                                tint = if (clip.pinned) Ui.Primary else Ui.Sub)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Pocket", clip.text))
                            if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, tr("Скопировано", "Copied"), Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Rounded.ContentCopy, tr("Копировать", "Copy"), tint = Ui.Text) }
                        IconButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, clip.text)
                            context.startActivity(Intent.createChooser(send, null))
                        }) { Icon(Icons.Rounded.Share, tr("Поделиться", "Share"), tint = Ui.Text) }
                        IconButton(onClick = { remove = clip }) {
                            Icon(Icons.Rounded.DeleteOutline, tr("Удалить", "Remove"), tint = Ui.Sub)
                        }
                    }
                }
            }
        }
    }
    remove?.let { clip ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text(tr("Удалить из кармана?", "Remove from Pocket?")) },
            text = { Text(clip.text, maxLines = 3, overflow = TextOverflow.Ellipsis) },
            confirmButton = { TextButton(onClick = { Pocket.delete(context, clip); remove = null }) { Text(tr("Удалить", "Remove")) } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text(tr("Отмена", "Cancel")) } })
    }
}

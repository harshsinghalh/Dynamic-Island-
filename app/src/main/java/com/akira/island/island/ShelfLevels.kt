package com.akira.island.island

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.*
import com.akira.island.core.IslandBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class ShelfReading(val value: Int, val range: IntRange, val adjustable: Boolean = true)

/**
 * One writer per device control. Keep the last requested level visible through
 * the drag and the service's acknowledgement window. Ignore any poll that was
 * already in flight when the user changed the value. All state changes are on Main.
 */
@Stable
internal class ShelfLevel {
    private val changed = Channel<Unit>(Channel.CONFLATED)
    private var revision = 0L
    private var dragging = false
    private var requested by mutableStateOf<Int?>(null)
    var reading by mutableStateOf<ShelfReading?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    val shown get() = requested ?: reading?.value

    fun change(value: Int, moving: Boolean) {
        if (value != shown) {
            revision++
            requested = value
            failed = false
            changed.trySend(Unit)
        }
        if (moving) dragging = true else endDrag()
    }

    fun endDrag() {
        if (dragging) {
            dragging = false
            changed.trySend(Unit)
        }
    }

    /** Serialise reads with writes. The signal is conflated, the desired level
     * lives on Main, and a new input always wins over an in-flight read. */
    suspend fun sync(apply: (Int) -> Boolean, read: () -> ShelfReading?) {
        var sent = 0L
        while (true) {
            changed.tryReceive()
            val ticket = revision
            val desired = requested
            if (ticket != sent && desired != null) {
                val ok = withContext(Dispatchers.IO) { runCatching { apply(desired) }.getOrDefault(false) }
                sent = ticket
                if (ticket == revision) failed = !ok
                delay(32)
                if (ticket != revision) continue
            }
            if (dragging) {
                changed.receive()
                continue
            }
            val result = withContext(Dispatchers.IO) { runCatching(read).getOrNull() }
            if (ticket != revision || dragging) continue
            if (desired != null && !failed && result?.value != desired) {
                // A service can still report the previous level just after a
                // successful write. Wait once, with any new input interrupting.
                if (withTimeoutOrNull(120) { changed.receive() } != null) continue
                val confirmed = withContext(Dispatchers.IO) { runCatching(read).getOrNull() }
                if (ticket != revision || dragging) continue
                reading = confirmed
            } else reading = result
            requested = null
            loaded = true
            withTimeoutOrNull(800) { changed.receive() }
        }
    }
}

@Composable
internal fun rememberShelfLevel(
    context: Context,
    volume: Boolean,
    preview: Boolean,
): ShelfLevel {
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    val resolver = context.contentResolver
    val screenOn by IslandBus.screenOn.collectAsState()
    val level = remember(context, volume, preview, screenOn) { ShelfLevel() }
    val stream = AudioManager.STREAM_MUSIC
    fun read(): ShelfReading? {
        if (volume) {
            val manager = audio ?: return null
            val min = if (Build.VERSION.SDK_INT >= 28) manager.getStreamMinVolume(stream) else 0
            val max = manager.getStreamMaxVolume(stream)
            if (max <= min) return null
            return ShelfReading(manager.getStreamVolume(stream).coerceIn(min, max), min..max, !manager.isVolumeFixed)
        }
        if (!Settings.System.canWrite(context)) return null
        return ShelfReading(Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS).coerceIn(1, 255), 1..255)
    }
    fun apply(value: Int): Boolean {
        if (preview || IslandBus.locked.value || !IslandBus.screenOn.value) return false
        if (volume) {
            val manager = audio ?: return false
            if (manager.isVolumeFixed) return false
            manager.setStreamVolume(stream, value, 0)
            return true
        }
        if (!Settings.System.canWrite(context)) return false
        val manual = Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        val mode = Settings.System.SCREEN_BRIGHTNESS_MODE
        if (Settings.System.getInt(resolver, mode, manual) != manual &&
            !Settings.System.putInt(resolver, mode, manual)) return false
        return Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value)
    }
    LaunchedEffect(level) { if (screenOn) level.sync(::apply, ::read) }
    return level
}

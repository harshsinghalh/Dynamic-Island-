package com.akira.island.pocket

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class Clip(val text: String, val pinned: Boolean = false)

internal const val MAX_CLIP = 4096
internal const val CAPACITY = 12

/** Pin order is stable. A new share never silently deletes an earlier note. */
internal fun List<Clip>.insertClip(raw: String): List<Clip>? {
    if (raw.length > MAX_CLIP) return null
    val value = raw.trim().takeIf(String::isNotEmpty) ?: return null
    val existing = firstOrNull { it.text == value }
    if (existing == null && size >= CAPACITY) return null
    return (listOf(existing ?: Clip(value)) + filterNot { it.text == value }).sortedByDescending { it.pinned }
}

/** This store has no background clipboard listener. All access is from a UI event. */
internal object Pocket {
    private val content = MutableStateFlow<List<Clip>>(emptyList())
    val clips = content.asStateFlow()
    private var loaded = false
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("island_pocket", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        val data = prefs(context).getString("clips", null)
        if (data != null) {
            content.value = runCatching { Json.decodeFromString<List<Clip>>(data) }
                .getOrDefault(emptyList()).filter { it.text.isNotBlank() && it.text.length <= MAX_CLIP }
                .distinctBy { it.text }.take(CAPACITY)
        }
        loaded = true
    }

    private fun store(context: Context, items: List<Clip>) {
        if (content.value == items) return
        prefs(context).edit().putString("clips", Json.encodeToString(items)).apply()
        content.value = items
    }

    fun save(context: Context, raw: String): Boolean {
        load(context)
        val next = content.value.insertClip(raw) ?: return false
        store(context, next)
        return true
    }

    fun delete(context: Context, clip: Clip) = store(context, content.value - clip)
    fun togglePin(context: Context, clip: Clip) = store(context, content.value.map {
        if (it == clip) it.copy(pinned = !it.pinned) else it
    }.sortedByDescending { it.pinned })
}

internal fun saveToPocket(context: Context, text: String) = Pocket.save(context, text)

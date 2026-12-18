package com.akira.island.pocket

import org.junit.Assert.*
import org.junit.Test

class PocketTest {
    @Test fun sharingAgainPreservesPinnedStateAndDoesNotDuplicate() {
        val saved = listOf(Clip("note", pinned = true), Clip("other"))
        assertEquals(saved, saved.insertClip("  note\n"))
        assertEquals(listOf(saved[0], Clip("new"), saved[1]), saved.insertClip("new"))
    }

    @Test fun fullPocketKeepsEarlierClipsAndAllowsExistingShares() {
        val saved = List(CAPACITY) { Clip("clip $it", it == 0) }
        assertNull(saved.insertClip("another note"))
        val again = saved.insertClip("clip 8")!!
        assertEquals(saved.toSet(), again.toSet())
        assertEquals(saved[8], again[1])
    }

    @Test fun rejectsBlankAndOversizedPayloadsWithoutTruncation() {
        val empty = emptyList<Clip>()
        assertNull(empty.insertClip(" \t\n"))
        assertNull(empty.insertClip("x".repeat(MAX_CLIP + 1)))
        assertEquals(MAX_CLIP, empty.insertClip("a".repeat(MAX_CLIP))!!.single().text.length)
    }
}

package com.akira.island.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceActionsTest {
    @Test fun resolvesOnlySupportedWholeUtterances() {
        assertEquals(10, VoiceActions.timerMinutes("Set a timer for ten minutes."))
        assertEquals(25, VoiceActions.timerMinutes("Please start a twenty-five minute timer"))
        assertEquals(8, VoiceActions.timerMinutes("Поставь таймер на 8 минут"))
        assertNull(VoiceActions.timerMinutes("Don't set a timer for ten minutes"))
        assertNull(VoiceActions.timerMinutes("Set a timer for ten minutes and remind me"))
        assertNull(VoiceActions.timerMinutes("Set a timer for 0 minutes"))
        assertNull(VoiceActions.timerMinutes("Set a timer for 100 minutes"))
        assertNull(VoiceActions.timerMinutes("Set a timer for 10 seconds"))
    }
}

package com.akira.island.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure transitions, without an Android activity, speech service, clock or timer engine. */
class VoiceSessionTest {
    private val id = VoiceSessionId(41)
    private val newer = VoiceSessionId(42)
    private val starting = VoiceUi(id = id, phase = VoicePhase.STARTING, route = SpeechRoute.ON_DEVICE)
    private val listening = starting.advance(id, VoicePhase.LISTENING)

    @Test fun permissionDoesNotAllowSpeechCallbacksOrActions() {
        val waiting = starting.advance(id, VoicePhase.PERMISSION)
        assertTrue(waiting.capturing)
        assertSame(waiting, waiting.advance(id, VoicePhase.LISTENING))
        assertSame(waiting, waiting.withFinal(id, "five minute timer"))
        assertSame(waiting, waiting.requestStop(id))
        assertSame(waiting, waiting.advance(newer, VoicePhase.STARTING))
        assertEquals(starting, waiting.advance(id, VoicePhase.STARTING))
        val denied = waiting.failed(id, VoiceError.DENIED)
        assertFalse(denied.capturing)
        assertSame(denied, denied.advance(id, VoicePhase.STARTING))
    }

    @Test fun onlyFinalSpeechCanProposeAnAction() {
        val draft = listening.withPartial(id, "five minute timer")
        assertEquals("five minute timer", draft.partial)
        assertEquals("", draft.transcript)
        assertNull(draft.timerMinutes)
        assertSame(draft, draft.withPartial(id, "  "))
        assertSame(draft, draft.withPartial(id, "five minute timer"))
        val result = draft.withFinal(id, "  five minute timer is already running  ")
        assertEquals("five minute timer is already running", result.transcript)
        assertEquals("", result.partial)
        assertNull(result.timerMinutes)
        assertFalse(result.capturing)
        assertSame(result, result.failed(id, VoiceError.TIMEOUT))
        assertSame(result, result.withFinal(id, "one minute timer"))
    }

    @Test fun explicitStopCannotRestartListeningAndAcceptsOneFinal() {
        val stopped = listening.withPartial(id, "timer for").requestStop(id)
        assertEquals(VoicePhase.TRANSCRIBING, stopped.phase)
        assertTrue(stopped.stopRequested)
        assertSame(stopped, stopped.requestStop(id))
        assertSame(stopped, stopped.advance(id, VoicePhase.LISTENING))
        assertSame(stopped, stopped.withPartial(id, "late draft"))
        val result = stopped.withFinal(id, "timer for 9 minutes")
        assertFalse(result.stopRequested)
        assertEquals(9, result.confirmedMinutes(id))
        assertFalse(result.timerStarted)
        assertNull(result.confirmedMinutes(newer))
        assertNull(result.copy(timerStarted = true).confirmedMinutes(id))
        assertNull(result.copy(timerMinutes = 100).confirmedMinutes(id))
        assertNull(result.copy(timerMinutes = 0).confirmedMinutes(id))
    }

    @Test fun automaticEndAndEmptyFinalNeverCommitTheLastDraft() {
        val ended = listening.withPartial(id, "timer for ten minutes").advance(id, VoicePhase.TRANSCRIBING)
        assertFalse(ended.stopRequested)
        val failed = ended.withFinal(id, "  ")
        assertEquals(VoiceError.NO_SPEECH, failed.error)
        assertEquals(SpeechRoute.ON_DEVICE, failed.route)
        assertFalse(failed.capturing)
        assertEquals("", failed.partial)
        assertNull(failed.confirmedMinutes(id))
        assertSame(failed, failed.withFinal(id, "timer for ten minutes"))
    }

    @Test fun confirmationNeverReplacesAnActiveTimerOrRepeatsACompletedAction() {
        val pending = listening.withFinal(id, "दस मिनट का टाइमर लगाओ")
        val started = mutableListOf<Int>()
        val start: (Int) -> Boolean = { started.add(it) }
        assertSame(pending, pending.confirmTimer(newer, false, start))
        val blocked = pending.confirmTimer(id, true, start)
        assertEquals(VoiceError.TIMER_ACTIVE, blocked.error)
        assertTrue(started.isEmpty())
        val failed = blocked.confirmTimer(id, false) { false }
        assertEquals(VoiceError.TIMER_FAILED, failed.error)
        assertFalse(failed.timerStarted)
        val done = failed.confirmTimer(id, false, start)
        assertNull(done.error)
        assertTrue(done.timerStarted)
        assertSame(done, done.confirmTimer(id, false, start))
        assertEquals(listOf(10), started)
    }

    @Test fun oldCallbacksCannotAffectTheIdleOrReplacementSession() {
        for (state in listOf(VoiceUi(), listening.copy(id = newer))) {
            assertSame(state, state.advance(id, VoicePhase.TRANSCRIBING))
            assertSame(state, state.withPartial(id, "old speech"))
            assertSame(state, state.withFinal(id, "1 minute timer"))
            assertSame(state, state.failed(id, VoiceError.TIMEOUT))
            assertSame(state, state.requestStop(id))
        }
    }
}

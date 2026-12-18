package com.akira.island.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceWaveTest {
    @Test fun levelsLearnProviderRangeIgnoreNonFiniteReadingsAndExpire() {
        val levels = SpeechLevels()
        assertEquals(0f, levels.read(0), 0f)
        levels.sample(-62f, 10)
        assertEquals(0f, levels.read(10), 0f)
        levels.sample(-24f, 50)
        assertTrue(levels.read(60) > .95f)
        levels.sample(Float.NaN, 100)
        levels.sample(Float.POSITIVE_INFINITY, 150)
        assertEquals(.5f, levels.read(330), .01f)
        assertEquals(0f, levels.read(450), 0f)
        levels.sample(-62f, 475)
        assertEquals(0f, levels.read(475), 0f)
    }

    @Test fun constantOrMissingSignalNeverGeneratesSparks() {
        val levels = SpeechLevels()
        val wave = VoiceWave()
        repeat(80) {
            levels.sample(10f, it * 20L)
            wave.advance(.02f, true, levels.read(it * 20L))
        }
        wave.advance(.02f, true, Float.NaN)
        wave.emit(floatArrayOf(1f, 5f, 1f), 3)
        assertEquals(0f, wave.amplitude, 0f)
        assertTrue(wave.sparks.all { wave.progress(it) >= 1f })
    }

    @Test fun attackAndDecayAreFrameRateIndependent() {
        val slow = VoiceWave()
        val fast = VoiceWave()
        repeat(3) { slow.advance(1f / 30f, true, 1f) }
        repeat(12) { fast.advance(1f / 120f, true, 1f) }
        assertEquals(slow.amplitude, fast.amplitude, .001f)
        assertTrue(slow.amplitude in .88f.. .92f)
        repeat(3) { slow.advance(1f / 30f, true, 0f) }
        repeat(12) { fast.advance(1f / 120f, true, 0f) }
        assertEquals(slow.amplitude, fast.amplitude, .001f)
        assertTrue(slow.amplitude in .45f.. .5f)
    }

    @Test fun crestEmissionIsRateLimitedAndStopsOnTranscription() {
        val wave = VoiceWave()
        repeat(12) { wave.advance(.016f, true, 1f) }
        val heights = floatArrayOf(1f, 2f, 5f, 2f, 1f)
        repeat(30) { wave.emit(heights, heights.size) }
        val spark = wave.sparks.single { wave.progress(it) < 1f }
        assertEquals(.5f, spark.x, 0f)
        wave.advance(.016f, false, 1f)
        assertTrue(wave.sparks.all { wave.progress(it) >= 1f })
        repeat(100) { wave.advance(.016f, false, 1f) }
        assertEquals(.115f, wave.amplitude, .001f)
    }
}

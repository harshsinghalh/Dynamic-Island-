package com.akira.island.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceActionsTest {
    @Test fun acceptsPoliteRequestsAndRecognizerPunctuation() {
        val cases = mapOf(
            "Set a timer for ten minutes." to 10,
            "Please start a twenty-five minute timer" to 25,
            "Can you please set a 5-minute timer for me?" to 5,
            "Could you set a timer for me for twenty nine minutes, please?" to 29,
            "Timer for a minute!" to 1,
            "start me a 20 min timer" to 20,
            "Set timer to 7 minutes" to 7,
            "  45\u00A0mins timer " to 45,
            "START A NINETY‑NINE MINUTE TIMER" to 99,
            "set a timer for half an hour" to 30,
            "Set an hour timer" to 60,
            "Start a timer for one hour and fifteen minutes" to 75,
            "timer for 1 hr 39 mins" to 99,
            "a half-hour timer please" to 30,
        )
        for ((speech, minutes) in cases) assertEquals(speech, minutes, VoiceActions.timerMinutes(speech))
    }

    @Test fun resolvesHindiDigitsWordsAndMixedScriptRequests() {
        val cases = mapOf(
            "१० मिनट का टाइमर लगाओ।" to 10,
            "कृपया मेरे लिए पाँच मिनट का टाइमर सेट कर दो" to 5,
            "टाइमर १५ मिनट के लिए लगा दो" to 15,
            "बीस मिनट के लिए टाइमर शुरू करो" to 20,
            "पच्चीस मिनट का timer लगाओ" to 25,
            "पंद्रह मिनट का टाइमर लगा दीजिए" to 15,
            "5 minute ka timer set kar do" to 5,
            "Paanch minute ka timer laga do please" to 5,
            "timer das minute ka lagao" to 10,
            "Set a timer for २५ minutes" to 25,
        )
        for ((speech, minutes) in cases) assertEquals(speech, minutes, VoiceActions.timerMinutes(speech))
    }

    @Test fun keepsRussianTimerSupport() {
        assertEquals(8, VoiceActions.timerMinutes("Поставь таймер на 8 минут"))
        assertEquals(1, VoiceActions.timerMinutes("Установи таймер на одну минуту"))
        assertEquals(25, VoiceActions.timerMinutes("Таймер на двадцать пять минут, пожалуйста"))
        assertEquals(30, VoiceActions.timerMinutes("Поставь таймер на полчаса"))
    }

    @Test fun rejectsNegationsCompoundOrAmbiguousRequestsAndOutOfRangeDurations() {
        listOf(
            "Don't set a timer for ten minutes", "How do I set a timer for ten minutes?",
            "Set a timer for ten minutes and remind me", "cancel the five minute timer",
            "Set a timer for 0 minutes", "Set a timer for 100 minutes", "Set a timer for 10 seconds",
            "timer for 1.5 minutes", "timer for -5 minutes", "timer for 1 hour and 40 minutes",
            "timer for 1 minute 20 seconds", "timer for 5 or 10 minutes", "ten minutes",
            "timer for 1,000 minutes", "timer for ten", "set a timer for ten minutes tomorrow",
            "दस मिनट का टाइमर मत लगाओ", "१०० मिनट का टाइमर लगाओ", "टाइमर बंद करो",
            "das minute ka timer mat lagao", "Не ставь таймер на десять минут", "таймер на ноль минут",
            "set a timer for " + "a".repeat(4096) + " minutes",
        ).forEach { assertNull(it, VoiceActions.timerMinutes(it)) }
    }
}

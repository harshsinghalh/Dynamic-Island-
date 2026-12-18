package com.akira.island.voice

import java.util.Locale

/**
 * Resolve only a complete timer request, never a substring of dictation. This proposes a duration
 * for review. The user's separate confirmation is the only path to Controls.startTimer.
 */
internal object VoiceActions {
    private val spaces = Regex("""[,\s\p{Zs}]+""")
    private val english = Regex(
        """(?:please )?(?:(?:could|would|can|will) you )?(?:please )?""" +
            """(?:(?:set up|set|start|create|put on)(?: me)? )?(?:(?:a|an|the) )?""" +
            """(?:timer(?: for me)?(?: for| to| of)?(?: the next)? (.+?)|(.+?) timer)(?: for me)?(?: please)?"""
    )
    private val minutes = Regex("""([a-z]+(?:[ -][a-z]+)?|[0-9]{1,2})[ -]?(?:minutes?|mins?)""")
    private val hour = Regex("""(?:(?:one|an?|1) ?)?(?:hour|hr)(?: (?:and )?(.+?))?""")
    private val russian = Regex(
        """(?:пожалуйста )?(?:(?:поставь|установи|запусти|включи|засеки) )?""" +
            """(?:таймер(?: на)? (.+?)|(.+?) таймер)(?: пожалуйста)?"""
    )
    private val russianMinutes = Regex("""([а-яё ]+|[0-9]{1,2}) ?мин(?:ут(?:у|ы)?)?""")
    // Common forms in Hindi, including recognizers that return a mix of Latin and Devanagari.
    private const val HINDI_DURATION = """([\p{L}\p{M}]+|[0-9]{1,2}) ?(?:मिनटों|मिनट|मिनिट|minutes?|mins?)"""
    private const val TIMER = "(?:टाइमर|timer)"
    private val hindi = Regex(
        """(?:(?:कृपया|प्लीज|प्लीज़|please) )?(?:(?:मेरे लिए|mere liye) )?""" +
            """(?:$HINDI_DURATION (?:(?:का|के लिए|ka|ke liye) )?$TIMER|$TIMER $HINDI_DURATION(?: (?:का|के लिए|ka|ke liye))?)""" +
            """(?: (?:सेट |शुरू |चालू |स्टार्ट |set |start |shuru )?""" +
            """(?:लगा दो|लगाओ|लगाना|लगाएं|लगाएँ|लगा दीजिए|लगा देना|कर दो|करो|करें|कर दीजिए|lagao|laga do|kar do|karo|kijiye))?""" +
            """(?: please| प्लीज| प्लीज़)?"""
    )
    private val small = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
        "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
    private val hindiNumbers = mapOf(
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पाँच" to 5, "पांच" to 5,
        "छह" to 6, "छः" to 6, "सात" to 7, "आठ" to 8, "नौ" to 9, "दस" to 10,
        "ग्यारह" to 11, "बारह" to 12, "तेरह" to 13, "चौदह" to 14, "पंद्रह" to 15,
        "पन्द्रह" to 15, "सोलह" to 16, "सत्रह" to 17, "अठारह" to 18, "उन्नीस" to 19,
        "बीस" to 20, "पच्चीस" to 25, "तीस" to 30, "चालीस" to 40, "पैंतालीस" to 45,
        "पचास" to 50, "साठ" to 60, "नब्बे" to 90,
        "ek" to 1, "do" to 2, "teen" to 3, "chaar" to 4, "char" to 4, "paanch" to 5, "panch" to 5,
        "chhe" to 6, "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10, "pandrah" to 15,
        "bees" to 20, "tees" to 30,
    )
    private val russianNumbers = mapOf(
        "одну" to 1, "две" to 2, "три" to 3, "четыре" to 4, "пять" to 5, "шесть" to 6,
        "семь" to 7, "восемь" to 8, "девять" to 9, "десять" to 10, "пятнадцать" to 15,
        "двадцать" to 20, "двадцать пять" to 25, "тридцать" to 30, "сорок пять" to 45,
    )

    fun timerMinutes(text: String): Int? {
        if (text.length > 180) return null
        val normalized = spaces.replace(text.lowercase(Locale.ROOT), " ").trim().trimEnd('.', '!', '?', '।').trim()
            .replace('‑', '-').replace('‐', '-')
        val request = buildString(normalized.length) {
            for (c in normalized) append(if (c in '०'..'९') '0' + (c - '०') else c)
        }
        val duration = english.matchEntire(request)?.argument()?.let(::englishMinutes)
            ?: russian.matchEntire(request)?.argument()?.let { value ->
                when (value) {
                    "полчаса" -> 30
                    "час", "один час" -> 60
                    else -> russianMinutes.matchEntire(value)?.groupValues?.get(1)?.trim()
                        ?.let { it.toIntOrNull() ?: russianNumbers[it] }
                }
            }
            ?: hindi.matchEntire(request)?.argument()?.let { it.toIntOrNull() ?: hindiNumbers[it] ?: englishNumber(it) }
        return duration?.takeIf { it in 1..99 }
    }

    private fun MatchResult.argument() = groups[1]?.value ?: groups[2]!!.value

    private fun englishMinutes(text: String): Int? {
        if (text == "half an hour" || text == "half hour" || text == "half-hour") return 30
        if (text == "an hour and a half" || text == "one and a half hours") return 90
        val hours = hour.matchEntire(text)
        if (hours != null && hours.groups[1] == null) return 60
        val value = hours?.groups?.get(1)?.value ?: text
        val number = minutes.matchEntire(value)?.groupValues?.get(1) ?: return null
        val count = number.toIntOrNull() ?: englishNumber(number) ?: return null
        return if (hours != null) 60 + count else count
    }

    private fun englishNumber(text: String): Int? {
        if (text == "a") return 1
        small.indexOf(text).takeIf { it >= 0 }?.let { return it }
        val words = text.split(' ', '-')
        if (words.size !in 1..2) return null
        val tensIndex = tens.indexOf(words.first())
        if (tensIndex < 0) return null
        val unit = if (words.size == 1) 0 else small.indexOf(words[1]).takeIf { it in 1..9 } ?: return null
        return (tensIndex + 2) * 10 + unit
    }
}

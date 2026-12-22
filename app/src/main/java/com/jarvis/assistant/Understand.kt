package com.jarvis.assistant

/** Приводит фразу, сказанную своими словами или с ошибками, к понятной команде. */
object Understand {
    private val WORDS = listOf("который", "сколько", "времени", "погода", "погоду", "фонарик", "включи", "выключи",
        "открой", "запусти", "позвони", "таймер", "громче", "потише", "сообщение", "отправь", "скачай")

    private val PHRASES = listOf(
        "сколько натикало|сколько на часах|время сколько|(?:скажи|подскажи) время" to "который час",
        "что (?:там )?на улице|нужен ли зонт|(?:холодно|тепло) (?:ли )?на улице" to "какая погода",
        "^посвети(?: мне)?$" to "включи фонарик",
        "^(?:вруби|врубай)" to "включи",
        "^(?:выруби|вырубай)" to "выключи",
        "^(?:звякни|набери мне)" to "позвони"
    )

    private val FILLER = Regex("^(?:(?:джарвис|слушай|ну|а|э|эй|так|короче|пожалуйста|можешь|будь добр)\\s+)+")

    fun fix(q: String): String {
        var t = q.lowercase().replace(Regex("[?!.,]"), " ").replace("-ка", "").replace(Regex("\\s+"), " ").trim()
        t = t.replace(FILLER, "").removeSuffix(" пожалуйста")
        // длинные фразы это обычный разговор, их не переделываем
        if (t.split(" ").size > 6) return t
        t = t.split(" ").joinToString(" ") { closest(it) }
        for ((from, to) in PHRASES) t = t.replace(Regex(from), to)
        return t
    }

    private fun closest(w: String): String {
        if (w.length < 5 || w in WORDS) return w
        val max = if (w.length >= 8) 2 else 1
        return WORDS.firstOrNull { it[0] == w[0] && distance(w, it) <= max } ?: w
    }

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }
}

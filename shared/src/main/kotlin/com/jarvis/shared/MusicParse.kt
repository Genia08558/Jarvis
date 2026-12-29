package com.jarvis.shared

/** Разбор фраз про музыку: что искать и где. Без Android, работает и на ПК. */
object MusicParse {
    private val STOP = setOf("найди", "найти", "поищи", "включи", "открой", "открыть", "поставь", "запусти",
        "хочу", "послушать", "сыграй", "проиграй", "мне", "у", "меня", "в", "на", "телефоне", "телефон",
        "интернете", "интернет", "браузере", "браузер", "ютубе", "ютуб", "онлайн", "музыку", "музыка", "музыки",
        "песню", "песня", "песни", "трек", "мелодию", "мелодия", "звуки", "про", "для", "с")

    private val VERB = Regex("^(?:найди|найти|поищи|включи|открой|открыть|поставь|запусти|хочу послушать|сыграй|проиграй)(?: |$)")
    private val MUSIC = Regex("музык|песн|трек|мелоди|послуш")

    /** Оставляет только название, без глаголов и слов «на телефоне». */
    fun clean(t: String): String =
        t.split(" ").filter { it.isNotBlank() && it !in STOP }.joinToString(" ").trim()

    /** «phone», «web» или null, если не сказано где. */
    fun where(t: String): String? = when {
        Regex("телефон").containsMatchIn(t) -> "phone"
        Regex("интернет|браузер|ютуб|youtube|онлайн|сети").containsMatchIn(t) -> "web"
        else -> null
    }

    /** Похоже ли на просьбу включить музыку. */
    fun isMusicRequest(t: String): Boolean = VERB.containsMatchIn(t) && MUSIC.containsMatchIn(t)
}

package com.jarvis.shared

/** Заметки: «запиши купить хлеб», «мои заметки». Без Android, работает и на ПК. */
object NotesParse {
    private val ADD = Regex("^(?:запиши|запиши мне|заметка|запомни)(?: что| про)? (.+)$")
    private val LIST = Regex("^(?:мои заметки|что я записал|что я записывал|покажи заметки)$")

    /** Текст заметки или null, если это не «запиши …». */
    fun add(t: String): String? = ADD.find(t)?.groupValues?.get(1)?.trim()

    /** Просьба показать заметки. */
    fun isList(t: String): Boolean = LIST.matches(t)
}

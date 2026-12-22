package com.jarvis.assistant

object Concise {
    private val DETAIL = Regex("подробн|расскаж|объясни|напиши|код|скрипт|программ|стих|сочини|истори|почему|как (?!дела|ты |жизнь|настроение|тебя)|что делать|посоветуй|сравни|отличается|план|список|перечисли|рецепт|инструкци")

    fun cut(q: String, a: String): String {
        val t = a.trim()
        if (t.contains("\u0060\u0060\u0060") || t.contains("\n") || DETAIL.containsMatchIn(q.lowercase())) return t
        val s = Regex("(?<=[.!?…])\\s+").split(t)
        return if (s.size <= 3) t else s.take(3).joinToString(" ")
    }
}

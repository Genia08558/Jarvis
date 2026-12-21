package com.jarvis.assistant

object Concise {
    private val DETAIL = Regex("подробн|расскаж|объясни|напиши|код|скрипт|программ|стих|сочини|истори|почему|как работает|список|перечисли|рецепт|инструкци")

    fun cut(q: String, a: String): String {
        val t = a.trim()
        if (t.contains("\u0060\u0060\u0060") || DETAIL.containsMatchIn(q.lowercase())) return t
        val sents = Regex("(?<=[.!?…])\\s+").split(t)
        if (sents.size <= 2) return t
        return sents.take(2).joinToString(" ")
    }
}

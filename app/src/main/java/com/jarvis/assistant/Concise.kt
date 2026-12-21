package com.jarvis.assistant
object Concise {
    fun cut(q: String, a: String): String {
        val t = a.trim()
        if (t.contains("\u0060\u0060\u0060") || Regex("подробн|расскаж|объясни|напиши|код|скрипт|программ|стих|сочини|истори|почему|как работает|список|перечисли|рецепт|инструкци").containsMatchIn(q.lowercase())) return t
        val s = Regex("(?<=[.!?…])\\s+").split(t)
        return if (s.size <= 2) t else s.take(2).joinToString(" ")
    }
}

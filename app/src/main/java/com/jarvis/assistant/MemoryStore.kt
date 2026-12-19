package com.jarvis.assistant

import android.content.Context
import java.io.File

object MemoryStore {
    private const val SEP = "\n=====\n"

    private fun file(c: Context) = File(c.filesDir, "memory.txt")

    fun save(c: Context, q: String, a: String) {
        if (a.startsWith("Ошибка") || q.isBlank()) return
        val f = file(c)
        f.appendText("Вопрос: " + q.trim() + "\nОтвет: " + a.trim() + SEP)
        if (f.length() > 200_000) f.writeText(f.readText().takeLast(150_000))
    }

    private fun words(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 3 }
            .map { it.take(5) }
            .toSet()

    fun recall(c: Context, query: String, limit: Int = 3, maxChars: Int = 900): String {
        val f = file(c)
        if (!f.exists()) return ""
        val qw = words(query)
        if (qw.isEmpty()) return ""
        val found = f.readText().split(SEP)
            .filter { it.isNotBlank() && it.substringAfter("Ответ:", "").isNotBlank() }
            .reversed()
            .map { it to words(it).count { w -> w in qw } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first.trim() }
        if (found.isEmpty()) return ""
        return (" Вспомни прошлые разговоры, если они помогают с вопросом:\n" +
            found.joinToString("\n---\n")).take(maxChars)
    }

    fun clear(c: Context) { file(c).delete() }
}

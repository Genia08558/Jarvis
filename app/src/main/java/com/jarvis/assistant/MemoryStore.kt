package com.jarvis.assistant

import android.content.Context
import java.io.File

object MemoryStore {
    private const val SEP = "\n=====\n"

    private fun file(c: Context) = File(c.filesDir, "memory.txt")

    private fun day(offset: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -offset)
        return java.text.SimpleDateFormat("dd.MM", java.util.Locale.US).format(cal.time)
    }

    fun save(c: Context, q: String, a: String) {
        if (a.startsWith("Ошибка") || q.isBlank()) return
        val f = file(c)
        f.appendText("Дата: " + day(0) + "\nВопрос: " + q.trim() + "\nОтвет: " + a.trim() + SEP)
        if (f.length() > 3_000_000) f.writeText(f.readText().takeLast(2_500_000))
    }

    private fun words(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 3 }
            .map { it.take(5) }
            .toSet()

    /** Старые записи могли сохраниться вместе с зацикленным ответом: чистим ответ при чтении. */
    private fun fix(block: String): String {
        val i = block.indexOf("Ответ:")
        if (i < 0) return block
        return block.substring(0, i + 6) + " " + AntiLoop.clean(block.substring(i + 6).trim())
    }

    fun recall(c: Context, query: String, limit: Int = 3, maxChars: Int = 900): String {
        val f = file(c)
        if (!f.exists()) return ""
        val ql = query.lowercase()
        val blocks = f.readText().split(SEP)
            .filter { it.isNotBlank() && it.substringAfter("Ответ:", "").isNotBlank() }
        val about = Regex("обсужда|говорили|спрашива|разговор|чат|помнишь|вспомни").containsMatchIn(ql)
        val off = when {
            !about -> -1
            ql.contains("позавчера") -> 2
            ql.contains("вчера") -> 1
            ql.contains("сегодня") -> 0
            else -> -1
        }
        if (off >= 0) {
            val d = "Дата: " + day(off)
            val dayBlocks = blocks.filter { it.trim().startsWith(d) }.takeLast(6)
            if (dayBlocks.isEmpty()) return ""
            return (" Вот о чём говорили в тот день:\n" + dayBlocks.joinToString("\n---\n") { fix(it.trim()) }).take(minOf(maxChars * 2, 1100))
        }
        val qw = words(query)
        if (qw.isEmpty()) return ""
        val found = blocks
            .reversed()
            .map { it to words(it).count { w -> w in qw } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { fix(it.first.trim()) }
        if (found.isEmpty()) return ""
        return (" Вспомни прошлые разговоры, если они помогают с вопросом:\n" +
            found.joinToString("\n---\n")).take(maxChars)
    }

    fun clear(c: Context) { file(c).delete() }
}

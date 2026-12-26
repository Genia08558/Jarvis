package com.jarvis.assistant

import android.content.Context
import java.io.File

/** Конспекты, которые Джарвис выучил из Википедии. Лежат в телефоне, работают и офлайн. */
object Study {
    private const val SEP = "\n=====\n"

    private fun file(c: Context) = File(c.filesDir, "knowledge.txt")

    private fun words(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 3 }.map { it.take(5) }.toSet()

    fun topicOf(q: String): String? {
        val t = q.lowercase().trim().trimEnd('.', '!', '?').replace(Regex("^(?:джарвис|альтрон)[,! ]+"), "")
        val m = Regex("^(?:обучись|изучи|выучи)\\s+(.+)$").find(t) ?: return null
        return m.groupValues[1].trim().replaceFirstChar { it.uppercase() }
    }

    fun forgetOf(q: String): String? {
        val t = q.lowercase().trim().trimEnd('.', '!', '?')
        return Regex("^(?:забудь|удали тему)\\s+(.+)$").find(t)?.groupValues?.get(1)?.trim()
    }

    fun isList(q: String): Boolean =
        Regex("^(?:джарвис |альтрон )?(?:что ты (?:выучил|знаешь)|какие темы ты (?:выучил|знаешь)|список тем)[?!.]*$")
            .matches(q.lowercase().trim())

    private fun blocks(c: Context): List<String> {
        val f = file(c)
        if (!f.exists()) return emptyList()
        return f.readText().split(SEP).filter { it.startsWith("Тема: ") }
    }

    private fun topicOfBlock(b: String) = b.substringAfter("Тема: ").substringBefore("\n")

    /** Тянет статью и сохраняет. Вызывать не из главного потока. */
    fun learn(c: Context, topic: String): String {
        val text = Wiki.summary(topic) ?: return "Не нашёл в Википедии «$topic»."
        file(c).appendText("Тема: " + topic + "\n" + text + SEP)
        return "Выучил: $topic. Теперь смогу отвечать на эту тему и без интернета."
    }

    fun list(c: Context): String {
        val t = blocks(c).map { topicOfBlock(it) }
        return if (t.isEmpty()) "Пока я ничему не учился. Скажите «обучись» и тема."
        else "Я выучил: " + t.joinToString(", ") + "."
    }

    fun forget(c: Context, topic: String): String {
        val keep = blocks(c).filterNot { topicOfBlock(it).equals(topic, ignoreCase = true) }
        file(c).writeText(if (keep.isEmpty()) "" else keep.joinToString(SEP) + SEP)
        return "Забыл: $topic."
    }

    /** Выученное, которое подходит к вопросу. Пустая строка, если ничего. */
    fun recall(c: Context, query: String, maxChars: Int = 700): String {
        val qw = words(query)
        if (qw.isEmpty()) return ""
        val found = blocks(c)
            .map { it to words(it).count { w -> w in qw } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(2)
            .map { it.first.trim() }
        if (found.isEmpty()) return ""
        return (" Ты это уже выучил, используй:\n" + found.joinToString("\n---\n")).take(maxChars)
    }
}

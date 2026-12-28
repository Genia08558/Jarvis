package com.jarvis.assistant

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Заметки и список покупок в файле телефона: работают офлайн и отвечают сразу. */
object Notes {
    private fun file(c: Context) = File(c.filesDir, "notes.txt")

    private fun load(c: Context): MutableList<String> =
        try { file(c).readLines(Charsets.UTF_8).filter { it.isNotBlank() }.toMutableList() } catch (e: Exception) { mutableListOf() }

    private fun save(c: Context, lines: List<String>) {
        try { file(c).writeText(lines.joinToString("\n") + "\n", Charsets.UTF_8) } catch (e: Exception) {}
    }

    private fun now(): String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru")).format(Date())

    // строка: тип|дата|текст. Тип: note — заметка, buy — покупка, done — уже куплено
    private fun typeOf(line: String) = line.substringBefore("|")
    private fun dateOf(line: String) = line.substringAfter("|").substringBefore("|")
    private fun textOf(line: String) = line.substringAfter("|").substringAfter("|")

    fun handle(c: Context, q: String, say: (String) -> Unit): Boolean {
        val t = q.trim().trimEnd('.', '!', '?')
            .replace(Regex("^(?:джарвис|альтрон|ультрон)[,! ]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
        val ic = RegexOption.IGNORE_CASE
        fun m(re: String) = Regex(re, ic).find(t)

        m("^(?:запиши|заметка|сделай заметку|запиши заметку)[: ]+(.+)$")?.let { r ->
            val lines = load(c)
            lines.add("note|" + now() + "|" + r.groupValues[1].trim())
            save(c, lines)
            say("Записал.")
            return true
        }
        m("^добавь в (?:список )?покупок[: ]+(.+)$")?.let { r -> addBuy(c, r.groupValues[1], say); return true }
        m("^добавь (.+?) в (?:список )?покупок$")?.let { r -> addBuy(c, r.groupValues[1], say); return true }

        if (m("^(?:что в (?:списке )?покупок|список покупок|покупки)$") != null) {
            val items = load(c).filter { typeOf(it) == "buy" }.map { textOf(it) }
            say(if (items.isEmpty()) "Список покупок пуст." else "В списке покупок: " + items.joinToString(", ") + ".")
            return true
        }

        m("^(?:вычеркни|купил|купила|купили) (.+)$")?.let { r ->
            val key = r.groupValues[1].trim().lowercase()
            val lines = load(c)
            var n = 0
            for (k in lines.indices) {
                if (typeOf(lines[k]) == "buy" && textOf(lines[k]).lowercase().contains(key)) {
                    lines[k] = "done|" + dateOf(lines[k]) + "|" + textOf(lines[k])
                    n++
                }
            }
            save(c, lines)
            say(if (n == 0) "Такого нет в списке покупок." else "Вычеркнул: $key.")
            return true
        }

        if (m("^(?:мои заметки|что я записал|что записал|заметки)$") != null) {
            val notes = load(c).filter { typeOf(it) == "note" }.takeLast(5).reversed()
            say(if (notes.isEmpty()) "Заметок пока нет." else "Последние заметки: " + notes.joinToString(". ") { textOf(it) } + ".")
            return true
        }

        m("^(?:найди|поищи) заметк\\S* (.+)$")?.let { r -> say(find(c, r.groupValues[1])); return true }
        m("^что (?:я )?(?:записал|писал) про (.+)$")?.let { r -> say(find(c, r.groupValues[1])); return true }

        m("^удали заметк\\S* (.+)$")?.let { r ->
            val key = r.groupValues[1].trim().lowercase()
            val lines = load(c)
            val before = lines.size
            lines.removeAll { typeOf(it) == "note" && textOf(it).lowercase().contains(key) }
            save(c, lines)
            val n = before - lines.size
            say(if (n == 0) "Такой заметки нет." else "Удалил заметок: $n.")
            return true
        }
        return false
    }

    private fun addBuy(c: Context, item: String, say: (String) -> Unit) {
        val lines = load(c)
        lines.add("buy|" + now() + "|" + item.trim())
        save(c, lines)
        say("Добавил в список покупок: " + item.trim() + ".")
    }

    private fun find(c: Context, key: String): String {
        val k = key.trim().lowercase()
        val hits = load(c).filter { typeOf(it) == "note" && textOf(it).lowercase().contains(k) }.takeLast(5).reversed()
        return if (hits.isEmpty()) "Ничего не нашёл по слову «$k»." else "Нашёл: " + hits.joinToString(". ") { textOf(it) } + "."
    }
}

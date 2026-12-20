package com.jarvis.assistant

/**
 * Защита от зацикливания маленькой модели: если ответ начал повторять
 * одну и ту же фразу или предложение, всё, что идёт после первого повтора, отбрасывается.
 * Блоки кода (в тройных обратных кавычках) не трогаем: там повторы бывают законными.
 */
object AntiLoop {
    /** Ограда блока кода: три обратные кавычки. */
    private const val FENCE = "\u0060\u0060\u0060"

    /** Сколько слов подряд должно совпасть, чтобы считать это повтором фразы. */
    private const val NGRAM = 8

    private val WORD = Regex("\\S+")
    private val SENT_END = Regex("[.!?…]")
    private val NOT_LETTER = Regex("[^\\p{L}\\p{N}]+")

    fun clean(text: String): String {
        if (text.isBlank()) return text
        val parts = text.split(FENCE)
        val out = StringBuilder()
        for ((i, part) in parts.withIndex()) {
            if (i > 0) out.append(FENCE)
            if (i % 2 == 1) { out.append(part); continue }
            val cut = cutIndex(part)
            if (cut >= 0) {
                out.append(tidy(part.substring(0, cut)))
                val r = out.toString().trim()
                return if (r.isBlank()) text.trim() else r
            }
            out.append(part)
        }
        return out.toString()
    }

    private fun norm(s: String): String =
        s.lowercase().replace(NOT_LETTER, " ").trim()

    /** Индекс символа, с которого начинается повтор, или -1, если повторов нет. */
    private fun cutIndex(s: String): Int {
        var best = -1

        // 1) Повтор фразы из NGRAM слов (ловит и повторы без знаков препинания)
        val toks = WORD.findAll(s).toList()
        val norm = toks.map { norm(it.value) }
        val idx = norm.indices.filter { norm[it].isNotEmpty() }
        val seen = HashSet<String>()
        for (k in 0..(idx.size - NGRAM)) {
            val key = (k until k + NGRAM).joinToString(" ") { norm[idx[it]] }
            if (!seen.add(key)) { best = toks[idx[k]].range.first; break }
        }

        // 2) Повтор предложения целиком (ловит короткие вроде «Слушаю, сэр.»)
        var start = 0
        var prev = ""
        val seenS = HashSet<String>()
        for (m in SENT_END.findAll(s)) {
            val end = m.range.last + 1
            if (best in 0..start) break
            val n = norm(s.substring(start, end))
            val words = if (n.isEmpty()) 0 else n.count { it == ' ' } + 1
            if ((words >= 2 && n == prev) || (words >= 3 && n in seenS)) {
                best = if (best < 0) start else minOf(best, start)
                break
            }
            if (n.isNotEmpty()) { prev = n; seenS.add(n) }
            start = end
        }
        return best
    }

    /** Убирает хвост-обрывок: если ответ оборван на полуслове, возвращаемся к последнему законченному предложению. */
    private fun tidy(s: String): String {
        var t = s.trimEnd(' ', '\n', '\t', ',', ';', ':', '-', '—')
        if (t.isEmpty()) return t
        if (t.last() !in ".!?…") {
            val last = t.indexOfLast { it in ".!?…" }
            if (last >= 20) t = t.substring(0, last + 1)
        }
        return t
    }
}

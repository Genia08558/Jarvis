package com.jarvis.assistant

/** Проценты и перевод единиц. Считает сам, без модели и интернета, поэтому отвечает сразу. */
object Calc {
    private const val N = "(\\d+(?:[.,]\\d+)?)"

    private fun num(s: String): Double = s.replace(',', '.').toDouble()

    private fun fmt(x: Double): String {
        if (x.isNaN() || x.isInfinite()) return "не получилось"
        val r = Math.round(x * 100.0) / 100.0
        return if (r == Math.floor(r) && Math.abs(r) < 1e15) r.toLong().toString()
        else r.toString().trimEnd('0').trimEnd('.')
    }

    // слово -> (категория, коэффициент к базовой единице)
    private val UNITS: Map<String, Pair<String, Double>> = HashMap<String, Pair<String, Double>>().apply {
        for (w in listOf("миля", "мили", "миль", "миле", "mi", "mile", "miles")) put(w, "len" to 1609.344)
        for (w in listOf("километр", "километра", "километров", "километры", "км", "km")) put(w, "len" to 1000.0)
        for (w in listOf("метр", "метра", "метров", "метры", "м", "m")) put(w, "len" to 1.0)
        for (w in listOf("сантиметр", "сантиметра", "сантиметров", "сантиметры", "см", "cm")) put(w, "len" to 0.01)
        for (w in listOf("миллиметр", "миллиметра", "миллиметров", "миллиметры", "мм", "mm")) put(w, "len" to 0.001)
        for (w in listOf("дюйм", "дюйма", "дюймов", "дюймы", "in")) put(w, "len" to 0.0254)
        for (w in listOf("фут", "фута", "футов", "футы", "ft")) put(w, "len" to 0.3048)
        for (w in listOf("ярд", "ярда", "ярдов", "ярды", "yd")) put(w, "len" to 0.9144)
        for (w in listOf("килограмм", "килограмма", "килограммов", "килограммы", "кило", "кг", "kg")) put(w, "wt" to 1.0)
        for (w in listOf("грамм", "грамма", "граммов", "граммы", "г", "g")) put(w, "wt" to 0.001)
        for (w in listOf("фунт", "фунта", "фунтов", "фунты", "lb", "lbs")) put(w, "wt" to 0.45359237)
        for (w in listOf("унция", "унции", "унций", "унцию", "oz")) put(w, "wt" to 0.0283495231)
        for (w in listOf("тонна", "тонны", "тонн", "тонну", "т")) put(w, "wt" to 1000.0)
        for (w in listOf("литр", "литра", "литров", "литры", "л", "l")) put(w, "vol" to 1.0)
        for (w in listOf("миллилитр", "миллилитра", "миллилитров", "миллилитры", "мл", "ml")) put(w, "vol" to 0.001)
        for (w in listOf("галлон", "галлона", "галлонов", "галлоны", "gal")) put(w, "vol" to 3.785411784)
    }

    private fun tempOf(w: String): String? = when (w) {
        "цельсия", "цельсий", "градусов", "градус", "c", "с" -> "C"
        "фаренгейта", "фаренгейт", "f" -> "F"
        "кельвина", "кельвин", "k" -> "K"
        else -> null
    }

    private fun toC(v: Double, from: String): Double = when (from) {
        "F" -> (v - 32) * 5 / 9
        "K" -> v - 273.15
        else -> v
    }

    private fun fromC(v: Double, to: String): Double = when (to) {
        "F" -> v * 9 / 5 + 32
        "K" -> v + 273.15
        else -> v
    }

    fun handle(q: String, say: (String) -> Unit): Boolean {
        val t = q.lowercase().trim().trimEnd('.', '!', '?')
            .replace(Regex("^(?:джарвис|альтрон|ультрон)[,! ]+"), "")
            .replace(Regex("\\s+"), " ")

        // «15% от 2400», «15 процентов от 2400»
        Regex("^" + N + "\\s*(?:%|процент\\S*)\\s+от\\s+" + N + "$").find(t)?.let { m ->
            say(fmt(num(m.groupValues[1]) * num(m.groupValues[2]) / 100)); return true
        }
        // «сколько процентов 300 от 1200»
        Regex("^сколько (?:процентов|процент) " + N + " от " + N + "$").find(t)?.let { m ->
            val b = num(m.groupValues[2])
            if (b == 0.0) { say("На ноль делить нельзя."); return true }
            say(fmt(num(m.groupValues[1]) / b * 100)); return true
        }
        // «прибавь 20% к 500»
        Regex("^(?:прибавь|добавь) " + N + "\\s*%\\s+(?:к|от)\\s+" + N + "$").find(t)?.let { m ->
            say(fmt(num(m.groupValues[2]) * (1 + num(m.groupValues[1]) / 100))); return true
        }
        // «скидка 30% на 1000»
        Regex("^скидка " + N + "\\s*%\\s+на\\s+" + N + "$").find(t)?.let { m ->
            say(fmt(num(m.groupValues[2]) * (1 - num(m.groupValues[1]) / 100))); return true
        }
        // «5 миль в километры», «25 градусов цельсия в фаренгейт»
        Regex("^" + N + " (?:градус\\S* )?(\\S+) (?:в|во) (?:градус\\S* )?(\\S+)$").find(t)?.let { m ->
            val v = num(m.groupValues[1])
            val w1 = m.groupValues[2]
            val w2 = m.groupValues[3]
            val t1 = tempOf(w1)
            val t2 = tempOf(w2)
            if (t1 != null && t2 != null) {
                say(fmt(fromC(toC(v, t1), t2)) + " " + w2 + ".")
                return true
            }
            val u1 = UNITS[w1]
            val u2 = UNITS[w2]
            if (u1 != null && u2 != null && u1.first == u2.first) {
                say(fmt(v * u1.second / u2.second) + " " + w2 + ".")
                return true
            }
        }
        return false
    }
}

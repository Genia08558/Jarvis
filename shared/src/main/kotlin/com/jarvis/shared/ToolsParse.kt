package com.jarvis.shared

/** Разбор фраз про таймер, будильник, случайные числа и курсы. Без Android, работает и на ПК. */
object ToolsParse {
    private val TIMER = Regex("^(?:поставь |заведи |включи )?таймер (?:на )?(\\d+) (секунд\\S*|минут\\S*|мин|час\\S*|ч)$")
    private val ALARM = Regex("^(?:поставь |заведи |включи )?будильник (?:на )?(\\d{1,2})(?::(\\d{2}))?(?: (утра|вечера|дня|ночи))?$")
    private val RANGE = Regex("^(?:случайное число|выбери число|случайно) от (\\d+) до (\\d+)$")
    private val CHOOSE = Regex("^выбери (.+?) или (.+)$")
    private val RATE = Regex("^курс (доллар\\S*|евро|злот\\S*|фунт\\S*)$")

    /** Таймер в секундах или null. */
    fun timerSeconds(t: String): Int? {
        val r = TIMER.find(t) ?: return null
        val n = r.groupValues[1].toInt()
        val unit = r.groupValues[2]
        return when {
            unit.startsWith("сек") -> n
            unit.startsWith("ч") -> n * 3600
            else -> n * 60
        }
    }

    /** Будильник: пара (часы, минуты) в 24-часовом формате или null, если время не поняли. */
    fun alarmTime(t: String): Pair<Int, Int>? {
        val r = ALARM.find(t) ?: return null
        var h = r.groupValues[1].toInt()
        val min = if (r.groupValues[2].isEmpty()) 0 else r.groupValues[2].toInt()
        val part = r.groupValues[3]
        if (h > 23 || min > 59) return null
        if ((part == "вечера" || part == "дня") && h < 12) h += 12
        if (part == "ночи" && h == 12) h = 0
        return Pair(h, min)
    }

    /** Диапазон для случайного числа или null, если второе число меньше первого. */
    fun randomRange(t: String): Pair<Int, Int>? {
        val r = RANGE.find(t) ?: return null
        val a = r.groupValues[1].toInt()
        val b = r.groupValues[2].toInt()
        return if (b < a) null else Pair(a, b)
    }

    /** Два варианта из фразы «выбери X или Y» или null. */
    fun choose(t: String): List<String>? {
        val r = CHOOSE.find(t) ?: return null
        return listOf(r.groupValues[1], r.groupValues[2])
    }

    /** Код валюты (USD, EUR, PLN, GBP) из фразы «курс доллара» или null. */
    fun currencyCode(t: String): String? {
        val r = RATE.find(t) ?: return null
        val w = r.groupValues[1]
        return when {
            w.startsWith("доллар") -> "USD"
            w == "евро" -> "EUR"
            w.startsWith("злот") -> "PLN"
            else -> "GBP"
        }
    }
}

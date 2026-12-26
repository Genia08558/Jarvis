package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Мгновенные ответы без модели: дата, день недели, заряд, простая арифметика. */
object LocalFast {
    private val SUM = Regex("^(?:сколько будет|посчитай|вычисли|сколько)\\s+(-?\\d+(?:[.,]\\d+)?)\\s*(умножить на|разделить на|плюс|минус|\\+|-|\\*|х|x|/)\\s*(-?\\d+(?:[.,]\\d+)?)\\s*[?!.]*$")
    private val DAY = Regex("^(?:какой сегодня день(?: недели)?|какой день недели(?: сегодня)?|какое сегодня число|какая сегодня дата)[?!.]*$")
    private val BATTERY = Regex("^(?:сколько заряда(?: батареи)?|какой заряд(?: батареи)?|заряд батареи|сколько процентов батареи)[?!.]*$")

    private fun fmt(r: Double): String =
        if (r == Math.floor(r) && Math.abs(r) < 1e15) r.toLong().toString()
        else String.format(Locale("ru"), "%.2f", r).trimEnd('0').trimEnd(',')

    /** Ответ или null, если вопрос надо отдать модели. */
    fun answer(c: Context, q: String): String? {
        val t = q.lowercase().replace(Regex("\\s+"), " ").trim()
            .replace(Regex("^(?:джарвис|альтрон)[,! ]+"), "")
        SUM.find(t)?.let { m ->
            val a = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val b = m.groupValues[3].replace(',', '.').toDoubleOrNull() ?: return null
            val r = when (m.groupValues[2]) {
                "плюс", "+" -> a + b
                "минус", "-" -> a - b
                "умножить на", "*", "х", "x" -> a * b
                else -> {
                    if (b == 0.0) return "На ноль делить нельзя."
                    a / b
                }
            }
            return "Ответ: " + fmt(r) + "."
        }
        if (DAY.matches(t)) {
            return if (t.contains("день")) "Сегодня " + SimpleDateFormat("EEEE", Locale("ru")).format(Date()) + "."
            else "Сегодня " + SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date()) + "."
        }
        if (BATTERY.matches(t)) {
            val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return null
            return "Заряд " + (level * 100 / scale) + " процентов."
        }
        return null
    }
}

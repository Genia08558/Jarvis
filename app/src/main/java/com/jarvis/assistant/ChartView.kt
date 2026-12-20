package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

class ChartView(ctx: Context, private val card: Commands.Card) : View(ctx) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#07141A") }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#1F6F86") }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#5CE1FF"); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()
    private val d = ctx.resources.displayMetrics.density

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), (200 * d).toInt())
    }

    private fun t(v: Float): String {
        val r = v.roundToInt()
        return (if (r > 0) "+" else "") + r + "°"
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        stroke.strokeWidth = d
        line.strokeWidth = 2.5f * d
        rect.set(d, d, w - d, h - d)
        c.drawRoundRect(rect, 16 * d, 16 * d, fill)
        c.drawRoundRect(rect, 16 * d, 16 * d, stroke)
        txt.textAlign = Paint.Align.LEFT
        txt.color = Color.parseColor("#5CE1FF"); txt.textSize = 13 * d
        c.drawText(card.title, 16 * d, 28 * d, txt)
        txt.color = Color.WHITE; txt.textSize = 38 * d
        c.drawText(card.big, 16 * d, 74 * d, txt)
        txt.color = Color.parseColor("#9FB4C0"); txt.textSize = 13 * d
        c.drawText(card.sub, 16 * d, 96 * d, txt)
        val s = card.series
        if (s.size < 2) return
        val x0 = 24 * d
        val x1 = w - 24 * d
        val y0 = 126 * d
        val y1 = h - 30 * d
        val mn = s.minOrNull() ?: 0f
        val mx = s.maxOrNull() ?: 0f
        val rg = max(mx - mn, 1f)
        path.reset()
        var iMin = 0
        var iMax = 0
        for (i in s.indices) {
            val x = x0 + (x1 - x0) * i / (s.size - 1)
            val y = y1 - (s[i] - mn) / rg * (y1 - y0)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            if (s[i] < s[iMin]) iMin = i
            if (s[i] > s[iMax]) iMax = i
        }
        c.drawPath(path, line)
        txt.textSize = 11 * d
        txt.textAlign = Paint.Align.CENTER
        for (i in listOf(iMin, iMax)) {
            val x = x0 + (x1 - x0) * i / (s.size - 1)
            val y = y1 - (s[i] - mn) / rg * (y1 - y0)
            c.drawCircle(x, y, 3 * d, dot)
            txt.color = Color.WHITE
            c.drawText(t(s[i]), x.coerceIn(20 * d, w - 20 * d), y - 8 * d, txt)
        }
        txt.color = Color.parseColor("#9FB4C0")
        var k = 0
        while (k < s.size) {
            val x = x0 + (x1 - x0) * k / (s.size - 1)
            c.drawText(String.format("%02d:00", (card.startHour + k) % 24), x.coerceIn(20 * d, w - 20 * d), h - 10 * d, txt)
            k += 6
        }
    }
}

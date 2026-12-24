package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Кристалл из шестиугольников: дышит, крутится и отзывается на речь. */
class OrbView(ctx: Context) : View(ctx) {
    // mode: 0 ждёт, 2 говорит, 3 думает
    var mode = 0
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var time = 0f
    private var turn = 0f

    private val violet = Color.parseColor("#9D7BFF")
    private val mint = Color.parseColor("#4DFFC3")

    fun start() { invalidate() }

    private fun hex(c: Canvas, x: Float, y: Float, r: Float, rot: Float, p: Paint) {
        path.reset()
        for (i in 0 until 6) {
            val a = rot + i * 1.0471976f
            if (i == 0) path.moveTo(x + r * cos(a), y + r * sin(a)) else path.lineTo(x + r * cos(a), y + r * sin(a))
        }
        path.close()
        c.drawPath(path, p)
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val rad = min(width, height) * 0.4f
        if (rad <= 0f) return
        val d = resources.displayMetrics.density
        time += if (mode == 2) 0.22f else if (mode == 3) 0.12f else 0.035f
        turn += if (mode == 3) 0.05f else 0.008f
        val beat = sin(time) * (if (mode == 2) 0.12f else 0.04f)

        fill.color = violet
        for (i in 3 downTo 1) {
            fill.alpha = 16
            hex(c, cx, cy, rad * (0.3f + 0.17f * i) * (1f + beat), turn, fill)
        }
        line.strokeWidth = 1.5f * d
        for (k in 1..3) {
            line.color = if (k == 2) mint else violet
            line.alpha = 230 - k * 45
            hex(c, cx, cy, rad * (0.38f + 0.2f * k) * (1f + beat / k), turn * (if (k == 2) -1.6f else 1f) + k * 0.3f, line)
        }
        for (i in 0 until 6) {
            val a = -turn * 2f + i * 1.0471976f
            val wave = if (mode == 2) sin(time + i) * 0.1f else 0f
            val dist = rad * (0.82f + wave)
            fill.color = if (i % 2 == 0) mint else violet
            hex(c, cx + dist * cos(a), cy + dist * sin(a), rad * 0.07f, a, fill)
        }
        fill.color = violet
        hex(c, cx, cy, rad * 0.3f * (1f + beat * 2f), -turn, fill)
        fill.color = mint
        hex(c, cx, cy, rad * 0.16f * (1f + beat * 3f), turn * 2f, fill)
        postInvalidateDelayed(if (mode == 0) 40L else 16L)
    }
}

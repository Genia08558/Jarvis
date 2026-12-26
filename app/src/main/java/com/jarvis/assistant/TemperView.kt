package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.sin

/** Полоса волн в цветах побежалости: зелёный, голубой, золотистый, коричневый. */
class TemperView(ctx: Context) : View(ctx) {
    private val colors = intArrayOf(0xFF2E8B6E.toInt(), 0xFF2A7FB8.toInt(), 0xFFC9A227.toInt(), 0xFF7A4A22.toInt())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    var speaking = false

    private val tick = object : Runnable {
        override fun run() {
            t += if (speaking) 0.06f else 0.02f
            invalidate()
            postDelayed(this, 33)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val amp = (if (speaking) 0.6f else 0.3f) * h
        for (i in colors.indices) {
            val path = Path()
            val base = h * (0.3f + i * 0.12f)
            path.moveTo(0f, h)
            var x = 0f
            while (x <= w) {
                val y = base + amp * 0.5f * sin(x / w * 6.283f * (1f + i * 0.3f) + t + i)
                path.lineTo(x, y)
                x += 8f
            }
            path.lineTo(w, h)
            path.close()
            paint.color = colors[i]
            paint.alpha = 110 - i * 15
            c.drawPath(path, paint)
        }
    }
}

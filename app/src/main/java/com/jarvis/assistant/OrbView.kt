package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class OrbView(ctx: Context) : View(ctx) {
    // mode: 2 говорит, 3 думает
    var mode = 3
    private val n = 260
    private val xs = FloatArray(n)
    private val ys = FloatArray(n)
    private val zs = FloatArray(n)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var angle = 0f
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f }
    private var pulse = 0f

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        val ga = (PI * (3.0 - sqrt(5.0))).toFloat()
        for (i in 0 until n) {
            val y = 1f - 2f * (i + 0.5f) / n
            val r = sqrt(1f - y * y)
            val t = ga * i
            xs[i] = cos(t) * r
            ys[i] = y
            zs[i] = sin(t) * r
        }
    }

    fun start() { invalidate() }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val rad = min(width, height) * 0.42f
        angle += if (mode == 3) 0.07f else 0.025f
        pulse += 0.09f
        val k = 1f + (if (mode == 2) 0.12f else 0.05f) * sin(pulse)
        val ca = cos(angle)
        val sa = sin(angle)
        ring.color = Color.argb(70, 92, 225, 255)
        c.drawCircle(cx, cy, rad * 1.18f * (1f + 0.02f * sin(pulse)), ring)
        ring.color = Color.argb(35, 92, 225, 255)
        c.drawCircle(cx, cy, rad * 1.34f, ring)
        for (i in 0 until n) {
            val x = xs[i] * ca + zs[i] * sa
            val z = -xs[i] * sa + zs[i] * ca
            val d = (z + 1f) / 2f
            paint.color = Color.argb((50 + 190 * d).toInt(), 80, (170 + 85 * d).toInt(), 255)
            c.drawCircle(cx + x * rad * k, cy + ys[i] * rad * k, 1.4f + 2.6f * d, paint)
        }
        postInvalidateOnAnimation()
    }
}

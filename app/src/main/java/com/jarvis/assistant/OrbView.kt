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
    // mode: 0 покой, 1 слушает, 2 говорит, 3 думает
    var mode = 0
    private val n = 260
    private val xs = FloatArray(n)
    private val ys = FloatArray(n)
    private val zs = FloatArray(n)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var angle = 0f
    private var pulse = 0f
    private var running = false
    fun start() { running = true; invalidate() }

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

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val rad = min(width, height) * 0.42f
        angle += when (mode) { 1 -> 0.035f; 2 -> 0.025f; 3 -> 0.07f; else -> 0.01f }
        pulse += 0.09f
        val amp = when (mode) { 2 -> 0.12f; 1 -> 0.08f; 3 -> 0.05f; else -> 0.03f }
        val k = 1f + amp * sin(pulse)
        val ca = cos(angle)
        val sa = sin(angle)
        for (i in 0 until n) {
            val x = xs[i] * ca + zs[i] * sa
            val z = -xs[i] * sa + zs[i] * ca
            val d = (z + 1f) / 2f
            paint.color = Color.argb((50 + 190 * d).toInt(), 80, (170 + 85 * d).toInt(), 255)
            c.drawCircle(cx + x * rad * k, cy + ys[i] * rad * k, 1.4f + 2.6f * d, paint)
        }
        if (running) postInvalidateOnAnimation()
    }
}

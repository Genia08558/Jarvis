package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class OrbView(ctx: Context) : View(ctx) {
    // mode: 0 ждёт, 2 говорит, 3 думает
    var mode = 0
    private val n = 620
    private val xs = FloatArray(n)
    private val ys = FloatArray(n)
    private val zs = FloatArray(n)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var angle = 0f
    private var time = 0f
    private var amp = 0f
    private var glowR = 0f
    private val helmet = ctx.getDrawable(R.drawable.ic_helmet)

    init {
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
        val rad = min(width, height) * 0.37f
        if (rad <= 0f) return
        val d0 = resources.displayMetrics.density
        angle += when (mode) { 3 -> 0.045f; 2 -> 0.018f; else -> 0.007f }
        time += if (mode == 0) 0.04f else 0.16f
        amp += ((if (mode == 2) 0.09f else if (mode == 3) 0.04f else 0.012f) - amp) * 0.1f
        if (glowR != rad) {
            glowR = rad
            glow.shader = RadialGradient(cx, cy, rad * 1.25f,
                intArrayOf(Color.argb(120, 40, 150, 175), Color.argb(55, 30, 90, 140), Color.TRANSPARENT),
                floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawCircle(cx, cy, rad * 1.25f, glow)
        val ca = cos(angle)
        val sa = sin(angle)
        for (i in 0 until n) {
            val x = xs[i] * ca + zs[i] * sa
            val z = -xs[i] * sa + zs[i] * ca
            val y = ys[i]
            val k = 1f + amp * sin(time + 5f * y + 3f * x) * sin(time * 0.7f + 4f * z)
            val d = (z + 1f) / 2f
            paint.color = Color.argb((45 + 210 * d).toInt(), (110 + 120 * d).toInt(), (190 + 60 * d).toInt(), 255)
            c.drawCircle(cx + x * rad * k, cy + y * rad * k, d0 * (0.6f + 1.1f * d), paint)
        }
        helmet?.let {
            val half = (rad * 1.05f).toInt()
            it.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
            it.draw(c)
        }
        postInvalidateDelayed(if (mode == 0) 40L else 16L)
    }
}

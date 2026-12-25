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

/** Сфера из точек: медленно дышит во все стороны, при речи сильнее. */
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
    private var power = 0.2f
    private var glowR = 0f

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
        angle += when (mode) { 3 -> 0.004f; 2 -> 0.002f; else -> 0.0006f }
        time += when (mode) { 2 -> 0.02f; 3 -> 0.013f; else -> 0.006f }
        power += ((if (mode == 2) 1f else if (mode == 3) 0.5f else 0.2f) - power) * 0.02f
        if (glowR != rad) {
            glowR = rad
            glow.shader = RadialGradient(cx, cy, rad * 1.3f,
                intArrayOf(Color.argb(120, 40, 150, 175), Color.argb(55, 30, 90, 140), Color.TRANSPARENT),
                floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawCircle(cx, cy, rad * 1.3f, glow)
        val ca = cos(angle)
        val sa = sin(angle)
        for (i in 0 until n) {
            val px = xs[i]
            val py = ys[i]
            val pz = zs[i]
            // три медленные волны в разных направлениях: сфера дышит неравномерно, не в одну сторону
            val s = 1f + power * (0.03f * sin(time * 0.9f + 3f * px + 2f * py) +
                0.025f * sin(time * 0.7f - 2f * pz + 4f * px) +
                0.02f * sin(time * 1.1f + 5f * py - 3f * pz))
            val x = px * ca + pz * sa
            val z = -px * sa + pz * ca
            val depth = (z + 1f) / 2f
            paint.color = Color.argb((45 + 210 * depth).toInt(), (110 + 120 * depth).toInt(), (190 + 60 * depth).toInt(), 255)
            c.drawCircle(cx + x * rad * s, cy + py * rad * s, d0 * (0.6f + 1.1f * depth), paint)
        }
        postInvalidateDelayed(33L)
    }
}

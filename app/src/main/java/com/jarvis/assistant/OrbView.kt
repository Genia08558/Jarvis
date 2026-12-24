package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Сфера из точек, по которой ходят волны, как по воде. */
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
    private var power = 0.5f
    private var glowR = 0f
    private var nextDrop = 0f

    // капли: место на сфере и время падения
    private val drops = 4
    private val dx = FloatArray(drops)
    private val dy = FloatArray(drops)
    private val dz = FloatArray(drops)
    private val born = FloatArray(drops) { -100f }
    private var last = 0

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

    private fun drop() {
        val y = Math.random().toFloat() * 1.6f - 0.8f
        val a = Math.random().toFloat() * 6.2831855f
        val r = sqrt(1f - y * y)
        // капля всегда на передней стороне, чтобы волну было видно
        val front = sqrt(1f - y * y) * kotlin.math.abs(sin(a))
        val side = r * cos(a)
        val ca = cos(angle)
        val sa = sin(angle)
        dx[last] = side * ca - front * sa
        dy[last] = y
        dz[last] = side * sa + front * ca
        born[last] = time
        last = (last + 1) % drops
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val rad = min(width, height) * 0.37f
        if (rad <= 0f) return
        val d0 = resources.displayMetrics.density
        angle += when (mode) { 3 -> 0.03f; 2 -> 0.012f; else -> 0.005f }
        time += 0.05f
        power += ((if (mode == 2) 1.8f else if (mode == 3) 1.2f else 0.6f) - power) * 0.08f
        if (time >= nextDrop) {
            drop()
            nextDrop = time + (if (mode == 2) 0.35f else if (mode == 3) 0.6f else 1.6f) * (0.6f + Math.random().toFloat())
        }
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
            // спокойная зыбь из двух встречных волн
            var wave = 0.022f * sin(time * 2.3f + 5f * py + 3f * px) + 0.018f * sin(time * 1.7f - 6f * px + 4f * pz)
            var crest = 0f
            for (k in 0 until drops) {
                val age = time - born[k]
                if (age > 3f) continue
                val dot = (px * dx[k] + py * dy[k] + pz * dz[k]).coerceIn(-1f, 1f)
                val gap = acos(dot) - age * 1.6f
                val ring = exp(-gap * gap * 22f) * (1f - age / 3f)
                wave += 0.11f * ring * cos(gap * 9f)
                crest += ring
            }
            val s = 1f + wave * power
            val x = px * ca + pz * sa
            val z = -px * sa + pz * ca
            val depth = (z + 1f) / 2f
            val light = (crest * power).coerceIn(0f, 1f)
            paint.color = Color.argb((45 + 210 * maxOf(depth, light)).toInt(), (110 + 120 * depth + 25 * light).toInt(), (190 + 60 * depth).toInt(), 255)
            c.drawCircle(cx + x * rad * s, cy + py * rad * s, d0 * (0.6f + 1.1f * depth + 0.9f * light), paint)
        }
        postInvalidateDelayed(16L)
    }
}

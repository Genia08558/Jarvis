package com.jarvis.assistant

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object Sharpener {
    var lastAuto = 1f
    private fun lum(c: Int): Float =
        0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)

    private fun blurLum(px: IntArray, w: Int, h: Int): FloatArray {
        val tmp = FloatArray(w * h)
        for (y in 0 until h) {
            val b = y * w
            for (x in 0 until w) {
                tmp[b + x] = (lum(px[b + max(x - 2, 0)]) + 4f * lum(px[b + max(x - 1, 0)]) +
                    6f * lum(px[b + x]) + 4f * lum(px[b + min(x + 1, w - 1)]) +
                    lum(px[b + min(x + 2, w - 1)])) / 16f
            }
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            val r0 = max(y - 2, 0) * w
            val r1 = max(y - 1, 0) * w
            val r2 = y * w
            val r3 = min(y + 1, h - 1) * w
            val r4 = min(y + 2, h - 1) * w
            for (x in 0 until w) {
                out[r2 + x] = (tmp[r0 + x] + 4f * tmp[r1 + x] + 6f * tmp[r2 + x] +
                    4f * tmp[r3 + x] + tmp[r4 + x]) / 16f
            }
        }
        return out
    }

    fun sharpen(src: Bitmap, strength: Float = 0f): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val blur = blurLum(px, w, h)

        var amount = strength
        if (amount <= 0f) {
            var sum = 0.0
            var n = 0
            var i = 0
            while (i < px.size) {
                sum += abs(lum(px[i]) - blur[i])
                n++
                i += 7
            }
            val detail = (sum / max(n, 1)).toFloat()
            amount = (3.2f - detail * 0.4f).coerceIn(0.5f, 2.8f)
        }

        lastAuto = amount
        for (i in px.indices) {
            var d = lum(px[i]) - blur[i]
            if (abs(d) < 2f) d *= 0.3f
            d = (d * amount).coerceIn(-60f, 60f)
            val c = px[i]
            px[i] = Color.rgb(
                (Color.red(c) + d).toInt().coerceIn(0, 255),
                (Color.green(c) + d).toInt().coerceIn(0, 255),
                (Color.blue(c) + d).toInt().coerceIn(0, 255)
            )
        }
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        res.setPixels(px, 0, w, 0, 0, w, h)
        return res
    }
}

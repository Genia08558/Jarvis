package com.jarvis.assistant

import android.graphics.Bitmap
import android.graphics.Color

object Sharpener {
    fun sharpen(src: Bitmap, amount: Float = 0.8f): Bitmap {
        val w = src.width
        val h = src.height
        val inp = IntArray(w * h)
        src.getPixels(inp, 0, w, 0, 0, w, h)
        val out = inp.copyOf()
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                var r = 0; var g = 0; var b = 0
                val c = inp[i]
                val n = intArrayOf(inp[i - 1], inp[i + 1], inp[i - w], inp[i + w])
                for (p in n) { r += Color.red(p); g += Color.green(p); b += Color.blue(p) }
                val nr = (Color.red(c) * (1 + 4 * amount) - r * amount).toInt().coerceIn(0, 255)
                val ng = (Color.green(c) * (1 + 4 * amount) - g * amount).toInt().coerceIn(0, 255)
                val nb = (Color.blue(c) * (1 + 4 * amount) - b * amount).toInt().coerceIn(0, 255)
                out[i] = Color.rgb(nr, ng, nb)
            }
        }
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        res.setPixels(out, 0, w, 0, 0, w, h)
        return res
    }
}

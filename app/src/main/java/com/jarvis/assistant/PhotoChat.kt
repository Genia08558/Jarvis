package com.jarvis.assistant

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.MediaStore
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class PhotoChat(private val act: Activity, private val log: LinearLayout, private val scroll: ScrollView) {
    private val dens = act.resources.displayMetrics.density
    private fun dp(v: Int) = (v * dens).toInt()
    private val gold = Color.parseColor("#F4C95D")

    fun newCameraUri(): Uri? {
        return try {
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "jarvis_cam_" + System.currentTimeMillis() + ".jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (android.os.Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Jarvis")
            }
            act.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
        } catch (e: Throwable) { null }
    }

    private fun rotation(uri: Uri): Int = try {
        act.contentResolver.openInputStream(uri)?.use {
            when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90
                3 -> 180
                8 -> 270
                else -> 0
            }
        } ?: 0
    } catch (e: Throwable) { 0 }

    private fun load(uri: Uri): Bitmap {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        act.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
        var sample = 1
        while (maxOf(b.outWidth, b.outHeight) / sample > 2000) sample *= 2
        val o = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = act.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) } ?: throw Exception("фото не открылось")
        val deg = rotation(uri)
        if (deg != 0) {
            val m = Matrix()
            m.postRotate(deg.toFloat())
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        return bmp
    }

    private fun save(bmp: Bitmap): Uri? {
        return try {
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "jarvis_" + System.currentTimeMillis() + ".jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (android.os.Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Jarvis")
            }
            val d = act.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return null
            act.contentResolver.openOutputStream(d)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            d
        } catch (e: Throwable) { null }
    }

    fun process(uri: Uri) {
        Toast.makeText(act, "Улучшаю фото...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val base = load(uri)
                val res = Sharpener.sharpen(base)
                val auto = Sharpener.lastAuto
                val saved = save(res)
                act.runOnUiThread { addBubble(base, res, auto, saved) }
            } catch (e: Throwable) {
                act.runOnUiThread { Toast.makeText(act, "Ошибка: " + e.message, Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    fun choose(onCamera: () -> Unit, onGallery: () -> Unit) {
        AlertDialog.Builder(act).setTitle("Фото")
            .setItems(arrayOf("📷 Снять", "🖼 Из галереи")) { _, i -> if (i == 0) onCamera() else onGallery() }
            .show()
    }

    private fun addBubble(base: Bitmap, first: Bitmap, auto: Float, firstUri: Uri?) {
        val factors = floatArrayOf(0f, 0.4f, 0.7f, 1f, 1.4f, 1.9f, 2.5f)
        var level = 3
        var savedUri = firstUri
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply { setColor(Color.parseColor("#13294D")); cornerRadius = dp(16).toFloat() }
        }
        val img = ImageView(act).apply { adjustViewBounds = true; setImageBitmap(first) }
        val status = TextView(act).apply { setTextColor(Color.WHITE); textSize = 13f; setPadding(0, dp(6), 0, dp(2)) }
        val minus = TextView(act).apply { text = "−"; setTextColor(gold); textSize = 28f; setPadding(dp(20), dp(2), dp(20), dp(2)) }
        val plus = TextView(act).apply { text = "＋"; setTextColor(gold); textSize = 28f; setPadding(dp(20), dp(2), dp(20), dp(2)) }
        val label = TextView(act).apply { setTextColor(Color.WHITE); textSize = 14f; gravity = android.view.Gravity.CENTER }
        fun title() { label.text = if (level == 0) "Оригинал" else "Резкость: " + level + " из 6" }
        fun setStatus(u: Uri?) { status.text = if (u != null) "✔ В галерее (Pictures/Jarvis)" else "Не удалось сохранить" }
        title()
        setStatus(firstUri)
        var busy = false
        fun setLevel(n: Int) {
            if (busy || n < 0 || n > 6) return
            busy = true
            label.text = "Работаю..."
            Thread {
                try {
                    val r = if (n == 0) base else Sharpener.sharpen(base, auto * factors[n])
                    val u = save(r)
                    val old = savedUri
                    act.runOnUiThread {
                        level = n
                        img.setImageBitmap(r)
                        if (u != null) {
                            savedUri = u
                            if (old != null) { try { act.contentResolver.delete(old, null, null) } catch (e: Throwable) {} }
                        }
                        setStatus(savedUri)
                        title()
                        busy = false
                    }
                } catch (e: Throwable) {
                    act.runOnUiThread {
                        title()
                        busy = false
                        Toast.makeText(act, "Ошибка: " + e.message, Toast.LENGTH_LONG).show()
                    }
                }
            }.start()
        }
        minus.setOnClickListener { setLevel(level - 1) }
        plus.setOnClickListener { setLevel(level + 1) }
        val ctl = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        ctl.addView(minus)
        ctl.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
        ctl.addView(plus)
        box.addView(img, LinearLayout.LayoutParams(-1, -2))
        box.addView(status)
        box.addView(ctl, LinearLayout.LayoutParams(-1, -2))
        val lp = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5); bottomMargin = dp(5) }
        log.addView(box, lp)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }
}

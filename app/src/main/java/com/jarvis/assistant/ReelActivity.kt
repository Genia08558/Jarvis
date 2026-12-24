package com.jarvis.assistant

import android.content.ContentValues
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import java.io.File

/** Простой монтаж для Reels: куски из нескольких видео, кадр 9:16, заголовок. */
class ReelActivity : AppCompatActivity() {
    private var clips: List<Uri> = emptyList()
    private lateinit var info: TextView
    private lateinit var title: EditText
    private lateinit var seconds: EditText
    private lateinit var make: Button
    private var transformer: Transformer? = null

    private val pick = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { list: List<Uri> ->
        if (list.isNotEmpty()) {
            clips = list
            info.text = "Выбрано видео: ${list.size}. Порядок в ролике — как в списке выбора."
            make.isEnabled = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(48, 48, 48, 48)
        }
        info = TextView(this).apply { text = "Монтаж ролика для Instagram"; setTextColor(Color.WHITE); textSize = 18f }
        title = EditText(this).apply { hint = "Заголовок на видео (можно пусто)"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        seconds = EditText(this).apply { setText("3"); hint = "Секунд из каждого видео"; inputType = android.text.InputType.TYPE_CLASS_NUMBER; setTextColor(Color.WHITE) }
        val choose = Button(this).apply { text = "1. Выбрать видео"; setOnClickListener { pick.launch("video/*") } }
        make = Button(this).apply { text = "2. Смонтировать"; isEnabled = false; setOnClickListener { export() } }
        root.addView(info)
        root.addView(choose)
        root.addView(TextView(this).apply { text = "Секунд из начала каждого видео:"; setTextColor(Color.GRAY) })
        root.addView(seconds)
        root.addView(title)
        root.addView(make)
        setContentView(root)
    }

    private fun export() {
        val sec = (seconds.text.toString().toLongOrNull() ?: 3L).coerceIn(1L, 60L)
        val text = title.text.toString().trim()
        val effects = mutableListOf<Effect>(Presentation.createForWidthAndHeight(1080, 1920, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
        if (text.isNotEmpty()) {
            val s = SpannableString(text)
            s.setSpan(AbsoluteSizeSpan(72), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(ForegroundColorSpan(Color.WHITE), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            effects.add(OverlayEffect(ImmutableList.of<TextureOverlay>(TextOverlay.createStaticTextOverlay(s))))
        }
        val items = clips.map { uri ->
            val media = MediaItem.Builder().setUri(uri)
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(sec * 1000).build())
                .build()
            EditedMediaItem.Builder(media).setEffects(Effects(listOf<AudioProcessor>(), effects)).build()
        }
        val out = File(cacheDir, "reel.mp4")
        out.delete()
        val t = Transformer.Builder(this).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) { save(out) }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                done("Не получилось смонтировать: ${exportException.errorCodeName}")
            }
        }).build()
        transformer = t
        make.isEnabled = false
        info.text = "Монтирую… не закрывай этот экран."
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try {
            t.start(Composition.Builder(listOf(EditedMediaItemSequence(items))).build(), out.absolutePath)
        } catch (e: Throwable) { done("Не получилось смонтировать: ${e.message}") }
    }

    private fun save(file: File) {
        Thread {
            val msg = try {
                val v = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "reel_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (android.os.Build.VERSION.SDK_INT >= 29) put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Jarvis")
                }
                val dest = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v) ?: throw Exception("не удалось сохранить")
                contentResolver.openOutputStream(dest)!!.use { o -> file.inputStream().use { it.copyTo(o) } }
                "Готово! Ролик в галерее, папка Movies/Jarvis."
            } catch (e: Throwable) { "Ошибка сохранения: ${e.message}" }
            runOnUiThread { done(msg) }
        }.start()
    }

    private fun done(msg: String) {
        info.text = msg
        make.isEnabled = true
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDestroy() {
        try { transformer?.cancel() } catch (e: Throwable) {}
        super.onDestroy()
    }
}

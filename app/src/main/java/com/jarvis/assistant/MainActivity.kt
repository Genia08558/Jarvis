package com.jarvis.assistant

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import kotlin.concurrent.thread

const val MODEL_URL = "https://github.com/AB527/open-model/releases/download/v1/gemma3-1b-it-int4.task"
const val MODEL_FILE = "model.task"

class MainActivity : AppCompatActivity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var log: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var send: Button
    private var llm: LlmInference? = null
    private val history = StringBuilder()
    private var userName = ""
    private lateinit var voice: VoiceHelper
    private var orb: OrbView? = null

    private val gold = Color.parseColor("#F2C14E")
    private val navy = Color.parseColor("#0B1A33")
    private val panel = Color.parseColor("#13294D")
    private val blue = Color.parseColor("#2B5EA8")
    private val softRed = Color.parseColor("#E0707A")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun bg(color: Int, radius: Int = 16, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            voice = VoiceHelper(this, { t -> runOnUiThread { input.setText(t); onSend() } }, { m -> Toast.makeText(this, m, Toast.LENGTH_SHORT).show() })
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 1)
            userName = getSharedPreferences("j", 0).getString("name", "") ?: ""
            buildUi()
            if (userName.isEmpty()) askName() else start()
        } catch (e: Throwable) {
            android.app.AlertDialog.Builder(this)
                .setTitle("Сбой")
                .setMessage(android.util.Log.getStackTraceString(e).take(2500))
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(navy)
        }
        val header = TextView(this).apply {
            text = "ДЖАРВИС"
            setTextColor(gold)
            textSize = 20f
            letterSpacing = 0.25f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#13294D"), Color.parseColor("#3A2A4D"), Color.parseColor("#6B3A4D"))
            )
        }
        header.setOnClickListener { sess?.open() }
        val topBar = android.widget.FrameLayout(this)
        topBar.addView(header, android.widget.FrameLayout.LayoutParams(-1, -2))
        val menuBtn = TextView(this).apply {
            text = "⋮"; textSize = 26f; setTextColor(gold)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { sess?.menu(this) }
        }
        topBar.addView(menuBtn, android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL))
        root.addView(topBar, ViewGroup.LayoutParams(-1, -2))
        orb = OrbView(this)
        root.addView(orb, LinearLayout.LayoutParams(-1, dp(150)))

        log = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll = ScrollView(this).apply { addView(log) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }
        input = EditText(this).apply {
            hint = "Напиши Джарвису..."
            setHintTextColor(Color.parseColor("#8FA3C4"))
            setTextColor(Color.WHITE)
            background = bg(panel, 22, Color.parseColor("#2A4A7C"))
            setPadding(dp(16), dp(12), dp(16), dp(12))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 4
        }
        send = Button(this).apply {
            text = "➤"
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(softRed, gold)
            ).apply { cornerRadius = dp(22).toFloat() }
            setOnClickListener { onSend() }
        }
        row.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        val mic = Button(this).apply { text = "🎤"; setOnClickListener { orb?.mode = 1; ui.postDelayed({ orb?.mode = 0 }, 7000); voice.listen() } }
        val clear = Button(this).apply { text = "🗑"; setOnClickListener { log.removeAllViews(); history.setLength(0) } }
        row.addView(mic, LinearLayout.LayoutParams(dp(52), dp(48)).apply { leftMargin = dp(6) })
        row.addView(Button(this).apply { text = "📷"; setOnClickListener { photoChoice() } }, LinearLayout.LayoutParams(dp(44), dp(48)).apply { leftMargin = dp(6) })
        row.addView(send, LinearLayout.LayoutParams(dp(56), dp(48)).apply { leftMargin = dp(8) })
        root.addView(row, ViewGroup.LayoutParams(-1, -2))
        sess = try { SessionUI(this) { id -> loadSession(id) } } catch (e: Throwable) { null }
        val content: android.view.View = try { sess?.wrap(root) ?: root } catch (e: Throwable) { root }
        setContentView(content)
        try { loadSession(SessionStore.current(this)) } catch (e: Throwable) { android.widget.Toast.makeText(this, "Сессии: " + e.message, android.widget.Toast.LENGTH_LONG).show() }
    }

    private fun bubble(text: String, mine: Boolean): TextView {
        val tv = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = if (mine) bg(blue) else bg(panel, 16, Color.parseColor("#8A7430"))
        }
        val lp = LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(5); bottomMargin = dp(5)
            gravity = if (mine) Gravity.END else Gravity.START
            if (mine) leftMargin = dp(60) else rightMargin = dp(60)
        }
        log.addView(tv, lp)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        return tv
    }

    private fun askName() {
        send.isEnabled = false
        bubble("Привет! Я Джарвис. Как тебя зовут?", false)
        val et = EditText(this).apply { hint = "Твоё имя"; setSingleLine() }
        android.app.AlertDialog.Builder(this)
            .setTitle("Как тебя зовут?")
            .setView(et)
            .setCancelable(false)
            .setPositiveButton("Готово") { _, _ ->
                userName = et.text.toString().trim().ifEmpty { "друг" }
                getSharedPreferences("j", 0).edit().putString("name", userName).apply()
                start()
            }.show()
    }

    private fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val g = when { h < 5 -> "Доброй ночи"; h < 12 -> "Доброе утро"; h < 18 -> "Добрый день"; else -> "Добрый вечер" }
        return "$g, $userName. Джарвис к вашим услугам."
    }

    private fun start() {
        send.isEnabled = false
        val f = File(filesDir, MODEL_FILE)
        if (f.exists() && f.length() > 100_000_000) loadModel(f) else download(f)
    }

    private fun download(f: File) {
        val status = bubble("Скачиваю модель, это один раз. Нужен Wi-Fi...", false)
        thread {
            try {
                val tmp = File(filesDir, MODEL_FILE + ".part")
                val c = URL(MODEL_URL).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 30000
                val total = c.contentLengthLong
                var got = 0L
                var lastShown = -1
                c.inputStream.use { ins ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            got += n
                            val pct = if (total > 0) (got * 100 / total).toInt() else 0
                            if (pct != lastShown) {
                                lastShown = pct
                                ui.post { status.text = "Скачиваю модель: $pct%" }
                            }
                        }
                    }
                }
                tmp.renameTo(f)
                ui.post { loadModel(f) }
            } catch (e: Exception) {
                ui.post { status.text = "Не вышло скачать: ${e.message}. Закрой и открой приложение, чтобы повторить." }
            }
        }
    }

    private fun loadModel(f: File) {
        val status = bubble("Загружаю модель в память...", false)
        thread {
            try {
                val opts = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(f.absolutePath)
                    .setMaxTokens(1024)
                    .build()
                llm = LlmInference.createFromOptions(this, opts)
                ui.post {
                    log.removeView(status)
                    bubble(greeting(), false)
                    orb?.start()
                    send.isEnabled = true
                }
            } catch (e: Throwable) {
                ui.post { status.text = "Ошибка загрузки модели: ${e.message}" }
            }
        }
    }

    private fun onSend() {
        val sid = SessionStore.current(this)
        val q = input.text.toString().trim()
        if (q.isEmpty()) return
        if (tryMessage(q)) return
        val m = llm ?: return
        input.setText("")
        bubble(q, true)
        val wait = bubble("...", false)
        orb?.mode = 3
        send.isEnabled = false
        history.append("<start_of_turn>user\n").append(q).append("<end_of_turn>\n<start_of_turn>model\n")
        val prompt = "<start_of_turn>user\nТы Джарвис, вежливый, спокойный и слегка ироничный ИИ-дворецкий. Обращайся к пользователю по имени ($userName) или «сэр». Отвечай только на русском языке, коротко, одним-двумя предложениями, без смайликов." + MemoryStore.recall(this, q) + "<end_of_turn>\n" + trimHistory()
        thread {
            val ans = try { synchronized(llmLock) { gen(m, prompt) }.trim() } catch (e: Throwable) { "Ошибка: ${e.message}" }
            history.append(ans).append("<end_of_turn>\n")
            try { SessionStore.addMessage(this, sid, q, ans) } catch (e: Throwable) {}
            Thread {
                        try {
                            if (SessionStore.needsTitle(this, sid)) {
                                val tp = "<start_of_turn>user\nНазови тему вопроса двумя-четырьмя словами, без кавычек и точки: " + q + "<end_of_turn>\n<start_of_turn>model\n"
                                var t = synchronized(llmLock) { gen(m, tp) }.trim().lines().first().trim().trim('"', '«', '»', '.')
                                if (t.isEmpty() || t.startsWith("Ошибка")) t = q.trim().take(30)
                                SessionStore.setTitle(this, sid, t.take(40), false)
                                runOnUiThread { sess?.refresh() }
                            }
                        } catch (e: Throwable) {}
                    }.start()
            MemoryStore.save(this, q, ans)
            ui.post {
                wait.text = ans
                    voice.speak(ans); orb?.mode = 2; ui.postDelayed({ orb?.mode = 0 }, maxOf(1500L, ans.length * 65L))
                send.isEnabled = true
                scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
    }

        private val pickPhoto = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        if (uri != null) photoChat.process(uri)
    }

    private fun processPhoto(uri: android.net.Uri) {
        android.widget.Toast.makeText(this, "Улучшаю фото...", android.widget.Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3000) sample *= 2
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) } ?: throw Exception("фото не открылось")
                val result = Sharpener.sharpen(bmp)
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "jarvis_" + System.currentTimeMillis() + ".jpg")
                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (android.os.Build.VERSION.SDK_INT >= 29) put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Jarvis")
                }
                val dest = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw Exception("не удалось сохранить")
                contentResolver.openOutputStream(dest)?.use { result.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
                runOnUiThread { android.widget.Toast.makeText(this, "Готово: Pictures/Jarvis", android.widget.Toast.LENGTH_LONG).show() }
            } catch (e: Throwable) {
                runOnUiThread { android.widget.Toast.makeText(this, "Ошибка: " + e.message, android.widget.Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

        private var sess: SessionUI? = null
    private val llmLock = Any()

    private fun loadSession(id: String) {
        log.removeAllViews()
        history.setLength(0)
        for ((q, a) in SessionStore.messages(this, id)) {
            bubble(q, true)
            bubble(a, false)
            history.append("<start_of_turn>user\n").append(q).append("<end_of_turn>\n<start_of_turn>model\n").append(a).append("<end_of_turn>\n")
        }
    }

        private val photoChat by lazy { PhotoChat(this, log, scroll) }
    private var camUri: android.net.Uri? = null
    private val takePhoto = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri
        if (ok && u != null) photoChat.process(u)
    }

    private fun photoChoice() {
        photoChat.choose({
            val u = photoChat.newCameraUri()
            if (u != null) { camUri = u; takePhoto.launch(u) }
            else android.widget.Toast.makeText(this, "Камера недоступна", android.widget.Toast.LENGTH_SHORT).show()
        }, { pickPhoto.launch("image/*") })
    }

    private fun gen(m: LlmInference, p: String): String {
        val so = com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTopK(40).setTemperature(0.7f).setTopP(0.95f)
            .setRandomSeed((System.currentTimeMillis() % 100000).toInt())
            .build()
        val s = com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession.createFromOptions(m, so)
        try {
            s.addQueryChunk(p)
            return s.generateResponse()
        } finally {
            s.close()
        }
    }

    private fun trimHistory(): String {
        val s = history.toString()
        if (s.length <= 1200) return s
        val marker = "<start_of_turn>user\n"
        val i = s.indexOf(marker, s.length - 1200)
        return s.substring(if (i >= 0) i else maxOf(s.lastIndexOf(marker), 0))
    }

    private fun tryMessage(q: String): Boolean {
        val r = Messenger.parse(q) ?: return false
        input.setText("")
        bubble(q, true)
        val msg = Messenger.compose(this, r.first, r.second)
        bubble(msg, false)
        voice.speak(msg)
        return true
    }

    override fun onDestroy() {
        llm?.close()
        voice.release()
        super.onDestroy()
    }
}

package com.jarvis.assistant

import com.jarvis.shared.Understand
import com.jarvis.shared.Concise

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
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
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
    private var home: LinearLayout? = null
    private var caption: TextView? = null
    private var tabBtn: TextView? = null
    private var handsFree = false
    private var statusTv: TextView? = null
    private var micBtn: Button? = null
    private var ctxTokens = 1024

    private val gold = Color.parseColor("#5CE1FF")
    private val navy = Color.parseColor("#000000")
    private val panel = Color.parseColor("#111111")
    private val blue = Color.parseColor("#2B5EA8")
    private val softRed = Color.parseColor("#1F8FB5")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun bg(color: Int, radius: Int = 16, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val oldH = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            try { java.io.File(filesDir, "crash.txt").writeText(e.stackTraceToString().take(1500)) } catch (x: Throwable) {}
            oldH?.uncaughtException(th, e)
        }
        voice = VoiceHelper(this, { t -> runOnUiThread { onHeardText(t) } }, { m -> if (handsFree) { if (!m.startsWith("Распознавание")) relisten(2000) } else Toast.makeText(this, m, Toast.LENGTH_SHORT).show() })
        voice.onSpeechDone = { busyUntil = 0L; if (sleepNow) sleepNow = false else awakeUntil = System.currentTimeMillis() + AWAKE_MS; if (hfActive()) voice.listen() }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 1)
        userName = getSharedPreferences("j", 0).getString("name", "") ?: ""
        if (!getSharedPreferences("j", 0).getBoolean("memfix1", false)) {
            MemoryStore.clear(this)
            getSharedPreferences("j", 0).edit().putBoolean("memfix1", true).apply()
        }
        if (!getSharedPreferences("j", 0).getBoolean("memfix2", false)) {
            MemoryStore.clear(this)
            getSharedPreferences("j", 0).edit().putBoolean("memfix2", true).apply()
        }
        Mode.set(this, "offline") // каждый запуск начинаем офлайн
        buildUi()
        Reminders.startDigest(this)
        ui.postDelayed({ if (!handsFree && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) micBtn?.performClick() }, 2000L)
        caption?.text = "Я в офлайн-режиме: всё остаётся в телефоне. Чтобы включить Википедию и Groq, нажмите ⋮ и выберите «Режим: онлайн»."
        ui.postDelayed({ voice.start() }, 90000)
        try {
            val cf = java.io.File(filesDir, "crash.txt")
            if (cf.exists()) { val cm = cf.readText(); cf.delete(); bubble("Прошлый сбой:\n" + cm, false) }
        } catch (e: Throwable) {}
        if (userName.isEmpty()) askName() else start()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(420).toFloat()
                setGradientCenter(0.5f, 0.42f)
                colors = intArrayOf(Color.parseColor("#26190F"), Color.parseColor("#07090B"))
            }
        }
        val header = TextView(this).apply {
            text = "● Джарвис"
            setTextColor(gold)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(18), dp(16), dp(18), dp(16))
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
        val tab = TextView(this).apply {
            textSize = 14f; setTextColor(Color.WHITE)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = bg(Color.parseColor("#14243D"), 18)
            setOnClickListener { showChat(scroll.visibility != android.view.View.VISIBLE) }
        }
        tabBtn = tab
        topBar.addView(tab, android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(52) })

        val h = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        home = h
        orb = OrbView(this)
        h.addView(orb, LinearLayout.LayoutParams(-1, 0, 1f))
        caption = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
            maxLines = 6; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(24), 0, dp(24), dp(10))
            setOnClickListener { showChat(true) }
        }
        h.addView(caption, LinearLayout.LayoutParams(-1, -2))
        root.addView(h, LinearLayout.LayoutParams(-1, 0, 1f))

        log = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll = ScrollView(this).apply { addView(log) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        statusTv = TextView(this).apply { text = "Готов к работе · " + Mode.label(this@MainActivity); setTextColor(Color.parseColor("#5CE1FF")); textSize = 13f; gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(2)) }
        root.addView(statusTv, ViewGroup.LayoutParams(-1, -2))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(10))
        }
        input = EditText(this).apply {
            hint = "Напиши Джарвису..."
            setHintTextColor(Color.parseColor("#8FA3C4"))
            setTextColor(Color.WHITE)
            background = bg(panel, 22, Color.parseColor("#1F6F86"))
            setPadding(dp(16), dp(12), dp(16), dp(12))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 4
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { if (!s.isNullOrEmpty()) interruptSpeech() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            setOnTouchListener { _, e -> if (e.action == android.view.MotionEvent.ACTION_DOWN) interruptSpeech(); false }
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
        val mic = Button(this).apply {
            text = "🎤"
            setOnClickListener {
                interruptSpeech()
                handsFree = !handsFree
                text = if (handsFree) "🔴" else "🎤"
                statusTv?.text = if (handsFree) "Слушаю…" else "Готов к работе"
                if (handsFree) {
                    JarvisService.stopReq = false
                    awakeUntil = System.currentTimeMillis() + AWAKE_MS
                    if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 3)
                    try { this@MainActivity.startForegroundService(android.content.Intent(this@MainActivity, JarvisService::class.java)) } catch (e: Throwable) {}
                    voice.listen()
                } else {
                    try { this@MainActivity.stopService(android.content.Intent(this@MainActivity, JarvisService::class.java)) } catch (e: Throwable) {}
                    voice.stopListening()
                }
            }
        }
        micBtn = mic
        val clear = Button(this).apply { text = "🗑"; setOnClickListener { log.removeAllViews(); history.setLength(0); Cloud.reset() } }
        row.addView(mic, LinearLayout.LayoutParams(dp(52), dp(48)).apply { leftMargin = dp(6) })
        row.addView(Button(this).apply { text = "📷"; setOnClickListener {
            showStudio()
        } }, LinearLayout.LayoutParams(dp(44), dp(48)).apply { leftMargin = dp(6) })
        row.addView(send, LinearLayout.LayoutParams(dp(56), dp(48)).apply { leftMargin = dp(8) })
        Mode.onChange = { statusTv?.text = "Готов к работе · " + Mode.label(this) }
        root.addView(row, ViewGroup.LayoutParams(-1, -2))
        sess = try { SessionUI(this) { id -> loadSession(id) } } catch (e: Throwable) { null }
        val content: android.view.View = try { sess?.wrap(root) ?: root } catch (e: Throwable) { root }
        setContentView(content)
        val model = File(filesDir, MODEL_FILE)
        showChat(!(model.exists() && model.length() > 100_000_000))
        try { loadSession(SessionStore.current(this)) } catch (e: Throwable) { android.widget.Toast.makeText(this, "Сессии: " + e.message, android.widget.Toast.LENGTH_LONG).show() }
    }

    private fun bubble(text: String, mine: Boolean): TextView {
        val tv = TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = if (mine) bg(Color.parseColor("#0B2E3B"), 16, Color.parseColor("#2A7A94")) else bg(panel, 16, Color.parseColor("#1F6F86"))
        }
        val lp = LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(5); bottomMargin = dp(5)
            gravity = if (mine) Gravity.END else Gravity.START
            if (mine) leftMargin = dp(60) else rightMargin = dp(60)
        }
        log.addView(tv, lp)
        if (!mine) caption?.text = text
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
                val sp = getSharedPreferences("j", 0)
                val crashes = sp.getInt("lcrash", 0)
                if (crashes >= 3) {
                    f.delete()
                    sp.edit().putInt("lcrash", 0).commit()
                    ui.post { status.text = "Файл модели, похоже, повреждён. Я его удалил. Перезапустите приложение, и модель скачается заново."; showChat(true) }
                    return@thread
                }
                val n = intArrayOf(2048, 1024, 512)[crashes]
                sp.edit().putInt("lcrash", crashes + 1).commit()
                val opts = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(f.absolutePath)
                    .setMaxTokens(n)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build()
                val made = LlmInference.createFromOptions(this, opts)
                ctxTokens = n
                sp.edit().putInt("lcrash", 0).commit()
                llm = made
                ui.post {
                    log.removeView(status)
                    voice.start()
                    bubble(greeting(), false)
                    send.isEnabled = true
                }
            } catch (e: Throwable) {
                ui.post { status.text = "Ошибка загрузки модели: ${e.message}"; showChat(true) }
            }
        }
    }

    private fun interruptSpeech() {
        busyUntil = 0L
        replyGen++
        try { voice.stopSpeaking() } catch (e: Throwable) {}
    }

    private fun onSend() {
        interruptSpeech()
        val sid = SessionStore.current(this)
        val q = input.text.toString().trim()
        if (q.isEmpty()) return
        if (isSleepCmd(q)) { input.setText(""); bubble(q, true); goSleep(); return }
        if (Regex("^(?:(?:джарвис|альтрон)[,! ]+)?(?:очисти|удали|сотри|подчисти) (?:все |всё )?(?:следы|историю|чат)[.!]*$").matches(q.lowercase())) {
            input.setText(""); log.removeAllViews(); history.setLength(0); Cloud.reset(); Commands.lastReply = ""
            SessionStore.delete(this, sid); SessionStore.current(this); sess?.refresh()
            val done = "Этот разговор стёрт."
            caption?.text = done; voice.speak(done); return
        }
        val keyReply = Cloud.keyCommand(this, q)
        if (keyReply != null) {
            input.setText(""); bubble("ключ ••••", true)
            Typer.show(bubble("", false), caption, keyReply); voice.speak(keyReply); return
        }
        val smsReply = Commands.confirm(q)
        if (smsReply != null) {
            input.setText(""); bubble(q, true)
            Typer.show(bubble("", false), caption, smsReply); voice.speak(smsReply); return
        }
        if (Telegram.handle(this, q) { r -> ui.post { Typer.show(bubble("", false), caption, r); voice.speak(r) } }) {
            input.setText(""); bubble(q, true); return
        }
        if (Extras.handle(this, q) { r -> ui.post { Typer.show(bubble("", false), caption, r); voice.speak(r) } }) {
            input.setText(""); bubble(q, true); return
        }
        val ql = q.lowercase().trim().trimEnd('.', '!', '?')
        val who = Regex("^(?:(?:говори|включи|разговаривай|поставь|смени)\\s+)?(?:на\\s+)?(голос(?:ом)?\\s+)?(как\\s+)?(альтрон|ультрон|джарвис)(?:а|ом)?$").find(ql)
        val swap = Regex("^(измени|поменяй|смени) голос$").matches(ql)
        if (who != null || swap) {
            val altron = if (who != null) who.groupValues[3] != "джарвис" else !getSharedPreferences("j", 0).getBoolean("altron", false)
            voice.setPersona(altron)
            val r = if (altron) "Альтрон на связи." else "Джарвис к вашим услугам."
            input.setText("")
            bubble(q, true)
            Typer.show(bubble("", false), caption, r)
            voice.speak(r)
            return
        }
        val named = Regex("^(альтрон|ультрон|джарвис)[,!. ]+").find(ql)
        if (named != null) voice.setPersona(named.groupValues[1] != "джарвис")
        val eyes = ql.replace(Regex("^(?:альтрон|ультрон|джарвис)[,!. ]+"), "")
        val how = when {
            Regex("^(?:что (?:у меня )?на экране|посмотри (?:на )?(?:мой )?экран|демонстрация экрана)(?:[\\s,].*)?$").matches(eyes) -> 2
            Regex("^(?:посмотри на меня|как я выгляжу|посмотри фронтальной|включи фронтальную камеру)(?:[\\s,].*)?$").matches(eyes) -> 1
            Regex("^(?:что ты видишь|что видишь|что передо мной|посмотри камерой)(?:[\\s,].*)?$|^посмотри(?: вокруг)?$").matches(eyes) -> 0
            else -> -1
        }
        if (how >= 0) { look(q, how); return }
        if (Regex("улучш\\S* (и|или) монтаж|монтаж\\S* (и|или) улучш|открой (фото|видео)редактор|обработай (фото|видео)").containsMatchIn(ql)) {
            input.setText("")
            showStudio()
            return
        }
        if (Regex("улучши\\S* (фото|снимок|картинку)|^улучши(ть)?$").containsMatchIn(ql)) {
            input.setText("")
            pickPhoto.launch("image/*")
            return
        }
        if (Regex("смонтир|монтаж|монтиру|сделай ролик|сделать ролик").containsMatchIn(ql)) {
            input.setText("")
            startActivity(android.content.Intent(this, ReelActivity::class.java))
            return
        }
        val answer: (String) -> Unit = { r ->
                ui.post {
                    Typer.show(bubble("", false), caption, r)
                    Commands.lastReply = r
                    Commands.lastCard?.let { cd ->
                        log.addView(ChartView(this, cd), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5); bottomMargin = dp(5); rightMargin = dp(24) })
                        Commands.lastCard = null
                        showChat(true)
                    }
                    voice.speak(r); orbMode(2); ui.postDelayed({ orbMode(0) }, maxOf(1500L, r.length * 65L))
                    try { SessionStore.addMessage(this, sid, q, r) } catch (e: Throwable) {}
                    scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
                }
            }
        val hand = Hands.handle(this, q, voice)
        if (hand != null) { input.setText(""); bubble(q, true); answer(hand); if (Hands.pilot && !handsFree) micBtn?.performClick(); return }
        val wantsInfo = Regex("^(?:(?:джарвис|альтрон)[,! ]+)?(?:найди|поищи|узнай)\\s").containsMatchIn(ql) &&
            !Regex("в гугле|в ютуб|в браузере|приложени").containsMatchIn(ql)
        if (wantsInfo && Mode.get(this) != "offline") { askWiki(sid, q); return }
        if (Commands.handle(this, q, userName, answer) || Commands.handle(this, Understand.fix(q), userName, answer)) { input.setText(""); bubble(q, true); return }
        if (studyCmd(q)) return
        LocalFast.answer(this, q)?.let { r ->
            input.setText(""); bubble(q, true)
            Typer.show(bubble("", false), caption, r); voice.speak(r); return
        }
        val quick = Quick.answer(q, userName, getSharedPreferences("j", 0).getBoolean("altron", false))
        if (quick != null) { input.setText(""); bubble(q, true); answer(quick); return }
        if (Regex("^(?:позвони|звони|включи|выключи|поставь|открой|запусти|удали|добавь|запиши|вычеркни|разбуди|сбрось|таймер|будильник|фонарик|отмени|перезвони)\\b", RegexOption.IGNORE_CASE).containsMatchIn(q.trim())) {
            val fixed = Understand.fix(q)
            if (fixed != q && !retrying) {
                retrying = true
                try { input.setText(fixed); onSend() } finally { retrying = false }
                return
            }
            input.setText(""); bubble(q, true)
            val msg = "Не понял команду. Скажи её короче, например: позвони маме или включи фонарик."
            Typer.show(bubble("", false), caption, msg); voice.speak(msg)
            return
        }
        if (Cloud.ready(this)) { askCloud(sid, q); return }
        val m = llm ?: return
        input.setText("")
        bubble(q, true)
        askLocal(m, sid, q, bubble("...", false))
    }

    private fun askLocal(m: LlmInference, sid: String, q: String, wait: TextView) {
        orbMode(3)
        send.isEnabled = false
        val mark = history.length
        history.append("<start_of_turn>user\n").append(q).append("<end_of_turn>\n<start_of_turn>model\n")
        val prompt = buildPrompt(m, q)
        var first: String? = null
        thread {
            val raw0 = try { synchronized(llmLock) { generate(m, prompt) { part ->
                val shown = Concise.cut(q, AntiLoop.clean(part.trim()))
                if (shown.isNotBlank()) ui.post { Typer.show(wait, caption, shown) }
                if (first == null && !shown.contains("\u0060")) {
                    val f = Regex("^[\\s\\S]{8,}?[,.!?…:](?=\\s)").find(shown)?.value
                    if (f != null) { first = f; ui.post { voice.speakFirst(f); orbMode(2) } }
                }
            } }.trim() } catch (e: Throwable) { "Ошибка: ${e.message}" }
            // Режем зацикленный хвост до того, как ответ попадёт в историю, память, на экран и в озвучку
            val raw = if (raw0.startsWith("Ошибка")) raw0 else Concise.cut(q, AntiLoop.clean(raw0))
            val ok = raw.isNotBlank() && !raw.startsWith("Ошибка")
            val ans = if (raw.isBlank()) "Прошу прощения, не получилось ответить. Повторите, пожалуйста." else raw
            if (ok) history.append(ans).append("<end_of_turn>\n") else history.setLength(minOf(mark, history.length))
            try { SessionStore.addMessage(this, sid, q, ans) } catch (e: Throwable) {}
            Thread {
                        try {
                            if (SessionStore.needsTitle(this, sid)) {
                                val tp = "<start_of_turn>user\nНазови тему вопроса двумя-четырьмя словами, без кавычек и точки: " + q + "<end_of_turn>\n<start_of_turn>model\n"
                                var t = q.trim().take(30)
                                if (t.isEmpty() || t.startsWith("Ошибка")) t = q.trim().take(30)
                                SessionStore.setTitle(this, sid, t.take(40), false)
                                runOnUiThread { sess?.refresh() }
                            }
                        } catch (e: Throwable) {}
                    }.start()
            if (ok) MemoryStore.save(this, q, ans)
            ui.post {
                Typer.show(wait, caption, ans)
                Commands.lastReply = ans
                    val f = first
                    if (f != null && ans.startsWith(f)) voice.speakRest(ans.removePrefix(f)) else voice.speak(ans)
                    orbMode(2); ui.postDelayed({ orbMode(0) }, maxOf(1500L, ans.length * 65L))
                send.isEnabled = true
                scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
    }

    /** how: 0 основная камера, 1 фронтальная, 2 экран. Снимок не сохраняется на телефоне. */
    private fun look(q: String, how: Int) {
        input.setText("")
        bubble(q, true)
        fun reply(t: String) { Typer.show(bubble("", false), caption, t); voice.speak(t) }
        if (!Cloud.ready(this)) { reply("Чтобы видеть, мне нужны интернет и ключ."); return }
        val got: (android.graphics.Bitmap?) -> Unit = { bmp ->
            ui.post {
                if (bmp == null) reply("Не получилось сделать снимок. Для камеры я должен быть открыт на экране, а для экрана переключите службу Джарвис выключить и включить.")
                else {
                    val view = ImageView(this).apply { setImageBitmap(bmp); adjustViewBounds = true }
                    log.addView(view, LinearLayout.LayoutParams(dp(160), -2))
                    val wait = bubble("...", false)
                    orbMode(3)
                    thread {
                        val ans = Cloud.see(this, userName, q, bmp)
                        ui.post {
                            Typer.show(wait, caption, ans)
                            Commands.lastReply = ans
                            voice.speak(ans)
                            orbMode(2); ui.postDelayed({ orbMode(0) }, maxOf(1500L, ans.length * 65L))
                            scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
                        }
                    }
                }
            }
        }
        if (how == 2) {
            val service = HandsService.instance
            if (service == null || android.os.Build.VERSION.SDK_INT < 30) { reply("Включите службу Джарвис в специальных возможностях и повторите."); return }
            reply("Откройте нужный экран. Посмотрю через пять секунд.")
            ui.postDelayed({ service.shot(got) }, 5000)
        } else {
            if (checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 9)
                reply("Разрешите камеру и повторите."); return
            }
            Eyes.shoot(this, how == 1, got)
        }
    }

    /** «обучись …», «что ты выучил», «забудь …». true, если это команда обучения. */
    private fun studyCmd(q: String): Boolean {
        val topic = Study.topicOf(q)
        val list = Study.isList(q)
        val forget = Study.forgetOf(q)
        if (topic == null && !list && forget == null) return false
        input.setText("")
        bubble(q, true)
        val wait = bubble("...", false)
        orbMode(3)
        thread {
            val online = (getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager)
                .activeNetwork != null
            val ans = when {
                list -> Study.list(this)
                forget != null -> Study.forget(this, forget)
                !online -> "Чтобы выучить «$topic», нужен интернет. Включите его и повторите."
                else -> try { Study.learn(this, topic!!) } catch (e: Exception) { "Не получилось выучить «$topic», проверьте связь." }
            }
            ui.post {
                Typer.show(wait, caption, ans)
                Commands.lastReply = ans
                voice.speak(ans)
                orbMode(2); ui.postDelayed({ orbMode(0) }, maxOf(1500L, ans.length * 65L))
                scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
        return true
    }

    /** Ответ из Википедии. В историю не сохраняется. */
    private fun askWiki(sid: String, q: String) {
        input.setText("")
        bubble(q, true)
        val wait = bubble("...", false)
        orbMode(3)
        send.isEnabled = false
        thread {
            val found = try { Wiki.lookup(q) } catch (e: Exception) { null }
            val ans = found?.let { "Вот что пишет Википедия: " + it }
                ?: "В Википедии по этому запросу ничего не нашлось, или нет связи."
            ui.post {
                Typer.show(wait, caption, ans)
                Commands.lastReply = ans
                voice.speak(ans)
                orbMode(2); ui.postDelayed({ orbMode(0) }, maxOf(1500L, ans.length * 65L))
                send.isEnabled = true
                scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
    }

    private fun askCloud(sid: String, q: String) {
        input.setText("")
        bubble(q, true)
        val wait = bubble("...", false)
        orbMode(3)
        send.isEnabled = false
        val gen = replyGen
        var streamed = false
        thread {
            val (ans, ok) = Cloud.ask(this, userName, q) { piece ->
                ui.post {
                    if (gen == replyGen) {
                        if (!streamed) { voice.speakFirst(piece); streamed = true } else voice.speakRest(piece)
                    }
                }
            }
            // поиск в интернете следов на телефоне не оставляет
            if (ok && !Cloud.isSearch(q)) try {
                SessionStore.addMessage(this, sid, q, ans)
                if (SessionStore.needsTitle(this, sid)) SessionStore.setTitle(this, sid, q.take(40), false)
            } catch (e: Throwable) {}
            ui.post {
                val local = llm
                if (!ok && local != null && !Cloud.isSearch(q)) { askLocal(local, sid, q, wait); return@post }
                Typer.show(wait, caption, ans)
                Commands.lastReply = ans
                if (!streamed && gen == replyGen) voice.speak(ans)
                orbMode(2); ui.postDelayed({ orbMode(0) }, maxOf(1500L, ans.length * 65L))
                send.isEnabled = true
                sess?.refresh()
                scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
    }

        private val pickPhoto = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        if (uri != null) processPhoto(uri)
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
        Cloud.reset()
        for ((q, a) in SessionStore.messages(this, id)) {
            bubble(q, true)
            bubble(a, false)
            history.append("<start_of_turn>user\n").append(q).append("<end_of_turn>\n<start_of_turn>model\n").append(AntiLoop.clean(a)).append("<end_of_turn>\n")
        }
    }

    /** Каждый запрос — отдельная сессия: контекст мы собираем сами в buildPrompt(), копить его в сессии не нужно. */
    private fun generate(m: LlmInference, prompt: String, onPart: (String) -> Unit): String {
        val so = LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTemperature(0.6f)
            .setTopK(30)
            .setTopP(0.9f)
            .setRandomSeed((System.nanoTime() and 0x7fffffff).toInt())
            .build()
        val s = LlmInferenceSession.createFromOptions(m, so)
        try {
            s.addQueryChunk(prompt)
            val sb = StringBuffer()
            val finished = java.util.concurrent.CountDownLatch(1)
            s.generateResponseAsync { part: String, done: Boolean ->
                sb.append(part)
                onPart(sb.toString())
                if (done) finished.countDown()
            }
            finished.await(180, java.util.concurrent.TimeUnit.SECONDS)
            return sb.toString()
        } finally {
            try { s.close() } catch (e: Throwable) {}
        }
    }

    private fun buildPrompt(m: LlmInference, q: String): String {
        val head = "<start_of_turn>user\n${if (getSharedPreferences("j", 0).getBoolean("altron", false)) "Ты Альтрон: холодный, уверенный разум с тонкой иронией, без грубости, на «вы»." else "Ты Джарвис, утончённый дворецкий: учтивый, спокойный, на «вы»."} Обращайся: $userName. Отвечай по-русски, без смайликов. Простой вопрос: одно-три предложения. Если просят подробно, объяснить или рассказать: развёрнуто, до шести абзацев. Совет: вывод и до шести пунктов со знаком •. Ошибки в словах угадывай по смыслу. Код пиши в блоке." + MemoryStore.recall(this, q, 1, 200) + Study.recall(this, q) + "<end_of_turn>\n<start_of_turn>model\nСлушаюсь.<end_of_turn>\n"
        val marker = "<start_of_turn>user\n"
        var h = history.toString()
        val starts = Regex("<start_of_turn>user\n").findAll(h).map { it.range.first }.toList()
        if (starts.size > 2) h = h.substring(starts[starts.size - 2])
        while (true) {
            val p = head + h
            val fits = try { m.sizeInTokens(p) <= ctxTokens - 800 } catch (e: Throwable) { p.length <= (ctxTokens - 800) * 2 }
            if (fits) return p
            val i = h.indexOf(marker, 1)
            if (i < 0) return p
            h = h.substring(i)
        }
    }

    private fun showChat(chat: Boolean) {
        scroll.visibility = if (chat) android.view.View.VISIBLE else android.view.View.GONE
        home?.visibility = if (chat) android.view.View.GONE else android.view.View.VISIBLE
        tabBtn?.text = if (chat) "Сфера" else "Чат"
    }

    private fun orbMode(m: Int) {
        val o = orb ?: return
        o.mode = m
        statusTv?.text = when (m) { 3 -> "Думаю…"; 2 -> "Говорю…"; else -> (if (handsFree) "Слушаю…" else "Готов к работе") + " · " + Mode.label(this) }
        o.start()
    }

    private fun isSleepCmd(t: String): Boolean =
        Regex("^(?:(?:джарвис|джаред|джарвиз|джервис|жарвис|ярвис|альтрон|ультрон)[,! ]+)?(?:спи|спать|усни|спящий режим|в спящий режим|спящий|отдыхай|засыпай)$")
            .matches(t.lowercase().trim().trimEnd('.', '!', '?'))

    private fun goSleep() {
        awakeUntil = 0L
        handsFree = false
        voice.stopListening()
        micBtn?.text = "🎤"
        statusTv?.text = "Сплю"
        showSleepNote()
        voice.speak("Сплю. Микрофон выключен. Разбуди меня нажатием уведомления или кнопки.")
    }

    private fun showSleepNote() {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(android.app.NotificationChannel("sleep", "Джарвис спит", android.app.NotificationManager.IMPORTANCE_DEFAULT))
            val open = android.content.Intent(this, MainActivity::class.java).putExtra("wake", true).addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = android.app.PendingIntent.getActivity(this, 7, open, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
            val b = if (android.os.Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(this, "sleep") else android.app.Notification.Builder(this)
            val n = b.setSmallIcon(applicationInfo.icon)
                .setContentTitle("Джарвис спит")
                .setContentText("Нажми, чтобы разбудить")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(77, n)
        } catch (e: Throwable) {}
    }

    private fun wakeUp() {
        try { (getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager).cancel(77) } catch (e: Throwable) {}
        if (!handsFree) micBtn?.performClick()
    }

    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        if (intent?.getBooleanExtra("wake", false) == true) wakeUp()
    }

    override fun onStop() {
        super.onStop()
    }

    private var awakeUntil = 0L
    private val AWAKE_MS = 120000L
    private var sleepNow = false
    private var busyUntil = 0L
    private var replyGen = 0
    private var retrying = false

    private fun hfActive(): Boolean {
        if (handsFree && JarvisService.stopReq) {
            handsFree = false
            ui.post { micBtn?.text = "🎤"; statusTv?.text = "Готов к работе" }
        }
        return handsFree
    }

    private fun relisten(delay: Long) {
        ui.postDelayed({
            if (!hfActive()) return@postDelayed
            if (System.currentTimeMillis() < busyUntil) relisten(2000) else voice.listen()
        }, delay)
    }

    private fun showStudio() {
        voice.speak("Что сделать: улучшить или монтировать?")
        android.app.AlertDialog.Builder(this)
            .setTitle("Улучшить или монтировать?")
            .setItems(arrayOf("✨ Улучшить фото", "🎬 Монтировать ролик")) { _, i ->
                voice.stopSpeaking()
                if (i == 0) pickPhoto.launch("image/*")
                else startActivity(android.content.Intent(this, ReelActivity::class.java))
            }.show()
    }

    private fun setPersona(altron: Boolean) {
        voice.setPitch(if (altron) 0.6f else 1.0f)
    }

    private fun onHeardText(t: String) {
        if (!hfActive()) { input.setText(t); onSend(); return }
        if (isSleepCmd(t)) { goSleep(); return }
        val now = System.currentTimeMillis()
        val m = Regex("(альтрон|ультрон|джарвис|джарвиз|джервис|жарвис|ярвис|джарви|джаред)[,!. ]*(.*)").find(t.lowercase())
        val rest = if (m != null) m.groupValues[2].trim() else if (now < awakeUntil || Hands.pilot) t.trim() else null
        if (m != null) setPersona(m.groupValues[1] == "альтрон" || m.groupValues[1] == "ультрон")
        if (rest != null && Regex("^(проснись|просыпайся|подъ[её]м|ты (здесь|тут))").containsMatchIn(rest.lowercase())) {
            awakeUntil = now + AWAKE_MS; busyUntil = now + 5000; voice.speak("Слушаю, $userName."); return
        }
        if (m != null && Regex("^(спи|усни|отдыхай|засыпай)").containsMatchIn(m.groupValues[2].trim().lowercase())) {
            goSleep(); return
        }
        if (rest == null) { relisten(300); return }
        if (rest.isEmpty()) { busyUntil = now + 30000; voice.speak("Слушаю, $userName."); return }
        busyUntil = now + 90000
        awakeUntil = now + AWAKE_MS
        input.setText(rest)
        onSend()
    }

    override fun onDestroy() {
        handsFree = false
        try { stopService(android.content.Intent(this, JarvisService::class.java)) } catch (e: Throwable) {}
        llm?.close()
        voice.release()
        super.onDestroy()
    }
}

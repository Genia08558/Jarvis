package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class VoiceHelper(
    private val context: Context,
    private val onHeard: (String) -> Unit,
    private val onFail: (String) -> Unit
) {
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var ready = false
    @Volatile private var started = false
    private var pending: String? = null
    private var lastText = ""
    private var fellBack = false
    private var seq = 0
    var onSpeechDone: (() -> Unit)? = null

    fun start() { if (tts == null) initTts(null) }

    private fun initTts(engine: String?) {
        ready = false
        try { tts?.shutdown() } catch (e: Throwable) {}
        val l = TextToSpeech.OnInitListener { status ->
            main.post {
                val t = tts
                if (status != TextToSpeech.SUCCESS || t == null) { fallback(); return@post }
                val r = t.setLanguage(Locale("ru", "RU"))
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) { fallback(); return@post }
                applyPersona(t)
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { started = true }
                    override fun onDone(id: String?) { if (id != "part") main.post { onSpeechDone?.invoke() } }
                    override fun onError(id: String?) { main.post { fallback() } }
                })
                ready = true
                pending?.let { pending = null; speak(it) }
            }
        }
        tts = try {
            if (engine == null) TextToSpeech(context, l) else TextToSpeech(context, l, engine)
        } catch (e: Throwable) { null }
        if (tts == null) fallback()
    }

    private fun fallback() {
        if (fellBack) return
        fellBack = true
        pending = lastText
        android.widget.Toast.makeText(context, "Голос: переключаюсь на Google", android.widget.Toast.LENGTH_SHORT).show()
        initTts("com.google.android.tts")
    }

    fun clean(t: String): String =
        t.replace(Regex("[\\p{So}\\p{Sk}\\p{Cs}\\u200D\\uFE0F*#_`~]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun speak(text: String) {
        val c = clean(text)
        if (c.isEmpty()) return
        lastText = c
        val t = tts
        if (t == null || !ready) { pending = c; return }
        applyPersona(t)
        started = false
        val my = ++seq
        t.speak(c, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
        main.postDelayed({ if (my == seq && !started && !fellBack) fallback() }, 8000)
    }

    /** Первое предложение звучит, пока модель дописывает остальное. */
    fun speakFirst(text: String) {
        val c = clean(text)
        val t = tts
        if (c.isEmpty() || t == null || !ready) return
        applyPersona(t)
        seq++
        t.speak(c, TextToSpeech.QUEUE_FLUSH, null, "part")
    }

    fun speakRest(text: String) {
        val t = tts ?: return
        val c = clean(text)
        if (c.isEmpty()) t.playSilentUtterance(50L, TextToSpeech.QUEUE_ADD, "jarvis")
        else t.speak(c, TextToSpeech.QUEUE_ADD, null, "jarvis")
    }

    fun setPitch(p: Float) { setPersona(p < 0.8f) }

    fun setPersona(altron: Boolean) {
        context.getSharedPreferences("j", 0).edit().putBoolean("altron", altron).apply()
        tts?.let { applyPersona(it) }
    }

    /** У Джарвиса и Альтрона разные голоса телефона, высота и темп. */
    private fun applyPersona(t: TextToSpeech) {
        val altron = context.getSharedPreferences("j", 0).getBoolean("altron", false)
        try {
            val online = try {
                (context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).activeNetwork != null
            } catch (e: Throwable) { false }
            val ru = t.voices?.filter { it.locale.language == "ru" && (online || !it.isNetworkConnectionRequired) && !it.features.contains("notInstalled") }
                ?.sortedBy { (if (it.isNetworkConnectionRequired) "0" else "1") + it.name } ?: emptyList()
            val v = ru.firstOrNull { it.name.contains(if (altron) "-ruf-" else "-rud-") } ?: ru.firstOrNull()
            if (v != null) t.setVoice(v)
        } catch (e: Throwable) {}
        t.setPitch(if (altron) 0.82f else 0.96f)
        t.setSpeechRate(if (altron) 0.92f else 0.96f)
    }

    fun stopSpeaking() {
        seq++
        tts?.stop()
    }

    fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onFail("Распознавание речи недоступно")
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!text.isNullOrBlank()) onHeard(text)
            }
            override fun onError(error: Int) {
                onFail("Не расслышал, попробуйте ещё раз")
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        }
        recognizer?.startListening(intent)
    }

    fun stopListening() { try { recognizer?.cancel() } catch (e: Throwable) {} }

    fun release() {
        tts?.shutdown()
        recognizer?.destroy()
    }
}

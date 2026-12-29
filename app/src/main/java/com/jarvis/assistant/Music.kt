package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import java.net.URLEncoder

/** Музыка: ищет на телефоне или в интернете, спрашивает, если не сказано где и что. */
object Music {
    private var waitWhere: String? = null   // ждём «на телефоне или в интернете», здесь запрос
    private var waitQuery = false           // ждём название песни
    private var pendingWhere: String? = null

    private val STOP = setOf("найди", "найти", "поищи", "включи", "открой", "открыть", "поставь", "запусти",
        "хочу", "послушать", "сыграй", "проиграй", "мне", "у", "меня", "в", "на", "телефоне", "телефон",
        "интернете", "интернет", "браузере", "браузер", "ютубе", "ютуб", "онлайн", "музыку", "музыка", "музыки",
        "песню", "песня", "песни", "трек", "мелодию", "мелодия", "звуки", "про", "для", "с")

    private fun clean(t: String): String =
        t.split(" ").filter { it.isNotBlank() && it !in STOP }.joinToString(" ").trim()

    private fun where(t: String): String? = when {
        Regex("телефон").containsMatchIn(t) -> "phone"
        Regex("интернет|браузер|ютуб|youtube|онлайн|сети").containsMatchIn(t) -> "web"
        else -> null
    }

    fun handle(c: Context, t: String, say: (String) -> Unit): Boolean {
        if (waitWhere != null) {
            val w = where(t)
            if (w == null) { say("Включить на телефоне или в интернете? Скажи «на телефоне» или «в интернете»."); return true }
            val q = waitWhere ?: return true
            waitWhere = null
            play(c, q, w, say)
            return true
        }
        if (waitQuery) {
            val q = clean(t)
            if (q.isEmpty()) { say("Какую музыку включить?"); return true }
            waitQuery = false
            val w = pendingWhere
            pendingWhere = null
            if (w == null) { waitWhere = q; say("Включить на телефоне или в интернете?"); return true }
            play(c, q, w, say)
            return true
        }
        if (!Regex("^(?:найди|найти|поищи|включи|открой|открыть|поставь|запусти|хочу послушать|сыграй|проиграй)(?: |$)").containsMatchIn(t)) return false
        if (!Regex("музык|песн|трек|мелоди|послуш").containsMatchIn(t)) return false
        val w = where(t)
        val q = clean(t)
        if (q.isEmpty()) { pendingWhere = w; waitQuery = true; say("Какую музыку включить?"); return true }
        if (w == null) { waitWhere = q; say("Включить на телефоне или в интернете?"); return true }
        play(c, q, w, say)
        return true
    }

    private fun play(c: Context, q: String, w: String, say: (String) -> Unit) {
        if (w == "phone") {
            // стандартная команда «включи музыку» для музыкальных приложений телефона
            val i = Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("query", q)
                .putExtra("android.intent.extra.focus", "vnd.android.cursor.item/*")
            try { c.startActivity(i); say("Ищу «$q» на телефоне и включаю."); return } catch (e: Exception) {}
            say("На телефоне не нашлось музыкального приложения. Открываю поиск в интернете.")
        }
        val url = "https://music.youtube.com/search?q=" + URLEncoder.encode(q, "UTF-8")
        try {
            c.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            say("Открываю поиск «$q» в интернете. Первую песню нужно нажать самому.")
        } catch (e: Exception) { say("Не получилось открыть поиск.") }
    }
}

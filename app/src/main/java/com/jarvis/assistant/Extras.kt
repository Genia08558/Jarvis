package com.jarvis.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

/** Перевод, громкость и музыка, открытие приложений и сайтов, поиск, уведомления. */
object Extras {
    private val LANGS = linkedMapOf(
        "английск" to "английский", "немецк" to "немецкий", "французск" to "французский",
        "испанск" to "испанский", "итальянск" to "итальянский", "польск" to "польский",
        "турецк" to "турецкий", "китайск" to "китайский", "японск" to "японский"
    )
    private val SITES = mapOf(
        "ютуб" to "youtube.com", "youtube" to "youtube.com", "гугл" to "google.com", "google" to "google.com",
        "вконтакте" to "vk.com", "вк" to "vk.com", "почту" to "mail.ru", "почта" to "mail.ru",
        "карты" to "maps.google.com", "яндекс" to "yandex.ru", "википедия" to "ru.wikipedia.org"
    )

    /** true, если команда распознана и обработана. say получает ответ (вызывается из любого потока). */
    fun handle(c: Context, q: String, say: (String) -> Unit): Boolean {
        val t = q.lowercase().trim().trimEnd('.', '!', '?')
            .replace(Regex("^(?:джарвис|альтрон|ультрон)[,! ]+"), "").replace(Regex("\\s+"), " ")

        AI.handle(c, q)?.let { r -> say(r); return true }
        if (Tools.handle(c, q, say)) return true
        if (Calc.handle(q, say)) return true
        if (Calc.handle(q, say)) return true
        if (Notes.handle(c, q, say)) return true
        if (Reminders.handle(c, t, say)) return true

        // перевод
        val tr = Regex("^как (?:будет )?по-(\\S+) (.+)$").find(t)
            ?: Regex("^как (?:будет )?(.+?) по-(\\S+)$").find(t)?.let { m -> return translate(c, m.groupValues[1], m.groupValues[2], say) }
            ?: Regex("^переведи (.+?) на (\\S+)$").find(t)?.let { m -> return translate(c, m.groupValues[1], m.groupValues[2], say) }
        if (tr != null) return translate(c, tr.groupValues[2], tr.groupValues[1], say)

        // громкость
        val vol = when (t) {
            "громче", "погромче", "сделай громче", "увеличь громкость", "прибавь громкость" -> AudioManager.ADJUST_RAISE
            "тише", "потише", "сделай тише", "уменьши громкость", "убавь громкость" -> AudioManager.ADJUST_LOWER
            else -> null
        }
        if (vol != null) {
            try {
                (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                    .adjustStreamVolume(AudioManager.STREAM_MUSIC, vol, AudioManager.FLAG_SHOW_UI)
            } catch (e: Exception) {}
            say(if (vol == AudioManager.ADJUST_RAISE) "Громче." else "Тише.")
            return true
        }

        // музыка
        val media = when (t) {
            "пауза", "поставь на паузу", "останови музыку", "стоп музыка" -> "pause"
            "играй", "продолжи", "продолжи музыку", "включи музыку" -> "play"
            "следующий трек", "следующая песня" -> "next"
            "предыдущий трек", "предыдущая песня" -> "prev"
            else -> null
        }
        if (media != null) { say(mediaCmd(c, media)); return true }

        // поиск в сервисе
        val search = Regex("^(?:найди|поищи|найти|ищи|поиск) в (гугле|гугл|google|ютубе|ютуб|youtube|яндексе|яндекс|википедии|вики)\\s+(.+)$").find(t)
        if (search != null) {
            val eng = search.groupValues[1]
            val base = when {
                eng.startsWith("ю") || eng.startsWith("you") -> "https://www.youtube.com/results?search_query="
                eng.startsWith("я") -> "https://yandex.ru/search/?text="
                eng.startsWith("вик") -> "https://ru.wikipedia.org/w/index.php?search="
                else -> "https://www.google.com/search?q="
            }
            startUrl(c, base + URLEncoder.encode(search.groupValues[2], "UTF-8"))
            say("Ищу: ${search.groupValues[2]}.")
            return true
        }

        // открыть приложение или сайт
        val open = Regex("^(?:открой|открыть|запусти|запустить) (.+)$").find(t)
        if (open != null && open.groupValues[1].trim().split(" ").size <= 3) {
            val name = open.groupValues[1].trim()
                .removePrefix("приложение ").removePrefix("сайт ").removePrefix("страницу ")
            val pkg = findApp(c, name)
            if (pkg != null) {
                val launch = c.packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try { c.startActivity(launch); say("Открываю $name."); return true } catch (e: Exception) {}
                }
            }
            val site = SITES[name] ?: if (Regex("[a-z0-9-]+\\.[a-z]{2,}(/.*)?").matches(name)) name else null
            if (site != null) { startUrl(c, "https://$site"); say("Открываю $name."); return true }
            return false
        }

        // уведомления
        if (Regex("^(что нового|какие уведомления|что пришло|уведомления|прочитай уведомления|что за уведомления)$").matches(t)) {
            if (!NotifService.enabled(c)) {
                say("Чтобы я читал уведомления, включи доступ: Настройки, Уведомления, Доступ к уведомлениям, Джарвис.")
            } else {
                val list = NotifService.latest(5)
                say(if (list.isEmpty()) "Новых уведомлений нет." else "Вот что пришло: " + list.joinToString(". "))
            }
            return true
        }
        return false
    }

    private fun translate(c: Context, phrase: String, langWord: String, say: (String) -> Unit): Boolean {
        val lang = LANGS.entries.firstOrNull { langWord.startsWith(it.key) }?.value ?: return false
        if (!Cloud.ready(c)) {
            say("Перевод работает в онлайн режиме. Включи онлайн в меню.")
            return true
        }
        thread {
            val r = chat(c, "Переведи фразу на язык: $lang. Ответь только переводом, без кавычек и пояснений.", phrase)
            say(if (r == null) "Не смог перевести. Попробуй ещё раз." else "Перевод на $lang: $r")
        }
        return true
    }

    /** Один запрос к облаку без истории. Вызывать не из главного потока. */
    private fun chat(c: Context, sys: String, user: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val msgs = JSONArray()
                .put(JSONObject().put("role", "system").put("content", sys))
                .put(JSONObject().put("role", "user").put("content", user))
            val body = JSONObject().put("model", "openai/gpt-oss-20b").put("messages", msgs)
                .put("reasoning_effort", "low").put("max_completion_tokens", 300)
            conn = URL("https://api.groq.com/openai/v1/chat/completions").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 6000
            conn.readTimeout = 30000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer " + (c.getSharedPreferences("j", 0).getString("groq", "") ?: ""))
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != 200) return null
            val msg = JSONObject(conn.inputStream.bufferedReader().readText())
                .getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val text = (if (msg.isNull("content")) "" else msg.getString("content"))
                .replace(Regex("(?s)<think>.*?(</think>|$)"), "").replace("**", "").trim()
            text.ifEmpty { null }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun mediaCmd(c: Context, cmd: String): String {
        if (!NotifService.enabled(c)) {
            return "Чтобы управлять музыкой, включи доступ к уведомлениям для Джарвиса: Настройки, Уведомления, Доступ к уведомлениям."
        }
        return try {
            val msm = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val ctl = msm.getActiveSessions(ComponentName(c, NotifService::class.java)).firstOrNull()
                ?: return "Сейчас ничего не играет."
            val tc = ctl.transportControls
            when (cmd) {
                "pause" -> { tc.pause(); "Пауза." }
                "play" -> { tc.play(); "Играю." }
                "next" -> { tc.skipToNext(); "Следующий." }
                else -> { tc.skipToPrevious(); "Предыдущий." }
            }
        } catch (e: SecurityException) {
            "Нет доступа к музыке. Включи доступ к уведомлениям для Джарвиса."
        } catch (e: Exception) {
            "Не получилось управлять музыкой."
        }
    }

    private fun startUrl(c: Context, url: String) {
        try {
            c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {}
    }

    private fun findApp(c: Context, name: String): String? {
        if (name.length < 3) return null
        val pm = c.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val hits = apps.map { it.loadLabel(pm).toString().lowercase() to it.activityInfo.packageName }
        val hit = hits.firstOrNull { it.first == name }
            ?: hits.firstOrNull { it.first.startsWith(name) }
            ?: hits.firstOrNull { it.first.length >= 3 && name.startsWith(it.first) }
            ?: hits.firstOrNull { it.first.contains(name) }
        return hit?.second
    }
}

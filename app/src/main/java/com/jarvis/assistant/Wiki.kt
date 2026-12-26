package com.jarvis.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Поиск по русской Википедии: без ключа и без облачной модели. Вызывать не из главного потока. */
object Wiki {
    private val STRIP = Regex("^(?:(?:джарвис|альтрон)[,! ]+)?(?:найди|поищи|узнай|расскажи|что такое|кто такой|кто такая|кто такие|что за)\\s+")
    private val TAIL = Regex("\\s+(?:в википедии|в интернете|в сети|пожалуйста)[.!?]*$")

    fun topic(q: String): String {
        var t = q.lowercase().trim().trimEnd('.', '!', '?')
        t = STRIP.replace(t, "")
        t = TAIL.replace(t, "")
        return t.trim().replaceFirstChar { it.uppercase() }
    }

    private fun get(u: String): String {
        val conn = URL(u).openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 10000
        conn.setRequestProperty("User-Agent", "JarvisAssistant/1.0 (personal app)")
        return try { conn.inputStream.bufferedReader().readText() } finally { conn.disconnect() }
    }

    /** Первые восемь предложений статьи по теме, для конспекта. */
    fun summary(t: String): String? {
        if (t.isBlank()) return null
        val found = JSONArray(get("https://ru.wikipedia.org/w/api.php?action=opensearch&limit=1&format=json&search=" +
            URLEncoder.encode(t, "UTF-8"))).getJSONArray(1)
        if (found.length() == 0) return null
        val title = URLEncoder.encode(found.getString(0).replace(' ', '_'), "UTF-8")
        val extract = JSONObject(get("https://ru.wikipedia.org/api/rest_v1/page/summary/$title")).optString("extract", "").trim()
        if (extract.isEmpty()) return null
        return Regex("(?<=[.!?])\\s+").split(extract).take(8).joinToString(" ")
    }

    /** Первые несколько предложений из статьи или null, если статьи нет. */
    fun lookup(q: String): String? {
        val t = topic(q)
        if (t.isEmpty()) return null
        val found = JSONArray(get("https://ru.wikipedia.org/w/api.php?action=opensearch&limit=1&format=json&search=" +
            URLEncoder.encode(t, "UTF-8"))).getJSONArray(1)
        if (found.length() == 0) return null
        val title = URLEncoder.encode(found.getString(0).replace(' ', '_'), "UTF-8")
        val extract = JSONObject(get("https://ru.wikipedia.org/api/rest_v1/page/summary/$title")).optString("extract", "").trim()
        if (extract.isEmpty()) return null
        return Regex("(?<=[.!?])\\s+").split(extract).take(3).joinToString(" ")
    }
}

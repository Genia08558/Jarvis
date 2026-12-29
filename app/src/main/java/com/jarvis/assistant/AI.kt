package com.jarvis.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Запасные облачные модели. Ключи добавляешь сам командой «ключ <сервис> <ключ>». */
object AI {
    // сервис, адрес, модель
    private val PROVIDERS = listOf(
        Triple("mistral", "https://api.mistral.ai/v1/chat/completions", "mistral-small-latest"),
        Triple("openrouter", "https://openrouter.ai/api/v1/chat/completions", "meta-llama/llama-3.3-70b-instruct:free"),
        Triple("gemini", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "gemini-2.0-flash"),
        Triple("deepseek", "https://api.deepseek.com/chat/completions", "deepseek-chat"),
        Triple("cerebras", "https://api.cerebras.ai/v1/chat/completions", "llama3.1-8b"),
        Triple("together", "https://api.together.xyz/v1/chat/completions", "meta-llama/Llama-3.3-70B-Instruct-Turbo-Free")
    )

    /** Сохраняет ключ запасного сервиса. null, если это не такая команда. */
    fun handle(c: Context, q: String): String? {
        val m = Regex("^ключ (\\S+) (\\S+)$", RegexOption.IGNORE_CASE).find(q.trim()) ?: return null
        val name = m.groupValues[1].lowercase()
        if (PROVIDERS.none { it.first == name }) return null
        c.getSharedPreferences("j", 0).edit().putString("ai_" + name, m.groupValues[2]).apply()
        return "Ключ " + name + " сохранён. Он будет запасным, если основная модель не ответит."
    }

    /** Пробует запасные сервисы по очереди. Вызывать не из главного потока. */
    fun fallback(c: Context, userName: String, q: String): Pair<String, Boolean>? {
        for ((name, url, model) in PROVIDERS) {
            val key = c.getSharedPreferences("j", 0).getString("ai_" + name, "") ?: ""
            if (key.isEmpty()) continue
            val text = chat(url, key, model, userName, q) ?: continue
            return text to true
        }
        return null
    }

    private fun chat(url: String, key: String, model: String, userName: String, q: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val msgs = JSONArray()
                .put(JSONObject().put("role", "system").put("content", "Ты Джарвис, учтивый помощник. Отвечай по-русски, коротко и по делу. Собеседника зовут " + userName + "."))
                .put(JSONObject().put("role", "user").put("content", q))
            val body = JSONObject().put("model", model).put("messages", msgs).put("max_tokens", 600)
            conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 6000
            conn.readTimeout = 30000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer " + key)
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
}

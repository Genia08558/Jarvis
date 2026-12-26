package com.jarvis.assistant

import android.content.Context
import android.net.ConnectivityManager
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Быстрые ответы из облака (Groq) и поиск в интернете. Ключ хранится только на телефоне. */
object Cloud {
    private const val URL_API = "https://api.groq.com/openai/v1/chat/completions"
    private const val MODEL = "openai/gpt-oss-20b"
    private val SEARCH = Regex("найди|поищи|узнай|в интернете|новост|сегодня|вчера|сейчас|последн|свеж|курс|цена|сколько стоит|когда выйдет|2026|2027")
    private val turns = ArrayList<Pair<String, String>>()

    private fun prefs(c: Context) = c.getSharedPreferences("j", 0)
    private fun key(c: Context) = prefs(c).getString("groq", "") ?: ""

    /** Команды с ключом. null, если это не они. */
    fun keyCommand(c: Context, q: String): String? {
        val t = q.trim()
        val m = Regex("^(?:ключ\\s*:?\\s*)?gsk_([A-Za-z0-9]{20,})$", RegexOption.IGNORE_CASE).find(t)
        if (m != null) {
            prefs(c).edit().putString("groq", "gsk_" + m.groupValues[1]).apply()
            return "Ключ сохранён. Быстрые ответы и поиск в интернете включены."
        }
        if (t.lowercase() == "удали ключ") {
            prefs(c).edit().remove("groq").apply()
            return "Ключ удалён. Отвечаю только без интернета."
        }
        return null
    }

    fun ready(c: Context): Boolean {
        if (key(c).isEmpty()) return false
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.activeNetwork != null
    }

    fun isSearch(q: String) = SEARCH.containsMatchIn(q.lowercase())

    fun reset() { synchronized(turns) { turns.clear() } }

    private fun system(c: Context, userName: String): String {
        val altron = prefs(c).getBoolean("altron", false)
        val who = if (altron)
            "Ты Альтрон: холодный, уверенный искусственный разум с тонкой иронией. Говоришь веско и чуть свысока, но помогаешь точно и честно. Без угроз и оскорблений."
        else
            "Ты Джарвис: утончённый дворецкий, учтивый, спокойный и остроумный в меру."
        val today = SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date())
        return who + " Обращайся на «вы», собеседника зовут " + userName + ". Сегодня " + today +
            ". Отвечай по-русски, ответ будет озвучен: одно-три предложения, без таблиц, ссылок и смайликов. Подробнее только если просят. Если не знаешь, так и скажи."
    }

    /** Вызывать не из главного потока. Второе значение: удалось ли получить ответ. */
    fun ask(c: Context, userName: String, q: String): Pair<String, Boolean> {
        var conn: HttpURLConnection? = null
        return try {
            val search = SEARCH.containsMatchIn(q.lowercase())
            val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system(c, userName)))
            synchronized(turns) {
                for ((a, b) in turns) {
                    msgs.put(JSONObject().put("role", "user").put("content", a))
                    msgs.put(JSONObject().put("role", "assistant").put("content", b))
                }
            }
            msgs.put(JSONObject().put("role", "user").put("content", q))
            val body = JSONObject().put("model", MODEL).put("messages", msgs)
                .put("reasoning_effort", "low").put("max_completion_tokens", if (search) 2048 else 1024)
            if (search) body.put("tool_choice", "required")
                .put("tools", JSONArray().put(JSONObject().put("type", "browser_search")))
            conn = URL(URL_API).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 6000
            conn.readTimeout = 40000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer " + key(c))
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code != 200) {
                val why = when (code) {
                    401 -> "Ключ не подошёл. Отправьте новый ключ."
                    429 -> "Бесплатный лимит пока исчерпан. Попробуйте чуть позже."
                    else -> "Облачный разум не ответил, код $code."
                }
                return why to false
            }
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            val msg = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val text = (if (msg.isNull("content")) "" else msg.getString("content"))
                .replace(Regex("【[^】]*】"), "").replace("**", "").trim()
            if (text.isEmpty()) return "Ответ пришёл пустым. Спросите ещё раз." to false
            synchronized(turns) {
                turns.add(q to text.take(600))
                while (turns.size > 3) turns.removeAt(0)
            }
            text to true
        } catch (e: Exception) {
            "Не удалось связаться с интернетом. Проверьте связь." to false
        } finally {
            conn?.disconnect()
        }
    }
}

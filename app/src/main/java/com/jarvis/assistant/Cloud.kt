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
        if (Mode.get(c) != "online") return false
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
            ". Отвечай по-русски, ответ будет озвучен. На простой вопрос одно-три предложения. Если просят подробно, объяснить или рассказать, отвечай развёрнуто, в нескольких абзацах. Без таблиц, ссылок и смайликов. Если не знаешь, так и скажи."
    }

    /** Отвечает по картинке. Вызывать не из главного потока. */
    fun see(c: Context, userName: String, q: String, picture: android.graphics.Bitmap): String {
        var conn: HttpURLConnection? = null
        return try {
            val k = minOf(1f, 1280f / maxOf(picture.width, picture.height))
            val small = android.graphics.Bitmap.createScaledBitmap(picture, (picture.width * k).toInt(), (picture.height * k).toInt(), true)
            val out = java.io.ByteArrayOutputStream()
            small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
            val data = "data:image/jpeg;base64," + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
            val content = JSONArray()
                .put(JSONObject().put("type", "text").put("text", system(c, userName) + " Тебе показали снимок. Вопрос: " + q))
                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", data)))
            val body = JSONObject().put("model", "qwen/qwen3.8-27b")
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
                .put("max_completion_tokens", 2048)
            conn = URL(URL_API).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 6000
            conn.readTimeout = 40000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer " + key(c))
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code == 429) return "Лимит на зрение пока исчерпан. Попробуйте позже."
            if (code != 200) return "Не смог рассмотреть, код $code."
            val msg = JSONObject(conn.inputStream.bufferedReader().readText())
                .getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            val text = (if (msg.isNull("content")) "" else msg.getString("content"))
                .replace(Regex("(?s)<think>.*?(</think>|$)"), "").replace("**", "").trim()
            if (text.isEmpty()) return "Не смог рассмотреть. Повторите."
            synchronized(turns) {
                turns.add(q to text.take(600))
                while (turns.size > 3) turns.removeAt(0)
            }
            text
        } catch (e: Exception) {
            "Не удалось связаться с интернетом. Проверьте связь."
        } finally {
            conn?.disconnect()
        }
    }

    /** Читает потоковый ответ и отдаёт законченные предложения по мере поступления. */
    private fun readStream(conn: HttpURLConnection, onPiece: (String) -> Unit): String {
        val sb = StringBuilder()
        var sent = 0
        fun clean(x: String) = x.replace(Regex("【[^】]*】"), "").replace("**", "").trim()
        conn.inputStream.bufferedReader().useLines { lines ->
            for (line in lines) {
                if (!line.startsWith("data:")) continue
                val d = line.removePrefix("data:").trim()
                if (d.isEmpty() || d == "[DONE]") continue
                val piece = JSONObject(d).getJSONArray("choices").getJSONObject(0).optJSONObject("delta")?.optString("content", "") ?: continue
                if (piece.isEmpty()) continue
                sb.append(piece)
                while (true) {
                    val m = Regex("[.!?…](\\s|$)").find(sb.substring(sent)) ?: break
                    val end = sent + m.range.last + 1
                    val part = clean(sb.substring(sent, end))
                    sent = end
                    if (part.isNotEmpty()) onPiece(part)
                }
            }
        }
        val rest = clean(sb.substring(sent))
        if (rest.isNotEmpty()) onPiece(rest)
        return sb.toString()
    }

    /** Вызывать не из главного потока. Второе значение: удалось ли получить ответ. */
    fun ask(c: Context, userName: String, q: String, onPiece: ((String) -> Unit)? = null): Pair<String, Boolean> {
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
                .put("reasoning_effort", "low").put("max_completion_tokens", if (search || Regex("подробн|полностью|код|сочинени|рассказ|объясни|расскажи").containsMatchIn(q.lowercase())) 3000 else 2048)
            if (search) body.put("tool_choice", "required")
                .put("tools", JSONArray().put(JSONObject().put("type", "browser_search")))
            conn = URL(URL_API).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 6000
            conn.readTimeout = 40000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer " + key(c))
            conn.setRequestProperty("Content-Type", "application/json")
            if (onPiece != null && !search) body.put("stream", true)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code != 200) {
                val why = when (code) {
                    401 -> "Ключ не подошёл. Отправьте новый ключ."
                    429 -> "Бесплатный лимит пока исчерпан. Попробуйте чуть позже."
                    else -> "Облачный разум не ответил, код $code."
                }
                return AI.fallback(c, userName, q) ?: (why to false)
            }
            val raw = if (onPiece != null && !search) readStream(conn, onPiece) else {
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val msg = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                if (msg.isNull("content")) "" else msg.getString("content")
            }
            val text = raw.replace(Regex("【[^】]*】"), "").replace("**", "").trim()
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

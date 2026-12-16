package com.jarvis.assistant

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

object SessionStore {
    const val DEFAULT = "Новая сессия"

    class S(val id: String, var title: String, var auto: Boolean)

    private fun idx(c: Context) = File(c.filesDir, "sessions.json")
    private fun cur(c: Context) = File(c.filesDir, "session_current.txt")
    private fun msgs(c: Context, id: String) = File(c.filesDir, "session_" + id + ".json")

    fun list(c: Context): MutableList<S> {
        val out = mutableListOf<S>()
        try {
            val f = idx(c)
            if (f.exists()) {
                val a = JSONArray(f.readText())
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    out.add(S(o.getString("id"), o.getString("title"), o.optBoolean("auto", true)))
                }
            }
        } catch (e: Throwable) {}
        return out
    }

    private fun saveList(c: Context, l: List<S>) {
        val a = JSONArray()
        for (s in l) a.put(JSONObject().put("id", s.id).put("title", s.title).put("auto", s.auto))
        idx(c).writeText(a.toString())
    }

    fun create(c: Context): S {
        val s = S(System.currentTimeMillis().toString(), "Сессия " + (list(c).size + 1), true)
        val l = list(c)
        l.add(0, s)
        saveList(c, l)
        cur(c).writeText(s.id)
        return s
    }

    fun current(c: Context): String {
        val l = list(c)
        var id = ""
        try { if (cur(c).exists()) id = cur(c).readText().trim() } catch (e: Throwable) {}
        if (l.any { it.id == id }) return id
        if (l.isNotEmpty()) {
            cur(c).writeText(l[0].id)
            return l[0].id
        }
        return create(c).id
    }

    fun setCurrent(c: Context, id: String) { cur(c).writeText(id) }

    fun title(c: Context, id: String): String {
        val s = list(c).firstOrNull { it.id == id }
        return s?.title ?: DEFAULT
    }

    fun needsTitle(c: Context, id: String): Boolean {
        val s = list(c).firstOrNull { it.id == id }
        return s != null && s.auto && s.title.startsWith("Сессия ")
    }

    fun setTitle(c: Context, id: String, t: String, manual: Boolean) {
        val l = list(c)
        val s = l.firstOrNull { it.id == id }
        if (s != null) {
            s.title = t
            if (manual) s.auto = false
        }
        saveList(c, l)
    }

    fun addMessage(c: Context, id: String, q: String, a: String) {
        if (a.startsWith("Ошибка")) return
        var arr = JSONArray()
        try { if (msgs(c, id).exists()) arr = JSONArray(msgs(c, id).readText()) } catch (e: Throwable) {}
        arr.put(JSONObject().put("q", q).put("a", a))
        msgs(c, id).writeText(arr.toString())
    }

    fun messages(c: Context, id: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        try {
            if (msgs(c, id).exists()) {
                val a = JSONArray(msgs(c, id).readText())
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    out.add(Pair(o.getString("q"), o.getString("a")))
                }
            }
        } catch (e: Throwable) {}
        return out
    }

    fun delete(c: Context, id: String) {
        msgs(c, id).delete()
        val l = list(c)
        l.removeAll { it.id == id }
        saveList(c, l)
    }
}

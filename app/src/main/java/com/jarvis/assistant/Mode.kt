package com.jarvis.assistant

import android.content.Context

/** Режим работы: офлайн (всё в телефоне), онлайн (облако и Википедия), гость (только Википедия). */
object Mode {
    var onChange: (() -> Unit)? = null

    private fun p(c: Context) = c.getSharedPreferences("j", 0)
    fun get(c: Context): String = p(c).getString("mode", "offline") ?: "offline"
    fun set(c: Context, m: String) {
        p(c).edit().putString("mode", m).apply()
        onChange?.invoke()
    }
    fun label(c: Context): String = when (get(c)) {
        "offline" -> "офлайн"
        "guest" -> "гость"
        else -> "онлайн"
    }
}

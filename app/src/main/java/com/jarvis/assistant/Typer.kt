package com.jarvis.assistant

import android.widget.TextView

/** Печатает ответ по буквам. */
object Typer {
    fun show(tv: TextView, copy: TextView?, text: String) {
        val running = tv.tag is String
        tv.tag = text
        if (running) return
        var shown = ""
        tv.post(object : Runnable {
            override fun run() {
                val goal = tv.tag as? String ?: return
                if (!goal.startsWith(shown)) shown = shown.commonPrefixWith(goal)
                val n = minOf(goal.length, shown.length + 1 + (goal.length - shown.length) / 60)
                shown = goal.substring(0, n)
                tv.text = shown
                copy?.text = shown
                if (shown == goal) tv.tag = null else tv.postDelayed(this, 10L)
            }
        })
    }
}

package com.jarvis.assistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlin.concurrent.thread

/** Срабатывает по будильнику: показывает напоминание или утреннюю сводку. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.getBooleanExtra("digest", false)) {
            val pending = goAsync()
            thread {
                try {
                    Reminders.notify(c, Reminders.DIGEST_ID, "Утренняя сводка\n\n" + Reminders.digest(c))
                } finally {
                    pending.finish()
                }
            }
        } else {
            val text = intent.getStringExtra("text") ?: ""
            Reminders.notify(c, (System.nanoTime() % 100000).toInt() + 1000, "Напоминание: $text")
        }
    }
}

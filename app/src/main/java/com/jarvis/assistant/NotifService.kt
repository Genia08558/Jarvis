package com.jarvis.assistant

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Читает уведомления только в памяти: на диск ничего не пишет, по запросу отдаёт последние. */
class NotifService : NotificationListenerService() {
    companion object {
        private val items = ArrayList<String>()

        fun enabled(c: Context): Boolean {
            val s = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
            return s.contains(ComponentName(c, NotifService::class.java).flattenToString())
        }

        fun latest(n: Int): List<String> = synchronized(items) { items.takeLast(n).reversed() }

        private fun add(s: String) = synchronized(items) {
            items.add(s)
            while (items.size > 30) items.removeAt(0)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val n = sbn ?: return
        if (n.packageName == packageName || n.isOngoing) return
        val extras = n.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(n.packageName, 0)).toString()
        } catch (e: Exception) {
            n.packageName
        }
        add(listOf(app, title, text).filter { it.isNotBlank() }.joinToString(": ").take(200))
    }
}

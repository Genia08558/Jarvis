package com.jarvis.assistant

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import kotlin.concurrent.thread

/** Напоминания и утренняя сводка: Каменское, Днепропетровская область, Украина, мир. */
object Reminders {
    const val DIGEST_ID = 901
    private const val DIGEST_CODE = 90001

    // название, ключевое слово в команде, как искать
    private val PLACES = listOf(
        Triple("Каменское", "каменск", "город Каменское, Днепропетровская область, Украина"),
        Triple("Днепропетровская область", "днепропетровск", "Днепропетровская область, Украина"),
        Triple("Украина", "украин", "Украина"),
        Triple("В мире", "мир", "мир")
    )

    fun handle(c: Context, t: String, say: (String) -> Unit): Boolean {
        val newsCmd = Regex("^(?:что (?:творится|происходит|нового|случилось)|новости) в (\\S+)(?: области| городе)?$").find(t)
        if (newsCmd != null) {
            val w = newsCmd.groupValues[1]
            val p = PLACES.firstOrNull { w.startsWith(it.second) } ?: return false
            thread { say(p.first + ": " + news(c, p.third)) }
            return true
        }
        if (Regex("^(?:сводка|утренняя сводка|что сегодня|сводка новостей)$").matches(t)) {
            thread { say(digest(c)) }
            return true
        }
        if (Regex("^(?:выключи|отключи) (?:утреннюю )?сводку$").matches(t)) {
            c.getSharedPreferences("j", 0).edit().putBoolean("digestOn", false).apply()
            cancelDigest(c)
            say("Утреннюю сводку выключил.")
            return true
        }
        if (Regex("^(?:включи|присылай) (?:утреннюю )?сводку$").matches(t)) {
            c.getSharedPreferences("j", 0).edit().putBoolean("digestOn", true).apply()
            startDigest(c)
            say("Буду присылать утреннюю сводку в восемь.")
            return true
        }
        Regex("^напомни (?:мне )?через (\\d+) (минут\\S*|мин|час\\S*|ч) (.+)$").find(t)?.let { m ->
            val n = m.groupValues[1].toLong()
            val ms = if (m.groupValues[2].startsWith("ч")) n * 3600000L else n * 60000L
            schedule(c, System.currentTimeMillis() + ms, m.groupValues[3])
            say("Напомню через ${m.groupValues[1]} ${m.groupValues[2]}: ${m.groupValues[3]}.")
            return true
        }
        Regex("^напомни (?:мне )?в (\\d{1,2})(?:[:.](\\d{2}))?(?: часов)?(?: (утра|вечера|дня|ночи))?\\s+(.+)$").find(t)?.let { m ->
            var h = m.groupValues[1].toInt()
            val min = if (m.groupValues[2].isEmpty()) 0 else m.groupValues[2].toInt()
            val part = m.groupValues[3]
            if (h > 23 || min > 59) return false
            if ((part == "вечера" || part == "дня") && h < 12) h += 12
            if (part == "ночи" && h == 12) h = 0
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
            schedule(c, cal.timeInMillis, m.groupValues[4])
            say("Напомню в " + String.format("%02d:%02d", h, min) + ": " + m.groupValues[4] + ".")
            return true
        }
        return false
    }

    /** Новости по одному месту. Вызывать не из главного потока. */
    fun news(c: Context, place: String): String {
        if (!Cloud.ready(c)) return "Новости работают только в онлайн режиме."
        val q = "Что нового сегодня в $place? Коротко, три-четыре предложения по-русски, только важное. Если ничего важного нет, так и скажи."
        val name = c.getSharedPreferences("j", 0).getString("name", "") ?: ""
        val (ans, ok) = Cloud.ask(c, name, q)
        return if (ok) ans else "Не получилось узнать. $ans"
    }

    /** Сводка по всем четырём местам. Вызывать не из главного потока. */
    fun digest(c: Context): String =
        PLACES.joinToString("\n\n") { it.first + ": " + news(c, it.third) }

    fun schedule(c: Context, at: Long, text: String) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val i = Intent(c, AlarmReceiver::class.java).putExtra("text", text)
        val code = 100000 + ((at / 1000 + text.hashCode()) and 0x7fffff).toInt() % 800000
        val pi = PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Ставит ежедневную сводку на восемь утра, если пользователь её не выключил. */
    fun startDigest(c: Context) {
        if (!c.getSharedPreferences("j", 0).getBoolean("digestOn", true)) return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, digestIntent(c))
    }

    fun cancelDigest(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(digestIntent(c))
    }

    private fun digestIntent(c: Context): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).putExtra("digest", true)
        return PendingIntent.getBroadcast(c, DIGEST_CODE, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun notify(c: Context, id: Int, text: String) {
        try {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("reminders", "Напоминания", NotificationManager.IMPORTANCE_HIGH))
            val open = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, "reminders") else Notification.Builder(c)
            val n = b.setSmallIcon(c.applicationInfo.icon)
                .setContentTitle("Джарвис")
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentText(text.take(120))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(id, n)
        } catch (e: Throwable) {}
    }
}

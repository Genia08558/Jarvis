package com.jarvis.assistant

import com.jarvis.shared.ToolsParse

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.AlarmClock
import android.provider.MediaStore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** Фонарик, таймер, будильник, помодоро, монетка, случайный выбор, курс валют. */
object Tools {
    fun handle(c: Context, q: String, say: (String) -> Unit): Boolean {
        val t = q.trim().trimEnd('.', '!', '?')
            .replace(Regex("^(?:джарвис|альтрон|ультрон)[,! ]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .lowercase()
        fun m(re: String) = Regex(re).find(t)
        if (Music.handle(c, t, say)) return true
        ToolsParse.timerSeconds(t)?.let { sec -> timer(c, sec, say); return true }
        ToolsParse.alarmTime(t)?.let { (h, min) -> alarm(c, h, min, say); return true }
        ToolsParse.randomRange(t)?.let { (a, b) -> say("Выпало: " + (a + (Math.random() * (b - a + 1)).toInt())); return true }
        ToolsParse.choose(t)?.let { opts -> say("Выбираю: " + opts.random()); return true }
        ToolsParse.currencyCode(t)?.let { cur -> thread { say(rate(cur)) }; return true }

        if (Regex("^(?:включи|зажги|вруби) фонарик\\S*$").matches(t)) { say(torch(c, true)); return true }
        if (Regex("^(?:выключи|погаси|выруби) фонарик\\S*$").matches(t)) { say(torch(c, false)); return true }
        if (Regex("^(?:какая|какой|какое|что за) (?:у (?:тебя|вас) )?(?:версия|версию|версии)(?: джарвиса)?(?: установлена| стоит)?$").matches(t) || Regex("^какой версии (?:у (?:тебя|вас) )?(?:установлена|стоит)(?: джарвис\\S*)?$").matches(t)) { say(appVersion(c)); return true }
        if (Regex("^(?:статус|доклад|отчет|отчёт|состояние)(?: систем\\S*)?$").matches(t)) { say(systemStatus(c)); return true }
        if (Regex("^(?:открой|открыть|включи|запусти|покажи) (?:камеру|камера|фотик|фотоаппарат)\\S*$").matches(t)) { say(openCamera(c)); return true }

        if (Regex("^помодоро$").matches(t)) { timer(c, 25 * 60, say); return true }

        m("^(?:поставь |заведи |включи )?таймер (?:на )?(\\d+) (секунд\\S*|минут\\S*|мин|час\\S*|ч)$")?.let { r ->
            val n = r.groupValues[1].toInt()
            val unit = r.groupValues[2]
            val sec = when {
                unit.startsWith("сек") -> n
                unit.startsWith("ч") -> n * 3600
                else -> n * 60
            }
            timer(c, sec, say)
            return true
        }

        m("^(?:поставь |заведи |включи )?будильник (?:на )?(\\d{1,2})(?::(\\d{2}))?(?: (утра|вечера|дня|ночи))?$")?.let { r ->
            var h = r.groupValues[1].toInt()
            val min = if (r.groupValues[2].isEmpty()) 0 else r.groupValues[2].toInt()
            val part = r.groupValues[3]
            if (h > 23 || min > 59) { say("Не понял время."); return true }
            if ((part == "вечера" || part == "дня") && h < 12) h += 12
            if (part == "ночи" && h == 12) h = 0
            alarm(c, h, min, say)
            return true
        }

        if (Regex("^подбрось монетку$").matches(t)) {
            say(if (Math.random() < 0.5) "Орёл." else "Решка.")
            return true
        }

        m("^(?:случайное число|выбери число|случайно) от (\\d+) до (\\d+)$")?.let { r ->
            val a = r.groupValues[1].toInt()
            val b = r.groupValues[2].toInt()
            if (b < a) { say("Второе число должно быть больше первого."); return true }
            say("Выпало: " + (a + (Math.random() * (b - a + 1)).toInt()))
            return true
        }

        m("^выбери (.+?) или (.+)$")?.let { r ->
            val opts = listOf(r.groupValues[1], r.groupValues[2])
            say("Выбираю: " + opts.random())
            return true
        }

        m("^курс (доллар\\S*|евро|злот\\S*|фунт\\S*)$")?.let { r ->
            val w = r.groupValues[1]
            val cur = when {
                w.startsWith("доллар") -> "USD"
                w == "евро" -> "EUR"
                w.startsWith("злот") -> "PLN"
                else -> "GBP"
            }
            thread { say(rate(cur)) }
            return true
        }
        return false
    }

    private fun fmtDur(sec: Int): String = when {
        sec % 3600 == 0 -> (sec / 3600).toString() + " ч"
        sec % 60 == 0 -> (sec / 60).toString() + " мин"
        else -> sec.toString() + " сек"
    }

    /** Версия установленного Джарвиса: номер сборки совпадает с номером на GitHub. */
    private fun appVersion(c: Context): String = try {
        val v = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "неизвестна"
        "Установлена версия " + v + ". Это сборка номер " + v.substringAfterLast(".") + "."
    } catch (e: Exception) { "Не получилось узнать версию." }

    /** Доклад в духе Джарвиса: заряд, время и дата. */
    private fun systemStatus(c: Context): String = try {
        val bi = c.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = bi?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bi?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        val st = bi?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING || st == android.os.BatteryManager.BATTERY_STATUS_FULL
        val pct = if (lvl >= 0 && scale > 0) lvl * 100 / scale else -1
        val now = java.util.Date()
        val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale("ru")).format(now)
        val date = java.text.SimpleDateFormat("d MMMM, EEEE", java.util.Locale("ru")).format(now)
        val head = if (pct in 0..19 && !charging) "Внимание, низкий заряд." else "Все системы в норме."
        head + " Заряд " + (if (pct >= 0) "$pct процентов" else "неизвестен") + (if (charging) ", идёт зарядка" else "") + ". Сейчас " + time + ", " + date + "."
    } catch (e: Exception) { "Не получилось снять показания." }

    /** Открывает приложение камеры на телефоне. */
    private fun openCamera(c: Context): String = try {
        val i = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i.resolveActivity(c.packageManager) != null) { c.startActivity(i); "Открываю камеру." }
        else { c.startActivity(Intent(MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Открываю камеру." }
    } catch (e: Exception) { "Не получилось открыть камеру." }

    private fun torch(c: Context, on: Boolean): String = try {
        val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id == null) "На телефоне нет фонарика."
        else {
            cm.setTorchMode(id, on)
            if (on) "Фонарик включил." else "Фонарик выключил."
        }
    } catch (e: Exception) {
        "Не получилось управлять фонариком."
    }

    private fun timer(c: Context, sec: Int, say: (String) -> Unit) {
        try {
            c.startActivity(
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, sec)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Джарвис")
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            say("Таймер поставил: " + fmtDur(sec) + ".")
        } catch (e: Exception) {
            say("Не нашёл приложение часов для таймера.")
        }
    }

    private fun alarm(c: Context, h: Int, min: Int, say: (String) -> Unit) {
        try {
            c.startActivity(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h)
                    .putExtra(AlarmClock.EXTRA_MINUTES, min)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Джарвис")
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            say("Будильник на " + String.format("%02d:%02d", h, min) + " поставил.")
        } catch (e: Exception) {
            say("Не нашёл приложение часов для будильника.")
        }
    }

    /** Курс к гривне. Вызывать не из главного потока. */
    private fun rate(cur: String): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL("https://open.er-api.com/v6/latest/USD").openConnection() as HttpURLConnection
            conn.connectTimeout = 6000
            conn.readTimeout = 8000
            val rates = JSONObject(conn.inputStream.bufferedReader().readText()).getJSONObject("rates")
            val uah = rates.getDouble("UAH")
            val perUsd = rates.getDouble(cur)
            "Курс: один " + cur + " примерно " + String.format("%.2f", uah / perUsd) + " гривны."
        } catch (e: Exception) {
            "Не получилось узнать курс. Проверь интернет."
        } finally {
            conn?.disconnect()
        }
    }
}

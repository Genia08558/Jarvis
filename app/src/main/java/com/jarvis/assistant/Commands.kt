package com.jarvis.assistant

import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Commands {
    class Card(val title: String, val big: String, val sub: String, val series: List<Float>, val startHour: Int)
    @Volatile var lastCard: Card? = null
    @Volatile var lastReply: String = ""

    private val aliases = mapOf(
        "ютуб" to listOf("youtube"), "телеграм" to listOf("telegram"), "телеграмм" to listOf("telegram"),
        "ватсап" to listOf("whatsapp"), "вотсап" to listOf("whatsapp"), "вайбер" to listOf("viber"),
        "настройки" to listOf("settings"), "камеру" to listOf("camera", "камера"), "камера" to listOf("camera"),
        "хром" to listOf("chrome"), "браузер" to listOf("chrome", "browser", "firefox"),
        "карты" to listOf("maps"), "гугл" to listOf("google"), "инстаграм" to listOf("instagram"),
        "тикток" to listOf("tiktok"), "калькулятор" to listOf("calculator", "calc"),
        "галерею" to listOf("gallery", "photos", "галерея"), "галерея" to listOf("gallery", "photos"),
        "музыку" to listOf("music", "музык"), "почту" to listOf("gmail", "mail"),
        "плей маркет" to listOf("play store", "vending"), "контакты" to listOf("contacts"),
        "телефон" to listOf("dialer", "phone"), "сообщения" to listOf("messages", "mms")
    )

    fun handle(ctx: Context, q: String, userName: String, cb: (String) -> Unit): Boolean {
        val t = q.lowercase(Locale("ru")).replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim()
        lastCard = null
        if (Regex("прочитай (?:мне )?(?:своё|свое|последнее|прошлое|предыдущее) сообщение|повтори (?:что ты сказал|последнее|своё сообщение|свое сообщение|ещё раз)").containsMatchIn(t)) {
            cb(if (lastReply.isBlank()) "Пока нечего повторять." else lastReply); return true
        }
        if (Regex("как тебя зовут|твоё имя|твое имя|кто ты|как к тебе обращаться").containsMatchIn(t)) {
            cb("Меня зовут Джарвис. К вашим услугам, $userName."); return true
        }
        val tz = Regex("(?:время|который час|сколько времени)(?:\\s+сейчас)?\\s+(?:в|во)\\s+(.+)$").find(t)
        if (tz != null) {
            val where = tz.groupValues[1].trim()
            val id = zoneFor(where)
            if (id != null) { cb(timeReply(where, id)); return true }
            Thread {
                val r = try {
                    val n = URLEncoder.encode(if (where.length > 5) where.dropLast(1) else where, "UTF-8")
                    val g = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$n&count=1&language=ru")).optJSONArray("results")
                    if (g != null && g.length() > 0) timeReply(where, g.getJSONObject(0).getString("timezone")) else "Прошу прощения, не нашёл место «$where»."
                } catch (e: Throwable) { "Прошу прощения, не удалось узнать время." }
                cb(r)
            }.start()
            return true
        }
        if (Regex("который час|сколько времени|сколько сейчас времени|сколько время").containsMatchIn(t)) {
            cb("Сейчас " + SimpleDateFormat("HH:mm", Locale("ru")).format(Date()) + "."); return true
        }
        if (Regex("какое сегодня число|какая сегодня дата|какой сегодня день|какое число").containsMatchIn(t)) {
            cb("Сегодня " + SimpleDateFormat("EEEE, d MMMM", Locale("ru")).format(Date()) + "."); return true
        }
        if (t.contains("фонар")) {
            val on = !Regex("выключ|погаси|отключ").containsMatchIn(t)
            cb(torch(ctx, on)); return true
        }
        if (Regex("громче|погромче|прибавь звук|тише|потише|убавь звук").containsMatchIn(t)) {
            val up = Regex("громче|погромче|прибавь").containsMatchIn(t)
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            repeat(3) { am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, if (up) android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER, 0) }
            cb(if (up) "Сделал громче." else "Сделал тише."); return true
        }
        val tm = Regex("таймер на (\\d+)\\s*(час|мин|сек)").find(t)
        if (tm != null) {
            val n = tm.groupValues[1].toInt()
            val sec = when (tm.groupValues[2]) { "час" -> n * 3600; "мин" -> n * 60; else -> n }
            val i = Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, sec)
                .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            cb(try { ctx.startActivity(i); "Таймер запущен." } catch (e: Throwable) { "Прошу прощения, не удалось поставить таймер." }); return true
        }
        val sm = Regex("^(?:найди|поищи|загугли|найти)\\s+(.+)$").find(t)
        if (sm != null) {
            val u = "https://www.google.com/search?q=" + URLEncoder.encode(sm.groupValues[1], "UTF-8")
            cb(try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Ищу: " + sm.groupValues[1] + "." } catch (e: Throwable) { "Прошу прощения, не удалось открыть поиск." }); return true
        }
        if (t.contains("курс")) {
            Thread {
                val r = try { rates(t) } catch (e: Throwable) { "Прошу прощения, не удалось узнать курс. Проверьте интернет." }
                cb(r)
            }.start()
            return true
        }
        val cl = Regex("^(?:джарвис )?(?:позвони|набери|звони|вызови|позвонить)\\s+(?:на\\s+)?(?:контакту?\\s+)?(.+)$").find(t)
        if (cl != null) { cb(call(ctx, cl.groupValues[1].trim())); return true }
        val st = Regex("^(?:джарвис )?(?:(?:открой|открыть|зайди на|перейди на)\\s+сайт|зайди на|перейди на)\\s+(.+)$").find(t)
        if (st != null) { cb(site(ctx, st.groupValues[1].trim())); return true }
        val sg = Regex("^(?:джарвис )?(?:напиши|отправь|скинь)\\s+(?:смс|sms)\\s+(?:сообщение\\s+)?(\\S+)\\s+(.+)$").find(t)
        if (sg != null && !Regex("код|программ|скрипт|функци|стих|рассказ|письмо|текст|статью|эссе|историю|шутку|сочинение|план|реферат|сказку|песню").containsMatchIn(sg.groupValues[1])) {
            val r = sms(ctx, sg.groupValues[1], sg.groupValues[2])
            if (r != null) { cb(r); return true }
        }
        val ps = Regex("^(?:джарвис )?(?:скачай|установи|загрузи)\\s+(?:приложение\\s+)?(.+)$").find(t)
        if (ps != null) { cb(store(ctx, ps.groupValues[1].trim())); return true }
        val m = Regex("^(?:джарвис )?(?:открой|запусти|включи|открыть|запустить)\\s+(?:приложение\\s+)?(.+)$").find(t)
        if (m != null) { cb(openApp(ctx, m.groupValues[1].trim())); return true }
        if (t.contains("погод")) {
            val tomorrow = t.contains("завтра")
            val c = Regex("(?:\\bв|\\bво|\\bдля)\\s+([а-яёa-z\\- ]+?)(?:\\s+(?:сегодня|сейчас|завтра))?$").find(t)?.groupValues?.get(1)?.trim()
            Thread {
                val r = try { weather(c, tomorrow) } catch (e: Throwable) { "Прошу прощения, не удалось узнать погоду. Проверьте интернет." }
                cb(r)
            }.start()
            return true
        }
        return false
    }

    private var torchOn = false
    private fun torch(ctx: Context, on: Boolean): String {
        return try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "Прошу прощения, на этом устройстве нет вспышки."
            cm.setTorchMode(id, on); torchOn = on
            if (on) "Фонарик включён." else "Фонарик выключен."
        } catch (e: Throwable) { "Прошу прощения, не получилось управлять фонариком." }
    }

    private fun fmt(x: Double): String = String.format(Locale("ru"), "%.2f", x)

    private fun rates(t: String): String {
        val j = JSONObject(get("https://open.er-api.com/v6/latest/USD")).getJSONObject("rates")
        fun r(from: String, to: String) = j.getDouble(to) / j.getDouble(from)
        val names = linkedMapOf("USD" to "доллар", "EUR" to "евро", "UAH" to "гривна", "PLN" to "злотый")
        val cur = when {
            t.contains("евро") -> "EUR"; t.contains("гривн") -> "UAH"; t.contains("злот") -> "PLN"
            t.contains("рубл") -> "RUB"; else -> "USD"
        }
        if (cur == "RUB") return "Доллар стоит " + fmt(r("USD", "RUB")) + " рубля, евро — " + fmt(r("EUR", "RUB")) + " рубля."
        return "Курс: 1 " + names[cur] + " — это " + fmt(r(cur, "RUB")) + " рубля и " + fmt(r(cur, "UAH")) + " гривны."
    }

    private fun call(ctx: Context, who: String): String {
        val need = listOf(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.CALL_PHONE)
            .filter { ctx.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) {
            (ctx as? android.app.Activity)?.requestPermissions(need.toTypedArray(), 7)
            return "Разрешите доступ к контактам и звонкам, затем повторите команду."
        }
        var number: String? = null
        var label = who
        val digits = who.replace(Regex("[\\s\\-()]"), "")
        if (Regex("^\\+?\\d{5,}$").matches(digits)) {
            number = digits
        } else {
            val stem = if (who.length > 4) who.dropLast(2) else if (who.length > 3) who.dropLast(1) else who
            var best: String? = null
            var bestName = ""
            ctx.contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val nm = c.getString(0) ?: continue
                    val low = nm.lowercase()
                    if (low == who || low.startsWith(stem)) { number = c.getString(1); label = nm; break }
                    if (best == null && low.contains(stem)) { best = c.getString(1); bestName = nm }
                }
            }
            if (number == null && best != null) { number = best; label = bestName }
        }
        val num = number ?: return "Прошу прощения, контакт «$who» не найден."
        return try {
            ctx.startActivity(Intent(Intent.ACTION_CALL, android.net.Uri.parse("tel:" + android.net.Uri.encode(num))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Звоню: $label."
        } catch (e: Throwable) { "Прошу прощения, не удалось позвонить." }
    }

    private fun findContact(ctx: Context, who: String): Pair<String, String>? {
        val stem = if (who.length > 4) who.dropLast(2) else if (who.length > 3) who.dropLast(1) else who
        var best: Pair<String, String>? = null
        ctx.contentResolver.query(
            android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )?.use { cur ->
            while (cur.moveToNext()) {
                val nm = cur.getString(0) ?: continue
                val num = cur.getString(1) ?: continue
                val low = nm.lowercase()
                if (low == who || low.startsWith(stem)) return Pair(nm, num)
                if (best == null && low.contains(stem)) best = Pair(nm, num)
            }
        }
        return best
    }

    private var pendingSms: Triple<String, String, String>? = null
    private var pendingAt = 0L

    /** Ответ «да» или «нет» на вопрос об отправке SMS. */
    fun confirm(q: String): String? {
        val p = pendingSms ?: return null
        pendingSms = null
        if (System.currentTimeMillis() - pendingAt > 60000) return null
        val t = q.lowercase().replace(Regex("^(?:джарвис|альтрон)[,!. ]+"), "").replace(",", "").trim().trimEnd('.', '!')
        if (Regex("^(нет|отмена|отмени|не надо|не отправляй)$").matches(t)) return "Отменил."
        if (!Regex("^(да|отправь|отправить|отправляй|да отправь|подтверждаю)$").matches(t)) return null
        return try {
            val sm = android.telephony.SmsManager.getDefault()
            sm.sendMultipartTextMessage(p.second, null, sm.divideMessage(p.third), null, null)
            "Отправил сообщение для " + p.first + "."
        } catch (e: Throwable) { "Прошу прощения, не удалось отправить сообщение." }
    }

    private fun sms(ctx: Context, who: String, text: String): String? {
        val need = listOf(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.SEND_SMS)
            .filter { ctx.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) {
            (ctx as? android.app.Activity)?.requestPermissions(need.toTypedArray(), 8)
            return "Разрешите доступ к контактам и сообщениям, затем повторите команду."
        }
        val c = findContact(ctx, who) ?: return null
        val body = Telegram.cutEnd(text).replaceFirstChar { it.uppercase() }
        if (body.isEmpty()) return "Что написать?"
        pendingSms = Triple(c.first, c.second, body)
        pendingAt = System.currentTimeMillis()
        return "SMS для " + c.first + ": «" + body + "». Отправить? Скажите «да» или «нет»."
    }

    private fun site(ctx: Context, what: String): String {
        val tlds = setOf("com", "ru", "ua", "org", "net", "io", "by", "kz", "ai", "app", "dev", "me", "tv", "info")
        val sites = mapOf("википедия" to "wikipedia.org", "ютуб" to "youtube.com", "гугл" to "google.com", "яндекс" to "yandex.ru",
            "вк" to "vk.com", "вконтакте" to "vk.com", "фейсбук" to "facebook.com", "инстаграм" to "instagram.com",
            "твиттер" to "x.com", "гитхаб" to "github.com", "амазон" to "amazon.com", "нетфликс" to "netflix.com")
        val tk = what.split(" ").filter { it.isNotEmpty() }
        val host: String? = when {
            tk.size >= 2 && tk.last() in tlds -> tk.dropLast(1).joinToString("") + "." + tk.last()
            sites.containsKey(what) -> sites[what]
            Regex("^[a-z0-9\\-]+$").matches(what) -> "$what.com"
            else -> null
        }
        val u = if (host != null) "https://$host" else "https://www.google.com/search?q=" + URLEncoder.encode(what, "UTF-8")
        return try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            if (host != null) "Открываю $host." else "Ищу: $what."
        } catch (e: Throwable) { "Прошу прощения, не удалось открыть сайт." }
    }

    private val zones = listOf(
        "кита" to "Asia/Shanghai", "пекин" to "Asia/Shanghai", "япон" to "Asia/Tokyo", "токио" to "Asia/Tokyo",
        "кентукки" to "America/Kentucky/Louisville", "нью-йорк" to "America/New_York", "нью йорк" to "America/New_York",
        "лос-анджелес" to "America/Los_Angeles", "лос анджелес" to "America/Los_Angeles", "калифорни" to "America/Los_Angeles",
        "флорид" to "America/New_York", "техас" to "America/Chicago", "чикаго" to "America/Chicago",
        "сша" to "America/New_York", "америк" to "America/New_York", "канад" to "America/Toronto", "торонто" to "America/Toronto",
        "лондон" to "Europe/London", "англи" to "Europe/London", "британи" to "Europe/London",
        "москв" to "Europe/Moscow", "росси" to "Europe/Moscow", "киев" to "Europe/Kiev", "украин" to "Europe/Kiev",
        "париж" to "Europe/Paris", "франци" to "Europe/Paris", "берлин" to "Europe/Berlin", "германи" to "Europe/Berlin",
        "варшав" to "Europe/Warsaw", "польш" to "Europe/Warsaw", "турци" to "Europe/Istanbul", "стамбул" to "Europe/Istanbul",
        "дубае" to "Asia/Dubai", "дубай" to "Asia/Dubai", "оаэ" to "Asia/Dubai", "инди" to "Asia/Kolkata", "дели" to "Asia/Kolkata",
        "коре" to "Asia/Seoul", "сеул" to "Asia/Seoul", "австрали" to "Australia/Sydney", "сидне" to "Australia/Sydney",
        "бразили" to "America/Sao_Paulo", "египт" to "Africa/Cairo"
    )

    private fun zoneFor(where: String): String? {
        val w = where.lowercase()
        return zones.firstOrNull { w.startsWith(it.first) }?.second
    }

    private fun timeReply(where: String, id: String): String {
        val n = java.time.ZonedDateTime.now(java.time.ZoneId.of(id))
        val hm = n.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        val dw = n.format(java.time.format.DateTimeFormatter.ofPattern("EEEE", Locale("ru")))
        return "В " + where.replaceFirstChar { it.uppercase() } + " сейчас " + hm + ", " + dw + "."
    }

    private fun store(ctx: Context, what: String): String {
        val enc = URLEncoder.encode(what, "UTF-8")
        return try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=$enc&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Открываю Google Play: $what. Осталось нажать «Установить»."
        } catch (e: Throwable) {
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/search?q=$enc&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Открываю Google Play: $what."
            } catch (e2: Throwable) { "Прошу прощения, не удалось открыть магазин." }
        }
    }

    private fun openApp(ctx: Context, name: String): String {
        val pm = ctx.packageManager
        val li = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(li, 0).filter { it.activityInfo.packageName != ctx.packageName }
        val cands = listOf(name) + (aliases[name] ?: emptyList())
        for (c in cands) {
            val hit = apps.firstOrNull {
                it.loadLabel(pm).toString().lowercase().contains(c) || it.activityInfo.packageName.lowercase().contains(c)
            }
            if (hit != null) {
                val intent = pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(intent)
                    return "Открываю " + hit.loadLabel(pm) + "."
                }
            }
        }
        return "Прошу прощения, приложение «$name» не найдено."
    }

    private fun get(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun deg(n: Int): String {
        val a = Math.abs(n)
        val w = if (a % 10 == 1 && a % 100 != 11) "градус" else if (a % 10 in 2..4 && a % 100 !in 12..14) "градуса" else "градусов"
        return (if (n > 0) "плюс " else if (n < 0) "минус " else "") + a + " " + w
    }

    private fun wmo(c: Int): String = when (c) {
        0 -> "ясно"; 1 -> "преимущественно ясно"; 2 -> "переменная облачность"; 3 -> "пасмурно"
        45, 48 -> "туман"; 51, 53, 55, 56, 57 -> "морось"; 61, 63, 65, 66, 67 -> "дождь"
        71, 73, 75, 77 -> "снег"; 80, 81, 82 -> "ливень"; 85, 86 -> "снегопад"; 95, 96, 99 -> "гроза"
        else -> "без осадков"
    }

    private fun weather(city: String?, tomorrow: Boolean): String {
        var lat = 50.45; var lon = 30.52; var place = "Киеве"
        var found = false
        if (!city.isNullOrBlank()) {
            for (cut in 0..2) {
                if (city.length - cut < 3) break
                val n = URLEncoder.encode(city.substring(0, city.length - cut), "UTF-8")
                val g = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$n&count=1&language=ru"))
                val r = g.optJSONArray("results")
                if (r != null && r.length() > 0) {
                    val o = r.getJSONObject(0)
                    lat = o.getDouble("latitude"); lon = o.getDouble("longitude"); place = "городе " + o.getString("name")
                    found = true; break
                }
            }
            if (!found) return "Прошу прощения, не нашёл город «$city»."
        } else {
            try {
                val ip = JSONObject(get("https://ipwho.is/"))
                if (ip.optBoolean("success", true) && ip.has("latitude")) {
                    lat = ip.getDouble("latitude"); lon = ip.getDouble("longitude"); place = "городе " + ip.optString("city", "")
                }
            } catch (e: Throwable) {}
        }
        val j = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m&hourly=temperature_2m&daily=temperature_2m_max,temperature_2m_min,weather_code&forecast_days=2&wind_speed_unit=ms&timezone=auto"))
        if (tomorrow) {
            val d = j.getJSONObject("daily")
            val hi = Math.round(d.getJSONArray("temperature_2m_max").getDouble(1)).toInt()
            val lo = Math.round(d.getJSONArray("temperature_2m_min").getDouble(1)).toInt()
            val w = wmo(d.getJSONArray("weather_code").getInt(1))
            return "Завтра в $place $w, днём ${deg(hi)}, ночью ${deg(lo)}."
        }
        val c = j.getJSONObject("current")
        val t = Math.round(c.getDouble("temperature_2m")).toInt()
        val f = Math.round(c.getDouble("apparent_temperature")).toInt()
        val wind = Math.round(c.getDouble("wind_speed_10m")).toInt()
        try {
            val hr = j.getJSONObject("hourly").getJSONArray("temperature_2m")
            val h0 = c.getString("time").substring(11, 13).toInt()
            val ser = (h0 until minOf(h0 + 24, hr.length())).map { hr.getDouble(it).toFloat() }
            val ttl = place.removePrefix("городе ").let { if (it == "Киеве") "Киев" else it }
            val sg = { v: Int -> (if (v > 0) "+" else "") + v + "°" }
            lastCard = Card("Погода · " + ttl, sg(t), wmo(c.getInt("weather_code")) + " · ощущается " + sg(f) + " · ветер " + wind + " м/с", ser, h0)
        } catch (e: Throwable) {}
        return "Сейчас в $place ${wmo(c.getInt("weather_code"))}, ${deg(t)}, ощущается как ${deg(f)}. Ветер $wind метров в секунду."
    }
}

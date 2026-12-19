package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract

object Messenger {
    private val cmd = Regex(
        "^\\s*(?:напиши|отправь\\s+сообщение|отправь\\s+смс)\\s+(\\S+)[\\s:,]+(.+)$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    fun parse(q: String): Pair<String, String>? {
        val m = cmd.find(q.trim()) ?: return null
        return m.groupValues[1] to m.groupValues[2].trim()
    }

    private fun findNumber(act: Activity, name: String): String? {
        val low = name.lowercase()
        val stem = if (low.length > 4) low.dropLast(2) else if (low.length == 4) low.dropLast(1) else low
        act.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(0) ?: continue
                if (n.lowercase().contains(stem)) return c.getString(1)
            }
        }
        return null
    }

    fun compose(act: Activity, name: String, text: String): String {
        val isNumber = name.all { it.isDigit() || it == '+' }
        val number: String? = if (isNumber) name else {
            if (act.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                act.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2)
                return "Мне нужен доступ к контактам. Разрешите его и повторите команду."
            }
            findNumber(act, name)
        }
        if (number == null) return "Не нашёл в контактах «" + name + "»."
        return try {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
            i.putExtra("sms_body", text)
            act.startActivity(i)
            "Сообщение для «" + name + "» готово. Нажмите «Отправить»."
        } catch (e: Throwable) {
            "Не удалось открыть сообщения."
        }
    }
}

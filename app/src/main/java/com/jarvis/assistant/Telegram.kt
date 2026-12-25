package com.jarvis.assistant

import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo

/** Пишет сообщение в Telegram: ищет контакт, вставляет текст, отправляет по команде «отправь». */
object Telegram {
    private val APPS = listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")
    private val main = Handler(Looper.getMainLooper())
    private var waiting = 0 // 1: ждём имя, 2: ждём текст
    private var who = ""
    private var draft = false
    private var asked = 0L
    private var job = 0

    /** true, если команда относится к Telegram. */
    fun handle(ctx: Context, q: String, say: (String) -> Unit): Boolean {
        val text = q.trim().replace(Regex("^(?:джарвис|альтрон)[,!. ]+", RegexOption.IGNORE_CASE), "")
        val t = text.lowercase().trimEnd('.', '!', '?')
        if (System.currentTimeMillis() - asked > 60000) waiting = 0
        if ((waiting != 0 || draft) && (t == "отмена" || t == "отмени" || t == "не надо")) {
            waiting = 0; draft = false; job++
            say("Отменил."); return true
        }
        if (draft && (t == "отправь" || t == "отправить" || t == "отправляй" || t == "да отправь")) {
            val s = HandsService.instance
            val button = s?.rootInActiveWindow?.takeIf { it.packageName?.toString() in APPS }
                ?.let { root -> all(root).firstOrNull { label(it) == "send" || label(it) == "отправить" } }
            if (s != null && button != null) { press(s, button); draft = false; say("Отправил.") }
            else say("Откройте чат в Telegram и нажмите кнопку отправки сами.")
            return true
        }
        if (waiting == 1) { who = text; waiting = 2; asked = System.currentTimeMillis(); say("Что написать?"); return true }
        if (waiting == 2) { waiting = 0; send(ctx, who, text, say); return true }

        val verb = Regex("^(?:напиши|отправь|напишите|скинь)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text) ?: return false
        var rest = verb.groupValues[1].trim()
        val tg = Regex("(?:\\bв\\s+|\\bчерез\\s+)?\\b(?:телег[а-я]*|тг|telegram)\\b", RegexOption.IGNORE_CASE)
        if (!tg.containsMatchIn(rest)) return false
        rest = tg.replace(rest, " ").trim()
        rest = rest.replace(Regex("^(?:сообщение\\s+|контакту\\s+)+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\bсообщение\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ").trim()
        var name = ""
        var msg = ""
        val tail = Regex("^(.+?)\\s+контакту\\s+(.+)$", RegexOption.IGNORE_CASE).find(rest)
        val mid = Regex("^(.+?)(?:\\s+что\\s+|\\s+текст\\s+|\\s+сообщение\\s+|\\s*:\\s*|\\s*,\\s*)(.+)$", RegexOption.IGNORE_CASE).find(rest)
        when {
            tail != null -> { msg = tail.groupValues[1]; name = tail.groupValues[2] }
            mid != null -> { name = mid.groupValues[1]; msg = mid.groupValues[2] }
            rest.isNotEmpty() -> { val p = rest.split(Regex("\\s+"), 2); name = p[0]; msg = p.getOrElse(1) { "" } }
        }
        asked = System.currentTimeMillis()
        if (name.isEmpty()) { waiting = 1; say("Кому написать?") }
        else if (msg.isEmpty()) { who = name; waiting = 2; say("Что написать?") }
        else send(ctx, name, msg, say)
        return true
    }

    private fun send(ctx: Context, name: String, msg: String, say: (String) -> Unit) {
        val s = HandsService.instance
        if (s == null) {
            try { ctx.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Throwable) {}
            say("Включите службу Джарвис в специальных возможностях и повторите."); return
        }
        val launch = APPS.firstNotNullOfOrNull { ctx.packageManager.getLaunchIntentForPackage(it) }
        if (launch == null) { say("Не нашёл Telegram на телефоне."); return }
        draft = false
        val my = ++job
        // «Маше» ищем как «маш»: так находится и «Маша»
        val stems = name.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            .map { w -> if (w.length > 3) w.trimEnd('а', 'я', 'е', 'у', 'ю', 'и', 'ы', 'й') else w }
        ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

        step(s, my, say, "Не вижу поиск в Telegram.", { root ->
            val icon = all(root).firstOrNull { label(it) == "search" || label(it) == "поиск" || label(it) == "search chats" }
            if (icon != null) { press(s, icon); true } else false
        }) {
            step(s, my, say, "Не нашёл поле поиска.", { root -> set(root, stems.joinToString(" ")) }) {
                main.postDelayed({
                    var found = ""
                    step(s, my, say, "Не нашёл контакт «$name».", { root ->
                        val row = all(root).firstOrNull { n ->
                            val words = label(n).split(Regex("[^\\p{L}\\p{N}]+"))
                            !n.isEditable && n.isVisibleToUser && stems.all { st -> words.any { it.startsWith(st) } }
                        }
                        if (row != null) { found = label(row).substringBefore('\n').substringBefore(',').take(40); press(s, row); true } else false
                    }) {
                        step(s, my, say, "Открыл чат, но не вижу поле сообщения.", { root -> set(root, msg) }) {
                            draft = true
                            say("Чат «$found», текст вставлен. Проверьте и скажите «отправь».")
                        }
                    }
                }, 900L)
            }
        }
    }

    /** Повторяет действие, пока нужный элемент не появится в Telegram. */
    private fun step(s: HandsService, my: Int, say: (String) -> Unit, fail: String,
                     action: (AccessibilityNodeInfo) -> Boolean, then: () -> Unit) {
        var tries = 0
        val r = object : Runnable {
            override fun run() {
                if (my != job) return
                val root = s.rootInActiveWindow
                if (root != null && root.packageName?.toString() in APPS && action(root)) then()
                else if (++tries < 14) main.postDelayed(this, 500L)
                else say(fail)
            }
        }
        main.postDelayed(r, 800L)
    }

    private fun all(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val q = ArrayList<AccessibilityNodeInfo>()
        q.add(root)
        var i = 0
        while (i < q.size && i < 2000) {
            val n = q[i++]
            for (k in 0 until n.childCount) n.getChild(k)?.let { q.add(it) }
        }
        return q
    }

    private fun label(n: AccessibilityNodeInfo): String =
        (n.text?.toString()?.takeIf { it.isNotBlank() } ?: n.contentDescription?.toString() ?: "").lowercase().trim()

    private fun set(root: AccessibilityNodeInfo, value: String): Boolean {
        val field = all(root).firstOrNull { it.isEditable && it.isVisibleToUser && !it.isPassword } ?: return false
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun press(s: HandsService, n: AccessibilityNodeInfo) {
        if (n.isClickable && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
        val r = Rect()
        n.getBoundsInScreen(r)
        val p = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        s.dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null)
    }
}

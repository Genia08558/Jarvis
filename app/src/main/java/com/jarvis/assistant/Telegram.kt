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
    private class App(val title: String, val words: String, val packages: List<String>)
    private val APPS = listOf(
        App("Telegram", "телег[а-я]*|тг|telegram", listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")),
        App("WhatsApp", "ват[сц]ап[а-я]*|вотс[аэ]п[а-я]*|вацап[а-я]*|whatsapp", listOf("com.whatsapp", "com.whatsapp.w4b")),
        App("Viber", "вайбер[а-я]*|viber", listOf("com.viber.voip"))
    )
    private var app = APPS[0]
    private val main = Handler(Looper.getMainLooper())
    private var waiting = 0 // 1: ждём имя, 2: ждём текст
    private var who = ""
    private var draft: String? = null
    private var asked = 0L
    private var job = 0

    /** Убирает слова-окончание диктовки: «фраза закончилась», «конец сообщения». */
    fun cutEnd(s: String): String =
        s.replace(Regex("[\\s,.!]*(?:(?:фраза|сообщение) (?:закончил[а-я]*|закончен[а-я]*)|конец (?:фразы|сообщения))[.!]*$", RegexOption.IGNORE_CASE), "").trim()

    /** true, если команда относится к мессенджеру. */
    fun handle(ctx: Context, q: String, say: (String) -> Unit): Boolean {
        val text = q.trim().replace(Regex("^(?:джарвис|альтрон)[,!. ]+", RegexOption.IGNORE_CASE), "")
        val t = text.lowercase().replace(",", "").trimEnd('.', '!', '?')
        if (System.currentTimeMillis() - asked > 120000) { waiting = 0; draft = null }
        if ((waiting != 0 || draft != null) && Regex("^(нет|отмена|отмени|не надо|не отправляй)$").matches(t)) {
            waiting = 0; draft = null; job++
            say("Отменил."); return true
        }
        val ready = draft
        if (ready != null && Regex("^(да|отправь|отправить|отправляй|да отправь|подтверждаю)$").matches(t)) {
            draft = null
            confirm(ctx, ready, say)
            return true
        }
        if (waiting == 1) { who = text; waiting = 2; asked = System.currentTimeMillis(); say("Что написать?"); return true }
        if (waiting == 2) { waiting = 0; send(ctx, who, cutEnd(text), say); return true }

        val verb = Regex("^(?:напиши|отправь|напишите|скинь)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text) ?: return false
        var rest = verb.groupValues[1].trim()
        var chosen: App? = null
        var mention: Regex? = null
        for (x in APPS) {
            val re = Regex("(?:\\bв\\s+|\\bчерез\\s+)?\\b(?:" + x.words + ")\\b", RegexOption.IGNORE_CASE)
            if (re.containsMatchIn(rest)) { chosen = x; mention = re; break }
        }
        if (chosen == null || mention == null) return false
        app = chosen
        draft = null
        rest = mention.replaceFirst(rest, " ").trim()
        rest = cutEnd(rest.replace(Regex("^(?:сообщение\\s+|контакту\\s+)+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\bсообщение\\b(?! законч)", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ").trim())
        var name = ""
        var msg = ""
        val byWord = Regex("^(.+?)\\s+контакту\\s+(.+)$", RegexOption.IGNORE_CASE).find(rest)
        val mid = Regex("^(.+?)(?:\\s+что\\s+|\\s+текст\\s+|\\s*:\\s*|\\s*,\\s*)(.+)$", RegexOption.IGNORE_CASE).find(rest)
        when {
            byWord != null -> { msg = byWord.groupValues[1]; name = byWord.groupValues[2] }
            mid != null -> { name = mid.groupValues[1]; msg = mid.groupValues[2] }
            rest.isNotEmpty() -> { val p = rest.split(Regex("\\s+"), 2); name = p[0]; msg = p.getOrElse(1) { "" } }
        }
        asked = System.currentTimeMillis()
        if (name.isEmpty()) { waiting = 1; say("Кому написать?") }
        else if (msg.isEmpty()) { who = name; waiting = 2; say("Что написать?") }
        else send(ctx, name, msg, say)
        return true
    }

    private fun launch(ctx: Context): Intent? =
        app.packages.firstNotNullOfOrNull { ctx.packageManager.getLaunchIntentForPackage(it) }

    private fun send(ctx: Context, name: String, msg: String, say: (String) -> Unit) {
        val s = HandsService.instance
        if (s == null) {
            try { ctx.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Throwable) {}
            say("Включите службу Джарвис в специальных возможностях и повторите."); return
        }
        val open = launch(ctx)
        if (open == null) { say("Не нашёл ${app.title} на телефоне."); return }
        val my = ++job
        // «Маше» ищем как «маш»: так находится и «Маша»
        val stems = name.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
            .map { w -> if (w.length > 3) w.trimEnd('а', 'я', 'е', 'у', 'ю', 'и', 'ы', 'й') else w }
        ctx.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

        step(s, my, say, "Не вижу поиск в ${app.title}.", { root ->
            val icon = all(root).firstOrNull { !it.isEditable && it.isVisibleToUser && (label(it).contains("поиск") || label(it).startsWith("search")) }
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
                            draft = msg
                            asked = System.currentTimeMillis()
                            say("${app.title}, чат «$found», текст: «$msg». Отправить? Скажите «да» или «нет».")
                        }
                    }
                }, 900L)
            }
        }
    }

    /** Жмёт «отправить», только если в открытом чате лежит тот самый черновик. */
    private fun confirm(ctx: Context, msg: String, say: (String) -> Unit) {
        val s = HandsService.instance
        val open = launch(ctx)
        if (s == null || open == null) { say("Не могу нажать сам. Отправьте в ${app.title} вручную."); return }
        val my = ++job
        ctx.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        step(s, my, say, "Не отправил: не вижу ваш черновик или кнопку отправки. Проверьте чат.", { root ->
            val nodes = all(root)
            val same = nodes.any { it.isEditable && it.text?.toString() == msg }
            val button = nodes.firstOrNull { it.isVisibleToUser && (label(it) == "send" || label(it) == "отправить") }
            if (same && button != null) { press(s, button); true } else false
        }) { say("Отправил.") }
    }

    /** Повторяет действие, пока нужный элемент не появится в Telegram. */
    private fun step(s: HandsService, my: Int, say: (String) -> Unit, fail: String,
                     action: (AccessibilityNodeInfo) -> Boolean, then: () -> Unit) {
        val pkgs = app.packages
        var tries = 0
        val r = object : Runnable {
            override fun run() {
                if (my != job) return
                val root = s.rootInActiveWindow
                if (root != null && root.packageName?.toString() in pkgs && action(root)) then()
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

package com.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Руки Джарвиса: листает, нажимает и печатает по голосовой команде. */
class HandsService : AccessibilityService() {
    companion object { @Volatile var instance: HandsService? = null }

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { instance = null; super.onDestroy() }

    /** Один снимок экрана по команде «что на экране». */
    fun shot(done: (android.graphics.Bitmap?) -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 30) { done(null); return }
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                    val buffer = screenshot.hardwareBuffer
                    val bmp = android.graphics.Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                        ?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                    buffer.close()
                    done(bmp)
                }
                override fun onFailure(errorCode: Int) { done(null) }
            })
        } catch (e: Exception) { done(null) }
    }

    fun swipe(down: Boolean): Boolean {
        val m = resources.displayMetrics
        val x = m.widthPixels / 2f
        val a = m.heightPixels * 0.75f
        val b = m.heightPixels * 0.25f
        val p = Path().apply { moveTo(x, if (down) a else b); lineTo(x, if (down) b else a) }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 300)).build()
        return dispatchGesture(g, null, null)
    }

    fun tap(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val queue = ArrayList<AccessibilityNodeInfo>()
        queue.add(root)
        var i = 0
        while (i < queue.size && i < 1500) {
            val n = queue[i++]
            val text = ((n.text ?: "").toString() + " " + (n.contentDescription ?: "").toString()).lowercase()
            if (n.isVisibleToUser && text.contains(label)) {
                var c: AccessibilityNodeInfo? = n
                while (c != null && !c.isClickable) c = c.parent
                if (c != null) return c.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            for (k in 0 until n.childCount) n.getChild(k)?.let { queue.add(it) }
        }
        return false
    }

    fun type(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        var node: AccessibilityNodeInfo? = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (node == null || !node.isEditable) {
            val queue = ArrayList<AccessibilityNodeInfo>()
            queue.add(root)
            var i = 0
            node = null
            while (i < queue.size && i < 1500 && node == null) {
                val n = queue[i++]
                if (n.isEditable && n.isVisibleToUser) node = n
                for (k in 0 until n.childCount) n.getChild(k)?.let { queue.add(it) }
            }
        }
        val field = node ?: return false
        if (field.isPassword) return false
        val old = if (field.isShowingHintText) "" else (field.text ?: "").toString()
        val args = android.os.Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, old + text)
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }
}

object Hands {
    @Volatile var pilot = false
    private val DANGER = Regex("оплат|купить|перевести|перевод|удалить|подтверд|pay|buy|delete|confirm")
    private const val NO_SERVICE = "Включите службу Джарвис в специальных возможностях и повторите."

    private fun openSettings(ctx: Context) {
        try { ctx.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Throwable) {}
    }

    private fun pilotCommand(ctx: Context, q: String, t: String): String? {
        if (Regex("^(режим )?пилот(а)?$|^(возьми|бери) (управление|контроль)$").matches(t)) {
            if (HandsService.instance == null) { openSettings(ctx); return NO_SERVICE }
            pilot = true
            return "Режим пилота. Говорите, что делать."
        }
        if (pilot && Regex("^(стоп|хватит|выйти|выйди из пилота)$").matches(t)) { pilot = false; return "Управление вернул вам." }
        val verbs = if (pilot) "напечатай|введи|напиши" else "напечатай|введи"
        val w = Regex("(?:^|\\s)(?:$verbs)\\s+(.+)$", RegexOption.IGNORE_CASE).find(q.trim())
        if (w != null && Regex("^(?:(?:джарвис|альтрон)[,! ]+)?(?:$verbs)\\s.*").matches(t)) {
            val s = HandsService.instance ?: run { openSettings(ctx); return NO_SERVICE }
            return if (s.type(w.groupValues[1])) "Напечатал." else "Нажмите на поле ввода и повторите."
        }
        if (pilot && (t == "вниз" || t == "вверх" || t == "дальше")) {
            val s = HandsService.instance ?: return NO_SERVICE
            return if (s.swipe(t != "вверх")) "Листаю." else "Не получилось пролистать."
        }
        return null
    }

    /** Возвращает ответ, если это команда для рук или голоса, иначе null. */
    fun handle(ctx: Context, q: String, voice: VoiceHelper): String? {
        val t = q.lowercase().replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim()
            .removePrefix("джарвис ").removePrefix("альтрон ")
        pilotCommand(ctx, q, t)?.let { return it }
        if (Regex("^(говори|разговаривай|включи голос) (как )?альтрона?$").matches(t)) return setVoice(ctx, voice, 0.6f, "Теперь я говорю как Альтрон.")
        if (Regex("^(говори|разговаривай|включи голос) (как )?джарвиса?$").matches(t)) return setVoice(ctx, voice, 1.0f, "Снова голос Джарвиса.")
        val scroll = Regex("^(?:листай|пролистай|прокрути|полистай)(?: (вниз|вверх|дальше))?$").find(t)
        val tap = Regex("^(?:нажми|тапни|кликни)(?: на)?(?: кнопку)? (.+)$").find(t)
        val back = t == "назад" || t == "вернись назад"
        val home = t == "домой" || t == "на главный экран" || t == "сверни всё" || t == "сверни все"
        if (scroll == null && tap == null && !back && !home) return null
        val s = HandsService.instance ?: run { openSettings(ctx); return NO_SERVICE }
        return when {
            scroll != null -> if (s.swipe(scroll.groupValues[1] != "вверх")) "Листаю." else "Не получилось пролистать."
            back -> { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); "Назад." }
            home -> { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME); "Главный экран." }
            else -> {
                val label = tap!!.groupValues[1]
                if (DANGER.containsMatchIn(label)) "Оплату и удаление нажмите сами, так безопаснее."
                else if (s.tap(label)) "Нажал." else "Не вижу на экране «$label»."
            }
        }
    }

    private fun setVoice(ctx: Context, voice: VoiceHelper, pitch: Float, reply: String): String {
        ctx.getSharedPreferences("j", 0).edit().putFloat("pitch", pitch).apply()
        voice.setPitch(pitch)
        return reply
    }
}

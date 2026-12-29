package com.jarvis.windows

import com.jarvis.shared.Calc
import com.jarvis.shared.MusicParse
import com.jarvis.shared.ToolsParse
import com.jarvis.shared.Understand
import java.awt.BorderLayout
import java.awt.Desktop
import java.awt.Toolkit
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.swing.JFrame
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingUtilities

fun main() {
    SwingUtilities.invokeLater { JarvisWindow().show() }
}

/** Окно Джарвиса для ПК: текст вместо голоса, пока. Разбор фраз общий с телефоном (модуль shared). */
class JarvisWindow {
    private val frame = JFrame("Джарвис")
    private val out = JTextArea().apply { isEditable = false; lineWrap = true; wrapStyleWord = true }
    private val input = JTextField()

    fun show() {
        frame.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
        frame.layout = BorderLayout()
        frame.add(JScrollPane(out), BorderLayout.CENTER)
        frame.add(input, BorderLayout.SOUTH)
        input.addActionListener {
            val q = input.text.trim()
            input.text = ""
            if (q.isNotEmpty()) ask(q)
        }
        frame.setSize(480, 640)
        frame.setLocationRelativeTo(null)
        frame.isVisible = true
        say("Готов к работе.")
    }

    private fun say(s: String) {
        out.append(s + "\n")
        out.caretPosition = out.document.length
    }

    private fun ask(q: String) {
        say("> " + q)
        val fixed = Understand.fix(q)
        if (route(fixed)) return
        say("Пока не умею этого. Попробуй: «проценты», «таймер на 5 минут», «найди музыку дождя», «который час».")
    }

    private fun route(t: String): Boolean {
        if (Regex("^(?:который час|сколько времени|время)$").matches(t)) {
            say(SimpleDateFormat("HH:mm", Locale("ru")).format(Date()))
            return true
        }
        if (Regex("^(?:какая дата|какое сегодня число|дата)$").matches(t)) {
            say(SimpleDateFormat("d MMMM, EEEE", Locale("ru")).format(Date()))
            return true
        }
        if (Calc.handle(t) { say(it) }) return true
        ToolsParse.timerSeconds(t)?.let { sec -> startTimer(sec); return true }
        ToolsParse.choose(t)?.let { opts -> say("Выбираю: " + opts.random()); return true }
        ToolsParse.randomRange(t)?.let { (a, b) -> say("Выпало: " + (a + (Math.random() * (b - a + 1)).toInt())); return true }
        ToolsParse.currencyCode(t)?.let { say("Курсы пока только на телефоне."); return true }
        if (MusicParse.isMusicRequest(t)) {
            val q = MusicParse.clean(t)
            if (q.isEmpty()) { say("Какую музыку включить?"); return true }
            openUrl("https://music.youtube.com/search?q=" + URLEncoder.encode(q, "UTF-8"))
            say("Открываю поиск «$q» в интернете. Первую песню нажми сам.")
            return true
        }
        if (Regex("^(?:открой|открыть) (?:ютуб|youtube)$").matches(t)) {
            openUrl("https://www.youtube.com")
            say("Открываю YouTube.")
            return true
        }
        return false
    }

    private fun startTimer(sec: Int) {
        say("Таймер на $sec сек. Напомню.")
        val timer = javax.swing.Timer(sec * 1000) {
            say("Таймер сработал.")
            Toolkit.getDefaultToolkit().beep()
        }
        timer.isRepeats = false
        timer.start()
    }

    private fun openUrl(u: String) {
        try {
            Desktop.getDesktop().browse(URI(u))
        } catch (e: Exception) {
            say("Не получилось открыть ссылку.")
        }
    }
}

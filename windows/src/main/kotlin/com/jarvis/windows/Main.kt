package com.jarvis.windows

import com.jarvis.shared.Calc
import com.jarvis.shared.MusicParse
import com.jarvis.shared.NotesParse
import com.jarvis.shared.ToolsParse
import com.jarvis.shared.Understand
import java.awt.BorderLayout
import java.awt.Desktop
import java.awt.Toolkit
import java.io.File
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.swing.JButton
import javax.swing.JFrame
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SwingUtilities

fun main() {
    SwingUtilities.invokeLater { JarvisWindow().show() }
}

/** Окно Джарвиса для ПК: голос через System.Speech Windows, текст тоже. Разбор фраз общий с телефоном. */
class JarvisWindow {
    private val frame = JFrame("Джарвис")
    private val out = JTextArea().apply { isEditable = false; lineWrap = true; wrapStyleWord = true }
    private val input = JTextField()
    private val micBtn = JButton("Говорить")
    private val notesFile = File(System.getProperty("user.home"), "jarvis_notes.txt")

    fun show() {
        frame.defaultCloseOperation = JFrame.EXIT_ON_CLOSE
        frame.layout = BorderLayout()
        frame.add(JScrollPane(out), BorderLayout.CENTER)
        val bottom = JPanel(BorderLayout())
        bottom.add(input, BorderLayout.CENTER)
        bottom.add(micBtn, BorderLayout.EAST)
        frame.add(bottom, BorderLayout.SOUTH)
        input.addActionListener {
            val q = input.text.trim()
            input.text = ""
            if (q.isNotEmpty()) ask(q)
        }
        micBtn.addActionListener {
            Thread {
                val heard = listen()
                SwingUtilities.invokeLater { if (heard.isNotEmpty()) ask(heard) else say("Не расслышал.") }
            }.start()
        }
        frame.setSize(480, 640)
        frame.setLocationRelativeTo(null)
        frame.isVisible = true
        say("Готов к работе.")
    }

    private fun write(s: String) {
        out.append(s + "\n")
        out.caretPosition = out.document.length
    }

    private fun say(s: String) {
        write(s)
        speak(s)
    }

    private fun ask(q: String) {
        write("> " + q)
        val fixed = Understand.fix(q)
        if (route(fixed)) return
        say("Пока не умею этого. Попробуй: «проценты», «таймер на 5 минут», «найди музыку дождя», «запиши купить хлеб».")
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
        NotesParse.add(t)?.let { text ->
            notesFile.appendText(text + "\n")
            say("Записал: " + text)
            return true
        }
        if (NotesParse.isList(t)) {
            val lines = if (notesFile.exists()) notesFile.readLines().takeLast(10) else emptyList()
            say(if (lines.isEmpty()) "Заметок нет." else lines.joinToString(". "))
            return true
        }
        if (Calc.handle(t) { say(it) }) return true
        ToolsParse.timerSeconds(t)?.let { sec -> startTimer(sec); return true }
        ToolsParse.choose(t)?.let { opts -> say("Выбираю: " + opts.random()); return true }
        ToolsParse.randomRange(t)?.let { (a, b) -> say("Выпало: " + (a + (Math.random() * (b - a + 1)).toInt())); return true }
        ToolsParse.currencyCode(t)?.let { cur ->
            Thread {
                val r = rate(cur)
                SwingUtilities.invokeLater { say(r) }
            }.start()
            return true
        }
        if (MusicParse.isMusicRequest(t)) {
            val q = MusicParse.clean(t)
            if (q.isEmpty()) { say("Какую музыку включить?"); return true }
            openUrl("https://music.youtube.com/search?q=" + URLEncoder.encode(q, "UTF-8"))
            say("Открываю поиск «" + q + "» в интернете. Первую песню нажми сам.")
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
        say("Таймер на " + sec + " сек. Напомню.")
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

    private fun rate(cur: String): String = try {
        val txt = URL("https://open.er-api.com/v6/latest/USD").readText()
        val uah = Regex("\"UAH\":([0-9.]+)").find(txt)!!.groupValues[1].toDouble()
        val other = Regex("\"" + cur + "\":([0-9.]+)").find(txt)!!.groupValues[1].toDouble()
        "Курс " + cur + ": " + String.format(Locale.US, "%.2f", uah / other) + " гривны."
    } catch (e: Exception) {
        "Не получилось узнать курс."
    }

    private val LISTEN = "[Console]::OutputEncoding = [Text.Encoding]::UTF8; " +
        "Add-Type -AssemblyName System.Speech; " +
        "\$r = New-Object System.Speech.Recognition.SpeechRecognitionEngine([System.Globalization.CultureInfo]'ru-RU'); " +
        "\$r.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar)); " +
        "\$r.SetInputToDefaultAudioDevice(); " +
        "\$res = \$r.Recognize([TimeSpan]::FromSeconds(8)); " +
        "if (\$res) { Write-Output \$res.Text }"

    private fun listen(): String = try {
        val p = ProcessBuilder("powershell", "-NoProfile", "-Command", LISTEN).start()
        val text = p.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
        p.waitFor()
        text
    } catch (e: Exception) {
        ""
    }

    private fun speak(text: String) {
        Thread {
            try {
                val p = ProcessBuilder("powershell", "-NoProfile", "-Command",
                    "[Console]::InputEncoding = [Text.Encoding]::UTF8; " +
                    "Add-Type -AssemblyName System.Speech; " +
                    "\$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                    "\$s.Speak([Console]::In.ReadToEnd())").start()
                p.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                p.waitFor()
            } catch (e: Exception) {
            }
        }.start()
    }
}

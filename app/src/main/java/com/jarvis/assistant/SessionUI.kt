package com.jarvis.assistant

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView

class SessionUI(private val act: Activity, private val onSwitch: (String) -> Unit) {
    private val dens = act.resources.displayMetrics.density
    private fun dp(v: Int) = (v * dens).toInt()
    private val gold = Color.parseColor("#F4C95D")
    private var panel: LinearLayout? = null
    private var scrim: View? = null
    private var items: LinearLayout? = null
    private var isOpen = false
    private var downX = 0f
    private var downY = 0f

    private inner class Host : FrameLayout(act) {
        override fun dispatchTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_DOWN) { downX = e.x; downY = e.y }
            if (e.action == MotionEvent.ACTION_UP) {
                val dx = e.x - downX
                val dy = Math.abs(e.y - downY)
                if (dy < dp(70)) {
                    if (!isOpen && dx > dp(90) && downX < width * 0.4f) open()
                    else if (isOpen && dx < -dp(60)) close()
                }
            }
            return super.dispatchTouchEvent(e)
        }
    }

    fun wrap(root: View): View {
        val host = Host()
        host.addView(root, FrameLayout.LayoutParams(-1, -1))
        val sc = View(act).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            visibility = View.GONE
            setOnClickListener { close() }
        }
        host.addView(sc, FrameLayout.LayoutParams(-1, -1))
        scrim = sc
        val w = dp(280)
        val p = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0A0A0A"))
            setPadding(dp(16), dp(40), dp(16), dp(16))
            translationX = -w.toFloat()
            isClickable = true
        }
        p.addView(TextView(act).apply { text = "СЕССИИ"; textSize = 20f; setTextColor(gold); setPadding(dp(8), 0, 0, dp(12)) })
        p.addView(TextView(act).apply {
            text = "+ Новая сессия"; textSize = 17f; setTextColor(Color.WHITE)
            setPadding(dp(8), dp(12), dp(8), dp(12))
            setOnClickListener { newSession() }
        })
        val box = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        items = box
        p.addView(ScrollView(act).apply { addView(box) })
        host.addView(p, FrameLayout.LayoutParams(w, -1))
        panel = p
        return host
    }

    fun refresh() {
        val l = items ?: return
        l.removeAllViews()
        val cur = SessionStore.current(act)
        for (s in SessionStore.list(act)) {
            l.addView(TextView(act).apply {
                text = s.title
                textSize = 17f
                setTextColor(if (s.id == cur) gold else Color.WHITE)
                setPadding(dp(8), dp(14), dp(8), dp(14))
                setOnClickListener { SessionStore.setCurrent(act, s.id); onSwitch(s.id); close() }
                setOnLongClickListener { rename(s.id); true }
            })
        }
    }

    fun open() {
        refresh()
        scrim?.visibility = View.VISIBLE
        panel?.animate()?.translationX(0f)?.setDuration(200)?.start()
        isOpen = true
    }

    fun close() {
        isOpen = false
        panel?.animate()?.translationX(-dp(280).toFloat())?.setDuration(200)?.withEndAction { scrim?.visibility = View.GONE }?.start()
    }

    private fun newSession() {
        val s = SessionStore.create(act)
        onSwitch(s.id)
        close()
    }

    fun menu(anchor: View) {
        val m = PopupMenu(act, anchor)
        m.menu.add(0, 1, 0, "Сессии")
        m.menu.add(0, 2, 1, "Новая сессия")
        m.menu.add(0, 3, 2, "Переименовать")
        m.menu.add(0, 4, 3, "🗑 Удалить переписку")
        m.menu.add(0, 5, 4, "Режим: офлайн")
        m.menu.add(0, 6, 5, "Режим: онлайн")
        m.menu.add(0, 7, 6, "Режим: гость")
        m.setOnMenuItemClickListener { it2 ->
            when (it2.itemId) {
                1 -> open()
                2 -> newSession()
                3 -> rename(SessionStore.current(act))
                4 -> confirmDelete()
                5 -> Mode.set(act, "offline")
                6 -> Mode.set(act, "online")
                7 -> Mode.set(act, "guest")
            }
            true
        }
        m.show()
    }

    private fun rename(id: String) {
        val et = EditText(act)
        et.setText(SessionStore.title(act, id))
        AlertDialog.Builder(act).setTitle("Название сессии").setView(et)
            .setPositiveButton("OK") { _, _ ->
                val t = et.text.toString().trim()
                if (t.isNotEmpty()) { SessionStore.setTitle(act, id, t.take(40), true); refresh() }
            }.setNegativeButton("Отмена", null).show()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(act).setTitle("Удаление")
            .setMessage("Вы точно хотите удалить переписку?")
            .setPositiveButton("Да") { _, _ ->
                SessionStore.delete(act, SessionStore.current(act))
                onSwitch(SessionStore.current(act))
                refresh()
            }.setNegativeButton("Нет", null).show()
    }
}

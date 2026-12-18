// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette

import android.annotation.SuppressLint
import android.graphics.Paint
import android.text.SpannableStringBuilder
import android.text.style.ImageSpan
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.synaelle.lapinette.lib.Look
import com.synaelle.lapinette.lib.Reminder
import com.synaelle.lapinette.lib.everyText
import com.synaelle.lapinette.lib.formatDate
import com.synaelle.lapinette.lib.notifyAt
import com.synaelle.lapinette.lib.timeLeft

/** The size of the first reminder's time left, and of every other's. */
const val BIG_TIME = 42
const val ROW_TIME = 20

/** "3h" at its full size, and the longer "25m ago" smaller, so the title keeps its room. */
fun TextView.writeTimeLeft(at: Long, now: Long, size: Int) {
    val left = timeLeft(at, now, Lapinette.zone())
    text = left
    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (left.length > 4) maxOf(size * 2 / 3, 16).toFloat() else size.toFloat())
}

/** A title with the full date under it, and the time left on the right. */
@SuppressLint("ViewConstructor")
class Headline(
    ui: Ui,
    title: CharSequence,
    tone: Tone,
    private val size: Int,
    /** What follows the date, such as how it repeats. */
    private val after: String = "",
    dateColor: Int = tone.muted,
    private val timeColor: (due: Boolean) -> Int,
) : LinearLayout(ui.context) {
    private val titleView = ui.ellipsize(ui.text(title, 16, tone.text, Type.bold), 4)
    private val date = ui.text("", 14, dateColor).apply { setPadding(0, ui.dp(1), 0, 0) }
    private val left = ui.text("", size, tone.text, Type.bold).apply { fontFeatureSettings = "tnum" }

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(ui.column(titleView, date), weighted())
        addView(left, wrap().margins(ui, start = 12))
    }

    fun show(at: Long, now: Long, due: Boolean = at <= now, title: CharSequence? = null) {
        if (title != null) titleView.text = title
        date.text = formatDate(at, now, Lapinette.zone()) + after
        left.writeTimeLeft(at, now, size)
        left.setTextColor(timeColor(due))
    }
}

/** One reminder in the list: the check mark marks it done, anywhere else opens it. */
@SuppressLint("ViewConstructor")
class ReminderRow(
    private val ui: Ui,
    private val reminder: Reminder,
    /** The first reminder, with its time written large. */
    big: Boolean,
    done: () -> Unit,
    open: () -> Unit,
) : LinearLayout(ui.context) {
    private val at = notifyAt(reminder) ?: 0
    private val tone = ui.palette.plain
    private val headline = Headline(
        ui,
        titleWithNote(),
        tone,
        if (big) BIG_TIME else ROW_TIME,
        after = reminder.repeat?.let { ", every ${everyText(it.every, it.interval)}" } ?: "",
    ) { due -> if (due) ui.palette.accent else tone.text }

    init {
        minimumHeight = ui.dp(60)
        val check = ui.iconButton(R.drawable.ic_check, "Done, ${reminder.title}") { done() }.apply {
            tooltipText = if (reminder.repeat != null) "Done, until next time" else "Done"
            background = ui.pressable(tone.button, radius = if (ui.look == Look.LOOKOUT) 20 else RADIUS)
        }
        // the whole height of the row is the button's to tap, the square sits in its middle
        val checkArea = FrameLayout(context).apply {
            setPadding(ui.dp(16), 0, ui.dp(12), 0)
            addView(check, FrameLayout.LayoutParams(ui.dp(40), ui.dp(40), Gravity.CENTER_VERTICAL))
        }
        headline.apply {
            setPadding(0, ui.dp(8), ui.dp(16), ui.dp(8))
            background = ui.pressable(0)
            setOnClickListener { open() }
            isFocusable = true
        }
        addView(checkArea, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(headline, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
    }

    private fun titleWithNote(): CharSequence {
        if (reminder.notes == null) return reminder.title
        val icon = context.getDrawable(R.drawable.ic_sticky_note)!!.mutate().apply {
            setTint(tone.muted)
            setBounds(0, 0, ui.dp(15), ui.dp(15))
        }
        return SpannableStringBuilder(reminder.title).append("  ")
            .append("note", ImageSpan(icon, ImageSpan.ALIGN_BASELINE), 0)
    }

    /** `until` is a time being typed to snooze it until, shown in place of its own. */
    fun show(now: Long, until: Long?) = headline.show(until ?: at, now, due = until != null || at <= now)
}

/** Just after Done or Delete a reminder stays in its place for a moment, with Undo and a way to close it. */
@SuppressLint("ViewConstructor")
class GoneRow(ui: Ui, title: String, said: String, undo: () -> Unit, close: () -> Unit) : LinearLayout(ui.context) {
    init {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ui.dp(60)
        setPadding(ui.dp(16), ui.dp(6), ui.dp(16), ui.dp(6))
        val tone = ui.palette.plain
        val struck = ui.ellipsize(ui.text(title, 16, tone.muted, Type.bold), 2).apply {
            paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        }
        addView(ui.column(struck, ui.text(said, 14, tone.muted).apply { setPadding(0, ui.dp(1), 0, 0) }), weighted())
        addView(ui.button("Undo", tone, onClick = undo), wrap().margins(ui, start = 12))
        addView(ui.iconButton(R.drawable.ic_x, "Close") { close() }, LayoutParams(ui.dp(CONTROL), ui.dp(CONTROL)).margins(ui, start = 4))
    }
}

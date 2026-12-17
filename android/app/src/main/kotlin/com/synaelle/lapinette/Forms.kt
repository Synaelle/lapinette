// SPDX-License-Identifier: GPL-3.0-or-later

// What can be typed on the main screen: a new reminder, a snooze, and changes to a reminder. Each
// is refreshed once a second, as "3h" means a later time every second.

package com.synaelle.lapinette

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Rect
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.synaelle.lapinette.lib.Change
import com.synaelle.lapinette.lib.Changes
import com.synaelle.lapinette.lib.Every
import com.synaelle.lapinette.lib.Look
import com.synaelle.lapinette.lib.Reminder
import com.synaelle.lapinette.lib.RepeatChange
import com.synaelle.lapinette.lib.TITLE_MAX
import com.synaelle.lapinette.lib.TimeUse
import com.synaelle.lapinette.lib.When
import com.synaelle.lapinette.lib.addDefaults
import com.synaelle.lapinette.lib.everyText
import com.synaelle.lapinette.lib.fieldsProblem
import com.synaelle.lapinette.lib.formatDate
import com.synaelle.lapinette.lib.notifyAt
import com.synaelle.lapinette.lib.parseEvery
import com.synaelle.lapinette.lib.parseTime
import com.synaelle.lapinette.lib.rankTimes
import com.synaelle.lapinette.lib.timestamp
import com.synaelle.lapinette.lib.typedText

/** What is being added, once both fields can be read. */
data class Answer(val title: String, val at: Long)

/**
 * Adding a reminder: what, then when. Enter adds it for exactly the time shown. The times used
 * most are under the fields and fill When.
 */
@SuppressLint("ViewConstructor")
class AddForm(
    private val ui: Ui,
    private val onChange: () -> Unit,
    /** Adds it, and says whether that worked. */
    private val add: (Answer, String) -> Boolean,
) : LinearLayout(ui.context) {
    private val tone = ui.palette.plain
    private val title = ui.field("What to remember", tone, entry = true).apply {
        filters = arrayOf(InputFilter.LengthFilter(TITLE_MAX))
    }
    private val whenField = WhenField(ui, tone, entry = true)
    private val plus = ui.iconButton(R.drawable.ic_plus, "Add", tone.muted) { submit() }
    private val wrong = ui.text("", 14, tone.error).apply {
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ui.dp(12), 0, ui.dp(12), 0)
    }
    private val times = ui.row()
    private val scroller = HorizontalScrollView(ui.context).apply {
        isHorizontalScrollBarEnabled = false
        addView(times)
    }

    /** The date it understood, for the look where nothing else shows it. */
    private val says = ui.text("", 14, ui.palette.accent).apply { setPadding(ui.dp(12), 0, ui.dp(12), 0) }
    private var shownTimes = emptyList<String>()
    private var ready: Boolean? = null

    var answer: Answer? = null
        private set

    init {
        orientation = VERTICAL
        wrong.layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        scroller.layoutParams = weighted()
        plus.layoutParams = LayoutParams(ui.dp(CONTROL), ui.dp(CONTROL))
        // both fields on one line, or the title on its own where the screen is too narrow
        val stacked = ui.roomBeside(32 + whenWidth(0) + CONTROL + 16) < ui.textRoom(140)
        if (stacked) {
            whenField.layoutParams = weighted().margins(ui, end = 8)
            addView(title, wide().margins(ui, bottom = 8))
            addView(ui.row(whenField, plus), wide())
        } else {
            title.layoutParams = weighted()
            whenField.layoutParams = LayoutParams(ui.dp(whenWidth(0)), ui.dp(CONTROL)).margins(ui, start = 8, end = 8)
            addView(ui.row(title, whenField, plus), wide())
        }
        addView(ui.row(wrong, scroller, says), wide(ui.dp(CONTROL)))
        title.onText { changed() }
        title.onEnter(EditorInfo.IME_ACTION_NEXT) { whenField.input.requestFocus() }
        whenField.input.onText { text ->
            if (!stacked) {
                whenField.layoutParams.width = ui.dp(whenWidth(text.length))
                whenField.requestLayout()
            }
            changed()
        }
        whenField.input.onEnter { submit() }
    }

    private fun changed() {
        refresh(System.currentTimeMillis())
        onChange()
    }

    fun showTimes(uses: List<TimeUse>, now: Long) {
        val ranked = rankTimes(uses, addDefaults, now, Lapinette.zone())
        if (ranked == shownTimes) return
        shownTimes = ranked
        times.removeAllViews()
        for (time in ranked) {
            val fill = ui.button(time, filled = false) {
                whenField.input.write(time)
                (if (title.text.isBlank()) title else whenField.input).showKeyboard()
            }
            times.addView(fill)
        }
    }

    fun refresh(now: Long) {
        val parsed = whenField.parsed(now)
        val text = title.text.toString().trim()
        answer = if (text.isNotEmpty() && parsed is When.Ok) Answer(text, parsed.at) else null
        val problem = (parsed as? When.Error)?.error?.takeIf { whenField.text.isNotBlank() }
        wrong.say(problem)
        val date = (parsed as? When.Ok)?.takeIf { ui.look == Look.LOOKOUT }?.let { formatDate(it.at, now, Lapinette.zone()) }
        says.say(date)
        scroller.showIf(problem == null && date == null)
        val complete = answer != null
        if (ready == complete) return
        ready = complete
        plus.imageTintList = ColorStateList.valueOf(if (complete) tone.onMain else tone.muted)
        plus.background = ui.pressable(if (complete) tone.main else ui.palette.entry, tone)
    }

    private fun submit() {
        refresh(System.currentTimeMillis())
        val adding = answer
        if (adding == null) {
            (if (title.text.isBlank()) title else whenField.input).showKeyboard()
            return
        }
        if (!add(adding, whenField.text)) return
        title.setText("")
        whenField.input.setText("")
        title.requestFocus()
    }

    /** "tomorrow 9:00" is longer than "3h", and a picked date longer still. */
    private fun whenWidth(length: Int): Int = 52 + ui.textRoom(if (length > 13) 144 else if (length > 6) 112 else 52)
}

/** Snoozing a reminder that is due, by typing for how long or until when. */
@SuppressLint("ViewConstructor")
class SnoozeLine(
    private val ui: Ui,
    private val tone: Tone,
    val id: String,
    private val onChange: () -> Unit,
    private val snooze: (String) -> Unit,
    /** Adds a Done button to the line. */
    done: (() -> Unit)? = null,
) : LinearLayout(ui.context) {
    private val whenField = WhenField(ui, tone)
    private val snoozeButton = ui.button("Snooze", tone) { submit() }
    private val doneButton = done?.let { ui.button("Done", tone, onClick = it) }
    private val wrong = ui.text("", 14, tone.error).apply { setPadding(0, ui.dp(8), 0, 0) }

    /** The time typed so far, shown as the reminder's own while it is typed. */
    var until: Long? = null
        private set

    init {
        orientation = VERTICAL
        val buttons = listOfNotNull(snoozeButton, doneButton)
        val buttonWidth = ui.textRoom(64) + 20
        buttons.forEach { it.setPadding(0, 0, 0, 0) }
        // what is typed always has the room to be read, with the buttons under it if they must
        if (ui.roomBeside(SIDES + buttons.size * (buttonWidth + 8)) < 40 + ui.textRoom(70)) {
            val line = ui.row()
            buttons.forEachIndexed { index, button ->
                line.addView(button, LayoutParams(0, ui.dp(CONTROL), 1f).margins(ui, start = if (index == 0) 0 else 8))
            }
            addView(whenField, wide().margins(ui, bottom = 8))
            addView(line, wide())
        } else {
            val line = ui.row(whenField)
            whenField.layoutParams = weighted()
            for (button in buttons) line.addView(button, LayoutParams(ui.dp(buttonWidth), ui.dp(CONTROL)).margins(ui, start = 8))
            addView(line, wide())
        }
        addView(wrong, wide())
        whenField.input.onText {
            refresh(System.currentTimeMillis())
            onChange()
        }
        whenField.input.onEnter { submit() }
        whenField.onFocus = onChange
        refresh(System.currentTimeMillis())
    }

    val typing: Boolean get() = whenField.input.hasFocus()

    private companion object {
        /** The card's edges and the page's, in dp. */
        const val SIDES = 64
    }

    fun refresh(now: Long) {
        val parsed = whenField.parsed(now)
        until = (parsed as? When.Ok)?.at
        val ready = until != null
        ui.emphasize(snoozeButton, tone, main = ready, ready = ready)
        doneButton?.let { ui.emphasize(it, tone, main = !ready) }
        wrong.say((parsed as? When.Error)?.error?.takeIf { whenField.text.isNotBlank() })
    }

    private fun submit() {
        refresh(System.currentTimeMillis())
        if (until == null) whenField.input.showKeyboard() else snooze(whenField.text)
    }
}

/** Changing a reminder in place: its text, its time, how it repeats and its note. */
@SuppressLint("ViewConstructor")
class EditForm(
    private val ui: Ui,
    private val reminder: Reminder,
    /** Writes the time left large above the fields. */
    big: Boolean,
    private val save: (Changes) -> Unit,
    delete: () -> Unit,
    cancel: () -> Unit,
) : LinearLayout(ui.context) {
    private val tone = ui.palette.plain
    private val at = notifyAt(reminder) ?: parseTime(reminder.dueAt)
    private val openedWhen = typedText(at, System.currentTimeMillis(), Lapinette.zone())

    private val date = ui.text("", 14, ui.palette.accent)
    private val size = if (big) BIG_TIME else ROW_TIME
    private val left = ui.text("", size, ui.palette.accent, Type.bold)
    private val title = ui.field("What to remember", tone).apply {
        filters = arrayOf(InputFilter.LengthFilter(TITLE_MAX))
        setText(reminder.title)
    }
    private val whenField = WhenField(ui, tone).apply { input.setText(openedWhen) }
    private val every = ui.field("3d", tone).apply {
        contentDescription = "Every"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        typeface = Type.medium
        reminder.repeat?.let { setText(everyText(it.every, it.interval)) }
    }
    private val notes = ui.field("Note", tone).apply {
        isSingleLine = false
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        maxLines = 4
        minHeight = ui.dp(CONTROL)
        setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12))
        setText(reminder.notes ?: "")
    }
    private val wrong = ui.text("", 14, tone.error).apply {
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val saveButton = ui.button("Save", tone) { submit() }.apply { setPadding(0, 0, 0, 0) }

    // until it is changed the reminder keeps its time, also one that has passed
    private val moved get() = whenField.text != openedWhen

    init {
        orientation = VERTICAL
        val everyLabel = ui.text("Every", 16, tone.muted).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val deleteButton = ui.iconButton(R.drawable.ic_trash_2, "Delete", tone.muted, delete)
        val gap = View(context)
        date.layoutParams = weighted()
        whenField.layoutParams = weighted()
        everyLabel.layoutParams = wrap().margins(ui, start = 12, end = 8)
        every.layoutParams = LayoutParams(ui.dp(24 + ui.textRoom(48)), ui.dp(CONTROL))
        // its icon, not its touch area, lines up with the fields
        deleteButton.layoutParams = LayoutParams(ui.dp(CONTROL), ui.dp(CONTROL)).margins(ui, start = -12)
        gap.layoutParams = LayoutParams(0, 0, 1f)
        saveButton.layoutParams = LayoutParams(ui.dp(20 + ui.textRoom(64)), ui.dp(CONTROL)).margins(ui, start = 4)

        addView(ui.row(date, left), wide())
        val parts = listOf(
            title,
            ui.row(whenField, everyLabel, every),
            notes,
            wrong,
            ui.row(deleteButton, gap, ui.button("Cancel", tone, filled = false, onClick = cancel), saveButton),
        )
        for (part in parts) addView(part, wide().margins(ui, top = 8))
        for (field in listOf(title, whenField.input, every, notes)) {
            field.onText { refresh(System.currentTimeMillis()) }
        }
        title.onEnter(EditorInfo.IME_ACTION_NEXT) { whenField.input.requestFocus() }
        whenField.input.setSelectAllOnFocus(true)
        whenField.input.onEnter { submit() }
        every.onEnter { submit() }
        refresh(System.currentTimeMillis())
    }

    /** Scrolls so that all of it shows, Save too. */
    fun reveal() {
        post { requestRectangleOnScreen(Rect(0, 0, width, height)) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        reveal()
    }

    private fun parsed(now: Long): When = if (moved) whenField.parsed(now) else When.Ok(at)

    private fun problem(now: Long): String? = (parsed(now) as? When.Error)?.error
        ?: (parseEvery(every.text.toString()) as? Every.Error)?.error
        ?: fieldsProblem(title.text.toString(), notes.text.toString())

    fun refresh(now: Long) {
        val parsed = parsed(now)
        if (parsed is When.Ok) {
            date.text = formatDate(parsed.at, now, Lapinette.zone())
            left.writeTimeLeft(parsed.at, now, size)
        }
        date.visibility = if (parsed is When.Ok) View.VISIBLE else View.INVISIBLE
        left.visibility = date.visibility
        val problem = problem(now)
        wrong.say(problem)
        ui.emphasize(saveButton, tone, main = problem == null, ready = problem == null)
    }

    private fun submit() {
        val now = System.currentTimeMillis()
        refresh(now)
        val parsed = parsed(now)
        if (problem(now) != null || parsed !is When.Ok) return
        val repeat = parseEvery(every.text.toString()) as? Every.Ok
        val same = repeat?.every == reminder.repeat?.every && repeat?.interval == reminder.repeat?.interval
        save(
            Changes(
                title = title.text.toString(),
                notes = Change(notes.text.toString().trim().ifEmpty { null }),
                dueAt = if (moved) timestamp(parsed.at) else null,
                repeat = if (same) null else Change(repeat?.let { RepeatChange(it.every, it.interval) }),
            ),
        )
    }
}

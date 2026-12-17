// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.InputType
import android.view.Gravity
import android.widget.LinearLayout
import com.synaelle.lapinette.lib.Clock
import com.synaelle.lapinette.lib.When
import com.synaelle.lapinette.lib.clock
import com.synaelle.lapinette.lib.parseWhen
import com.synaelle.lapinette.lib.pickerText
import java.time.Instant
import java.time.LocalDateTime

/**
 * "When": typed text (3h, 18:00, tomorrow 9:00), or a date from Android's own calendar and clock,
 * which write it into the same field.
 */
@SuppressLint("ViewConstructor")
class WhenField(private val ui: Ui, tone: Tone, entry: Boolean = false) : LinearLayout(ui.context) {
    val input = ui.field("When", tone, entry).apply {
        // no autocorrect on "2h", which the visible password variation turns off, in the usual font
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        typeface = Type.medium
        contentDescription = "When"
        background = null
        setPadding(ui.dp(12), 0, 0, 0)
    }
    private val calendar = ui.iconButton(R.drawable.ic_calendar, "Pick a date", tone.muted) { pickDate() }
    private val resting = ui.box(if (entry) ui.palette.entry else tone.field, if (entry) ui.palette.entryEdge else null)
    private val focused = ui.box(if (entry) ui.palette.entry else tone.field, tone.focus, RADIUS, 2)

    var onFocus: () -> Unit = {}
    val text: String get() = input.text.toString()

    init {
        gravity = Gravity.CENTER_VERTICAL
        background = resting
        minimumHeight = ui.dp(CONTROL)
        addView(input, weighted())
        addView(calendar, LayoutParams(ui.dp(40), ui.dp(CONTROL)))
        input.setOnFocusChangeListener { _, has ->
            background = if (has) focused else resting
            onFocus()
        }
    }

    fun parsed(now: Long): When = parseWhen(text, now, Lapinette.zone())

    /** Opens on the time in the field, or in an hour. */
    private fun pickDate() {
        val now = System.currentTimeMillis()
        val start = Instant.ofEpochMilli((parsed(now) as? When.Ok)?.at ?: (now + 3_600_000))
            .atZone(Lapinette.zone()).toLocalDateTime()
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                input.write(pickerText(LocalDateTime.of(year, month + 1, day, hour, minute)))
                input.requestFocus()
            }, start.hour, start.minute, clock == Clock.H24).show()
        }, start.year, start.monthValue - 1, start.dayOfMonth).apply {
            datePicker.minDate = now - 60_000
        }.show()
    }
}

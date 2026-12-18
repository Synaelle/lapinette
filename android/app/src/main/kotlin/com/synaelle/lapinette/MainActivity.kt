// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.synaelle.lapinette.lib.ActionError
import com.synaelle.lapinette.lib.Change
import com.synaelle.lapinette.lib.Changes
import com.synaelle.lapinette.lib.Look
import com.synaelle.lapinette.lib.NewReminder
import com.synaelle.lapinette.lib.Pose
import com.synaelle.lapinette.lib.Reminder
import com.synaelle.lapinette.lib.RepeatChange
import com.synaelle.lapinette.lib.State
import com.synaelle.lapinette.lib.addReminder
import com.synaelle.lapinette.lib.editReminder
import com.synaelle.lapinette.lib.markDone
import com.synaelle.lapinette.lib.noteTimeUse
import com.synaelle.lapinette.lib.notifyAt
import com.synaelle.lapinette.lib.remove
import com.synaelle.lapinette.lib.restingPose
import com.synaelle.lapinette.lib.restoreReminder
import com.synaelle.lapinette.lib.snoozeTyped
import com.synaelle.lapinette.lib.syncSummary
import com.synaelle.lapinette.lib.timestamp
import com.synaelle.lapinette.lib.toJson
import java.time.LocalDate

private const val UNDO_MS = 4000L
private const val ASK_NOTIFICATIONS = 1

/**
 * The reminders, soonest first, and the fields to add one. Pocket gives the first reminder a card
 * of its own, Lookout keeps them all on one panel.
 */
class MainActivity : Activity() {
    /** Just marked done or deleted: it keeps its place in the list until Undo is over. */
    private class Gone(val reminder: Reminder, val said: String, val undo: (State, Long) -> Unit)

    private class Item(val key: String, val reminder: Reminder, val gone: Gone?) {
        val at = notifyAt(reminder) ?: 0
    }

    private lateinit var ui: Ui
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var bunny: View
    private lateinit var resting: View
    private lateinit var unsynced: Button
    private lateinit var card: FrameLayout
    private lateinit var cardScroll: ScrollView
    private lateinit var list: LinearLayout
    private lateinit var listScroll: ScrollView
    private lateinit var error: TextView
    private lateinit var notice: LinearLayout
    private lateinit var noticeText: TextView
    private lateinit var noticeButton: Button
    private lateinit var addForm: AddForm

    /** The reminder being changed. */
    private var opened: String? = null
    private var gone: Gone? = null
    private var snoozeLine: SnoozeLine? = null
    private var editForm: EditForm? = null

    /** What the views on screen were built from, to leave them alone until it changes. */
    private var built: String? = null

    /** Each writes the times again in one of the views on screen. */
    private val refreshers = mutableListOf<(Long) -> Unit>()

    private val render: () -> Unit = { render() }
    private val tick = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }
    private val forget = Runnable {
        gone = null
        render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = applyLook(Lapinette.read(this).look)
        setContentView(build())
        openFrom(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
        render()
    }

    /** Opens the reminder of a notification, unless it is first and can already be snoozed there. */
    private fun openFrom(intent: Intent?) {
        val id = intent?.data?.takeIf { it.scheme == "lapinette" && it.host == "reminder" }?.lastPathSegment ?: return
        val items = items(Lapinette.read(this))
        open(id.takeIf { items.any { item -> item.key == id } && items.first().key != id })
    }

    override fun onResume() {
        super.onResume()
        if (Lapinette.read(this).look != ui.look) {
            recreate()
            return
        }
        Lapinette.listen(render)
        tick.run()
        Lapinette.inBackground { Lapinette.catchUp(applicationContext) }
        Lapinette.sync(this)
    }

    override fun onPause() {
        super.onPause()
        Lapinette.unlisten(render)
        handler.removeCallbacks(tick)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(forget)
    }

    // Back closes the form; from Android 13 through the back dispatcher
    private val closeOnBack: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        OnBackInvokedCallback { close() }
    } else {
        null
    }

    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (opened != null) {
            close()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    private fun open(id: String?) {
        if (opened == id) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = closeOnBack as OnBackInvokedCallback
            if (opened != null) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
            if (id != null) {
                onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            }
        }
        opened = id
        editForm = null
        currentFocus?.hideKeyboard()
    }

    private fun close() {
        open(null)
        render()
    }

    private fun build(): View {
        val p = ui.palette
        val pose = restingPose(LocalDate.now())
        bunny = Bunny(ui, Pose.AWAKE)
        resting = Bunny(ui, pose)
        unsynced = ui.button("", filled = false) { Lapinette.sync(this) }.apply {
            setTextColor(p.plain.error)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_cloud_off, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(p.plain.error)
            compoundDrawablePadding = ui.dp(6)
        }
        val gear = ui.iconButton(R.drawable.ic_settings, "Settings") {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        val gap = View(this)
        val header = ui.row(bunny, gap, unsynced, gear)
        bunny.layoutParams = wrap().margins(ui, start = 32).apply { gravity = Gravity.BOTTOM }
        gap.layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
        gear.layoutParams = LinearLayout.LayoutParams(ui.dp(CONTROL), ui.dp(CONTROL)).margins(ui, end = 18)

        fun scroller(content: View) = ScrollView(this).apply {
            addView(content)
            clipToOutline = true
            isVerticalScrollBarEnabled = false
            // the keyboard leaves less room: Save stays in sight with the fields
            addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top == oldBottom - oldTop) return@addOnLayoutChangeListener
                editForm?.reveal()
                post(render)
            }
        }
        card = FrameLayout(this)
        cardScroll = scroller(card)
        list = ui.column()
        listScroll = scroller(list)
        if (ui.look == Look.LOOKOUT) listScroll.background = ui.box(p.card, null, CARD_RADIUS)
        val body = ui.column(cardScroll, listScroll)

        error = ui.text("", 14, p.plain.error).apply {
            setPadding(ui.dp(32), ui.dp(8), ui.dp(32), ui.dp(8))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE
            visibility = View.GONE
        }
        noticeText = ui.text("", 14, p.plain.error)
        noticeButton = ui.button("") {}
        noticeText.layoutParams = weighted()
        notice = ui.row(noticeText, noticeButton).apply { setPadding(ui.dp(16), 0, 0, 0) }
        addForm = AddForm(ui, render) { answer, typed -> add(answer, typed) }

        return ui.column(header, body, error, notice, resting, addForm).apply {
            header.layoutParams = wide(ui.dp(60))
            body.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                .margins(ui, start = 16, end = 16, bottom = 8)
            notice.layoutParams = wide().margins(ui, start = 16, end = 16, bottom = 8)
            // leaning in from the screen's own edge, or standing on the fields
            resting.layoutParams =
                if (pose == Pose.ASIDE) wrap().margins(ui, bottom = 24) else wrap().margins(ui, start = 32)
            addForm.layoutParams = wide().margins(ui, start = 16, end = 16, bottom = 4)
            padForBars()
        }
    }

    private fun items(state: State): List<Item> {
        val waiting = state.reminders.values.filter { notifyAt(it) != null }.map { Item(it.id, it, null) }
        val left = gone?.let { Item("gone-${it.reminder.id}", it.reminder, it) }
        return (waiting + listOfNotNull(left)).sortedBy { it.at }
    }

    private fun render() {
        val now = System.currentTimeMillis()
        val state = Lapinette.read(this)
        val items = items(state)
        if (opened != null && items.none { it.key == opened }) open(null)
        addForm.showTimes(state.times, now)
        addForm.refresh(now)

        val shown = items.joinToString("\n") { "${it.key} ${it.at <= now} ${it.reminder.toJson()}" }
        val wanted = "$shown\n$opened ${addForm.answer != null}"
        if (wanted != built) {
            built = wanted
            rebuild(items, now)
        }
        refreshers.forEach { it(now) }
        // a form takes the room while a reminder is changed, or snoozed on a short screen
        addForm.showIf(addForm.answer != null || (opened == null && !snoozingInLittleRoom()))

        val code = syncSummary(state, now).first.code
        unsynced.showIf(state.server != null && code != null)
        unsynced.text = "Not synced ($code)"
        renderNotice(items.isNotEmpty())
    }

    private fun snoozingInLittleRoom(): Boolean {
        if (resources.configuration.screenHeightDp >= 640 || snoozeLine?.typing != true) return false
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
    }

    /** What keeps Android from notifying on time, with the button to its setting. */
    private fun renderNotice(waiting: Boolean) {
        val off = waiting && !Notifier.allowed(this)
        val late = waiting && !off && !Alarms.exact(this)
        notice.showIf(off || late)
        if (!off && !late) return
        noticeText.text = if (off) "Notifications are off" else "Reminders can come some minutes late"
        noticeButton.text = if (off) "Turn on" else "Allow"
        noticeButton.setOnClickListener {
            startActivity(
                if (off) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                } else {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                },
            )
        }
    }

    /** Builds the card and the list again, keeping the fields typed in and their focus. */
    private fun rebuild(items: List<Item>, now: Long) {
        val typing = currentFocus
        (snoozeLine?.parent as? ViewGroup)?.removeView(snoozeLine)
        (editForm?.parent as? ViewGroup)?.removeView(editForm)
        if (items.firstOrNull()?.key != snoozeLine?.id) snoozeLine = null
        card.removeAllViews()
        list.removeAllViews()
        refreshers.clear()

        val empty = items.isEmpty() && addForm.answer == null
        bunny.showIf(!empty)
        resting.showIf(empty)
        if (ui.look == Look.POCKET) pocket(items, now) else lookout(items, now)
        if (typing != null && typing.isAttachedToWindow) typing.requestFocus()
    }

    private fun pocket(items: List<Item>, now: Long) {
        val editing = items.find { it.key == opened }
        val first = if (addForm.answer != null || editing != null) null else items.firstOrNull()
        val due = first != null && first.gone == null && first.at <= now
        val content = when {
            addForm.answer != null -> answerCard()
            editing != null -> padded(edit(editing.reminder, big = true))
            first == null -> null
            due -> dueCard(first.reminder, first.at)
            else -> row(first, big = true).apply { minimumHeight = ui.dp(76) }
        }
        content?.let(card::addView)
        cardScroll.showIf(content != null)
        cardScroll.background = ui.box(if (due) ui.palette.accent else ui.palette.card, null, CARD_RADIUS)
        for (item in items) {
            if (item === first || (item === editing && addForm.answer == null)) continue
            list.addView(row(item), wide())
        }
    }

    private fun lookout(items: List<Item>, now: Long) {
        cardScroll.showIf(false)
        listScroll.showIf(items.isNotEmpty())
        for ((index, item) in items.withIndex()) {
            if (index > 0) {
                val rule = View(this).apply { setBackgroundColor(ui.palette.rule) }
                list.addView(rule, wide(ui.dp(1)).margins(ui, start = 16, end = 16))
            }
            if (item.key == opened) {
                list.addView(padded(edit(item.reminder, big = false)), wide())
                continue
            }
            val snoozable = index == 0 && item.gone == null && item.at <= now
            list.addView(row(item, snoozable = snoozable), wide())
            if (snoozable) {
                val line = snoozeLine(item.reminder, ui.palette.plain, done = null)
                list.addView(line, wide().margins(ui, start = 52, end = 16, bottom = 14))
            }
        }
    }

    private fun padded(view: View): View = FrameLayout(this).apply {
        setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12))
        addView(view)
    }

    /** What is being typed, as it will be. */
    private fun answerCard(): View {
        val accent = ui.palette.accent
        val headline = Headline(ui, "", ui.palette.plain, BIG_TIME, dateColor = accent) { accent }
        refreshers += { now -> addForm.answer?.let { headline.show(it.at, now, title = it.title) } }
        return padded(headline)
    }

    private fun dueCard(reminder: Reminder, at: Long): View {
        val tone = ui.palette.due
        val headline = Headline(ui, reminder.title, tone, BIG_TIME) { tone.text }.apply {
            setOnClickListener {
                open(reminder.id)
                render()
            }
            isFocusable = true
        }
        val line = snoozeLine(reminder, tone) { done(reminder) }
        refreshers += { now -> headline.show(line.until ?: at, now) }
        line.layoutParams = wide().margins(ui, top = 12)
        return padded(ui.column(headline, line))
    }

    private fun snoozeLine(reminder: Reminder, tone: Tone, done: (() -> Unit)?): SnoozeLine {
        val line = snoozeLine
            ?: SnoozeLine(ui, tone, reminder.id, render, { typed -> snooze(reminder, typed) }, done)
        snoozeLine = line
        refreshers.add(0) { now -> line.refresh(now) }
        return line
    }

    private fun edit(reminder: Reminder, big: Boolean): EditForm {
        val form = editForm ?: EditForm(
            ui,
            reminder,
            big,
            save = { changes ->
                if (act { state, now -> editReminder(state, reminder.id, changes, now) }) close()
            },
            delete = { delete(reminder) },
            cancel = { close() },
        )
        editForm = form
        refreshers += { now -> form.refresh(now) }
        return form
    }

    private fun row(item: Item, big: Boolean = false, snoozable: Boolean = false): View {
        item.gone?.let { gone -> return GoneRow(ui, gone.reminder.title, gone.said, { undo() }, { handler.removeCallbacks(forget); forget.run() }) }
        val row = ReminderRow(
            ui,
            item.reminder,
            big,
            done = { done(item.reminder) },
            open = {
                open(item.key)
                render()
            },
        )
        refreshers += { now -> row.show(now, if (snoozable) snoozeLine?.until else null) }
        return row
    }

    /** Runs a change, and shows why when it cannot be made. */
    private fun act(change: (State, Long) -> Unit): Boolean {
        val problem = try {
            Lapinette.change(this) { change(it, System.currentTimeMillis()) }
            null
        } catch (failure: ActionError) {
            failure.message
        }
        error.say(problem)
        return problem == null
    }

    private fun add(answer: Answer, typed: String): Boolean {
        val added = act { state, now ->
            addReminder(state, NewReminder(answer.title, null, timestamp(answer.at), Lapinette.zone().id, null), now)
            noteTimeUse(state, typed, now)
        }
        if (added) askForNotifications()
        return added
    }

    private fun snooze(reminder: Reminder, typed: String) {
        if (act { state, now -> snoozeTyped(state, listOf(reminder.id), typed, now, Lapinette.zone()) }) {
            currentFocus?.hideKeyboard()
        }
    }

    private fun leave(left: Gone) {
        currentFocus?.hideKeyboard()
        handler.removeCallbacks(forget)
        gone = left
        handler.postDelayed(forget, UNDO_MS)
        render()
    }

    private fun done(reminder: Reminder) {
        if (!act { state, now -> markDone(state, reminder.id, now) }) return
        val before = Changes(
            dueAt = reminder.dueAt,
            snoozedUntil = Change(reminder.snoozedUntil),
            doneAt = Change(reminder.doneAt),
            repeat = Change(reminder.repeat?.let { RepeatChange(it.every, it.interval, it.start) }),
        )
        val said = if (reminder.repeat != null) "Done, until next time" else "Done"
        leave(Gone(reminder, said) { state, now -> editReminder(state, reminder.id, before, now) })
    }

    private fun delete(reminder: Reminder) {
        if (!act { state, now -> remove(state, reminder.id, now) }) return
        open(null)
        leave(Gone(reminder, "Deleted") { state, now -> restoreReminder(state, reminder, now) })
    }

    private fun undo() {
        val left = gone ?: return
        handler.removeCallbacks(forget)
        gone = null
        act(left.undo)
        render()
    }

    /** Asked once there is something to notify about, from Android 13 on. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), ASK_NOTIFICATIONS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == ASK_NOTIFICATIONS) render()
    }
}

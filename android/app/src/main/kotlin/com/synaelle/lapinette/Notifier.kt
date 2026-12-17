// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.synaelle.lapinette.lib.Reminder
import com.synaelle.lapinette.lib.State
import com.synaelle.lapinette.lib.SUMMARY_ABOVE
import com.synaelle.lapinette.lib.formatDate
import com.synaelle.lapinette.lib.notificationText
import com.synaelle.lapinette.lib.notifyAt
import com.synaelle.lapinette.lib.rankTimes
import com.synaelle.lapinette.lib.snoozeDefaults
import com.synaelle.lapinette.lib.stillDue
import com.synaelle.lapinette.lib.summaryText
import com.synaelle.lapinette.lib.summaryTitle

/** The notifications: one per reminder, or one summary when many come due at once. */
object Notifier {
    private const val CHANNEL = "reminders"
    const val SUMMARY = "summary"
    // every notification is told apart by its tag, the reminder's id
    private const val ID = 1
    private const val SAID_MS = 4000L

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Reminders when they are due"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Whether notifications can show at all: allowed for the app and for the channel. */
    fun allowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        return manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun broadcast(context: Context, action: String, tag: String, ids: List<String>, typed: Boolean = false): PendingIntent {
        val intent = Intent(context, ActionReceiver::class.java)
            .setAction(action)
            // the data keeps each notification's intents apart
            .setData(Uri.parse("lapinette://notification/$tag"))
            .putExtra(ActionReceiver.IDS, ids.toTypedArray())
            .putExtra(ActionReceiver.TAG, tag)
        // Android writes what was typed into the intent, which it can only do to a mutable one
        val change = when {
            !typed -> PendingIntent.FLAG_IMMUTABLE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> PendingIntent.FLAG_MUTABLE
            else -> 0
        }
        return PendingIntent.getBroadcast(context, 0, intent, change or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun done(context: Context, tag: String, ids: List<String>): Notification.Action =
        Notification.Action.Builder(null, "Done", broadcast(context, ActionReceiver.DONE, tag, ids)).build()

    /** Snooze opens a field to type a time in, with the times used most to pick from. */
    private fun snooze(context: Context, state: State, tag: String, ids: List<String>, now: Long): Notification.Action {
        val times = rankTimes(state.times, snoozeDefaults, now, Lapinette.zone())
        val field = RemoteInput.Builder(ActionReceiver.WHEN)
            .setLabel("When, like 3h")
            .setChoices(times.toTypedArray())
            .build()
        return Notification.Action.Builder(null, "Snooze", broadcast(context, ActionReceiver.SNOOZE, tag, ids, typed = true))
            .addRemoteInput(field)
            // the field is read by rules of its own, so no replies made up from the text
            .setAllowGeneratedReplies(false)
            .build()
    }

    private fun open(context: Context, reminderId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("lapinette://reminder/${reminderId ?: ""}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun builder(context: Context): Notification.Builder = Notification.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(Palette.of(Lapinette.read(context).look).accent)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setAutoCancel(true)

    private fun text(builder: Notification.Builder, text: String) =
        builder.setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))

    private fun summary(context: Context, state: State, due: List<Reminder>, now: Long): Notification.Builder {
        val ids = due.map { it.id }
        return text(builder(context), summaryText(due))
            .setContentTitle(summaryTitle(due, now))
            .setContentIntent(open(context, null))
            // the one action snoozes every reminder in the summary
            .addAction(snooze(context, state, SUMMARY, ids, now))
    }

    private fun single(context: Context, state: State, reminder: Reminder, now: Long): Notification.Builder {
        val ids = listOf(reminder.id)
        return text(builder(context), notificationText(reminder, now, Lapinette.zone()))
            .setContentTitle(reminder.title)
            .setWhen(notifyAt(reminder) ?: now)
            .setShowWhen(true)
            .setContentIntent(open(context, reminder.id))
            .addAction(done(context, reminder.id, ids))
            .addAction(snooze(context, state, reminder.id, ids, now))
    }

    private fun post(context: Context, tag: String, builder: Notification.Builder) {
        ensureChannel(context)
        context.getSystemService(NotificationManager::class.java).notify(tag, ID, builder.build())
    }

    fun show(context: Context, state: State, due: List<Reminder>, now: Long) {
        if (due.size > SUMMARY_ABOVE) return post(context, SUMMARY, summary(context, state, due, now))
        for (reminder in due) post(context, reminder.id, single(context, state, reminder, now))
    }

    /** Says until when it was snoozed, then leaves on its own. */
    fun snoozed(context: Context, tag: String, at: Long, now: Long) {
        val said = text(builder(context), formatDate(at, now, Lapinette.zone()))
            .setContentTitle("Snoozed")
            .setContentIntent(open(context, null))
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(SAID_MS)
        post(context, tag, said)
    }

    /** What was typed is not a time: the same notification again, saying why. */
    fun askAgain(context: Context, tag: String, ids: List<String>, why: String, now: Long) {
        val state = Lapinette.read(context)
        val due = ids.mapNotNull { state.reminders[it] }.filter { notifyAt(it) != null }
        if (due.isEmpty()) return cancel(context, tag)
        val again = if (tag == SUMMARY) summary(context, state, due, now) else single(context, state, due.first(), now)
        post(context, tag, text(again, why).setOnlyAlertOnce(true))
    }

    fun cancel(context: Context, tag: String) {
        context.getSystemService(NotificationManager::class.java).cancel(tag, ID)
    }

    /** Takes down notifications of reminders that were done, snoozed or deleted since. */
    fun clearStale(context: Context, state: State, now: Long) {
        val manager = context.getSystemService(NotificationManager::class.java)
        for (shown in manager.activeNotifications) {
            val tag = shown.tag ?: continue
            // what says "Snoozed" leaves on its own
            if (shown.notification.timeoutAfter > 0) continue
            // the summary stays while any of its reminders is still due
            val stale = if (tag == SUMMARY) state.summary.none { stillDue(state, it, now) } else !stillDue(state, tag, now)
            if (stale) manager.cancel(tag, shown.id)
        }
    }
}

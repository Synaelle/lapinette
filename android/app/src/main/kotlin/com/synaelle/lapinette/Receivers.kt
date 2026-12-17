// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.synaelle.lapinette.lib.When
import com.synaelle.lapinette.lib.markDone
import com.synaelle.lapinette.lib.notifyAt
import com.synaelle.lapinette.lib.snoozeTyped

/** Runs the work off the main thread, keeping the phone awake until it is done. */
private fun BroadcastReceiver.work(context: Context, work: (Context) -> Unit) {
    val pending = goAsync()
    val app = context.applicationContext
    Lapinette.inBackground {
        try {
            work(app)
        } finally {
            pending.finish()
        }
    }
}

/** The alarm for the next reminder. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { Lapinette.catchUp(it) }
}

/**
 * The phone started, the app was updated, or the clock or time zone changed: alarms are gone or
 * wrong, and whatever came due meanwhile notifies you now.
 */
class SystemReceiver : BroadcastReceiver() {
    private val actions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in actions) catchUp(context)
    }

    private fun catchUp(context: Context) = work(context) { app ->
        Lapinette.catchUp(app)
        SyncJob.schedule(app)
        Lapinette.syncNow(app)
    }
}

/** Done on a notification, and Snooze with the time typed or picked in it. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val DONE = "com.synaelle.lapinette.DONE"
        const val SNOOZE = "com.synaelle.lapinette.SNOOZE"
        const val IDS = "ids"
        const val TAG = "tag"
        const val WHEN = "when"
    }

    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        val ids = intent.getStringArrayExtra(IDS)?.toList().orEmpty()
        val tag = intent.getStringExtra(TAG) ?: return@work
        val now = System.currentTimeMillis()
        when (intent.action) {
            DONE -> {
                Notifier.cancel(app, tag)
                Lapinette.change(app, syncAfter = false) { state ->
                    // some may have been done or deleted since, here or on another device
                    ids.filter { id -> state.reminders[id]?.let(::notifyAt) != null }.forEach { markDone(state, it, now) }
                }
            }
            SNOOZE -> {
                val typed = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(WHEN)?.toString().orEmpty()
                val parsed = Lapinette.change(app, syncAfter = false) { state ->
                    snoozeTyped(state, ids, typed, now, Lapinette.zone())
                }
                // Android shows the reply as being sent until the notification is posted again
                when (parsed) {
                    is When.Ok -> Notifier.snoozed(app, tag, parsed.at, now)
                    is When.Error -> Notifier.askAgain(app, tag, ids, parsed.error, now)
                }
            }
        }
        Lapinette.syncNow(app)
    }
}

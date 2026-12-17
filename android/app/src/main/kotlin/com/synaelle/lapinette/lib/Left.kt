// SPDX-License-Identifier: GPL-3.0-or-later

// How long until a reminder, written the short way people type it: "23m", "3h", "7d".

package com.synaelle.lapinette.lib

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val MINUTE = 60_000L
private const val HOUR = 3_600_000L
private const val DAY = 86_400_000L

/** Something due this recently still reads "now", not "2m ago". */
private const val NOW_FOR_MS = 10 * MINUTE

/**
 * The time left in its largest unit, rounded down. From a day on it counts days on the calendar,
 * so next Thursday is 7d whatever the hour. What has gone by reads "now", then "25m ago".
 */
fun timeLeft(at: Long, now: Long, zone: ZoneId): String {
    // counted between the minutes a clock shows, so 3h reads 3h right after it was typed
    val exact = abs(at - now)
    val left = if (exact < MINUTE) exact else maxOf(MINUTE, abs(at / MINUTE - now / MINUTE) * MINUTE)
    fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val size = when {
        left < MINUTE -> "${left / 1000}s"
        left < HOUR -> "${left / MINUTE}m"
        left < DAY -> "${left / HOUR}h"
        else -> "${abs(ChronoUnit.DAYS.between(day(now), day(at)))}d"
    }
    if (at > now) return size
    return if (left < NOW_FOR_MS) "now" else "$size ago"
}

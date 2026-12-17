// SPDX-License-Identifier: GPL-3.0-or-later

// Dates and times as the app writes them, in English like the rest of it, 24-hour unless 12-hour
// is chosen in the settings.

package com.synaelle.lapinette.lib

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class Clock(val stored: String) {
    H24("24h"),
    H12("12h");

    companion object {
        fun of(stored: String?): Clock = if (stored == H12.stored) H12 else H24
    }
}

/** The chosen clock, applied when the settings load and when it is changed. */
@Volatile
var clock: Clock = Clock.H24

private fun pattern(text: String): DateTimeFormatter = DateTimeFormatter.ofPattern(text, Locale.ENGLISH)

private val shortDay = pattern("EEE d MMM")
private val shortDayYear = pattern("EEE d MMM yyyy")
private val longDay = pattern("EEEE d MMMM")
private val longDayYear = pattern("EEEE d MMMM yyyy")
private val time24 = pattern("HH:mm")
private val time12 = pattern("h:mm a")

private fun zoned(ms: Long, zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(zone)

private fun localDate(ms: Long, zone: ZoneId): LocalDate = zoned(ms, zone).toLocalDate()

/** "Today", "Tomorrow", "Yesterday" or a short date like "Wed 18 Nov". */
fun formatDay(ms: Long, now: Long, zone: ZoneId): String {
    val day = localDate(ms, zone)
    val today = localDate(now, zone)
    return when (ChronoUnit.DAYS.between(today, day)) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        else -> (if (day.year == today.year) shortDay else shortDayYear).format(day)
    }
}

/** "18:00" or "6:00 PM". */
fun formatTime(ms: Long, zone: ZoneId): String =
    (if (clock == Clock.H24) time24 else time12).format(zoned(ms, zone))

/** "Today, 14:00" or "Monday 21 December, 10:00", the full date under a reminder. */
fun formatDate(ms: Long, now: Long, zone: ZoneId): String {
    val at = zoned(ms, zone)
    val near = formatDay(ms, now, zone)
    val day = when {
        near == "Today" || near == "Tomorrow" || near == "Yesterday" -> near
        at.year == zoned(now, zone).year -> longDay.format(at)
        else -> longDayYear.format(at)
    }
    return "$day, ${formatTime(ms, zone)}"
}

/** "at 14:00" today, "yesterday at 14:00" or "Tue 10 Nov at 14:00" otherwise, for sentences. */
fun formatAt(ms: Long, now: Long, zone: ZoneId): String {
    val day = formatDay(ms, now, zone)
    if (day == "Today") return "at ${formatTime(ms, zone)}"
    val lower = if (day == "Tomorrow" || day == "Yesterday") day.lowercase() else day
    return "$lower at ${formatTime(ms, zone)}"
}

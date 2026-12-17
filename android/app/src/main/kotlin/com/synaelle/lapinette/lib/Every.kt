// SPDX-License-Identifier: GPL-3.0-or-later

// What people type for "every": "3d", "2 weeks", "month". Here m is months, as nothing repeats
// more than once a day.

package com.synaelle.lapinette.lib

sealed interface Every {
    data class Ok(val every: RepeatUnit, val interval: Int) : Every
    data class Error(val error: String) : Every
}

private val EVERY = Regex("""^(?:every\s*)?(\d+)?\s*(d|days?|w|wks?|weeks?|m|mo|months?|y|yrs?|years?)$""")

/** What was typed as a repeat, null when it is empty, or why it cannot be one. */
fun parseEvery(text: String): Every? {
    val input = text.trim().lowercase()
    if (input.isEmpty()) return null
    val found = EVERY.find(input) ?: return Every.Error("Repeat every 3d, 1w, 2mo or 1y")
    val every = when (found.groupValues[2].first()) {
        'd' -> RepeatUnit.DAY
        'w' -> RepeatUnit.WEEK
        'm' -> RepeatUnit.MONTH
        else -> RepeatUnit.YEAR
    }
    val interval = if (found.groupValues[1].isEmpty()) 1 else found.groupValues[1].toIntOrNull() ?: 0
    if (interval !in 1..INTERVAL_MAX) return Every.Error("Repeat every 1 to $INTERVAL_MAX")
    return Every.Ok(every, interval)
}

/** A repeat the way it is typed, "3d" or "2mo". */
fun everyText(every: RepeatUnit, interval: Int): String = interval.toString() + when (every) {
    RepeatUnit.DAY -> "d"
    RepeatUnit.WEEK -> "w"
    RepeatUnit.MONTH -> "mo"
    RepeatUnit.YEAR -> "y"
}

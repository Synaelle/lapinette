// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette.lib

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val zone = PARIS

private fun local(text: String): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

// some seconds into the minute, as it nearly always is
private val now = local("2026-12-17T14:32:20")

private fun assertShown(vararg cases: Pair<String, String>, show: (Long) -> String) {
    assertEquals(cases.map { "${it.first} is ${it.second}" }, cases.map { "${it.first} is ${show(local(it.first))}" })
}

class ShownTest {
    @After
    fun resetClock() {
        clock = Clock.H24
    }

    @Test
    fun `the time left`() = assertShown(
        "2026-12-17T14:33" to "40s",
        "2026-12-17T14:55" to "23m",
        "2026-12-17T18:00" to "3h",
        "2026-12-17T17:32" to "3h",
        "2026-12-18T09:00" to "18h",
        "2026-12-21T10:00" to "4d",
        "2026-12-24T11:00" to "7d",
        "2026-12-17T14:30" to "now",
        "2026-12-17T14:07" to "25m ago",
        "2026-12-15T14:00" to "2d ago",
    ) { timeLeft(it, now, zone) }

    @Test
    fun `the full date`() = assertShown(
        "2026-12-17T18:00" to "Today, 18:00",
        "2026-12-18T09:00" to "Tomorrow, 09:00",
        "2026-12-21T10:00" to "Monday 21 December, 10:00",
        "2027-01-04T08:30" to "Monday 4 January 2027, 08:30",
    ) { formatDate(it, now, zone) }

    @Test
    fun `the full date follows the chosen clock, kept in storage`() {
        val storage = MemoryStorage()
        Store(storage).update { it.clock = Clock.H12 }
        clock = Store(storage).read().clock
        assertEquals("Today, 6:30 PM", formatDate(local("2026-12-17T18:30"), now, zone))
    }

    @Test
    fun `a time as typed, which reads back as the same time`() {
        assertShown(
            "2026-12-17T18:00" to "18:00",
            "2026-12-18T09:00" to "tomorrow 09:00",
            "2026-12-21T10:00" to "monday 10:00",
            "2026-12-24T11:00" to "2026-12-24 11:00",
            "2026-12-17T14:30" to "2026-12-17 14:30",
        ) { typedText(it, now, zone) }
        for (text in listOf("2026-12-17T18:00", "2026-12-18T09:00", "2026-12-21T10:00", "2026-12-24T11:00")) {
            assertEquals(When.Ok(local(text)), parseWhen(typedText(local(text), now, zone), now, zone))
        }
    }

    @Test
    fun `reads every`() {
        val cases = listOf("3d" to "3d", "every 2 weeks" to "2w", "month" to "1mo", "2m" to "2mo", "1 year" to "1y")
        for ((text, written) in cases) {
            val every = parseEvery(text) as Every.Ok
            assertEquals(written, everyText(every.every, every.interval))
        }
    }

    @Test
    fun `every is nothing when empty, and says what it takes when it cannot be read`() {
        assertNull(parseEvery("  "))
        assertEquals(Every.Error("Repeat every 3d, 1w, 2mo or 1y"), parseEvery("3h"))
        assertEquals(Every.Error("Repeat every 1 to 1000"), parseEvery("0d"))
    }

    @Test
    fun `the resting bunny stays the same all day and takes every pose over a month`() {
        val day = LocalDate.of(2026, 12, 17)
        assertEquals(restingPose(day), restingPose(day))
        assertEquals(
            setOf(Pose.ASLEEP, Pose.HIDING, Pose.ASIDE),
            (0L until 30).map { restingPose(day.plusDays(it)) }.toSet(),
        )
    }

    @Test
    fun `the look is kept, and is Pocket until chosen`() {
        val storage = MemoryStorage()
        assertEquals(Look.POCKET, Store(storage).read().look)
        Store(storage).update { it.look = Look.LOOKOUT }
        assertEquals(Look.LOOKOUT, Store(storage).read().look)
    }
}

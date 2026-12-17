// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette.lib

import java.time.LocalDate
import kotlin.random.Random

/** What the bunny does. The last three are for when there is nothing to remember. */
enum class Pose { AWAKE, ASLEEP, HIDING, ASIDE }

/**
 * The resting pose of a day, at random but the same all day. The phone closes and starts an app as
 * it likes, so there is no moment like a browser starting to pick it at.
 */
fun restingPose(day: LocalDate): Pose =
    listOf(Pose.ASLEEP, Pose.HIDING, Pose.ASIDE).random(Random(day.toEpochDay()))

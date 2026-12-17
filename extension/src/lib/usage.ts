// SPDX-License-Identifier: GPL-3.0-or-later

// The times this person uses, so the ones under the fields are theirs first.

import type { State } from './store'
import { normalizeWhen } from './when'

/** One reusable time (see normalizeWhen), how often it was chosen and when last. */
export interface TimeUse {
  when: string
  count: number
  last: number
}

export const KEEP_TIMES = 50
export const SHOWN_TIMES = 4

export const addDefaults = ['10m', '1h', '18:00', 'tomorrow 9:00', 'monday 9:00']
export const snoozeDefaults = ['10m', '1h', '1d', 'tomorrow 9:00', '1w']

/** Counts a time chosen for a new reminder or a snooze. A one-off date counts for nothing. */
export function noteTimeUse(state: State, text: string | undefined, now: number): void {
  const when = text === undefined ? null : normalizeWhen(text)
  if (when === null) return
  const used = state.times.find((entry) => entry.when === when)
  if (used) {
    used.count += 1
    used.last = now
  } else {
    state.times.push({ when, count: 1, last: now })
  }
  if (state.times.length > KEEP_TIMES) state.times = byUse(state.times).slice(0, KEEP_TIMES)
}

function byUse(times: TimeUse[]): TimeUse[] {
  return [...times].sort((a, b) => b.count - a.count || b.last - a.last)
}

const TIME_OF_DAY =
  /^(?:(tomorrow|monday|tuesday|wednesday|thursday|friday|saturday|sunday) )?(\d{1,2}):(\d{2})$/

/** A time of day ("18:00") that has already gone by today, so it is not worth offering. */
function passed(when: string, now: number, timeZone: string): boolean {
  const found = TIME_OF_DAY.exec(when)
  if (!found || found[1] !== undefined) return false
  const today = Temporal.Instant.fromEpochMilliseconds(now).toZonedDateTimeISO(timeZone)
  const at = today.with({
    hour: Number(found[2]),
    minute: Number(found[3]),
    second: 0,
    millisecond: 0,
  })
  return at.epochMilliseconds <= now
}

/** The most used times first, ties to the most recent, then the defaults in their order. */
export function rankTimes(
  times: TimeUse[],
  defaults: string[],
  now: number,
  timeZone: string,
): string[] {
  const shown: string[] = []
  for (const when of [...byUse(times).map((entry) => entry.when), ...defaults]) {
    if (shown.length === SHOWN_TIMES) break
    if (!shown.includes(when) && !passed(when, now, timeZone)) shown.push(when)
  }
  return shown
}

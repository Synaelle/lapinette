// SPDX-License-Identifier: GPL-3.0-or-later

// How long until a reminder, written the short way people type it: "23m", "3h", "7d".

const MINUTE = 60_000
const HOUR = 3_600_000
const DAY = 86_400_000
/** Something due this recently still reads "now", not "2m ago". */
const NOW_FOR_MS = 10 * MINUTE

const calendarDay = (ms: number, timeZone: string) =>
  Temporal.Instant.fromEpochMilliseconds(ms).toZonedDateTimeISO(timeZone).toPlainDate()

/**
 * The time left in its largest unit, rounded down. From a day on it counts days on the calendar,
 * so next Thursday is 7d whatever the hour. What has gone by reads "now", then "25m ago".
 */
export function timeLeft(at: number, now: number, timeZone: string): string {
  // counted between the minutes a clock shows, so 3h reads 3h right after it was typed
  const minute = (ms: number) => Math.floor(ms / MINUTE) * MINUTE
  const exact = Math.abs(at - now)
  const left = exact < MINUTE ? exact : Math.max(MINUTE, Math.abs(minute(at) - minute(now)))
  const size =
    left < MINUTE
      ? `${Math.floor(left / 1000)}s`
      : left < HOUR
        ? `${Math.floor(left / MINUTE)}m`
        : left < DAY
          ? `${Math.floor(left / HOUR)}h`
          : `${Math.abs(calendarDay(now, timeZone).until(calendarDay(at, timeZone)).days)}d`
  if (at > now) return size
  return left < NOW_FOR_MS ? 'now' : `${size} ago`
}

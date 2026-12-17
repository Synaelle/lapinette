// SPDX-License-Identifier: GPL-3.0-or-later

// What people type for "every": "3d", "2 weeks", "month". Here m is months, as nothing repeats
// more than once a day.

import { INTERVAL_MAX, type RepeatUnit } from './reminder'

export interface Every {
  every: RepeatUnit
  interval: number
}

const EVERY = /^(?:every\s*)?(\d+)?\s*(d|days?|w|wks?|weeks?|m|mo|months?|y|yrs?|years?)$/
const units: Record<string, RepeatUnit> = { d: 'day', w: 'week', m: 'month', y: 'year' }
const short: Record<RepeatUnit, string> = { day: 'd', week: 'w', month: 'mo', year: 'y' }

/** What was typed as a repeat, null when it is empty, or why it cannot be one. */
export function parseEvery(text: string): Every | { error: string } | null {
  const input = text.trim().toLowerCase()
  if (!input) return null
  const found = EVERY.exec(input)
  const every = units[found?.[2]?.charAt(0) ?? '']
  if (!found || every === undefined) return { error: 'Repeat every 3d, 1w, 2mo or 1y' }
  const interval = Number(found[1] ?? 1)
  if (interval < 1 || interval > INTERVAL_MAX) return { error: `Repeat every 1 to ${INTERVAL_MAX}` }
  return { every, interval }
}

/** A repeat the way it is typed, "3d" or "2mo". */
export function everyText({ every, interval }: Every): string {
  return `${interval}${short[every]}`
}

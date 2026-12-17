// SPDX-License-Identifier: GPL-3.0-or-later

import { beforeEach, describe, expect, it } from 'vitest'
import { everyText, parseEvery } from '../src/lib/every'
import { chooseClock, formatDate, loadClock, setClock } from '../src/lib/format'
import { timeLeft } from '../src/lib/left'
import { restingPose } from '../src/lib/pose'
import { parseWhen, typedText } from '../src/lib/when'
import { installFakeChrome } from './fakeChrome'

const zone = Intl.DateTimeFormat().resolvedOptions().timeZone
const local = (text: string) =>
  Temporal.PlainDateTime.from(text).toZonedDateTime(zone).epochMilliseconds
// some seconds into the minute, as it nearly always is
const now = local('2026-12-17T14:32:20')

beforeEach(() => {
  installFakeChrome()
  setClock('24h')
})

describe('the time left', () => {
  it.each([
    ['2026-12-17T14:33', '40s'],
    ['2026-12-17T14:55', '23m'],
    ['2026-12-17T18:00', '3h'],
    ['2026-12-17T17:32', '3h'],
    ['2026-12-18T09:00', '18h'],
    ['2026-12-21T10:00', '4d'],
    ['2026-12-24T11:00', '7d'],
    ['2026-12-17T14:30', 'now'],
    ['2026-12-17T14:07', '25m ago'],
    ['2026-12-15T14:00', '2d ago'],
  ])('%s is %s', (at, said) => expect(timeLeft(local(at), now, zone)).toBe(said))
})

describe('the full date', () => {
  it.each([
    ['2026-12-17T18:00', 'Today, 18:00'],
    ['2026-12-18T09:00', 'Tomorrow, 09:00'],
    ['2026-12-21T10:00', 'Monday 21 December, 10:00'],
    ['2027-01-04T08:30', 'Monday 4 January 2027, 08:30'],
  ])('%s is %s', (at, said) => expect(formatDate(local(at), now)).toBe(said))

  it('follows the chosen clock, kept in storage', async () => {
    await chooseClock('12h')
    expect(formatDate(local('2026-12-17T18:30'), now)).toMatch(/^Today, 6:30\s?pm$/i)
    expect(await loadClock()).toBe('12h')
  })
})

describe('a time as typed', () => {
  it.each([
    ['2026-12-17T18:00', '18:00'],
    ['2026-12-18T09:00', 'tomorrow 09:00'],
    ['2026-12-21T10:00', 'monday 10:00'],
    ['2026-12-24T11:00', '2026-12-24 11:00'],
    ['2026-12-17T14:30', '2026-12-17 14:30'],
  ])('%s is %s, and reads back as the same time', (at, text) => {
    expect(typedText(local(at), now, zone)).toBe(text)
    const read = parseWhen(text, now, zone)
    if (local(at) > now) expect(read.ok && read.at).toBe(local(at))
  })
})

describe('every', () => {
  it.each([
    ['3d', '3d'],
    ['every 2 weeks', '2w'],
    ['month', '1mo'],
    ['2m', '2mo'],
    ['1 year', '1y'],
  ])('reads %j as %s', (text, written) => {
    const every = parseEvery(text)
    if (every === null || 'error' in every) throw new Error(`${text} was not read`)
    expect(everyText(every)).toBe(written)
  })

  it('is nothing when empty, and says what it takes when it cannot be read', () => {
    expect(parseEvery('  ')).toBeNull()
    expect(parseEvery('3h')).toEqual({ error: 'Repeat every 3d, 1w, 2mo or 1y' })
    expect(parseEvery('0d')).toEqual({ error: 'Repeat every 1 to 1000' })
  })
})

describe('the resting bunny', () => {
  it('stays the same until the browser closes', async () => {
    expect(await restingPose(() => 0.5)).toBe('hiding')
    expect(await restingPose(() => 0.9)).toBe('hiding')
    installFakeChrome()
    expect(await restingPose(() => 0.9)).toBe('aside')
  })
})

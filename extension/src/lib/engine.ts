// SPDX-License-Identifier: GPL-3.0-or-later

import {
  addReminder,
  editReminder,
  markDone,
  remove,
  reopen,
  restoreReminder,
  snooze,
} from './actions'
import type { Message } from './messages'
import { showOverdue } from './badge'
import { clearStale, notifyDue, reminderOf, SUMMARY_ID } from './notify'
import { reschedule, SWEEP } from './schedule'
import { readState, withState } from './store'
import { connect, disconnect, replaceToken, sync } from './sync'
import { noteTimeUse } from './usage'

/**
 * Notifies what came due, then sets the alarms, takes down notifications that are stale and
 * shows how many reminders are overdue on the toolbar icon.
 */
export async function catchUp(): Promise<void> {
  await withState((state) => notifyDue(state, Date.now()))
  const state = await readState()
  const now = Date.now()
  await reschedule(state.reminders, now)
  await clearStale(state.reminders, now)
  await showOverdue(state.reminders, now)
}

async function syncThenCatchUp(): Promise<void> {
  if (!(await readState()).server) return
  await sync()
  await catchUp()
}

/** Browser start, install and update: whatever came due while the browser was closed notifies you now. */
export async function wake(): Promise<void> {
  await catchUp()
  await syncThenCatchUp()
}

export async function alarmFired(name: string): Promise<void> {
  await catchUp()
  if (name === SWEEP) await syncThenCatchUp()
}

async function apply(message: Message): Promise<unknown> {
  const now = Date.now()
  switch (message.type) {
    case 'add':
      return withState((state) => {
        const { id } = addReminder(state, message.reminder, now)
        noteTimeUse(state, message.when, now)
        return id
      })
    case 'done':
      return withState((state) => markDone(state, message.id, now))
    case 'reopen':
      return withState((state) => reopen(state, message.id, now))
    case 'snooze':
      return withState((state) => {
        for (const id of message.ids) snooze(state, id, message.until, now)
        noteTimeUse(state, message.when, now)
      })
    case 'delete':
      return withState((state) => remove(state, message.id, now))
    case 'edit':
      return withState((state) => editReminder(state, message.id, message.changes, now))
    case 'restore':
      return withState((state) => restoreReminder(state, message.reminder, now))
    case 'connect':
      return withState((state) => connect(state, message.server))
    case 'token':
      return withState((state) => replaceToken(state, message.server))
    case 'disconnect':
      return withState(disconnect)
    case 'sync':
      return undefined
  }
}

/**
 * Applies a change from one of the pages. The answer comes once the change is
 * stored and scheduled; the sync with the server follows on its own.
 */
export async function handle(message: Message): Promise<unknown> {
  const value = await apply(message)
  await catchUp()
  const following = syncThenCatchUp()
  if (message.type === 'sync' || message.type === 'connect' || message.type === 'token') {
    await following
  }
  return value
}

/** Opens the small window where a time to snooze until is typed. It fits itself to its content. */
async function openSnooze(ids: string[]): Promise<void> {
  if (ids.length === 0) return
  await chrome.windows.create({
    url: chrome.runtime.getURL(`snooze.html#${ids.join(',')}`),
    type: 'popup',
    width: 340,
    height: 220,
  })
}

/** The reminders of the summary that are still there to act on. */
async function summaryIds(): Promise<string[]> {
  const { summary } = await chrome.storage.session.get('summary')
  const { reminders } = await readState()
  // some may have been done or deleted since, from the popup or another device
  return ((summary ?? []) as string[]).filter(
    (id) => reminders[id] && !reminders[id].deleted && reminders[id].done_at === null,
  )
}

/** Where notifications have no buttons, a click is the way to act on the reminder. */
export async function notificationClicked(notificationId: string): Promise<void> {
  const reminderId = reminderOf(notificationId)
  await chrome.notifications.clear(notificationId)
  await openSnooze(reminderId === null ? await summaryIds() : [reminderId])
}

export async function notificationButton(notificationId: string, index: number): Promise<void> {
  await chrome.notifications.clear(notificationId)
  if (notificationId === SUMMARY_ID) {
    await openSnooze(await summaryIds())
    return
  }
  const reminderId = reminderOf(notificationId)
  if (reminderId === null) return
  if (index === 0) await handle({ type: 'done', id: reminderId })
  else await openSnooze([reminderId])
}

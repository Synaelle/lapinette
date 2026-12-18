<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- The toolbar popup: the reminders, soonest first, and the fields to add one. Pocket gives the
     first reminder a card of its own, Lookout keeps them all on one panel. -->
<script lang="ts">
  import { untrack } from 'svelte'
  import { formatDate, localZone } from '../lib/format'
  import { timeLeft } from '../lib/left'
  import type { Look } from '../lib/look'
  import { send, type Message } from '../lib/messages'
  import type { RestingPose } from '../lib/pose'
  import { notifyAt, type Reminder } from '../lib/reminder'
  import Bunny from '../ui/Bunny.svelte'
  import Icon from '../ui/Icon.svelte'
  import { clock, liveState } from '../ui/live.svelte'
  import Settings from '../ui/Settings.svelte'
  import { syncSummary } from '../ui/syncText'
  import AddForm from './AddForm.svelte'
  import EditForm from './EditForm.svelte'
  import Row from './Row.svelte'
  import SnoozeLine from './SnoozeLine.svelte'

  let { look: startLook, resting }: { look: Look; resting: RestingPose } = $props()

  const UNDO_MS = 4000
  const live = liveState()
  const time = clock()
  const zone = localZone()

  let look = $state(untrack(() => startLook))
  let settings = $state(false)
  let error = $state<string | null>(null)
  /** The reminder being changed. */
  let opened = $state<string | null>(null)
  let answer = $state<{ title: string; at: number } | null>(null)
  let until = $state<number | null>(null)
  /** Just marked done or deleted: it keeps its place in the list until Undo is over. */
  let gone = $state<{ reminder: Reminder; said: string; undo: Message } | null>(null)
  let goneTimer: ReturnType<typeof setTimeout> | undefined

  const now = $derived(time.now)
  const at = (reminder: Reminder) => notifyAt(reminder) ?? 0

  interface Item {
    key: string
    reminder: Reminder
    gone: string | null
  }
  const items = $derived.by(() => {
    const open: Item[] = Object.values(live.current?.reminders ?? {})
      .filter((reminder) => notifyAt(reminder) !== null)
      .map((reminder) => ({ key: reminder.id, reminder, gone: null }))
    if (gone)
      open.push({ key: `gone-${gone.reminder.id}`, reminder: gone.reminder, gone: gone.said })
    return open.sort((a, b) => at(a.reminder) - at(b.reminder))
  })
  const editing = $derived(items.find((item) => item.key === opened)?.reminder ?? null)
  /** What Pocket's card shows: what is typed or changed, else the first reminder. */
  const first = $derived(answer || editing ? null : (items[0] ?? null))
  const firstDue = $derived(first !== null && !first.gone && at(first.reminder) <= now)
  const empty = $derived(live.current !== null && items.length === 0 && !answer)
  const sync = $derived(live.current?.server ? syncSummary(live.current, now) : null)

  async function act(message: Message): Promise<boolean> {
    error = null
    try {
      await send(message)
      return true
    } catch (reason) {
      error = reason instanceof Error ? reason.message : String(reason)
      return false
    }
  }

  function leave(reminder: Reminder, said: string, undo: Message) {
    clearTimeout(goneTimer)
    gone = { reminder, said, undo }
    goneTimer = setTimeout(() => (gone = null), UNDO_MS)
  }

  async function markDone(reminder: Reminder) {
    const before = $state.snapshot(reminder)
    if (!(await act({ type: 'done', id: before.id }))) return
    const { due_at, repeat, snoozed_until, done_at } = before
    leave(before, before.repeat ? 'Done, until next time' : 'Done', {
      type: 'edit',
      id: before.id,
      changes: { due_at, repeat, snoozed_until, done_at },
    })
  }

  async function remove(reminder: Reminder) {
    const before = $state.snapshot(reminder)
    if (!(await act({ type: 'delete', id: before.id }))) return
    opened = null
    leave(before, 'Deleted', { type: 'restore', reminder: before })
  }

  function close() {
    clearTimeout(goneTimer)
    gone = null
  }

  async function undo() {
    if (!gone) return
    const { undo: message } = gone
    clearTimeout(goneTimer)
    gone = null
    await act(message)
  }

  function snooze(reminder: Reminder, to: number, when: string) {
    until = null
    void act({ type: 'snooze', ids: [reminder.id], until: to, when })
  }

  function escape(event: KeyboardEvent) {
    if (event.key !== 'Escape' || !(opened || settings)) return
    event.preventDefault()
    opened = null
    settings = false
  }
</script>

<svelte:window onkeydown={escape} />

{#snippet row(item: Item, big = false, typed: number | null = null)}
  <Row
    reminder={item.reminder}
    {now}
    gone={item.gone}
    {big}
    until={typed}
    ondone={() => void markDone(item.reminder)}
    onopen={() => (opened = item.key)}
    onundo={() => void undo()}
    onclose={close}
  />
{/snippet}

{#snippet edit(reminder: Reminder, big = false)}
  <EditForm
    {reminder}
    {now}
    {big}
    onsave={async (changes) => {
      if (await act({ type: 'edit', id: reminder.id, changes })) opened = null
    }}
    ondelete={() => void remove(reminder)}
    oncancel={() => (opened = null)}
  />
{/snippet}

{#snippet headline(title: string, when: number)}
  <div class="headline">
    <div class="text">
      <span class="title">{title}</span>
      <span class="date">{formatDate(when, now)}</span>
    </div>
    <span class="time" class:past={when <= now}>{timeLeft(when, now, zone)}</span>
  </div>
{/snippet}

{#if settings}
  <Settings {look} onlook={(chosen) => (look = chosen)} onback={() => (settings = false)} />
{:else}
  <header class:resting={empty}>
    <span class="bunny" class:aside={empty && resting === 'aside'}>
      <Bunny pose={empty ? resting : 'awake'} />
    </span>
    {#if sync && (sync.tone === 'offline' || sync.tone === 'error')}
      <button
        type="button"
        class="plain error"
        title={sync.text}
        onclick={() => void act({ type: 'sync' })}
      >
        <Icon name="cloud-off" />Not synced ({sync.code})
      </button>
    {/if}
    <button
      type="button"
      class="plain gear"
      title="Settings"
      aria-label="Settings"
      onclick={() => (settings = true)}
    >
      <Icon name="settings" />
    </button>
  </header>

  {#if error}<p class="error problem" role="alert">{error}</p>{/if}
  {#if empty}<h1 class="visually-hidden">Nothing to remember</h1>{/if}

  {#if look === 'pocket' && (answer || editing || first)}
    <section class="card" class:due={firstDue} class:answer>
      {#if editing && !answer}
        {#key editing.id}{@render edit(editing, true)}{/key}
      {:else if answer}
        {@render headline(answer.title, answer.at)}
      {:else if first && firstDue}
        {#key first.key}
          <button type="button" class="reopen" onclick={() => (opened = first.key)}>
            {@render headline(first.reminder.title, until ?? at(first.reminder))}
          </button>
          <SnoozeLine
            id={first.reminder.id}
            {now}
            bind:until
            onsnooze={(to, when) => snooze(first.reminder, to, when)}
            ondone={() => void markDone(first.reminder)}
          />
        {/key}
      {:else if first}
        {@render row(first, true)}
      {/if}
    </section>
    <ul class="list">
      {#each items.filter((item) => item !== first && (answer || item.key !== opened)) as item (item.key)}
        <li>{@render row(item)}</li>
      {/each}
    </ul>
  {:else if look === 'lookout' && items.length > 0}
    <ul class="list panel">
      {#each items as item (item.key)}
        <li>
          {#if item.key === opened}
            <div class="edit">{@render edit(item.reminder)}</div>
          {:else}
            {@const snoozable = item === items[0] && !item.gone && at(item.reminder) <= now}
            {@render row(item, false, snoozable ? until : null)}
            {#if snoozable}
              <div class="snooze">
                <SnoozeLine
                  id={item.reminder.id}
                  {now}
                  bind:until
                  onsnooze={(to, when) => snooze(item.reminder, to, when)}
                />
              </div>
            {/if}
          {/if}
        </li>
      {/each}
    </ul>
  {/if}

  <div class="add" class:resting={empty}>
    <AddForm {now} times={live.current?.times ?? []} bind:answer says={look === 'lookout'} />
  </div>
{/if}

<style>
  /* 600 px is the tallest a popup gets in Chromium and Firefox: past it the list scrolls, and the
     fields under it stay in sight */
  :global(body) {
    width: 340px;
  }
  :global(#app) {
    display: flex;
    flex-direction: column;
    max-height: 600px;
    padding: 0 var(--space-3) var(--space-2);
  }
  header {
    display: flex;
    flex: none;
    align-items: flex-end;
    height: 46px;
    padding-left: var(--space-3);
  }
  .bunny {
    margin-right: auto;
  }
  /* leaning in from the window's own edge */
  .bunny.aside {
    align-self: center;
    margin-left: calc(var(--space-5) * -1 - 2px);
  }
  .plain {
    align-self: center;
  }
  .gear {
    width: 40px;
    justify-content: flex-end;
    padding: 0 var(--space-3) 0 0;
  }
  .problem {
    margin: 0 0 var(--space-2);
    padding: var(--space-2) var(--space-3);
    border-radius: var(--radius);
    background: var(--color-card);
  }

  .card {
    flex: none;
    margin-bottom: var(--space-1);
    padding: var(--space-3);
    border-radius: var(--radius-card);
    background: var(--color-card);
  }
  .card.due {
    --focus: var(--color-on-accent);
    --color-text: var(--color-on-accent);
    --color-muted: var(--color-on-accent-muted);
    --color-field: var(--color-due-field);
    --color-button: var(--color-due-button);
    --color-hover: var(--color-accent-high);
    --color-error: var(--color-on-accent);
    display: grid;
    gap: var(--space-3);
    background: var(--color-accent);
    color: var(--color-text);
  }
  .card.due :global(.main) {
    background: var(--color-on-accent);
    color: var(--color-due-field);
  }
  .headline {
    display: flex;
    flex: 1;
    align-items: center;
    gap: var(--space-3);
    min-width: 0;
  }
  .headline .text {
    flex: 1 1 0;
    min-width: 0;
  }
  .headline .title {
    display: -webkit-box;
    overflow: hidden;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 4;
    line-clamp: 4;
  }
  .headline .time {
    font-size: 34px;
    line-height: 36px;
  }
  /* "25m ago" is longer, and leaves the title its room */
  .headline .past:not(:only-child) {
    font-size: 26px;
  }
  .answer .date,
  .answer .time {
    color: var(--color-accent);
  }
  .reopen {
    height: auto;
    padding: 0;
    background: none;
    text-align: left;
    white-space: normal;
  }
  .reopen:hover {
    background: none;
  }
  .reopen .date {
    font-weight: 500;
  }

  .list {
    flex: 0 1 auto;
    min-height: 0;
    margin: 0;
    padding: 0 var(--space-3);
    overflow-y: auto;
    list-style: none;
    scrollbar-color: var(--color-button) transparent;
    scrollbar-width: thin;
  }
  .panel {
    --done-radius: 50%;
    border-radius: var(--radius-card);
    background: var(--color-card);
  }
  .panel li + li {
    box-shadow: inset 0 1px 0 var(--color-rule);
  }
  .snooze {
    padding: 0 0 var(--space-3) 32px;
  }
  .edit {
    padding: var(--space-3) 0;
  }
  .add {
    flex: none;
    margin-top: var(--space-2);
  }
  .add.resting {
    margin-top: 0;
  }
</style>

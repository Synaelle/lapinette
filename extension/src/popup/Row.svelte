<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- One reminder in the list: the check mark marks it done, anywhere else opens it. Just after
     Done or Delete it stays in its place for a moment, with Undo and a way to close it. -->
<script lang="ts">
  import { everyText } from '../lib/every'
  import { formatDate, localZone } from '../lib/format'
  import { timeLeft } from '../lib/left'
  import { notifyAt, type Reminder } from '../lib/reminder'
  import Icon from '../ui/Icon.svelte'

  let {
    reminder,
    now,
    gone = null,
    big = false,
    until = null,
    ondone,
    onopen,
    onundo,
    onclose,
  }: {
    reminder: Reminder
    now: number
    /** What just happened to it, while it can still be undone. */
    gone?: string | null
    /** The first reminder, with its time written large. */
    big?: boolean
    /** A time being typed to snooze it until, shown in place of its own. */
    until?: number | null
    ondone: () => void
    onopen: () => void
    onundo: () => void
    onclose: () => void
  } = $props()

  const at = $derived(until ?? notifyAt(reminder) ?? Date.parse(reminder.due_at))
  const due = $derived(until !== null || at <= now)
</script>

<div class="row" class:due class:gone class:big>
  {#if gone}
    <div class="text">
      <span class="title">{reminder.title}</span>
      <span class="date">{gone}</span>
    </div>
    <button type="button" onclick={onundo}><Icon name="undo-2" />Undo</button>
    <button type="button" class="plain square" title="Close" aria-label="Close" onclick={onclose}>
      <Icon name="x" />
    </button>
  {:else}
    <button
      type="button"
      class="square done"
      title={reminder.repeat ? 'Done, until next time' : 'Done'}
      aria-label="Done, {reminder.title}"
      onclick={ondone}
    >
      <Icon name="check" size={18} />
    </button>
    <button type="button" class="open" onclick={onopen}>
      <span class="text">
        <span class="title">
          {reminder.title}
          {#if reminder.notes}<span class="note"><Icon name="sticky-note" size={14} /></span>{/if}
        </span>
        <span class="date">
          {formatDate(at, now)}{#if reminder.repeat}, every {everyText(reminder.repeat)}{/if}
        </span>
      </span>
      <span class="time">{timeLeft(at, now, localZone())}</span>
    </button>
  {/if}
</div>

<style>
  .row {
    display: flex;
    align-items: center;
    min-height: 46px;
  }
  .text {
    flex: 1 1 0;
    min-width: 0;
  }
  .title {
    display: -webkit-box;
    overflow: hidden;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 4;
    line-clamp: 4;
  }
  .note {
    display: inline-block;
    margin-left: var(--space-1);
    color: var(--color-muted);
    vertical-align: -2px;
  }
  .time {
    font-size: 18px;
    line-height: 24px;
  }
  .big .time {
    font-size: 34px;
    line-height: 36px;
  }
  .due .time {
    color: var(--color-accent);
  }
  .done {
    margin-right: var(--space-3);
    border-radius: var(--done-radius, var(--radius));
    color: var(--color-muted);
  }
  .done:hover {
    color: var(--color-text);
  }
  .open {
    flex: 1 1 0;
    height: auto;
    min-height: 46px;
    background: none;
    gap: var(--space-3);
    justify-content: flex-start;
    min-width: 0;
    padding: var(--space-1) 0;
    text-align: left;
    white-space: normal;
  }
  .open:hover .title {
    color: var(--color-accent);
  }
  .date {
    font-weight: 500;
  }
  .gone .title {
    color: var(--color-muted);
    text-decoration: line-through;
  }
</style>

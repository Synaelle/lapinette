<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- Changing a reminder in place: its text, its time, how it repeats and its note. -->
<script lang="ts">
  import type { Changes } from '../lib/actions'
  import { everyText, parseEvery } from '../lib/every'
  import { formatDate, localZone } from '../lib/format'
  import { timeLeft } from '../lib/left'
  import { fieldsProblem, notifyAt, TITLE_MAX, type Reminder } from '../lib/reminder'
  import { parseWhen, typedText } from '../lib/when'
  import Icon from '../ui/Icon.svelte'
  import WhenField from '../ui/WhenField.svelte'

  let {
    reminder,
    now,
    big = false,
    onsave,
    ondelete,
    oncancel,
  }: {
    reminder: Reminder
    now: number
    /** Writes the time left large above the fields. */
    big?: boolean
    onsave: (changes: Changes) => void
    ondelete: () => void
    oncancel: () => void
  } = $props()

  const zone = localZone()
  // the form holds what the reminder was when it opened, a sync meanwhile does not change it
  // svelte-ignore state_referenced_locally
  const opened = { ...reminder, at: notifyAt(reminder) ?? Date.parse(reminder.due_at) }
  // svelte-ignore state_referenced_locally
  const openedWhen = typedText(opened.at, now, zone)

  let title = $state(opened.title)
  let when = $state(openedWhen)
  let every = $state(opened.repeat ? everyText(opened.repeat) : '')
  let notes = $state(opened.notes ?? '')
  let whenInput: HTMLInputElement | undefined = $state()

  // until it is changed the reminder keeps its time, also one that has passed
  const moved = $derived(when !== openedWhen)
  const parsed = $derived(
    moved ? parseWhen(when, now, zone) : ({ ok: true, at: opened.at } as const),
  )
  const repeat = $derived(parseEvery(every))
  const wrong = $derived(
    !parsed.ok
      ? parsed.error
      : repeat && 'error' in repeat
        ? repeat.error
        : fieldsProblem({ title, notes }),
  )

  $effect(() => whenInput?.select())

  function save() {
    if (wrong || !parsed.ok || (repeat && 'error' in repeat)) return
    const same =
      repeat?.every === opened.repeat?.every && repeat?.interval === opened.repeat?.interval
    onsave({
      title,
      notes: notes.trim() || null,
      ...(moved ? { due_at: new Date(parsed.at).toISOString() } : {}),
      ...(same ? {} : { repeat }),
    })
  }
</script>

<form
  novalidate
  aria-label="Edit {opened.title}"
  onsubmit={(event) => {
    event.preventDefault()
    save()
  }}
>
  <div class="answer" class:big>
    {#if parsed.ok}
      <span class="date">{formatDate(parsed.at, now)}</span>
      <span class="time">{timeLeft(parsed.at, now, zone)}</span>
    {/if}
  </div>
  <label class="visually-hidden" for="edit-what">What to remember</label>
  <input id="edit-what" bind:value={title} maxlength={TITLE_MAX} autocomplete="off" />
  <div class="line">
    <WhenField id="edit-when" bind:value={when} bind:input={whenInput} {parsed} {now} wide />
    <label for="edit-every">Every</label>
    <input
      id="edit-every"
      class="every"
      bind:value={every}
      placeholder="3d"
      autocomplete="off"
      spellcheck="false"
      aria-invalid={repeat && 'error' in repeat ? 'true' : undefined}
    />
  </div>
  <label class="visually-hidden" for="edit-note">Note</label>
  <textarea
    id="edit-note"
    rows={notes.includes('\n') || notes.length > 38 ? 3 : 1}
    bind:value={notes}
    placeholder="Note"></textarea>
  {#if wrong}<p id="edit-when-error" class="error" role="alert">{wrong}</p>{/if}
  <div class="line">
    <button
      type="button"
      class="plain delete"
      title="Delete"
      aria-label="Delete"
      onclick={ondelete}
    >
      <Icon name="trash-2" />
    </button>
    <span class="grow"></span>
    <button type="button" class="plain" onclick={oncancel}>Cancel</button>
    <button type="submit" class="save" class:main={!wrong} disabled={wrong !== null}>Save</button>
  </div>
</form>

<style>
  form {
    display: grid;
    gap: var(--space-2);
  }
  .answer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    min-height: 24px;
  }
  .answer .date,
  .answer .time {
    color: var(--color-accent);
  }
  .time {
    font-size: 18px;
    line-height: 24px;
  }
  .big {
    min-height: 36px;
  }
  .big .time {
    font-size: 34px;
    line-height: 36px;
  }
  label {
    color: var(--color-muted);
  }
  .every {
    width: 64px;
  }
  .delete {
    width: 32px;
    margin-left: calc(var(--space-2) * -1);
    padding: 0;
  }
  .save {
    width: 72px;
    padding: 0;
  }
  p {
    margin: 0;
  }
</style>

<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- The small window a notification opens, since notifications take no typed text: for how long or
     until when to snooze. It fits its content and sits where notifications do. -->
<script lang="ts">
  import { tick } from 'svelte'
  import { formatDate, localZone } from '../lib/format'
  import { send, type Message } from '../lib/messages'
  import { EARLY_MS } from '../lib/notify'
  import { notifyAt } from '../lib/reminder'
  import { rankTimes, snoozeDefaults } from '../lib/usage'
  import { parseWhen } from '../lib/when'
  import Bunny from '../ui/Bunny.svelte'
  import { clock, liveState } from '../ui/live.svelte'
  import WhenField from '../ui/WhenField.svelte'

  const MARGIN = 16
  const zone = localZone()
  const ids = location.hash.slice(1).split(',')
  const live = liveState()
  const time = clock()

  let when = $state('')
  let error = $state<string | null>(null)
  let busy = false
  let input: HTMLInputElement | undefined = $state()

  // one snoozed, moved or done from elsewhere meanwhile is not this window's to change any more
  const reminders = $derived(
    ids
      .map((id) => live.current?.reminders[id])
      .filter((reminder) => reminder !== undefined)
      .filter((reminder) => (notifyAt(reminder) ?? Infinity) <= time.now + EARLY_MS),
  )
  const parsed = $derived(parseWhen(when, time.now, zone))
  const only = $derived(reminders.length === 1 ? reminders[0] : undefined)
  const date = $derived(parsed.ok ? parsed.at : only ? notifyAt(only) : null)

  $effect(() => {
    // again when the title has come, it can take several lines
    if (live.current) void tick().then(fit)
  })
  $effect(() => input?.focus())

  async function fit() {
    await document.fonts.ready
    const width = 320 + outerWidth - innerWidth
    const height = document.body.offsetHeight + outerHeight - innerHeight
    // Firefox gives these like Chromium does, the types leave them out
    const { availLeft, availTop, availWidth, availHeight } = screen as Screen & {
      availLeft: number
      availTop: number
    }
    await chrome.windows.update((await chrome.windows.getCurrent()).id, {
      left: availLeft + availWidth - width - MARGIN,
      top: availTop + availHeight - height - MARGIN,
      width,
      height,
    })
  }

  async function act(messages: Message[]) {
    // a second click would act again, and skip a repeating reminder's next time
    if (busy) return
    busy = true
    error = null
    try {
      for (const message of messages) await send(message)
      window.close()
    } catch (reason) {
      error = reason instanceof Error ? reason.message : String(reason)
      busy = false
    }
  }
</script>

<svelte:window onkeydown={(event) => event.key === 'Escape' && window.close()} />

{#if live.current}
  <main>
    {#if reminders.length === 0}
      <p>No longer due</p>
    {:else}
      <header>
        <div class="text">
          <h1 class="title">{only?.title ?? `${reminders.length} reminders`}</h1>
          <span class="date" class:answer={parsed.ok}>
            {date === null ? '' : formatDate(date, time.now)}
          </span>
        </div>
        <span class="bunny"><Bunny /></span>
      </header>
      <form
        novalidate
        onsubmit={(event) => {
          event.preventDefault()
          if (!parsed.ok) return input?.focus()
          void act([{ type: 'snooze', ids: reminders.map(({ id }) => id), until: parsed.at, when }])
        }}
      >
        <div class="line">
          <WhenField id="until" bind:value={when} bind:input {parsed} now={time.now} wide />
          <button type="submit" class:main={parsed.ok} disabled={!parsed.ok}>Snooze</button>
        </div>
        <div class="line under">
          {#if error ?? (when && !parsed.ok)}
            <p id="until-error" class="error grow" role="alert">
              {error ?? (parsed.ok ? '' : parsed.error)}
            </p>
          {:else}
            <div class="times" role="group" aria-label="Times used most">
              {#each rankTimes(live.current.times, snoozeDefaults, time.now, zone) as text (text)}
                <button
                  type="button"
                  class="plain"
                  onclick={() => {
                    when = text
                    input?.focus()
                  }}>{text}</button
                >
              {/each}
            </div>
          {/if}
          <!-- elsewhere the notification has its own Done, and here it is one slip away from Snooze -->
          {#if __BROWSER__ === 'firefox'}
            <button
              type="button"
              onclick={() => void act(reminders.map(({ id }) => ({ type: 'done', id })))}
              >Done</button
            >
          {/if}
        </div>
      </form>
    {/if}
  </main>
{/if}

<style>
  main {
    display: flow-root;
    padding: 0 var(--space-3) var(--space-3);
  }
  header {
    display: flex;
    gap: var(--space-3);
    align-items: flex-end;
    min-height: 56px;
  }
  .text {
    flex: 1 1 0;
    min-width: 0;
    padding: var(--space-3) 0 var(--space-2);
  }
  h1 {
    margin: 0;
    font-size: inherit;
  }
  .answer {
    color: var(--color-accent);
  }
  /* over the field, not over the button beside it */
  .bunny {
    margin-right: 96px;
  }
  .line button:not(.plain) {
    width: 76px;
    padding: 0;
  }
  form > .line:first-child {
    --when-field: var(--color-entry);
    --when-edge: inset 0 0 0 1px var(--color-entry-edge);
  }
  .under {
    margin-top: var(--space-2);
  }
  .times {
    display: flex;
    flex: 1 1 0;
    flex-wrap: wrap;
    height: 32px;
    overflow: hidden;
  }
  p {
    margin: 0;
  }
  main > p {
    padding-top: var(--space-3);
  }
</style>

<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- Adding a reminder: what, then when. Enter adds it for exactly the time shown. The times used
     most are under the fields and fill When. -->
<script lang="ts">
  import { formatDate, localZone } from '../lib/format'
  import { send } from '../lib/messages'
  import { TITLE_MAX } from '../lib/reminder'
  import { addDefaults, rankTimes, type TimeUse } from '../lib/usage'
  import { parseWhen } from '../lib/when'
  import Icon from '../ui/Icon.svelte'
  import WhenField from '../ui/WhenField.svelte'

  let {
    now,
    times,
    answer = $bindable(),
    says = false,
  }: {
    now: number
    times: TimeUse[]
    /** What is being added, once both fields can be read. */
    answer: { title: string; at: number } | null
    /** Writes the date it understood beside the times, where nothing else shows it. */
    says?: boolean
  } = $props()

  const zone = localZone()
  let title = $state('')
  let when = $state('')
  let error = $state<string | null>(null)
  let adding = $state(false)
  let titleInput: HTMLInputElement | undefined = $state()
  let whenInput: HTMLInputElement | undefined = $state()

  // `now` ticks on each second, so the time shown and the time added are the same
  const parsed = $derived(parseWhen(when, now, zone))
  const ready = $derived(title.trim() !== '' && parsed.ok)
  const wrong = $derived(error ?? (when && !parsed.ok ? parsed.error : null))
  $effect(() => {
    answer = ready && parsed.ok ? { title: title.trim(), at: parsed.at } : null
  })
  $effect(() => titleInput?.focus())

  async function add() {
    if (title.trim() === '') return titleInput?.focus()
    if (!parsed.ok) return whenInput?.focus()
    adding = true
    error = null
    try {
      await send({
        type: 'add',
        reminder: {
          title: title.trim(),
          notes: null,
          due_at: new Date(parsed.at).toISOString(),
          time_zone: zone,
          repeat: null,
        },
        when,
      })
      title = ''
      when = ''
      titleInput?.focus()
    } catch (reason) {
      error = reason instanceof Error ? reason.message : String(reason)
    } finally {
      adding = false
    }
  }
</script>

<form
  novalidate
  onsubmit={(event) => {
    event.preventDefault()
    void add()
  }}
>
  <div class="line">
    <label class="visually-hidden" for="what">What to remember</label>
    <input
      id="what"
      class="grow"
      bind:this={titleInput}
      bind:value={title}
      maxlength={TITLE_MAX}
      placeholder="What to remember"
      autocomplete="off"
    />
    <WhenField id="when" bind:value={when} bind:input={whenInput} {parsed} {now} />
    <!-- never disabled for a missing field: that would also stop Enter from going to it -->
    <button
      type="submit"
      class="square"
      class:main={ready}
      title="Add"
      aria-label="Add"
      aria-disabled={!ready}
      disabled={adding}
    >
      <Icon name="plus" />
    </button>
  </div>
  <div class="under">
    {#if wrong}
      <p id="when-error" class="error" role="alert"><Icon name="circle-alert" />{wrong}</p>
    {:else}
      <div class="times" role="group" aria-label="Times used most">
        {#each rankTimes(times, addDefaults, now, zone) as time (time)}
          <button
            type="button"
            class="plain"
            onclick={() => {
              when = time
              whenInput?.focus()
            }}
          >
            {time}
          </button>
        {/each}
      </div>
      {#if says && parsed.ok}<output>{formatDate(parsed.at, now)}</output>{/if}
    {/if}
  </div>
</form>

<style>
  /* a soft edge and a step lighter than the ground, so it is plain where to type */
  .line {
    --when-field: var(--color-entry);
    --when-edge: inset 0 0 0 1px var(--color-entry-edge);
  }
  .line > input {
    background: var(--color-entry);
    box-shadow: inset 0 0 0 1px var(--color-entry-edge);
  }
  .line :global(input::placeholder) {
    color: color-mix(in oklab, var(--color-text) 72%, var(--color-entry));
  }
  .square:not(.main) {
    background: var(--color-entry);
    color: var(--color-muted);
  }
  .under {
    display: flex;
    align-items: center;
    height: 32px;
    margin-top: var(--space-1);
  }
  /* those that do not fit go to a second line, which is not shown */
  .times {
    display: flex;
    flex: 1 1 0;
    flex-wrap: wrap;
    gap: 0 var(--space-1);
    height: 32px;
    padding-left: var(--space-1);
    overflow: hidden;
  }
  output {
    flex: none;
    padding: 0 var(--space-3) 0 var(--space-2);
    color: var(--color-accent);
  }
  p {
    display: flex;
    gap: var(--space-2);
    align-items: center;
    margin: 0;
    padding-left: var(--space-3);
  }
</style>

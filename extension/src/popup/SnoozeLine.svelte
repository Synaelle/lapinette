<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- Snoozing a reminder that is due, by typing for how long or until when. -->
<script lang="ts">
  import { localZone } from '../lib/format'
  import { parseWhen } from '../lib/when'
  import WhenField from '../ui/WhenField.svelte'

  let {
    id,
    now,
    until = $bindable(),
    onsnooze,
    ondone,
  }: {
    id: string
    now: number
    /** The time typed so far, shown as the reminder's own while it is typed. */
    until: number | null
    onsnooze: (until: number, when: string) => void
    /** Adds a Done button to the line. */
    ondone?: () => void
  } = $props()

  let when = $state('')
  const parsed = $derived(parseWhen(when, now, localZone()))
  $effect(() => {
    until = parsed.ok ? parsed.at : null
  })
</script>

<form
  novalidate
  onsubmit={(event) => {
    event.preventDefault()
    if (parsed.ok) onsnooze(parsed.at, when)
  }}
>
  <div class="line">
    <WhenField id="snooze-{id}" bind:value={when} {parsed} {now} wide />
    <button type="submit" class="act" class:main={parsed.ok} disabled={!parsed.ok}>Snooze</button>
    {#if ondone}
      <button type="button" class="act" class:main={!parsed.ok} onclick={ondone}>Done</button>
    {/if}
  </div>
  {#if when && !parsed.ok}
    <p id="snooze-{id}-error" class="error">{parsed.error}</p>
  {/if}
</form>

<style>
  .act {
    width: 72px;
    padding: 0;
  }
  p {
    margin: var(--space-2) 0 0;
  }
</style>

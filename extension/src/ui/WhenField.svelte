<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- "When": typed text (3h, 18:00, tomorrow 9:00), or a date from the browser's own calendar,
     which writes it into the same field. -->
<script lang="ts">
  import { localZone } from '../lib/format'
  import { pickerText, pickerValue, type When } from '../lib/when'
  import Icon from './Icon.svelte'

  let {
    id,
    value = $bindable(),
    parsed,
    now,
    wide = false,
    input = $bindable(),
  }: {
    id: string
    value: string
    parsed: When
    now: number
    /** Takes the room left in the line, else only what a short time needs. */
    wide?: boolean
    input?: HTMLInputElement
  } = $props()

  let picker: HTMLInputElement | undefined = $state()
  // a picked date is longer than a typed time
  const long = $derived(value.length > 8)

  function pick() {
    if (!picker) return
    // opens on the time in the field, or in an hour
    picker.value = pickerValue(parsed.ok ? parsed.at : now + 3_600_000, localZone())
    picker.showPicker()
  }
</script>

<div class="when" class:wide class:long>
  <label class="visually-hidden" for={id}>When</label>
  <input
    {id}
    bind:this={input}
    bind:value
    placeholder="When"
    autocomplete="off"
    spellcheck="false"
    aria-invalid={value && !parsed.ok ? 'true' : undefined}
    aria-describedby={value && !parsed.ok ? `${id}-error` : undefined}
  />
  <button type="button" class="plain" title="Pick a date" aria-label="Pick a date" onclick={pick}>
    <Icon name="calendar" />
  </button>
  <!-- only its calendar is used, the button above opens it -->
  <input
    class="picker"
    type="datetime-local"
    bind:this={picker}
    tabindex="-1"
    aria-hidden="true"
    onchange={() => {
      if (!picker?.value) return
      value = pickerText(picker.value)
      input?.focus()
    }}
  />
</div>

<style>
  .when {
    position: relative;
    flex: none;
    width: 100px;
  }
  .when.long {
    width: 172px;
  }
  .when.wide {
    flex: 1 1 0;
    width: 0;
  }
  input {
    width: 100%;
    padding-right: 32px;
    background: var(--when-field, var(--color-field));
    box-shadow: var(--when-edge, none);
  }
  button {
    position: absolute;
    top: 0;
    right: 0;
    width: 32px;
    padding: 0;
  }
  .picker {
    position: absolute;
    right: 0;
    bottom: 0;
    width: 32px;
    height: 1px;
    padding: 0;
    opacity: 0;
    pointer-events: none;
  }
</style>

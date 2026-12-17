<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- A look in miniature, without a word in it: the bunny over a card or a panel, and lines where
     the reminders are. It is drawn in that look's own colours. -->
<script lang="ts">
  import type { Look } from '../lib/look'
  import Bunny from './Bunny.svelte'

  let { look }: { look: Look } = $props()
</script>

<span class="preview" data-look={look} aria-hidden="true">
  <span class="bunny"><Bunny width={24} /></span>
  {#if look === 'pocket'}
    <span class="card"><i style:width="38px"></i><b></b></span>
    {#each [44, 32, 50] as width (width)}
      <span class="row"><u></u><i style:width="{width}px"></i><b></b></span>
    {/each}
  {:else}
    <span class="panel">
      {#each [38, 44, 32, 50] as width, index (width)}
        <span class="row" class:first={index === 0}
          ><u></u><i style:width="{width}px"></i><b></b></span
        >
      {/each}
    </span>
  {/if}
</span>

<style>
  .preview {
    display: flex;
    flex-direction: column;
    height: 124px;
    padding: var(--space-2);
    border-radius: var(--radius);
    background: var(--color-ground);
    color: var(--color-text);
  }
  .bunny {
    margin-left: 6px;
  }
  .card,
  .row {
    display: flex;
    align-items: center;
    gap: 6px;
  }
  .card {
    height: 28px;
    margin-bottom: 3px;
    padding: 0 var(--space-2);
    border-radius: 6px;
    background: var(--color-accent);
  }
  .row {
    height: 19px;
    padding: 0 var(--space-2);
  }
  .panel {
    padding: 3px 0;
    border-radius: 6px;
    background: var(--color-card);
  }
  .panel .row + .row {
    box-shadow: inset 0 1px 0 var(--color-rule);
  }
  /* a title, a time left and a box to tick, as bars */
  i,
  b {
    height: 4px;
    border-radius: 2px;
    background: var(--color-text);
  }
  b {
    width: 12px;
    margin-left: auto;
  }
  u {
    width: 8px;
    height: 8px;
    border-radius: 2px;
    box-shadow: inset 0 0 0 1.5px var(--color-box);
  }
  .panel u {
    border-radius: 50%;
  }
  .first b {
    background: var(--color-accent);
  }
  .card i,
  .card b {
    height: 5px;
    background: var(--color-on-accent);
  }
  .card b {
    width: 20px;
    height: 9px;
  }
</style>

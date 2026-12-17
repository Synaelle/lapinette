<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- The bunny that peeks over whatever is under it. Awake it keeps one ear up to listen. With
     nothing to remember it sleeps, hides until only its ears show, or leans in from the side.
     Both ears are one stroke of the same length and thickness. -->
<script lang="ts">
  import type { RestingPose } from '../lib/pose'

  let { pose = 'awake', width = 42 }: { pose?: 'awake' | RestingPose; width?: number } = $props()

  const EAR_UP = 'M24 32 20.4 10.3'
  const EAR_FOLDED = 'M39 32 42 19.5 50 24'
  const EAR_FOLDED_LEFT = 'M24 32 21 19.5 13 24'
  // how much shows above the edge: up to the eyes, or the ears alone
  const shown = $derived(pose === 'hiding' ? 27 : 47)
</script>

<svg
  class:aside={pose === 'aside'}
  {width}
  height={(width * shown) / 52}
  viewBox="6 2 52 {shown}"
  aria-hidden="true"
>
  <g class="ears">
    <path d={pose === 'asleep' ? EAR_FOLDED_LEFT : EAR_UP} />
    <path d={EAR_FOLDED} />
  </g>
  <rect x="11" y="27" width="41" height="32" rx="16" />
  {#if pose === 'asleep'}
    <path class="lids" d="M20 42.5q3.5 3.5 7 0M36 42.5q3.5 3.5 7 0" />
  {:else}
    <circle class="eye" cx="24" cy="42" r="3.2" />
    <circle class="eye" cx="39" cy="42" r="3.2" />
  {/if}
</svg>

<style>
  svg {
    display: block;
    flex: none;
    fill: var(--color-text);
  }
  .ears {
    fill: none;
    stroke: var(--color-text);
    stroke-width: 11.5;
    stroke-linecap: round;
    stroke-linejoin: round;
  }
  .eye {
    fill: var(--color-ground);
  }
  .lids {
    fill: none;
    stroke: var(--color-ground);
    stroke-width: 2.6;
    stroke-linecap: round;
  }
  /* turned to come in from the left edge, with the folded ear on top */
  .aside {
    transform: rotate(90deg) scaleX(-1);
  }
</style>

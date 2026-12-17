<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- The settings as a page of their own, where a server is added. -->
<script lang="ts">
  import type { Look } from '../lib/look'
  import Settings from '../ui/Settings.svelte'

  let { look }: { look: Look } = $props()
</script>

<div class="page">
  <Settings {look} />
  <p class="date">
    M PLUS Rounded 1c is under the
    <a href="/fonts/MPLUSRounded1c-OFL.txt">SIL Open Font License</a>, Lucide icons under the ISC
    license.
  </p>
</div>

<style>
  .page {
    width: min(100%, 400px);
    margin: 0 auto;
    padding: var(--space-5) var(--space-4);
  }
  p {
    margin: var(--space-5) 0 0;
  }
  a {
    color: var(--color-text);
  }
</style>

<!-- SPDX-License-Identifier: GPL-3.0-or-later -->
<!-- The settings: the look, the clock and the server. The popup shows them in place. A server is
     added from the full page, since asking for permission to reach it can close the popup. -->
<script lang="ts">
  import { untrack } from 'svelte'
  import { NAME } from '../brand'
  import { chooseClock, loadClock, type Clock } from '../lib/format'
  import { chooseLook, looks, type Look } from '../lib/look'
  import { send } from '../lib/messages'
  import { originPattern, Offline, request } from '../lib/sync'
  import Icon from './Icon.svelte'
  import { clock, liveState } from './live.svelte'
  import LookPreview from './LookPreview.svelte'
  import { syncSummary } from './syncText'

  let {
    look: startLook,
    onlook,
    onback,
  }: {
    look: Look
    onlook?: (look: Look) => void
    /** Given in the popup, where the settings are opened over the list. */
    onback?: () => void
  } = $props()

  const live = liveState()
  const time = clock()
  const names: Record<Look, string> = { pocket: 'Pocket', lookout: 'Lookout' }
  const clocks: { value: Clock; label: string }[] = [
    { value: '24h', label: '24-hour' },
    { value: '12h', label: '12-hour' },
  ]

  let look = $state(untrack(() => startLook))
  let hours = $state<Clock>('24h')
  void loadClock().then((stored) => (hours = stored))
  let url = $state('')
  let token = $state('')
  let changing = $state(false)
  let busy = $state(false)
  let error = $state<string | null>(null)

  const server = $derived(live.current?.server ?? null)
  const summary = $derived(live.current ? syncSummary(live.current, time.now) : null)

  /** The address as typed, or null when it is not an http(s) URL. */
  function normalized(address: string): string | null {
    try {
      const parsed = new URL(address.trim())
      if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') return null
      // the API's own /v1 is added when asking, so an address copied with it still works
      return (parsed.origin + parsed.pathname).replace(/\/+$/, '').replace(/\/v1$/, '')
    } catch (reason) {
      if (reason instanceof TypeError) return null
      throw reason
    }
  }

  async function run(action: () => Promise<unknown>) {
    error = null
    busy = true
    try {
      await action()
    } catch (reason) {
      error =
        reason instanceof Offline
          ? 'The server could not be reached. Check the address. (SERVER-OFFLINE)'
          : reason instanceof Error
            ? reason.message
            : String(reason)
    } finally {
      busy = false
    }
  }

  /** Checks the token with the server and gives the name the server knows it by. */
  async function checked(address: string): Promise<string> {
    const answer = await request({ url: address, token: token.trim() }, 'GET', '/v1/token')
    if (answer.status === 401) throw new Error('The server refused this token. (SERVER-TOKEN)')
    const name = (answer.data as { name?: unknown } | null)?.name
    if (answer.status !== 200 || typeof name !== 'string') {
      throw new Error(`This is not a Lapinette server. (SERVER-${answer.status})`)
    }
    return name
  }

  async function connect() {
    const address = server?.url ?? normalized(url)
    if (address === null) {
      error = 'Enter the server address, like https://example.com/lapinette'
      return
    }
    if (!token.trim()) {
      error = 'Paste the token made on the server'
      return
    }
    // asked first thing, while the click still counts as the user's
    const allowed = chrome.permissions.request({ origins: [originPattern(address)] })
    await run(async () => {
      if (!(await allowed)) {
        throw new Error(`${NAME} needs permission to reach this server. (SERVER-PERMISSION)`)
      }
      const name = await checked(address)
      await send({
        type: server ? 'token' : 'connect',
        server: { url: address, token: token.trim(), name },
      })
      url = ''
      token = ''
      changing = false
    })
  }

  function disconnect(address: string) {
    return run(async () => {
      await send({ type: 'disconnect' })
      await chrome.permissions.remove({ origins: [originPattern(address)] })
    })
  }
</script>

<header class:page={!onback}>
  {#if onback}
    <button type="button" class="plain square" title="Back" aria-label="Back" onclick={onback}>
      <Icon name="arrow-left" />
    </button>
  {/if}
  <h1>Settings</h1>
</header>

<div class="looks" role="radiogroup" aria-label="Look">
  {#each looks as option (option)}
    <label title={names[option]}>
      <input
        type="radio"
        name="look"
        value={option}
        aria-label={names[option]}
        bind:group={look}
        onchange={() => {
          void chooseLook(option)
          onlook?.(option)
        }}
      />
      <LookPreview look={option} />
    </label>
  {/each}
</div>

<section>
  <h2 id="clock">Clock</h2>
  <div class="segments" role="radiogroup" aria-labelledby="clock">
    {#each clocks as option (option.value)}
      <label>
        <input
          type="radio"
          name="clock"
          value={option.value}
          bind:group={hours}
          onchange={() => void chooseClock(option.value)}
        />
        <span>{option.label}</span>
      </label>
    {/each}
  </div>
</section>

<section>
  <h2>Server</h2>
  {#if server}
    <p class="address">{server.url}</p>
    {#if summary}<p class:error={summary.code} role="status">{summary.text}</p>{/if}
    <div class="line">
      <button type="button" disabled={busy} onclick={() => void run(() => send({ type: 'sync' }))}
        >Sync now</button
      >
      {#if onback}
        <button type="button" class="plain" onclick={() => void chrome.runtime.openOptionsPage()}>
          Change
        </button>
      {:else}
        <button type="button" disabled={busy} onclick={() => (changing = !changing)}>
          New token
        </button>
        <button type="button" disabled={busy} onclick={() => void disconnect(server.url)}>
          Disconnect
        </button>
      {/if}
    </div>
  {:else if onback}
    <button type="button" onclick={() => void chrome.runtime.openOptionsPage()}>
      Add a server
    </button>
  {/if}
  {#if !onback && live.current && (!server || changing)}
    <form
      novalidate
      onsubmit={(event) => {
        event.preventDefault()
        void connect()
      }}
    >
      {#if !server}
        <label for="url">Address</label>
        <input
          id="url"
          type="url"
          bind:value={url}
          placeholder="https://example.com/lapinette"
          autocomplete="url"
          spellcheck="false"
        />
      {/if}
      <label for="token">Token</label>
      <input id="token" type="password" bind:value={token} autocomplete="off" spellcheck="false" />
      <button type="submit" class="main" disabled={busy}>{busy ? 'Connecting…' : 'Connect'}</button>
    </form>
  {/if}
  {#if error}<p class="error" role="alert">{error}</p>{/if}
</section>

<style>
  header {
    display: flex;
    flex: none;
    align-items: center;
    height: 46px;
    margin-left: calc(var(--space-2) * -1);
  }
  .page {
    margin-left: 0;
  }
  h1 {
    margin: 0 0 0 var(--space-1);
    font-size: 16px;
    font-weight: 800;
  }
  .page h1 {
    margin-left: 0;
  }
  h2 {
    margin: 0 0 var(--space-2);
    color: var(--color-muted);
    font-size: 14px;
    font-weight: 500;
  }
  section {
    margin: var(--space-4) 0 var(--space-1);
  }
  p {
    margin: 0 0 var(--space-2);
  }
  .address {
    font-weight: 800;
    overflow-wrap: anywhere;
  }

  .looks {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--space-2);
  }
  .looks label {
    display: block;
    border-radius: var(--radius-card);
    padding: var(--space-1);
    background: var(--color-card);
    cursor: pointer;
  }
  .looks label:has(:checked) {
    box-shadow: 0 0 0 2px var(--color-accent);
  }
  .looks label:has(:focus-visible),
  .segments label:has(:focus-visible) {
    outline: 2px solid var(--color-text);
    outline-offset: 2px;
  }
  input[type='radio'] {
    position: absolute;
    width: 1px;
    height: 1px;
    opacity: 0;
  }

  .segments {
    display: grid;
    grid-template-columns: 1fr 1fr;
    border-radius: var(--radius);
    background: var(--color-field);
  }
  .segments label {
    display: grid;
    place-items: center;
    height: 32px;
    border-radius: var(--radius);
    color: var(--color-muted);
    font-weight: 800;
    cursor: pointer;
  }
  .segments label:has(:checked) {
    background: var(--color-button);
    color: var(--color-text);
  }

  form {
    display: grid;
    gap: var(--space-1);
  }
  form label {
    color: var(--color-muted);
  }
  form input {
    margin-bottom: var(--space-2);
    background: var(--color-entry);
    box-shadow: inset 0 0 0 1px var(--color-entry-edge);
  }
  .line {
    flex-wrap: wrap;
  }
  .error {
    margin-top: var(--space-2);
  }
</style>

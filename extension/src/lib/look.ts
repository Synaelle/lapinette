// SPDX-License-Identifier: GPL-3.0-or-later

// The look chosen in the settings. Both are dark and say the same things, they differ in their
// colours and in how the reminder that comes first is shown.

export const looks = ['pocket', 'lookout'] as const
export type Look = (typeof looks)[number]

// read by public/look.js before the first paint
const COPY_KEY = 'look'

const known = (value: unknown): Look => looks.find((look) => look === value) ?? looks[0]

function apply(look: Look): void {
  document.documentElement.dataset.look = look
  localStorage.setItem(COPY_KEY, look)
}

/** Applies the stored choice and keeps the paint-time copy in step. */
export async function loadLook(): Promise<Look> {
  const { look } = await chrome.storage.local.get('look')
  const chosen = known(look)
  apply(chosen)
  return chosen
}

export async function chooseLook(look: Look): Promise<void> {
  apply(look)
  await chrome.storage.local.set({ look })
}

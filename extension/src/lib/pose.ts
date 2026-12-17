// SPDX-License-Identifier: GPL-3.0-or-later

// What the bunny does when there is nothing to remember. It is picked at random once for as long
// as the browser runs, so it does not change each time the popup opens.

export const restingPoses = ['asleep', 'hiding', 'aside'] as const
export type RestingPose = (typeof restingPoses)[number]

export async function restingPose(random = Math.random): Promise<RestingPose> {
  // session storage goes when the browser closes
  const { pose } = await chrome.storage.session.get('pose')
  const kept = restingPoses.find((known) => known === pose)
  if (kept) return kept
  const picked = restingPoses[Math.floor(random() * restingPoses.length)] ?? restingPoses[0]
  await chrome.storage.session.set({ pose: picked })
  return picked
}

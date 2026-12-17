// SPDX-License-Identifier: GPL-3.0-or-later

/** The Lucide icons the pages use, bundled at build time (lucide-static/icons/<name>.svg). */
export const iconNames = [
  'arrow-left',
  'calendar',
  'circle-alert',
  'cloud-off',
  'plus',
  'settings',
  'sticky-note',
  'trash-2',
  'undo-2',
] as const

export type IconName = (typeof iconNames)[number]

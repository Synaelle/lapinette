// SPDX-License-Identifier: GPL-3.0-or-later

import { mount } from 'svelte'
import '../ui/theme.css'
import { loadClock } from '../lib/format'
import { loadLook } from '../lib/look'
import { restingPose } from '../lib/pose'
import Popup from './Popup.svelte'

// every time on the page is written in the chosen clock, so it is read first
const [look, resting] = await Promise.all([loadLook(), restingPose(), loadClock()])
mount(Popup, { target: document.getElementById('app') as HTMLElement, props: { look, resting } })

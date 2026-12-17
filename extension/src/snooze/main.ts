// SPDX-License-Identifier: GPL-3.0-or-later

import { mount } from 'svelte'
import '../ui/theme.css'
import { loadClock } from '../lib/format'
import { loadLook } from '../lib/look'
import Snooze from './Snooze.svelte'

await Promise.all([loadLook(), loadClock()])
mount(Snooze, { target: document.getElementById('app') as HTMLElement })

// SPDX-License-Identifier: GPL-3.0-or-later

import { mount } from 'svelte'
import '../ui/theme.css'
import { loadLook } from '../lib/look'
import Options from './Options.svelte'

const look = await loadLook()
mount(Options, { target: document.getElementById('app') as HTMLElement, props: { look } })

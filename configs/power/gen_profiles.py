#!/usr/bin/env python3
#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#
# Writes the power HAL configs of the performance profiles (Settings > System >
# Performance), one folder per SoC: <soc>/powerhint-<profile>.json.
#
#   python3 configs/power/gen_profiles.py
#
# Edit the tables here and run it again rather than editing the JSON by hand. The page
# in ExynosParts (PerfProfiles.java) shows the same numbers, so keep the two in step.
#
# Every profile writes its CPU and GPU caps once when the HAL starts (ResetOnInit, after
# boot completes): the kernel boots at Samsung's clocks and only the overclock profiles
# raise them. "Touch" is what INTERACTION holds while the screen is touched; "launch" is
# the app launch boost (full speed for that many ms). 9999999 means "the cap".
#
# Gaming: while a game is in front, Android sends the power HAL the GAME mode. GAME starts
# one GAME_<level> hint, the gaming level picked in Settings > System > Performance, which
# holds a clock floor until the game leaves the screen (libperfmgr ends the hints a hint
# started when that hint ends: patches/.../hardware/google/pixel). Init turns the level
# and the Gaming boost switch (persist.exynos.perf.game_level, persist.exynos.perf.gaming)
# into one exynos.perf.game.<level> property per level, true for the one in use; the HAL
# reads them each time a game comes to the front, so changing either needs no restart.
# A level never goes above the profile's caps: on a profile without overclock, the
# overclock levels hold Max, and Overclock 2 holds Overclock 1 on Overclock 1.

import json
import os

MAX = 9999999

SOCS = {
    # A30, A30s, A40
    'exynos7904': {
        'stock': (1586000, 1768000, 845000),
        'oc1': (1690000, 1976000, 1001000),
        'oc2': (1690000, 2080000, 1100000),
        'touch': {
            'light': (1014000, 1144000, 450000),
            'smooth': (1144000, 1352000, 676000),
            'fast': (1352000, 1560000, 845000),
            'max': (MAX, MAX, 845000),
            'oc1': (1586000, 1768000, 845000),
            'oc2': (1586000, 1768000, 845000),
        },
    },
    # A10, A20, A20e
    'exynos7884B': {
        'stock': (1352000, 1560000, 676000),
        'oc1': (1586000, 1768000, 845000),
        'oc2': (1690000, 2080000, 1001000),
        'touch': {
            'light': (1014000, 1144000, 450000),
            'smooth': (1144000, 1352000, 676000),
            'fast': (1248000, 1560000, 676000),
            'max': (MAX, MAX, 676000),
            'oc1': (1352000, 1560000, 676000),
            'oc2': (1352000, 1560000, 676000),
        },
    },
}

# profile: (app launch boost in ms, scheduler boost to the big cores, GPU clock held
# for launches, games and heavy blur; None = the GPU cap). Smooth is the old default
# powerhint.json, unchanged.
BOOST = {
    'light': (2000, False, 545000),
    'smooth': (5000, True, 676000),
    'fast': (5000, True, None),
    'max': (8000, True, None),
    'oc1': (8000, True, None),
    'oc2': (8000, True, None),
}

PROFILES = ['stock', 'light', 'smooth', 'fast', 'max', 'oc1', 'oc2']

# Gaming levels, in the order of the Settings page.
LEVELS = ['light', 'smooth', 'fast', 'max', 'oc1', 'oc2']


def game_floor(s, name, level):
    """The clocks a game is held at on this level with this profile (see the note at the top)."""
    want = {'light': s['touch']['light'], 'smooth': s['touch']['smooth'], 'fast': s['touch']['fast'],
            'max': s['stock'], 'oc1': s['oc1'], 'oc2': s['oc2']}[level]
    cap = s.get(name, s['stock'])
    return tuple(min(a, b) for a, b in zip(want, cap))

CPU0 = '/sys/devices/system/cpu/cpu0/cpufreq/'
CPU6 = '/sys/devices/system/cpu/cpu6/cpufreq/'


def node(name, path, values, default, reset=True):
    # libperfmgr gives the first value in the list the highest priority.
    values = sorted({str(v) for v in values} | {str(default)}, key=int, reverse=True)
    return {'Name': name, 'Path': path, 'Values': values,
            'DefaultIndex': values.index(str(default)), 'ResetOnInit': reset}


def action(hint, node_name, value, duration=0, enable=None):
    a = {'PowerHint': hint, 'Node': node_name, 'Duration': duration, 'Value': str(value)}
    if enable:
        a['EnableProperty'] = enable
    return a


def profile(soc, name):
    s = SOCS[soc]
    cap = s.get(name, s['stock'])
    nodes = [
        {'Name': 'TouchscreenEnable', 'Path': '/sys/class/sec/tsp/input/enabled',
         'Values': ['1', '0'], 'ResetOnInit': True},
        {'Name': 'KernelBatterySaver', 'Path': '/sys/module/battery_saver/parameters/enabled',
         'Values': ['1', '0'], 'ResetOnInit': True},
        {'Name': 'DoubleTapToWakeEnable', 'Path': '/sys/class/sec/tsp/cmd',
         'Values': ['aot_enable,0', 'aot_enable,1'], 'DefaultIndex': 0, 'ResetOnInit': False},
        # The caps: written once at start and never touched by a hint.
        node('CPULittleClusterMaxFreq', CPU0 + 'scaling_max_freq', [], cap[0]),
        node('CPUBigClusterMaxFreq', CPU6 + 'scaling_max_freq', [], cap[1]),
        node('GPUMaxClock', '/sys/kernel/gpu/gpu_max_clock', [], cap[2]),
    ]
    actions = [
        action('DOUBLE_TAP_TO_WAKE', 'DoubleTapToWakeEnable', 'aot_enable,1'),
        action('INTERACTIVE', 'TouchscreenEnable', 1),
        action('LOW_POWER', 'KernelBatterySaver', 1),
    ]
    games = {lv: game_floor(s, name, lv) for lv in LEVELS}
    gl = [g[0] for g in games.values()]
    gb = [g[1] for g in games.values()]
    gg = [g[2] for g in games.values()]
    if name == 'stock':
        # No touch boost on stock: the min-speed nodes are only there for games.
        nodes += [
            node('CPULittleClusterMinFreq', CPU0 + 'scaling_min_freq', gl, 208000),
            node('CPUBigClusterMinFreq', CPU6 + 'scaling_min_freq', gb, 208000),
            node('GPUMinClock', '/sys/kernel/gpu/gpu_min_clock', gg, 0),
            node('HMPBoost', '/sys/kernel/hmp/boost', [1], 0),
        ]
    else:
        touch = s['touch'][name]
        launch_ms, hmp, gpu_top = BOOST[name]
        gpu_top = gpu_top or cap[2]
        nodes += [
            node('CPULittleClusterMinFreq', CPU0 + 'scaling_min_freq', [MAX, touch[0]] + gl, 208000),
            node('CPUBigClusterMinFreq', CPU6 + 'scaling_min_freq', [MAX, touch[1]] + gb, 208000),
            node('GPUMinClock', '/sys/kernel/gpu/gpu_min_clock', [gpu_top, touch[2]] + gg, 0),
            # The scheduler boost is used by games on every profile.
            node('HMPBoost', '/sys/kernel/hmp/boost', [1], 0),
        ]
        sets = [
            ('INTERACTION', 0, touch[0], touch[1], touch[2]),
            ('LAUNCH', launch_ms, MAX, MAX, gpu_top),
            ('FIXED_PERFORMANCE', 0, MAX, MAX, gpu_top),
        ]
        for hint, ms, little, big, gpu in sets:
            actions += [
                action(hint, 'CPULittleClusterMinFreq', little, ms),
                action(hint, 'CPUBigClusterMinFreq', big, ms),
                action(hint, 'GPUMinClock', gpu, ms),
            ]
            if hmp:
                actions.append(action(hint, 'HMPBoost', 1, ms))
        actions.append(action('EXPENSIVE_RENDERING', 'GPUMinClock', gpu_top))
    # GAME starts the level in use; each level is its own hint because a hint may set a
    # node only once. The scheduler boost is for every level but Light.
    for lv in LEVELS:
        hint = 'GAME_' + lv.upper()
        actions.append({'PowerHint': 'GAME', 'Type': 'DoHint', 'Value': hint,
                        'EnableProperty': 'exynos.perf.game.' + lv})
        g = games[lv]
        actions += [
            action(hint, 'CPULittleClusterMinFreq', g[0]),
            action(hint, 'CPUBigClusterMinFreq', g[1]),
            action(hint, 'GPUMinClock', g[2]),
        ]
        if lv != 'light':
            actions.append(action(hint, 'HMPBoost', 1))
    return {'Nodes': nodes, 'Actions': actions}


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    for soc in SOCS:
        os.makedirs(os.path.join(here, soc), exist_ok=True)
        for name in PROFILES:
            path = os.path.join(here, soc, 'powerhint-%s.json' % name)
            with open(path, 'w') as f:
                json.dump(profile(soc, name), f, indent=4)
                f.write('\n')
            print(path)


if __name__ == '__main__':
    main()

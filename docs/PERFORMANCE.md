# Performance

## 1.3.0 on the phone

Motorola Edge 50 Neo, Android 16, release build, 79 apps, one run on 2026-12-08 with the same
script as the earlier versions, Still not the default launcher.

| Measure | 1.2.0 | 1.3.0 |
|---|---|---|
| Cold start, median of 8 (`am start -W`) | 157 ms (141 to 185) | 177 ms (170 to 199) |
| CPU, idle on home, 60 s | 30 ms | 20 ms |
| Frames drawn in those 60 s | 2 | 2 |
| Memory, TOTAL PSS, first reading | 210 MB | 178 MB |

Cold start was about 20 ms slower; the cause has not been examined. Memory readings on this
phone swing widely. The running countdown was not measured for 1.3.0.

## On a phone: 1.0.0, 1.1.0 and 1.2.0

Motorola Edge 50 Neo, Android 16, release builds, 78 apps, one run each on 2026-12-07,
with the phone charging and Still **not** the default launcher.

| Measure | 1.0.0 | 1.1.0 | 1.2.0 |
|---|---|---|---|
| Cold start, median of 8 (`am start -W`) | 158 ms (153 to 172) | 156 ms (145 to 235) | 157 ms (141 to 185) |
| CPU, idle on home, 60 s | 20 ms | 20 ms | 30 ms |
| Frames drawn in those 60 s | 2 | 2 | 2 |
| CPU, Focus timer on screen, 60 s | not measured | 1270 ms, 122 frames | 1340 ms, 122 frames |
| Memory, TOTAL PSS, first reading | 279 MB | 252 MB | 210 MB |
| Memory, TOTAL PSS, a few minutes later | 131 MB | 119 MB | not measured |

Memory on this phone is mostly graphics buffers (68 to 78 MB in the later reading) and swings
widely between readings, so it shows no meaningful difference between the versions. It is
far higher than on the emulator below. On the phone the Focus timer draws about two frames a
second. On the Android 17 emulator, temporary logging showed one draw of the figures and one
frame per second, so the second frame appears to be specific to the phone; its cause is not
known. Warm start, search latency, dropped frames while
dragging the letter rail, the cost of reading shortcuts while typing, and battery were not
measured.

## Emulator baseline (version 1.0.0)

Measured 2026-11-29 on the release build (R8 and resource shrinking). A last fix to how
Still detects whether it is the default launcher (one system query when a screen resumes)
came after these runs; they were not repeated.

## Read this first

All figures come from an **x86_64 Android 17 (AOSP) emulator** with 4 host cores, KVM and
**software rendering** (SwiftShader), in a 1080×2400 profile. They are **not phone numbers**.
Software rendering inflates start-up times and drawing CPU, and the app was measured as
sideloaded (compiler filter `verify`, no baseline profile). Use these as a baseline for
spotting regressions. An empty one-screen app on the same emulator shows the platform's floor.

Reproduce:

```sh
scripts/make-probe-apps.sh 150   # brings the device to about 162 launchable apps
scripts/measure.sh               # needs a second home app installed
```

## Size

| | |
|---|---|
| Release APK, 1.0.0 | 75,918 bytes (about 74 KiB) |
| Release APK, 1.2.0 | 216,238 bytes (about 211 KiB); the two bundled fonts are most of the increase |
| Debug APK | 987,611 bytes |
| Release APK, 1.3.0 | 237,482 bytes (about 232 KiB) |
| Runtime libraries | Kotlin standard library only |
| Permissions | none |

## Start-up (`am start -W`, TotalTime, median of 10; 162 apps)

| Start | Still | Empty app |
|---|---|---|
| Cold (process killed) | 1733 ms (1475 to 2460) | 1575 ms (1470 to 2151) |
| Warm (process alive, activity recreated) | 1349 ms (535 to 1984) | not measured |
| Hot (returning home) | 114 ms (61 to 156) | not measured |

* Cold start was 75 to 160 ms above the empty app in three runs (medians 1691 vs 1562,
  1620 vs 1545, and, in the table, 1733 vs 1575 ms). The ranges overlap; almost all of the
  time is platform and emulator cost.
* **Warm start is noisy here.** An earlier run of the same script had a median of 758 ms
  (563 to 1642). Do not rely on this figure; measure on a real device.
* Hot start, the usual "press home" case, had medians of 114 to 162 ms across three runs.

## Memory (`dumpsys meminfo`, TOTAL PSS)

| State | Still |
|---|---|
| Idle on home, 20 to 30 s after a cold start | 26.2 to 26.6 MB (RSS about 157 MB) |
| Searching, keyboard open | 17.5 MB * |
| All apps open and scrolled, 163 apps, text only | 18.0 to 18.2 MB * |
| All apps scrolled, icons on | 26.1 MB * |
| Back home afterwards | 18.0 MB (icons off), 25.7 MB (icons on) * |
| Empty app, idle | 14.0 to 14.6 MB |

\* One sequential run. The drop below the first reading is probably start-up memory being
reclaimed later; it does **not** mean that searching saves memory. The fair reading is
that Still sits at roughly 18 to 27 MB PSS and that text-only search adds nothing measurable.
Icons cost about 8 MB in that run. The icon cache is capped at 3 MB of bitmaps and is
cleared when Android reports that the UI is hidden.

## CPU, drawing and background work

| Measure | Result |
|---|---|
| CPU, idle on home, 60 s | 10 to 20 ms |
| Frames drawn, idle on home, 60 s | 1 (the clock's minute change) |
| CPU, Focus timer visible, 60 s | 780 ms, 61 frames |
| CPU, Focus session with screen off, 30 s | 0 ms |
| Services / jobs / alarms / wake locks | 0 / 0 / 0 / 0 |

CPU time comes from `/proc/<pid>/stat` (10 ms resolution). The visible Focus countdown
redraws once a second; about 13 ms per frame is mostly software rendering. It stops
whenever home is not in the foreground. (The Focus rows were measured before a final
two-line accessibility-id fix and a scroll-reset change, neither of which touches the timer.)

## Search and app discovery (162 apps)

Timed with temporary log statements in a throwaway release build, then removed.

| Measure | Result |
|---|---|
| Filtering per keystroke (excludes drawing) | typically 0.17 to 0.27 ms; worst of 15 samples 2.1 ms |
| Full app-list scan, background thread, 5 cold starts | 101 to 142 ms after the first; 299 ms right after install |

The unit test `searchingManyAppsIsFast` measured 1.7 ms per search over 2,000 apps on the
host JVM. Keystroke-to-screen latency and frame jank were not measured: software rendering
would make them meaningless.

## Battery

**Not measured.** An emulator has no meaningful battery model. The evidence available is
indirect: near-zero idle CPU, no background components, and nothing running with the
screen off. No claim is made about battery life or overall Android performance.

## 1.4.0 on the phone

Motorola Edge 50 Neo, Android 16, after `cmd package compile -m speed`; lock not enabled.

| Measure | 1.3.0 | 1.4.0 |
|---|---|---|
| Cold start, median of 8 | 177 ms | 186 to 198 ms over four runs |
| Return to Still from another app | not measured | about 58 ms |
| Idle CPU over 60 s | 20 ms | 20 to 40 ms |
| PSS (varies with graphics buffers) | 178 MB | 175 to 268 MB |

Forced compilation did not improve cold start, and the lock code made it slightly slower.
The cost of the lock during a block, and battery life, were not measured.

## 1.5.1 on the phone

Same phone, after `cmd package compile -m speed`, with Still as the default home and the
lock off. Home now also redraws its clock once a minute while it is on screen.

| Measure | 1.5.1 |
|---|---|
| Cold start, six runs | 180 to 193 ms |
| Return to Still from the clock app, hot | 33 to 42 ms |
| Idle CPU over 60 s | 30 ms |
| PSS (varies with graphics buffers) | 158 to 201 MB |

The lock's cost during a block, and battery life, are still not measured.

## 1.6.0 on the phone

Home with the Outlook calendar and Todoist widgets showing: idle CPU 60 ms over 60 s (1.5.1,
without widgets: 30 ms), PSS 142 MB. Start-up time was not re-measured.

## 1.7.x

Not measured: idle CPU with the calendar card was not recorded before the phone was unplugged.

## What keeps it light

Written for 1.0.0 to 1.2.0. Since 1.3.0 home is rebuilt on every resume and change, and the
notes below about the dot clock and Focus no longer apply.

* Plain framework views; no Compose, AppCompat or AndroidX.
* One full app scan per process. Package callbacks re-query only the changed package.
* Search is a linear scan over labels that are normalised once.
* Search views exist only while search is open.
* Icons are off by default, decoded only for visible rows, and cached in a bounded LRU.
* Home is rebuilt only when what it shows has changed.
* The dot clock redraws on the system minute tick, and listens only while visible. The
  battery receiver is registered only while a battery line is visible.
* Focus is two timestamps. No service or alarm; expiry is computed when it is next read.

## 1.8.0

The lock changed from accessibility events to reading usage events every 400 ms, in a
foreground service that exists only while a block or Pomodoro is on and the screen is on.
Between blocks there is no service. **Battery use during a block has not been measured**, and
the start-up and memory figures above were not repeated for this version.

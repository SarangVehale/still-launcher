# Testing

* **Unit tests (131):** search matching and ordering, block and Pomodoro timing, pause and resume, routines,
  history, streaks and parachutes, the automatic theme, music apps, the daily tally, calendar
  arrangement, statistics periods, banking-app detection, filtering, key resolution, backup validation and fuzzing, long breaks, the screens shut during a block, and figures.
* **Manual and scripted checks** (`scripts/ui.py`, driven over adb; its labels predate 1.3.0) on AOSP emulators:
  Android 17 at 1080×2400 and Android 8.0 at 480×800.

**The 2.17.0 release build**, 21 December 2026:

| Checked | Where | Result |
|---|---|---|
| End signal with the screen off and deep idle forced, battery reported as unplugged | LG, Android 10 | Delivered at the set second |
| The same, with Alarms & reminders allowed | Moto Edge 50 Neo, Android 16 | Delivered at the set second, listed as allowed by the permission |
| Opening Settings during a block | LG | Returned to Still |
| The bunny on a calendar stamp | LG | Pass |
| Focus, Allowed, Stats and Settings at both sideways rotations | Moto | No crash, nothing off screen; Focus shows the bunny beside the figures |
| Every control on Focus, Allowed and Stats has a name and is at least 48 dp | Moto | Pass, measured again for 2.17.1 from the views' real bounds |
| Dock, Join button and setup note on Home at 48 dp (2.17.1) | Moto, LG | Pass; the note still opens the timer |
| Words moved into string resources: the text of the Focus tab, the Pomodoro panel, the parachute sheet, every Settings section, Allowed, Stats and a block (running, paused, break, ending), before and after | LG | Identical, apart from a count that my own test blocks changed |
| Quick Settings tile pressed from another app: started a block (Settings was sent back to Still), paused, resumed and paused again; the open Still followed each change; the block was ended during a break | LG (Android 10) | Pass. `cmd statusbar click-tile` reaches the tile only while Quick Settings is listening, so later presses were not delivered |
| The same tile pressed with Settings in front: started a block, the lock service ran and Settings was sent back to Still; ended at the break | Moto (Android 16) | Pass for starting. Pausing and resuming by tile were not tried there, and a press by hand with the panel open was not tried on either phone |
| Scheduled block: routine set for 16:45 to 17:00 on a Tuesday, Settings in front, the screen on and kept on while plugged in | Moto (Android 16) | The exact alarm was set (allowed by permission), the block started at 16:45 from the background and Still came to the front; it ended at 17:00 by itself. Screen-off on Android 12 and later was not tried |
| Android's per-app language set to Marathi (`cmd locale set-app-locales`), then cleared | Moto (Android 16) | The Focus tab changed to Marathi and went back; the language is chosen by Android, not by a picker in Still |
| Scheduled block: routine 1 set for 14:45 to 15:15 on a weekday, another app in front, screen off from 14:38 | LG (Android 10) | Started by itself at 14:45 with the screen still off; the lock service was running at 14:46; waking the phone showed Still in front. The Android 16 run is listed above |
| Pomodoro panel's Scheduled blocks entry turns the Routines tab on and opens it | LG | Pass |
| Launcher shortcut registered (`dumpsys shortcut`) | LG | Present; not pressed, as it can only be started by a launcher |
| The dock in a running block | LG | Pass for names. An earlier note here gave its icons as 33 dp tall; that was a clipped reading, and the tabs are 62 dp and the dock 56 dp tall |
| A second list of allowed apps ("Study", Calculator removed): a block started with it turned Calculator away and let Maps through; the list could not be switched, added or deleted while the block was paused or at the break; deleting it restored the default | LG (Android 10) | Pass. A list given to a routine, and lists on the Moto, were not tried |
| A label ("thesis") on a block: a 3-minute block showed "thesis 3 min" under By label in Stats Focus; a block paused before its first full minute counted as 0 minutes, as time is counted in whole minutes, and showed nothing | LG | Pass; the label stays in Still's saved names, which have no way to remove one |
| Hindi, Marathi and Japanese, forced with a throwaway build that was not committed: Focus, the Pomodoro panel, Allowed and Stats Focus in all three, Settings and one subpage in Marathi | LG | Read cleanly after two fixes (the block status word was still English; Devanagari vowel signs under weekday letters were cut off). The Moto's per-app language setting was not tried, as it was locked, and the translations have not been read by a native reader |
| Spanish, French, German, Portuguese, Italian, Russian, Chinese, Korean, Indonesian and Turkish | Not yet tried on a phone | Every string and plural is present in each language (479 strings, 6 plurals, same placeholders). They have not been seen on a screen or read by native readers |
| Language files: the format reader (9 unit tests: placeholders, stray `%`, escapes, size, bad headers, unknown names), and all 13 built files read by the app's own reader (`RealPacksTest`); the release APK carries English only (`check-apk.sh` fails on any other language) | Unit tests, and the APK checks | Passed. **Adding a file through Settings, switching and removing it, plural forms on a screen, and the screens redrawing after a change have not been tried on a phone**: neither phone was reachable |
| A tablet-sized screen, made by the LG reporting 1440x2560 at 320 dpi (720 dp wide): Focus, Allowed, Stats Focus and Settings upright, and Focus, Allowed and Stats Focus sideways; then reset | LG | Readable and uncut, in the two-column layout; some Stats tiles stretch tall with space around the text. Not a test on a tablet or a Chromebook |

The chime itself was not listened for, and the phones were on USB. A phone on silent plays nothing by design, and on the LG Do Not Disturb hides the ringer mode, so the chime was not tried there. Not tried: the desk clock turning with the phone on a charger (it follows the motion sensor, which adb cannot set), TalkBack, and battery drain.

**The redrawn bunny and rotation**, after 2.16.0, 21 December 2026:

| Checked | Where | Result |
|---|---|---|
| All six scenes, in the light and dark themes | Android 17 emulator | Pass |
| Focus, Allowed and Stats at both sideways rotations | LG LM-X525 | Pass, no crash |
| Settings sideways, and the desk clock sideways while unplugged | LG | Pass |
| Bunny beside the figures on the sideways Focus tab | LG | Pass |
| Keep the screen on: idle timer, running focus, paused, and the setting off, with a 15 s screen timeout | LG | Sleeps, stays on, sleeps, sleeps |
| Idle bunny recorded at its final frame rate | LG | Breathes, blinks and hops |
| Processor time a minute on the idle Focus tab, old bunny then new | LG | 4.9 s, 9.1 s |

Rotation on the Motorola was tried after 2.17.0 (see above); the desk clock turned while on a charger was not. Processor figures elsewhere in this file that were
taken with animations off leave the bunny out.

**Version 2.16.0 and the fixes after it**, 21 December 2026:

| Checked | Where | Result |
|---|---|---|
| Blocking, long break and session card | Moto Edge 50 Neo, Android 16 | Pass |
| The same on 32-bit, Android 10 | LG LM-X525 | Pass |
| End signal with the screen off and idle forced, on USB | Moto | On time |
| Alarms in forced deep idle without Alarms & reminders | Android 17 emulator | The exact one is held back; the backup may come up to three quarters of the wait late |
| The same with it allowed | Emulator | An exact alarm, not held back; the chime on time and once. The emulator never suspends, so this does not show a sleeping phone |
| Allowing it during a block, and taking it away during a break | Emulator | The pending alarm changed at once; the block was kept |
| Alarm and Default apps screen on Android 10 | LG | Exact alarm set; the screen is shut after a second fix |
| Repeating signal, screen off, at the end of a focus time and of a session | Emulator | 11 signals, 6 seconds apart |
| Restart during a block | Emulator | The block carried on |
| Text at twice the size, a tablet size, right-to-left | Emulator | Pass after one fix in the Pomodoro panel; some values sit unevenly right-to-left |
| Names on the Focus timer settings page | Emulator | Every touch target has one. TalkBack itself not tried |
| Settings opened beside Still, and in a freeform window, during a block | Emulator | Back to Still |
| Tapped notification, floating video window and split screen, with a local test app | Emulator | Back to Still; the floating window stays until tapped |
| Adding a widget, keeping it over a restart, removing its app | Emulator | Pass |
| Processor time in 60 s: home with no block, running timer, home during a block, screen off during a block | Emulator, software rendering, animations off | 0.02 s, 1.0 s, 0.9 s, 0 s |
| 8,000 random events | Emulator | No crash and no freeze in Still |

Not done for this version: battery drain and the end signal on a phone on battery, sound by ear,
widgets from real apps, TalkBack and phones from other makers.

**Versions 2.8.0 to 2.8.2** on an Android 17 foldable emulator: the timer idle, running, paused
and in a break, waiting for play after a break, the Pomodoro sheet, allowed apps during a block,
Settings, the desk view, and the outer, tabletop, book and short-screen layouts. With sound on
(2.8.2), the chime's player started, unmuted, after a focus time and after a break.

**Version 2.8.2** on the Moto Edge 50 Neo (Android 16), one round of ten minutes: start, Do Not
Disturb on, the desk view sideways, a pause that held the time for over half a minute, the Play
Store started while paused and not staying in front, resume, and the block ending by itself with
the chime's player started and Do Not Disturb off. Nobody listened for the chime. Breaks were not
run on the phone.

**Version 2.15.3** on Android 17 and 8 emulators, after removing the task affinity: one home screen and
one task, Settings opens and Home leaves it, a block still turns Settings away, and on Android 17 the link
wait still opens the linked screen.

**Version 2.15.2**, measured against Android's
[core app quality guidelines](https://developer.android.com/docs/quality-guidelines/core-app-quality)
on the foldable emulator:

| Area | Result | How |
|---|---|---|
| Screen reader labels | Pass | Every touch target on each main screen has a name |
| Touch targets of 48 dp | Partly | Measured on both phones for 2.17.1 from the views' real bounds. Under 48 dp: the date line, the "+" that adds an event, and the dock on a phone under 700 dp tall (40 dp wide) |
| Text at twice the size with a large display | Pass | No names cut off; Stats shortens its app list to keep the chart |
| Killed by Android with Settings, a sheet or a tab open | Pass | Comes back to the home screen; a block's process is kept alive |
| Fold, unfold and rotate with Settings open | Pass | No crash |
| Cold start | Pass | 1.5 to 1.8 s, software rendering |
| Link through the wait | Pass | Rerun on this build |

**Version 2.15.1**, the check before it goes on a phone:

| Area | Result | How |
|---|---|---|
| A link from another app, app with a wait | Pass | Stand-in app on Android 17 and 8: the wait appears; Open leaves the linked screen in front; Not now, Back and Home go home; screen off and on keeps the wait |
| Breaks on time while the phone sleeps | Pass | Forced deep sleep on the emulator: the buzz came within a second of the break being due |
| Updating from 2.9.0 during a block | Pass | The block carried on, the home apps and history were kept, Calculator, Gmail and Outlook were added once |
| Android 8 (oldest supported) | Pass | Setup, block, Settings turned away, break, Stream sound, bunny, link wait |
| Random input, 20,000 events on each of Android 17 and 8 | Pass | No crash and no freeze in Still |
| Processor time, 60 s | Measured | Home screen 0.06 s; running timer 6.4 s with the bunny moving, 1.0 s with animations off (software rendering) |
| Real links, Motorola's background rules, sound and buzz by feel, battery | Phone only | |
| Picture-in-picture, split screen, a notification tapped during a block | Phone only | |
| Restoring a backup saved by 2.9.0 | Pass | Saved from 2.9.0, app removed, restored into 2.15.1: all 60 settings the same, Calculator, Gmail and Outlook added to the allowed list |

**Version 2.15.0** on the foldable emulator: the attempts to get out of a block listed in the security
review, a reboot during a block, the month calendar with sample days, and 15 rounds on a narrow screen.
Unit tests cover deeply nested backup files and
how many rounds fit in 12 hours. The wake receiver's check of the alarm's action was verified by reading
the code, not by waiting for the alarm in a killed process.

**Version 2.14.0** on the foldable emulator: the recorded Stream sound started with a block, stopped on
pause, came back on resume and stopped when the block ended. Not checked: how it sounds, and how smooth
the loop is to the ear.

**Version 2.13.0** on the foldable emulator: an app with a wait, launched from outside Still with no
service running, came back to its wait, including after six minutes with Still behind; after the wait, a
visit to another app and back did not ask again, and going home first did. All six bunny scenes were
captured and the animation seen to move. A new sound started during a block. Not checked: a tapped link or
notification on a real phone, and how the sounds come across to the ear.

**Version 2.12.0** on the foldable emulator with no exact-alarm permission in the APK: the alarm
manager listed an exact alarm (listener) and an idle-safe one for the end of the focus time; the
exact one fired within a millisecond of its time, the break began and the end-of-round buzz was
recorded as an alarm vibration. Deep idle with the screen off for long was not tried.

**Version 2.11.0** on the foldable emulator: the Settings list, its summary lines, and the Focus
timer, Permissions and Appearance pages. Hosted widgets were not tried: the recolouring is
written for Android 12 and later and has not been seen on a widget.

**Version 2.10.0** on the foldable emulator, with stand-in calculator, mail and music apps: a new
install allows the clock, calculator, Gmail and Outlook; the block screen shows the parachute count
and a music button; paused, it offers skip and opens the phone; a focus time that ends shows the
break countdown; the Music switch saves on one tap and its list opens; an app with a wait,
opened by `am start` from outside Still, sent the phone back to Still and its wait. Not tried on
the real Recents screen, the buzz, or a phone.

**Version 2.9.0** on the foldable emulator, with access taken away: each disclosure appears, backing
out grants nothing, agreeing opens the calendar pop-up or Android's switch, and the policy link
opens a browser. A block sent an opened gallery app back home. Not tried on a phone.

**Version 2.8.3:** unit tests, lint and the APK checks. The call notification fix has not been
tried on a device.

**Version 1.9.0** on an Android 17 emulator at 1200×2670: statistics for a day, week, month and
year, touching a bar and stepping back, upright and sideways; the desk view in focus and in a
Pomodoro break, plugged and unplugged (screen held on only when sideways and charging), Apps and Slide to
exit from it, and the screen released afterwards. Not tested: Android 8, the Follow phone theme
in the desk view, and long runs on a real stand.

**Version 1.9.0** on a Motorola Edge 50 Neo (Android 16), with a one-minute block: YouTube sent
back, WhatsApp opened, Do Not Disturb and the lock on and off with the block, the desk view
sideways. The sideways turn was forced through the rotation
setting with the charger simulated as unplugged; turning the phone by hand on a charger was not
tried.

**Version 2.0.0** on an Android 17 emulator: a block with the overlay permission absent, with
other apps sent back, after 40 seconds away and after the process was killed; a stand-in "Test
Bank" app listed and opening; adding and moving a dock app in Settings; the plain wallpaper,
which then showed behind the app during a swipe home.

**Version 2.1.0** on the Moto Edge 50 Neo: a one-minute block with YouTube sent back and WhatsApp,
Firefox and a payment app opening; a test notification held during a block and returned after it, with
Do Not Disturb on and then off; YouTube and Reddit opened from Still leaving no card in recent apps while
Clock did; the security checks in [SECURITY_REVIEW.md](SECURITY_REVIEW.md).

The table below was run on version 1.0.0.

| Checked | Android 17 | Android 8.0 |
|---|:-:|:-:|
| Default home, launching, swipe-down search, All apps | ✓ | home and search |
| Keyboard opens, Back steps, recents, Go key | ✓ | |
| Install, update, disable, uninstall while running | ✓ | |
| Focus: filtering, persistence, confirm, timed expiry, locked settings | ✓ | |
| Focus: unlimited, 10-second exit delay | | ✓ |
| Customisation, greyscale icons, double tap, swipe up | ✓ | |
| Backup, reset, restore, invalid file | ✓ | |
| 8 apps at largest text, overflow scrolling, home limit | | ✓ |
| Reorder, remove, open single match | | ✓ |
| Add to home from search, landscape | ✓ | |
| In-app **Set as default launcher** flow | ✓ | ✓ |
| Gesture navigation: home and back swipes, app list clears the handle | ✓ | |

**Version 1.1.0:** on emulators, shortcuts in search and the touch-and-hold menu, Focus
timer, filtering and exit question, new settings rows and landscape home (Android 17); home,
letter rail and search (Android 8.0). On a Motorola Edge 50 Neo (Android 16), not set as
default: home, letter rail, All apps, search and maker labels.

**Version 1.2.0:** on emulators, home, Focus start, countdown, slide and confirm, settings,
the touch-and-hold menu, all three themes, several accents, both bundled fonts and the clock
styles (Android 17); home, Focus start, Paper theme, search and the compact layout (Android
8.0). On the phone: home, search, letter rail and Focus in Graphite.

**Version 1.8.0** on an Android 17 emulator: every tab upright and sideways; a block with
Settings, Chrome and YouTube sent back and Clock opening; the lock after screen off, process
kill, a restart and an update; calls allowed from anyone in Still's own Do Not Disturb rule,
with the phone's own rule unchanged; another app's notification held and returned; swipe to
allowed apps; theme by time; parachute buttons; the Routines switch; an incoming phone call
ringing over the lock; and an app with a call notification allowed to show its screen. 
**Version 1.8.0** on a Motorola Edge 50 Neo (Android 16), with a one-minute block: YouTube,
Android Settings and Google Pay (not on the allowed list) were sent back; WhatsApp and Firefox
opened; swipe left listed the allowed apps; Still's Do Not Disturb rule let calls and messages
from anyone through; the block ended on time and YouTube opened again. Payments with Google Pay
worked outside a block with usage access and display over apps allowed. Notification access was
not allowed there, so holding notifications is untested on the phone, as are a real incoming
call, a restart and battery use during a block.

**Version 1.7.1** on the phone, with one-minute blocks and the lock on: YouTube, WhatsApp and
Settings were sent back; Outlook and Microsoft Authenticator (including its "confirm it's you"
screen) stayed; Do Not Disturb went on and off with the block; the lock stayed on through an
update. A call during a block, a reboot and a routine were not tried on the phone.

**Version 1.7.0**: the calendar card, its permission request and swipes over a long list on an
Android 17 emulator with
sample events; installed on the phone, where calendar access had not yet been allowed.

**Version 1.6.0** on the same phone: the dock layout, adding the Outlook calendar and Todoist
widgets, and scrolling inside one. Removing, resizing and reordering widgets were not tried.

**Version 1.5.1** was installed on a Motorola Edge 50 Neo (Android 16): five tabs, home favourites, bag packing and the Until time. The phone lock has not been tried there.

**Version 1.5.0**, on emulators (Android 17 at 1200×2670, and Android 8): all five tabs,
adding a home app, the calculator, pause, rename, notification and screen-off gestures, a
block with the lock on, a Pomodoro with its break (lock and Do Not Disturb off, then on again),
and quick flicks on the slider. Not tested: this version on the phone,
hiding and unhiding an app, the next-alarm line, backup and restore on a device.

**Version 1.4.0**, phone lock, on an Android 17 emulator: Settings, Chrome, recents and the
uninstaller bounced; clock and messages stayed; an incoming call could be answered; the block
released itself and Do Not Disturb cleared while another app was in front; a routine started on
time while Settings was open; the lock held after a reboot; sound played behind a bag app and
stopped on exit. Not tested: the lock on the phone itself, typing with an on-screen keyboard,
Pomodoro breaks with the lock on, Android 8.

**Version 1.3.0:** on emulators, start, +15, bag-only search, parachute exit, wheel, custom
time, Pomodoro and a break, a routine starting and staying ended, completion, tower and
statistics (Android 17); all tabs, the locked screen and exit on the compact layout (Android
8.0). On the phone: the four tabs, app picker, tower, search and settings; **no block was run
on the phone.**

The 1.0.0 to 1.2.0 notes above describe the earlier list-based home screen.

**Not tested:** backup and restore of 1.3.0 data on a device (the format has a unit test), gestures and shortcuts with Still as the default on a physical phone, other
manufacturers' Android skins, tablets, work profiles, right-to-left languages, and TalkBack
itself.

## Battery, 29 December 2026

Run on the LG (LM-X525, Android 10, 3500 mAh) on a USB lead, with the code that became 2.19.0. Each case ran
for 60 seconds with the same brightness and the same screen in front, and was repeated. For the first
runs the phone was made to report discharging with `dumpsys battery unplug` (undone with `dumpsys battery
reset`) and its statistics were cleared with `dumpsys batterystats --reset`. Processor time is read from
`/proc` for Still's threads and for the system server, frames from `dumpsys gfxinfo`, and the battery
current from `/sys/class/power_supply/battery/current_now`. `scripts/battery-measure.sh` does the reading.
Identical runs differed by 20 mA or more in current, because the charger's share moves, so the current
is only a rough check and the processor time is what the comparisons rest on.

| Case | Still's processor time a minute | Notes |
|---|---|---|
| Screen off, idle or in a block | 0 ms | Nothing runs. The phone's own history shows about 17 mA asleep. |
| Home tab, nothing running | 30 ms | |
| Another app in front, wait check on | 160 to 220 ms | The system server used the same 2.3 to 3.1 s with the check on or off, so the check adds nothing measurable there. |
| Block, sideways as the desk clock | 1.1 to 1.4 s | Lock check every 0.4 s and the clock once a second. |
| Focus tab, bunny moving, drawn at full size | 10.2 to 10.4 s | 8.6 frames a second, about 24 ms each, mostly in the drawing thread. In a block it was 13.4 to 15 s. |
| The same with frames every 250 ms | 6.4 s | Cost follows the number of frames. Not adopted. |
| The same, drawn small into a bitmap and enlarged | 7.3 to 7.4 s | |
| The same, resting after 12 s and stirring 4 s a minute | 0.47 to 0.49 s | What 2.19.0 does. 27 frames a minute against 425. A touch or key press set it moving again for 12 s (56 frames in 14 s), then 0 frames. |
| Running block, portrait, the same | 1.76 to 1.79 s | Against 13.4 to 15 s before: the clock's own second-by-second update and the lock check. |
| A break with Animate the bunny off | 0.17 s | In a focus round with system animations off, 1.2 s. |

Android's own estimate for the full-size bunny in a block was 0.8 mAh in 3.8 minutes, about 13 mA of a
total near 177 mA. Screen on against screen off was about 80 mA more. Keeping the screen lit through a block
is therefore the biggest cost Still can add, then the bunny. Neither explains a phone needing three
charges a day, so a real report needs that phone's own statistics (`dumpsys -t 120 batterystats`, since the
default 10 second limit truncates a long history) from a day of use.

## Language files, 1 January 2027

LG (Android 10), release build signed with the release key, installed over the existing app. Files added
with the system file picker from a folder on the phone.

| Step | Result |
| --- | --- |
| Settings, Language, Add a language file, Russian | Title and card turned Russian. Before the fix the page stayed empty until it was left and opened again, because Settings remembered the open page by its translated title. |
| The same after the fix, Hindi added over Russian | Stays on the Language page, now in Hindi, conjuncts shaped correctly. |
| Hindi Settings list | Numbers and the plural line ("25 मिनट के 4 राउंड") read correctly. |
| Force-stop and reopen | Hindi kept. |
| Remove | Back to English on the same page. |

Not tried: Marathi, Japanese and the other files on a phone, the Moto, and a native reader for any of them.

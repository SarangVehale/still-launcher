# Still

[![CI](https://github.com/SarangVehale/still-launcher/actions/workflows/ci.yml/badge.svg)](https://github.com/SarangVehale/still-launcher/actions/workflows/ci.yml)

**Website, downloads and documentation: <https://sarangvehale.github.io/still-launcher/>**

An Android home screen built around timed focus blocks. Rounded tiles, block figures and one
accent colour. The layout is inspired by Blockit, a focus-timer app; the name, figures,
icons and code are Still's own.

* Android 8.0 (API 26) or later; targets API 37.
* No network, analytics or accessibility service, and nothing drawn over other apps. Calendar,
  usage access, notification access and Do Not Disturb access each do nothing until you allow
  them.
* A small APK, of which the two bundled fonts are the largest part. See
  [docs/PERFORMANCE.md](docs/PERFORMANCE.md).

<p>
  <img src="docs/screenshots/home.png" width="24%" alt="Home">
  <img src="docs/screenshots/focus.png" width="24%" alt="Focus">
  <img src="docs/screenshots/block.png" width="24%" alt="A running block">
  <img src="docs/screenshots/stats.png" width="24%" alt="Statistics">
</p>
<p><img src="docs/screenshots/desk.png" width="97%" alt="A block on a stand"></p>

<p><a href="docs/media/still-walkthrough.mp4"><img src="docs/media/still-walkthrough.gif" width="26%" alt="A short walkthrough: Home, a block with a search, an app sent back, a pause and a break, Stats and Settings"></a><br><sub>A walkthrough of about a minute and a quarter. Select it for the full-quality version.</sub></p>

New here? Follow the [walkthrough](docs/WALKTHROUGH.md).

## Using it

| Tab | What is there |
|---|---|
| **Home** | The time (tap for alarms), date (tap for calendar), battery and next alarm; your calendar for the coming week; a dock with search, up to seven apps and the phone |
| **Focus** | One Pomodoro: large figures, a dot for each round and **Slide to start**. Tap the time to change rounds, focus and break |
| **Allowed** | Can be hidden in Settings. The apps that stay open during a block, switches for music (tap its name to choose which apps) and for banking apps, and the three always allowed (phone, messages, camera). Up to three more lists (Study, Writing) can be made beside the default and chosen before a block |
| **Routines** | Off unless switched on in Settings (the Pomodoro panel's Scheduled blocks entry does it). Three blocks that start by themselves: days, start, end and which list of allowed apps |
| **Stats** | A day, week, month or year at a time. **Screen time**: total, bars and the most used apps (needs usage access). **Focus**: focused time, a month calendar with a bunny on each focus day, blocks finished and left early, streak, and which apps were turned away |

Turned sideways, each tab splits into two columns and the tab bar moves to the left. During a
block, sideways is a full-screen desk clock, which on a charger turns with the phone even with
rotation locked. **Keep the screen on**, under Focus timer, holds the screen awake while a timer
runs and is on show. It is off to begin with, and uses a lot of battery. **Animate the bunny**, in the same
place, turns the moving bunny into a still picture, which saves processor time.

**Quick start.** Add Still's tile to Quick Settings, or long-press its icon in another launcher, to start, pause and resume a block without opening the app. Neither ends a block; that is done in Still and costs a parachute. In the Pomodoro panel, **Label** names a block (Stats shows focus time by label) and **List** picks which allowed apps it uses.

**Languages.** Still itself is English. Thirteen more come as small files that each release carries: Hindi, Marathi, Japanese, Spanish, French, German, Portuguese, Italian, Russian, Chinese (Simplified), Korean, Indonesian and Turkish. In Settings, **Language** opens the download page in your browser (**Get language files**); then **Add a language file** and pick the one you downloaded. Still has no network access, so it never fetches anything: it reads only the file you pick, shows its words as plain text, and keeps English for any word the file lacks. The translations have not yet been read by native readers.

The top left button opens your **tower**: one block for each day in a row with at least 5
focused minutes. Top right are your parachutes and Settings.

**Finding apps.** Swipe down anywhere, or tap the search icon in the dock. Swipe up (changeable) lists
everything A to Z with a letter rail. Type a sum such as `1200*15%` and the answer appears;
tap it to copy.

**Friction.** Apps kept out of recent apps, and any you set to **Pause before opening**, make
you wait when opened from Still. The wait grows with each open that day (5 s, 10 s, 15 s and so
on, up to 45 s). Settings → **Friction and stats** can also ask **what for** first (you type a few
letters; Stats lists the answers for the period) and set a **daily limit**: past it, the wait
starts at 30 s and the box says how long you have used the app. The limit needs usage access.
**Grayscale during blocks** (Android 15 and later) turns the screen grey while a block runs.
The wait also asks when such an app is opened from a link, a notification or recent apps (this
needs usage access, and can be turned off). After it, a minute in another app and back does not ask
again. An app already listed in recent apps stays listed until you swipe its card away once.

**The dock.** Settings → Home screen → **Dock apps** adds, removes and reorders. Its icons are
drawn as plain shapes of one size, without their round backgrounds (**Plain dock icons**).

**Swiping home.** The gesture animation belongs to your phone's own recents screen, which shows
your wallpaper behind the app. Settings → Appearance → **Plain wallpaper in the theme colour** makes
that blend in with Still, if you want your wallpaper replaced.

**Touch and hold an app** for its own shortcuts, and to add it to the dock or move it left, **allow** it
during blocks, make it **pause five seconds before opening**, **rename** it, **hide** it from the
lists (Settings → Search and gestures → Hidden apps brings it back) or open app info. App shortcuts are those each
app publishes, and Android gives them only to the default launcher.

**Gestures.** Swipe down is search; touch and hold empty space opens the menu. Double tap and
swipe up, left or right can open search, All apps, Settings, the timer, notifications or any app.
During a block, swipe left or up for the allowed apps.
Home or Back returns to the Home tab.

**Calendar.** Home lists the next seven days from every calendar account synced to the phone,
in Still's own type and colours. **Join** appears for Zoom, Meet, Teams, Webex, Jitsi and
Whereby links; tap an event to open it, or **+** for a new one. A Microsoft 365 calendar that
exists only inside Outlook shows up once Outlook is allowed to sync it to the phone.

**A widget instead of the calendar.** One widget from a work app can stand where the calendar
card does: mail, calendars, to-do lists, notes, work chat and meetings, and nothing else. Settings →
Home screen → **Calendar or widget** (or touch and hold empty space). Android asks before Still
shows it. A widget is not shown during a block and is not part of a backup.

**Screens.** A wide screen, such as an unfolded Fold or a tablet, gets two columns. Half folded, a Flip on a
table and a Fold held like a book put their two halves either side of the hinge. A Flip's outer screen gets a short
layout, if its maker lets the app open there, and very short phones get figure-only Focus tiles. The
[walkthrough](docs/WALKTHROUGH.md#11-flip-and-fold-phones) shows each. The app has no
processor-specific code, so one download runs on 32-bit and 64-bit phones with Android 8 or later.

**Settings** open as a short list of sections, with a search across all of them on the first page.
Long lists of apps can be searched too.

**Looks** (Settings → Appearance): themes Paper (light, the default), Graphite (warm dark),
Classic (black), **Auto by time** (Paper by day, Graphite between two times you set) and
**Follow phone** (Android's dark theme, which it can switch at sunset and sunrise); accents Ember, Red, Lime, Sky, Violet and Mono; typefaces Outfit, Space
Grotesk and four system faces. Large figures can be blocks, dots or the typeface.

## Blocks

While a block runs, home shows only the timer: **focus** or **break**, the time, a dot for each
round, a bunny that writes or types through a focus time and naps, bathes or paints through a
break, a **pause** button and a dock with
the phone, messages, camera and search. Swipe left, or search, for your other allowed apps. Search,
All apps and gestures offer only the allowed apps. The allowed list, the exit rule, restore and
reset are locked.

* **Pause** stops the clock; paused time is not counted as focus. Paused, the buttons are **play**,
  **start this round again** and **end**; **skip** moves to the break (or the next round) and is
  free. Pausing opens the phone, so you can use an important app, and "Block paused: tap to resume"
  on Home brings the block back. Turn **Pausing opens the phone** off (Settings → Focus timer, fixed
  during a block) to keep the phone locked while paused. A pause left for 12 hours ends the block.
  Only **end** costs a parachute.
* **Parachutes** end a block early. You start with 3, each full week of your tower adds one,
  and Settings adds or removes them. With none left, a block ends only when its time is up; a
  block over 3 hours, or a routine, will not start without one. **Ending early: Free** removes
  the cost.
* **Music apps stay open** (on by default): music players such as YouTube Music, Spotify, Apple
  Music, TIDAL and Qobuz. Tap **Music stays open** on the Allowed tab to tick or untick any audio app
  on the phone; audiobook apps start unticked. YouTube is never offered.
* **Banking and payment apps stay open** (on by default): apps that act as a payment card over
  NFC, common banks and UPI apps, apps with "bank" in their name, and apps that open payment
  links and are named like one. Shops and chat apps that can also take payments do not count.
  The Allowed tab names what was found; add any other app by hand. A bank's one-time-password
  page may open in your browser, so allow the browser if you pay by card during blocks.
* **Pomodoro**: rounds, focus, break and long break are changed by tapping the time on the Focus
  tab, or in Settings. A long break follows every fourth focus time. Everything is open in a break.
  Each break and focus time waits until you tap play, unless **Start the next one by itself** is on.
  A chime at the media volume marks the end of each focus time and break,
  unless the phone was on silent or vibrate.
* **Sound**: rain, waves, white or brown noise, city, breeze, brook, campfire, heater or a ticking
  timer, generated as it plays, and a recorded stream (public domain, see `NOTICE`); fades over the
  last minute.

### Notifications

**Only allowed apps may notify** (on by default) needs two switches:

* **Notification access** lets Still put other apps' notifications away until the block would
  have ended, and pause what a blocked app is playing. After an early exit they still come back
  at the original end time. Ongoing notifications are left alone. Their text is not read.
* **Do Not Disturb access** keeps other noise down. Every call, repeat caller, alarm, message
  and media sound is let through. A Do Not Disturb you set yourself is left alone.

Limits: a messaging app that is not allowed may sound once before its notification is put away,
and an allowed app whose notifications are not calls or messages (e-mail, for example) shows
them without a sound.

## Phone lock

Two things are needed: Still must be your **home app**, and it needs **usage access** (which
app opened). Android lets the home app bring itself to the front, so no "display over other
apps" permission is asked for. A foreground service runs only while a block is on. If Android
calls a setting restricted for a sideloaded app: App info → ⋮ → **Allow restricted settings**,
then try again.

Opening anything not allowed returns you to Still within about a second. Always usable:
phone, messages, camera, clock and alarms, keyboards, the "confirm it's you" fingerprint or PIN
screen, the system's permission and file pickers, and Google sign-in screens. Android's Default
apps screen, where another home app can be chosen, is shut. Nothing is
bounced while a call is in progress. With notification access, an app that is not allowed can
still show its own call screen while it is ringing you (Zoom, Telegram and the like); without
it, that screen is sent home.

Until 1.7 the lock was an accessibility service. Payment apps (Google Pay among them) can refuse
to pay while one is switched on, so 1.8 replaced it.

It is a strong nudge, not a security boundary. Switching off either permission, force-stopping
Still or safe mode ends it. A website is part of the browser: if the browser is allowed, so is
youtube.com. Time is counted from the timer.

On Android 12 and later, allow **Alarms & reminders** (optional) so that the end of a round is on
time on a phone left lying still. Without it the signal can come late: at worst by about three
quarters of the round. In deep idle it sounds once, even with Repeat until you look on.

## Installing

Download `still-x.y.z.apk` from [Releases](https://github.com/SarangVehale/still-launcher/releases),
or point [Obtainium](https://github.com/ImranR98/Obtainium) at this repository to receive
updates. Copy the APK to the phone and open it, or:

```sh
adb install -r still-x.y.z.apk
```

Open **Still** once, tap **Set as default launcher**, and confirm. To go back: Android Settings →
Apps → Default apps → Home app. Keep another launcher installed (your phone's own is fine) while
you try it.

> **Coming from 1.x:** 2.0.0 has a new application ID, so it installs beside the old app rather
> than over it. Back up your settings in the old one, restore them in the new one, grant the
> permissions again, then uninstall the old one.

## Building

JDK 17 or later (built with 21) and the Android SDK with `platforms;android-37.0` and build
tools. Point `local.properties` at the SDK (`sdk.dir=/path/to/Sdk`).

```sh
./gradlew testDebugUnitTest lintRelease assembleDebug
```

Signing and releases: [docs/RELEASING.md](docs/RELEASING.md).

## Documentation

| | |
|---|---|
| [Website](https://sarangvehale.github.io/still-launcher/) | Product page, downloads and all of these documents |
| [Walkthrough](docs/WALKTHROUGH.md) | Setting up and a day of use, with screenshots |
| [Security review](docs/SECURITY_REVIEW.md) | What was checked, what is accepted, how to run it again |
| [Changelog](CHANGELOG.md) | What changed in each version |
| [Privacy and permissions](docs/PRIVACY.md) | What is asked for, and why |
| [Design](docs/DESIGN.md) | Technology choices, code layout, visual rules, limits |
| [Testing](docs/TESTING.md) | What has been tried, where, and what has not |
| [Performance](docs/PERFORMANCE.md) | Measurements |
| [Releasing](docs/RELEASING.md) | Branches, versions, signing |
| [Contributing](CONTRIBUTING.md) | Setting up and project rules |
| [F-Droid](docs/fdroid/README.md) | Submission recipe and timing |
| [Other phones and tablets](docs/DEVICES.md) | Battery settings that keep a block on time, a tester checklist, large screens |

## Licence

[MIT](LICENSE). The bundled fonts are under the SIL Open Font License 1.1 ([NOTICE](NOTICE)).

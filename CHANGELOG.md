# Changelog

All notable changes to Still. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and versions follow [Semantic Versioning](https://semver.org/).

Versions before 1.8.0 were built and installed directly, before this repository existed, so
they have no tags or release files here. Their entries come from the release notes written at
the time.

## [2.19.0] - 2027-01-01

### Added
- **Animate the bunny**, under Settings, Focus timer. The moving bunny took about a sixth of a processor
  core while it was on show; off, it is a still picture and takes almost none. On to begin with.
- Language files. Still is English only; each release carries a small file for Hindi, Marathi, Japanese,
  Spanish, French, German, Portuguese, Italian, Russian, Chinese (Simplified), Korean, Indonesian and Turkish.
  Settings, then Language, opens the download page in the browser and adds the file you pick. Still still
  has no network access: it reads only that file, as plain text, and keeps English for any word it lacks.
  None has been read through by a native reader.

### Fixed
- Adding, removing or switching a language file left the Language page empty until you went back and
  opened it again, because Settings remembered the open page by its translated name. It now stays on the
  page that was open, whatever the language.

### Changed
- The bunny moves for twelve seconds after something happens (a new round, the screen coming on, a touch)
  and then sits still, stirring for four seconds each minute. A screen that is not changing now costs the
  phone almost nothing: on the LG, 0.5 s of processor time a minute against 10 s before.
- The moving bunny is drawn small into a bitmap and enlarged, which takes about 30% less processor time
  than redrawing every curve at full size on each frame.
- **Keep the screen on** is now off to begin with, because a screen kept lit through every block
  uses a lot of battery. Turn it on under Settings, Focus timer; a choice already made stays as it was.
  Its line now says that it uses a lot of battery.
- Hindi, Marathi and Japanese are no longer built in. A phone set to one of them shows English until the
  file is added, and Android's own per-app language setting no longer lists Still's languages. The APK is
  smaller, and a build check now fails if it carries any language but English.
- Small capitals are also set without letter spacing in Chinese and Korean.
- Two settings lines in Hindi, Marathi and Japanese kept the wide gap before the number that English has.

## [2.18.0] - 2026-12-22

### Added
- A Quick Settings tile that starts the block, pauses it and picks it up again, and a launcher shortcut
  (long-press Still's icon in another launcher) that does the same. Neither can end a block, which still
  costs a parachute and is done in the app. A block that would need a parachute you do not have opens Still.

- Scheduled blocks can be found where the timer is: the Pomodoro panel has a Scheduled blocks entry that
  turns the Routines tab on and opens it, and says when the next one starts. Where Android 12 or later holds
  alarms back, the Routines tab now says that Alarms & reminders is needed to start on the minute.

- Separate lists of allowed apps (up to three more besides the default), for blocks that need other apps,
  such as Study or Writing. A new list starts as a copy of the default. The next block uses the list chosen
  in the Allowed tab or the Pomodoro panel, each routine can name its own, and a running block keeps the list
  it began with; lists cannot be switched, added or removed during a block.
- Labels for blocks ("Thesis", "Email"), chosen in the Pomodoro panel. Stats shows the focus time under each
  label for the period on show. Nothing else uses them, and they stay on the phone.
- The bunny sleeps on the Focus tab between 11 pm and 5 am.
- Hindi, Marathi and Japanese. Still follows the phone's language; on Android 13 and later it can also be set
  per app in Android's settings. Not yet read through by a native reader.

### Changed
- Small capitals are set without letter spacing in Hindi, Marathi and Japanese, and the clock always uses
  0 to 9, whatever the language.
- The home screen now follows a block that the tile pauses or resumes while Still is open.
- Every word on screen now comes from the app's string resources, ready to be translated. Nothing looks
  different in English, apart from spoken descriptions that now say "1 parachute" and "Tower of 1 block".

## [2.17.1] - 2026-12-22

### Changed
- Bigger touch targets: the dock's icons, the Join button on an event and the setup note on Home
  are now 48 dp.
- This release is built from nothing, so a clean build of it gives the same APK.

## [2.17.0] - 2026-12-22

### Changed
- The bunny is redrawn: one soft, round shape with a floppy ear, colours and blush, and it breathes,
  blinks and does something of its own in each scene. It moves about seven times a second, and it is on the calendar's stamps too.
- Sideways, the Focus tab keeps the bunny, beside the figures.

### Added
- **Keep the screen on**, under Settings, Focus timer, and on to begin with: the screen stays awake
  while a running timer is on show.
- **Alarms & reminders**, an optional access on Android 12 and later, so that the end of a round or a
  break is on time on a phone left lying still. Without it, Android may hold the signal back.

### Fixed
- Android's Default apps screen, where another home app can be chosen, stayed open during a block.
- Repeat until you look now wakes the phone for each repeat, so that they keep time with the screen
  off, and it also repeats at the end of a session. In Android's deep idle the signal sounds once.
- Large text no longer breaks the figures in the Pomodoro panel.
- The setup screen mentions restricted settings only on Android 13 and later, which has them.

## [2.16.0] - 2026-12-21

### Added
- A long break of 15 minutes after every fourth focus time. Settings can change it or turn it off.
- A card when a session has run its full time.
- A separate break sound, and a volume for each sound.
- Four chime tones, and an option to repeat the signal until Still is opened, for up to a minute.

### Changed
- Each break and focus time now waits until you tap play. Settings, Start the next one by itself,
  turns this off. It replaces Wait for play after a break.

### Fixed
- After a switch in Android's settings stays off, Still now says how to allow restricted settings,
  which Android asks of apps installed from a downloaded file. This used to be said only on the
  first-run screen.

## [2.15.3] - 2026-12-20

### Security

- Still's screens no longer share a task affinity, which another app could copy to slip its own
  screen into Still's on Android 8 to 10. This lessens that attack; only Android 11 and later stop
  it altogether.

## [2.15.2] - 2026-12-20

### Changed

- The explanation before usage access now says that Still checks which app is in front whenever the
  screen is on, unless you switch that off.
- Header buttons, the Stats switchers and arrows, Back and the parachute buttons are at least 48 dp
  tall, so they are easier to hit.
- The keyboard is asked not to learn from what you type into "What for?".

### Fixed

- At very large text sizes, tab and switcher names were cut off and the Stats chart disappeared.

## [2.15.1] - 2026-12-16

### Fixed

- A link, notification or recent app that meets its wait now opens where it was going. Before, the
  app's front page was put over it.
- Still no longer checks for opened apps while its own home screen is in front.

## [2.15.0]

### Added
- Up to 15 rounds, and breaks of up to 55 minutes. A block is at most 12 hours, so long focus times
  offer fewer rounds; before, the last ones were silently cut off.
- Stats → Focus → Month is a calendar, with a bunny stamped on each day with five minutes or more of
  focus.

### Fixed
- Restoring a damaged, deeply nested file says so and cannot crash the app.
- Another app can no longer open the widget chooser during a block.
- The part of Still that wakes a block accepts only its own alarm and the system's restart and clock
  notices.

## [2.14.0]

### Added
- A recorded focus sound, Stream: a public-domain recording of running water.

## [2.13.0]

### Added
- Six more focus sounds, made on the phone like the others: brown noise, breeze, brook, campfire,
  heater and ticking.

### Changed
- A bunny takes the plant's place on the timer. It types or reads while you focus, and naps,
  bathes or paints during a break.

### Fixed
- An app with a wait now asks however you reach it: from a link, a notification or recent apps.
  Before, a link tapped inside another app opened it straight away. After the wait, a minute in
  another app and back does not ask again; going to the home screen does.

## [2.12.0] - 2026-12-16

### Changed
- Still no longer asks for any exact-alarm permission, so Google Play has nothing to refuse. While
  a block runs, periods still end at the second, through an alarm that needs no permission.

## [2.11.0] - 2026-12-16

### Changed
- Settings follows the pattern of Android's own: a list of categories, each with an icon and a
  line saying how it is set, and rows with the title above and its current value or a plain
  explanation below. The categories are Focus timer, During a block, Permissions, Friction and
  screen time, Appearance, Home screen, Search and gestures, Backup and reset, and About. Search
  still finds every row.
- A new Permissions page lists every access with whether it is allowed and what it is for.
- Widgets that take their colours from Android's Material You palette are drawn in Still's colours
  and its light or dark side. A widget with colours of its own is left as its app drew it.

## [2.10.0] - 2026-12-16

### Added
- Pausing a block opens the phone, so that an important app can be used; "Block paused: tap to
  resume" brings the block back. This is now on by default.
- Skip is offered whenever the timer is paused, for a focus time and for a break. Only ending the
  whole block costs a parachute.
- The parachute count is back on the block screen.
- A music button in the block dock, and a Sound choice in the Pomodoro sheet.
- A short buzz when a round or a break ends (a vibrate permission), and a light tap on buttons.
- The calculator, Gmail and Outlook (whichever are installed), the clock and maps are allowed from
  the start, and added once for people who already had a list.
- On the Allowed tab, the switch at the right of Music and Banking is a large target, and the
  left opens a list of the apps: pick the music apps, or untick a banking app.
- An app with a wait that is reached from the recent apps sends you back to Still and its wait
  (Settings can turn this off). A launcher cannot remove a card that is already in that list.

### Changed
- When a focus time ends, the timer is shown so that the break can be seen.
- Every permission is explained in plain words before it is asked for, including being the home
  app and showing a widget.

## [2.9.0] - 2026-12-15

### Added
- Before usage access, notification access, Do Not Disturb or the calendar is asked for, Still says
  what it reads, what for and where it stays, and waits for a yes.
- A link to the privacy policy in Settings and on the setup screen.
- An app bundle build, for Google Play.

## [2.8.3] - 2026-12-15

### Fixed
- An app stayed open during a block if its call notification turned into another one, such as a
  missed call, without being cleared first.

## [2.8.2] - 2026-12-15

### Fixed
- The chime was silent while Do Not Disturb was on. It now plays at the media volume, and stays quiet
  if the phone was on silent or vibrate when the focus time began.
- A paused routine no longer offers to start again, which pushed its end time back.

## [2.8.1] - 2026-12-15

### Fixed
- The timer's figures are thin on every phone, whatever its system font.

## [2.8.0] - 2026-12-15

### Changed
- One timer: a Pomodoro. The Focus tab and the block screen show large thin figures, a dot for each
  round and a plant that grows. Tap the time to change rounds, focus and break.
- During a block the screen has no tiles. **Pause** is the only button; paused, there are play, start
  again and end. The dock holds only the phone, messages, camera and search. Swipe left for your
  other allowed apps.
- Only music players stay open with music. Audiobook and other audio apps do not, unless ticked.
- **Look** in Settings is now **Appearance**.

### Added
- Choose the music apps from the Allowed tab.
- A chime at the end of each focus time and break, and **Wait for play after a break**.

### Removed
- The 15 minute, 45 minute, 3 hour, End at and any-length blocks, +15 minutes, and the Apps tile.
  Routines still run from their start time to their end time.
- **Hide status bar**, which left the space empty.

## [2.7.1] - 2026-12-14

### Fixed
- On a short screen, the pause button no longer squeezes the rest of the lock screen.

## [2.7.0] - 2026-12-14

### Added
- Pause a block, a Pomodoro or a break, and resume where you left off. The phone stays locked while
  paused unless **Pausing opens the phone** is on. A pause left for 12 hours ends the block.
- While paused, start the current round again. During a break, skip to the next round.
- The round you are on, such as 2 of 4.

## [2.6.0] - 2026-12-14

### Added
- Half folded layouts for a Flip on a table and a Fold held like a book: the two halves sit either
  side of the hinge. Needs Android 11 or later and a hinge angle sensor.
- A layout for a Flip's small outer screen.

### Fixed
- On an unfolded screen wider than it is tall, or a square outer screen, a block no longer turns into
  the sideways desk clock.

## [2.5.0] - 2026-12-13

### Added
- A two-column layout on wide screens: unfolded foldables and tablets.
- Very small screens (under 600 dp tall): the Focus tiles show figures only, and Stats scrolls.

### Changed
- Search and menus open and close at once, without fading or sliding.

### Removed
- Double tap to lock the screen, and with it the wait before taps on the clock, date, events and widgets.
  Updating from 2.4.0 removes its device admin. Anyone who wants the lock can install 2.4.0 from the
  Releases page; going back to it from a later version means uninstalling first.

## [2.4.0] - 2026-12-13

### Added
- Double tap anywhere on Home locks the screen, and is the default. It uses a device admin that can only
  lock; after such a lock Android asks for the PIN rather than a fingerprint. Offered in setup too.

### Changed
- A widget now takes the calendar card's place instead of sitting under it, one at a time, and only work
  apps are offered: mail, calendars, to-do lists, notes, work chat and meetings.
- With a double-tap action set, a tap on the clock, the date, an event or a widget waits a moment to see
  whether a second follows.

### Fixed
- In Settings, a section's rows no longer run into the search field, which now shows on the first page only.

### Removed
- The "Calendar card" switch, and resizing and reordering of widgets.

## [2.3.0] - 2026-12-13

### Added
- Screen time in Stats: the total for a day, week, month or year, with the most used apps. It needs usage
  access, is kept only on the phone and can be switched off. Focus figures are on a second view.
- Still's own widget list, grouped by app and searchable, with mail, calendar, to-do and work apps first.
  It is also reached from Settings. The calendar card can be switched off to make room.
- A search field in Settings and in long lists of apps.

### Changed
- Settings open as a short list of sections instead of one long page, with shorter notes.
- Switching on "Keep out of recent apps" now says to swipe away a card that is already listed, which
  Android keeps until you do.

## [2.2.0] - 2026-12-09

### Added
- Friction for distracting apps. The wait before they open grows with each open that day, and an optional
  box asks what for; the answers appear in Stats. Settings → Friction turns each part on or off.
- A daily limit for those apps, from 10 minutes to 2 hours. Past it, the wait starts at 30 seconds.
  It needs usage access.
- Grayscale during blocks on Android 15 and later, through Do Not Disturb's display effects.

## [2.1.0] - 2026-12-09

### Added

- A setup screen on first run, also under Settings, with one button for each permission.
- Social and video apps (YouTube, Instagram, Reddit and the like) opened from Still are left out of
  the phone's recent apps. Choose which in Settings or by touching and holding an app.
- `SECURITY.md`, a security review (`docs/SECURITY_REVIEW.md`), a check that fails the build if the
  app ever asks for network access or another permission, secret scanning and CodeQL in CI, and
  Dependabot.

### Changed

- Asking for a permission explains it first and opens Still's own switch. The home app and the
  calendar use Android's pop-ups.
- Meeting links from calendar events open only if they are https.
- GitHub Actions are pinned to commit hashes, and Gradle checks the checksums of build dependencies.

## [2.0.1] - 2026-12-09

### Fixed
- The phone, which has its own button, no longer takes one of the dock's seven places or appears
  in the dock list. A full dock now says so.

### Changed
- The note about the bundled fonts' licence moved to NOTICE.

## [2.0.0] - 2026-12-09

**Installs as a new app.** The application ID is now `io.github.sarangvehale.still`. Back up
your settings in 1.x, restore them here, grant the permissions again and uninstall 1.x.

### Added
- Banking and payment apps stay open during blocks (can be switched off).
- Dock apps can be added, removed and reordered in Settings.
- Plain dock icons: one-colour shapes of one size, without round backgrounds.
- A button to set a plain wallpaper in the theme colour, which is what shows while swiping home.

### Changed
- The phone lock no longer needs "display over other apps". It needs usage access, and Still as
  the home app.
- The screen shown while Still starts follows the theme instead of being black.

## [1.9.0] - 2026-12-08

### Added
- A desk view: turned sideways, a running block is a full-screen countdown with a progress line.
- On a charger during a block the screen turns with the phone, and the desk view stays on
  (can be switched off).
- Statistics by week, and a bar can be touched to read it.

### Changed
- Statistics redesigned around one period at a time, so that every figure on the page means the
  same stretch of time. Lifetime records are in the tower.

### Removed
- The round dial on the statistics page.

## [1.8.0] - 2026-12-08

### Added
- One **Allowed** list in place of the three bags, with an option to hide its tab.
- Music apps stay open during a block.
- Only allowed apps may notify during a block (needs notification access).
- Swipe left, or tap **Apps**, to reach allowed apps during a block.
- Themes **Auto by time** and **Follow phone**.
- Sideways layouts, with the tab bar on the left.
- More statistics: finished and ended early, best hour, apps turned away.
- Buttons to remove parachutes as well as add them.

### Changed
- The phone lock now uses usage access and display over other apps.
- Focus page: Pomodoro 25 is first and largest, with an upright wheel for other lengths.
- Routines are hidden unless switched on.

### Removed
- The accessibility service, which some payment apps refuse to run beside.
- The screen-off gesture, which depended on it.

### Fixed
- Turning the phone no longer jumps back to the Home tab.

## [1.7.1] - 2026-12-08
### Fixed
- The "confirm it's you" fingerprint or PIN screen was blocked during a block.
- Repeated copies of one calendar event are shown once.

## [1.7.0] - 2026-12-08
### Added
- Still's own calendar on Home, read from the phone's calendar accounts, with **Join** links.
### Removed
- The default calendar and to-do widgets, and the timer shortcuts on Home.

## [1.6.0] - 2026-12-08
### Changed
- Home rebuilt: a small dock of apps at the bottom, widgets above it.
### Added
- Up to three Android widgets on Home.

## [1.5.1] - 2026-12-08
### Fixed
- **Until** could look selected when it was not, and could end later than the time shown.

## [1.5.0] - 2026-12-08
### Added
- A **Home** tab with favourite apps, sums in search, a five-second pause before chosen apps,
  renaming and hiding apps, and more gestures.
### Fixed
- A quick swipe on **Slide to start** or **Slide to exit** could be ignored.

## [1.4.0] - 2026-12-08
### Added
- A phone lock during blocks, Do Not Disturb, routines that start by themselves, custom
  Pomodoro, longer blocks and generated background sounds.

## [1.3.0] - 2026-12-08
### Changed
- New layout around Session, Bag, Routines and Statistics tabs, with a streak tower,
  parachutes and a locked screen during a block. Light theme by default.

## [1.2.0] - 2026-12-08
### Changed
- Tiles and pills, block figures, the Outfit typeface, themes and accents.

## [1.1.0] - 2026-12-07
### Added
- Dot-matrix clock, A to Z letter rail, app shortcuts, web search.
### Changed
- Search moved next to the keyboard.

## [1.0.0] - 2026-11-29
### Added
- First version: a text home screen, swipe-down search, All apps, settings with backup and
  restore, and a focus mode.

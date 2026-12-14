# Walkthrough

The screenshots use sample data on an emulator.

<a href="media/still-walkthrough.mp4"><img src="media/still-walkthrough.gif" width="260" alt="A short walkthrough: Home, search, Settings, Stats, the wait and a block"></a>

A video of just over a minute: Home, search, searching Settings, the widget list, Stats and the tower, the wait before an app opens, and the start of a block. Recorded with version 2.5.0. Select it for the full-quality version.

## 1. First run
Install the APK, open **Still**, tap **Set as default launcher** and confirm.

## 2. Allow what you want to use
<img src="screenshots/setup.png" width="260" alt="The setup screen">

Each of these is optional; [PRIVACY.md](PRIVACY.md) says what each one reads.

| For | Do this |
|---|---|
| Locking the phone | On the setup screen allow **Home app** and **Usage access** (later: Settings → Set up Still) |
| Quiet during blocks | Settings → Blocks → **Notification access** and **Do Not Disturb access** |
| Your week on Home | Tap **Show your calendar** |

If Android says a setting is restricted: App info → ⋮ → **Allow restricted settings**.

## 3. Home
<img src="screenshots/home.png" width="260" alt="Home: clock, the week's events and the dock">

The time, your calendar for the week with **Join** on meeting links, and a dock. Touch and hold
an app for its menu; swipe down anywhere to search. Settings → Home screen → **Dock apps** arranges
the dock, and **Calendar or widget** puts a mail, calendar, to-do or other work app's widget where the calendar
is.

<img src="screenshots/widgets.png" width="260" alt="The widget list, limited to work apps">

The list holds only work apps: mail, calendar, to-do, notes and work chat. One widget shows at a
time, and **Still's calendar** brings the calendar back.

Social and video apps (YouTube, Instagram and the like) are kept out of the phone's recent apps when
opened from Still. Settings → **Kept out of recent apps** changes the list, as does **Keep out of
recent apps** in an app's menu. A card that is already there, or one from a link or a notification, stays until you
swipe it away once.

<img src="screenshots/recents.png" width="260" alt="Settings: Kept out of recent apps">

These apps also wait before they open. The wait is 5 seconds the first time on a given day and
grows by 5 seconds with each open, up to 45 seconds. Still can ask what you are opening the app for,
and you type a few letters before **Open** unlocks. The answers appear in Stats. A daily limit
(Settings → **Friction and stats**) starts the wait at 30 seconds once you pass it. Each part can be switched
off in Settings → **Friction and stats**.

<img src="screenshots/friction.png" width="260" alt="The wait before an app opens, with the box that asks what for">

## 4. Choose what stays open
<img src="screenshots/allowed.png" width="260" alt="The Allowed tab">

Add the apps you need while working. Phone, messages and camera always open; music apps and
banking apps stay open unless you switch that off.

## 5. Start a block
<img src="screenshots/focus.png" width="260" alt="The Focus tab with Pomodoro selected">

Pomodoro is selected to begin with. Or take 15, 45 minutes, 3 hours, **End at** a time, or turn
the upright wheel for any length. Then **Slide to start**.

## 6. During a block
<img src="screenshots/block.png" width="260" alt="A running block">

Tap **Apps** or swipe left for the allowed apps. **+15 min** extends, up to four times.
**Slide to exit** ends early and costs a parachute.

### Pause

<img src="screenshots/paused.png" width="260" alt="A paused block">

Need to step away? Tap pause instead of ending the block. The clock stops, and resume carries on
where you left off; paused time is not counted as focus. The round arrow starts the current round
again. During a Pomodoro break, the Focus tab has buttons to skip to the next round, pause, or end.

The phone stays locked while paused, with calls and your allowed apps at hand. To have a pause open
everything, turn on Settings → Blocks → **Pausing opens the phone** before the block starts. A
pause left for 12 hours ends the block.

## 7. On a stand
<img src="screenshots/desk.png" width="640" alt="The desk view, sideways">

Turn the phone sideways during a block for a full-screen countdown. While it charges, the screen
turns with the phone, even if rotation is locked, and this sideways clock stays on; the picture
shifts slightly each minute to spare an OLED screen. Upright, the screen turns off as usual.
Switch this off in Settings → Blocks → **Desk clock on a charger**.

## 8. Look back
Stats opens on **Screen time**: the total, a bar for each hour, day or month, and the apps used
most. It comes from the same usage records as Android's own screen-time page, so the figures are
close to it but not identical. Android keeps those records for about a week, so longer views fill
in from the day you start. Tap **Focus** for your blocks, and the streak to open the tower.

<img src="screenshots/stats.png" width="260" alt="Statistics for a week"> <img src="screenshots/tower.png" width="260" alt="The tower">

Pick **Day**, **Week**, **Month** or **Year**. The total, bars, figures and turned-away apps all
describe that period; touch a bar to read it. **Streak** opens your tower, which keeps the
lifetime records.

## 9. Find anything
<img src="screenshots/search.png" width="260" alt="Search">

Type a few letters, or a sum such as `1200*15%`.

## 10. Change a setting

<img src="screenshots/settings.png" width="260" alt="Settings search showing the calendar or widget row">

Settings has six sections: Blocks, Friction and stats, Look, Home screen, Search and gestures, and
System. Type in the box at the top to find a setting without opening them.

## 11. Flip and Fold phones

<img src="screenshots/flip.gif" width="260" alt="A Flip phone open, half folded in a block, and on its outer screen"> <img src="screenshots/fold.gif" width="260" alt="A Fold phone on its outer screen, open, and half folded in a block">

Still lays itself out again as you open, half fold or shut the phone, and a running block carries
on. These screens come from an emulator with a hinge sensor, not from real Flip or Fold phones.

### Open

<img src="screenshots/unfolded.png" width="420" alt="Home in two columns on an unfolded screen">

A screen at least 600 dp wide, such as an unfolded Fold or a tablet, gets two columns.

### Half folded

<img src="screenshots/tabletop.png" width="260" alt="A block on a half folded Flip phone"> <img src="screenshots/book.png" width="420" alt="A block on a half folded Fold phone">

Stand a half folded Flip on a table and the countdown keeps to the upright half, with the buttons
on the flat one. Hold a Fold like a book and the two halves sit either side of the hinge. Phones
on Android 11 or later that report a hinge angle do this; no permission is needed.

### Outer screen

<img src="screenshots/cover.png" width="260" alt="A block on a small square outer screen">

On a small outer screen Still shows the clock and dock, four block lengths, and during a block the
countdown, **+15 min**, **Apps** and **Slide to exit**.

Samsung and Motorola decide which apps may run there, so you have to allow Still first:

* Galaxy Z Flip7: Settings, Advanced features, Labs, **Apps allowed on cover screen**
  ([Samsung's guide](https://www.samsung.com/us/support/answer/ANS10006881/)).
* motorola razr 2026: Settings, External display, **App settings**
  ([Motorola's guide](https://help.motorola.com/hc/5532/16/na/en-us/CG1005867902.html)).

Menus differ between models. These settings open apps on the outer screen; they do not make Still
its home screen. We have not checked on a real phone that Still appears in either list, or that the
phone lock catches apps opened on the outer screen.

## 12. Tablets and small phones

A tablet gets two columns too. On a very short screen the Focus tiles show figures only and Stats
scrolls.

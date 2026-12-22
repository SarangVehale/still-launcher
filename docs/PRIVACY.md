# Privacy and permissions

Privacy policy for Still, the Android launcher (`io.github.sarangvehale.still`), developed by
Sarang Vehale. Last updated 15 December 2026.

Still has no network permission. It contains no analytics, advertising or crash reporting, and
nothing it reads can leave the phone through it. A settings backup is written only when you
ask, to a file you choose. Android's cloud backup and device transfer are switched off.

**Still collects and shares no data.** What it reads is used on your phone and stays there.

## Access you grant yourself

Each is off until you allow it in Android's settings, and Still works without it, with the
feature it powers missing.

| Access | Used for | What Still reads or does |
|---|---|---|
| Calendar | The week on Home | Event titles, times, places and descriptions (for meeting links). Read only |
| Usage access | Phone lock, the wait before an app, screen time in Stats, daily limit | Which app has come to the front, checked while a block runs, and outside blocks while the screen is on so that an app with a wait asks however it was opened (Settings → **Ask when opened another way** switches that off). For screen time: how long each app was in front and when, read when you open Stats or return home, added up by day and hour and kept on this phone (not in backups; Settings → Friction and screen time switches it off and deletes it). For a daily limit: one app's time today, when you open it |
| Home app | Launcher and phone lock | Being your home app is what lets Still come to the front |
| Notification access | "Only allowed apps may notify" | Which app posted, and the notification's category and flags. Its title and text are not read. Also used to pause playing media at the start of a block |
| Alarms & reminders (Android 12 and later) | The end of a round or a break on time | Nothing. It only lets Still name an exact time for its own alarm |
| Do Not Disturb access | Quiet during blocks, and grey in blocks | Adds Still's own rules; calls, messages, alarms and media still come through. The grey rule only changes the screen's colour |

## Permissions granted at install

| Permission | Why |
|---|---|
| Foreground service (special use) | Keeps the lock alive while a block runs, and only then |
| Vibrate | A short buzz when a round or a break ends, if Settings has it on. Nothing is read |
| Receive boot completed | A running block carries on after a restart |
| Expand status bar | The "Notifications" gesture |
| Set wallpaper | Only the "Plain wallpaper" button, when you press it |

On a folding phone Still reads the hinge angle while it is on screen, to lay itself out either side
of the hinge. This needs no permission and nothing is stored.

## Which apps are installed
A launcher has to list your apps. Still also notes which of them declare payment links or an NFC
payment service, so that banking apps stay open during a block. The list is not stored beyond
the apps you choose yourself, and cannot be sent anywhere.

## How long data is kept, and deleting it

Everything Still keeps is in its own private storage on your phone: your settings and allowed
apps (including any extra lists of them you make), focus history, the labels you give blocks and
the focus time under each, and the daily screen time totals.

* **Screen time** can be deleted on its own: switch it off in Settings, under Friction and stats.
* **Settings → Reset preferences** clears settings, allowed apps, routines, history, labels and screen time.
* **Uninstalling Still, or clearing its storage in Android's settings,** removes everything it holds.
* **Backup files** are written only when you ask, where you choose. Delete them like any file.

Calendar events and notifications are not copied or kept. Still has no accounts, so there is
nothing to delete anywhere else.

## Questions

Ask in the project's [issue tracker](https://github.com/SarangVehale/still-launcher/issues), or
report a vulnerability privately as described in [SECURITY.md](../SECURITY.md).

## No accessibility service

Still deliberately has none. Up to 1.7 the lock was an accessibility service; some payment apps
refuse to pay while one is switched on, so 1.8 replaced it. Since 2.0 Still does not ask to
display over other apps either.

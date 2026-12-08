# Privacy and permissions

Still has no network permission. It contains no analytics, advertising or crash reporting, and
nothing it reads can leave the phone through it. A settings backup is written only when you
ask, to a file you choose. Android's cloud backup and device transfer are switched off.

## Access you grant yourself

Each is off until you allow it in Android's settings, and Still works without it, with the
feature it powers missing.

| Access | Used for | What Still reads or does |
|---|---|---|
| Calendar | The week on Home | Event titles, times, places and descriptions (for meeting links). Read only |
| Usage access | Phone lock | Which app has come to the front, checked only while a block runs |
| Display over other apps | Phone lock | Lets Still bring itself to the front from the background. Nothing is drawn over other apps |
| Notification access | "Only allowed apps may notify" | Which app posted, and the notification's category and flags. Its title and text are not read. Also used to pause playing media at the start of a block |
| Do Not Disturb access | Quiet during blocks | Adds Still's own rule; calls, messages, alarms and media still come through |

## Permissions granted at install

| Permission | Why |
|---|---|
| Foreground service (special use) | Keeps the lock alive while a block runs, and only then |
| Exact alarms | Blocks, breaks and routines change on time |
| Receive boot completed | A running block carries on after a restart |
| Expand status bar | The "Notifications" gesture |

## No accessibility service

Still deliberately has none. Up to 1.7 the lock was an accessibility service; some payment apps
refuse to pay while one is switched on, so 1.8 replaced it.

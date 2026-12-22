# Other phones, tablets and watches

Still has been run on two phones: a Motorola Edge 50 Neo (Android 16) and an LG LM-X525
(Android 10). Everything below says what that does and does not tell you.

## Keeping a block on time

Still runs a small foreground service during a block and sets alarms for the end of each round
and for routines. Phone makers add their own limits on top of Android's. If a block ends late, a
routine starts late or the lock lets apps through, set these for **Still**:

* **Alarms & reminders** (Android 12 and later): allow it in Still's Settings → Permissions.
  Without it Android may hold the alarm back while the phone idles.
* **Battery**: set Still to unrestricted (Settings → Apps → Still → Battery; the words differ:
  "Unrestricted", "No restrictions", "Don't optimise").
* **Autostart** (Xiaomi, Oppo, Realme, Vivo and some OnePlus phones): allow Still to start
  itself, so that a routine can begin when the app is not open.
* **Samsung**: Settings → Battery → Background usage limits. Take Still off the "Sleeping apps"
  and "Deep sleeping apps" lists, and leave "Put unused apps to sleep" off for it.

These come from the makers' own settings and from the notes at
[dontkillmyapp.com](https://dontkillmyapp.com/), which keeps a page for each brand. Menu names
change between versions. None of it has been tried on those phones.

## Phones and makers

| Phone | Tried | Notes |
|---|---|---|
| Motorola, Android 16 | Yes | Full checks in [TESTING.md](TESTING.md) |
| LG, Android 10 | Yes | Full checks; no Android 12 restrictions apply there |
| Pixel, Samsung, Xiaomi, OnePlus and others | No | Use the checklist below and report what you find |

### Checklist for a tester on another phone

1. Install the APK, open Still, set it as the home app and allow what you want to use.
2. Slide to start a block. Open an app that is not allowed: you should be sent back to Still.
3. Turn the screen off for a few minutes. At the end of the round, does it chime or buzz on time?
4. Pause the block: does the phone open? Resume it. Skip to the break and leave it.
5. In Routines, set one to start about 15 minutes ahead, put another app in front, turn the screen
   off. Does the block start by itself, on time?
6. If your version has the Quick Settings tile, add it and press it to start, pause and resume.
7. Rotate the phone, and fold or unfold it if it does that. Is anything clipped or out of reach?
8. Note the phone, Android version and anything that went wrong. Do not send screenshots that show
   your calendar or notifications.

## Tablets and Chromebooks

Still has layouts for upright, sideways and cover screens, and sizes them from the space it has,
not from the kind of device. I checked a tablet-sized screen only by making the LG pretend to be
one with `wm size` and `wm density` (1440x2560 at 320 dpi), then putting both back. Focus, Allowed,
Stats and Settings were readable and uncut upright, and the first three sideways, in the two-column
layout; some Stats tiles stretch tall. It is not a test on a tablet. Chromebooks run Android apps, but they handle launchers in their own way,
so I do not call them supported.

## Watches

Wear OS is a separate app with its own rules, and there is nothing to test it on here. Still is
not planned for it. iPhones do not allow third-party launchers.

## Getting Still onto more phones

* **Obtainium**: point it at this repository (see the README).
* **F-Droid**: [the recipe](fdroid/README.md) is ready; the next submission is allowed from 9
  March 2027.
* **IzzyOnDroid**: see [izzyondroid.md](izzyondroid.md).

# Security review of 2.15.3

A review and hands-on test of the app and its build, done on 16 December 2026 and repeated in part on 20 December. It covers what another app
on the phone, a malicious calendar invite, a damaged backup, the owner trying to get out of a block, or a
copy of the repository could do. The app has no internet permission, so there is no network side to test.
It is not an outside audit.
How it measures up to each OWASP MASVS control is in [MASVS.md](MASVS.md).
Every Android technique in MITRE ATT&CK is gone through in [ATTACK.md](ATTACK.md).

## What was checked, and the result

No high or medium severity vulnerability was found.

| Area | Check | Result |
|---|---|---|
| Permissions and network | `scripts/check-apk.sh` on the released APK | 9 permissions, all on the allowlist; no network; not debuggable; no backups |
| Exported components | Manifest of the released APK and code read | Only the home screen and the notification service (guarded by Android's bind permission); the wait screen added in 2.15.1 is not exported; no intent from another app can start, pause or end a block, or name an app to open |
| Pending intents | Code read | All explicit and immutable |
| Calendar links | Code read and unit tests | Only https links to a short list of meeting hosts |
| Widgets | Code read | Only apps on the work list; bound through Android's widget host |
| Backup file | Code read and tests, deeply nested files among them | Read up to 256 KB and validated whole before use; restoring is refused during a block; a running block cannot be restored from a file |
| Sounds | Code read | The recorded sound is a file inside the app; nothing from outside is played |
| Static analysis | CodeQL, security-extended queries | One finding, fixed in 2.15.0: the block's wake receiver acted on any intent sent to it. It was never open to other apps; it now checks the action |
| Signing | `apksigner verify` | One signer, certificate SHA-256 `36909ad1...c2f6`, the same as the F-Droid recipe's |
| Reproducible build | Clean clone of `v2.15.3`, compared file by file | All 20 files match the released APK, signature aside |
| Secrets | File names in the whole history | No keystore or `keystore.properties` ever committed |
| Supply chain | Build files and workflows | No runtime libraries; actions pinned by hash; dependency and Gradle checksums; pull requests run with a read-only token |

## Tried against 2.15.0 on an emulator

From an unprivileged user, as another app would be:

| Attempt | Result |
|---|---|
| Open the settings or setup screen, start the lock service | Refused by Android: not exported |
| Open the home screen with junk extras and data during a block | No crash; the block and the allowed list unchanged |

During a block, opening each of these came back to Still: system settings, Still's app info page, a web link,
a Play Store link, a freeform window, the assistant key, the settings key, and the recent apps. After a
force stop and after a reboot the block carried on and settings were still turned away.

## Known limits of the block

The block is a strong nudge, not a security boundary. The phone's owner can get past it, and these are not
prevented:

- During a pause or a break the phone is open, so usage access can be taken away, another home app chosen,
  Still uninstalled, or the clock moved forward to end the block.
- In Android's safe mode, apps you installed, Still included, do not run.
- A picture-in-picture window, split screen and a tapped notification were not tried.

Two rules trust what an app says about itself:

- An app with a call notification is let through while that notification stands, so an app that labels an
  ordinary notification as a call stays open. Since 2.8.3 it is shut again once the notification changes
  into something else.
- With "Banking apps stay open" on, an app that offers NFC card emulation, or has "bank" in its name, is
  treated as a banking app. The Allowed tab lists what was found, and the setting can be switched off.

## Accepted, and why

- **Coming forward by itself.** Outside a block, an app with a wait that Still did not open gets a Still
  screen laid over it that asks first. That screen is not exported, so only Still can start it or name the
  app, and Open only closes it: nothing is launched on another app's say-so.
- **Usage access** shows which app is in front. That is how the lock works. It is read while a block runs
  and, outside blocks, while the screen is on so that an app with a wait asks however it was opened; only the
  package name of the app in front is held, in memory. With a daily limit set it also reads today's time in front of one app, when you open it. Screen
  time in Stats reads every app's time in front and keeps daily totals on the phone, outside backups; a switch
  in Settings turns it off and deletes them.
- **Notification access** can read any notification. Still reads sender and kind only; the code is short
  enough to check (`block/NotificationGuard.kt`).
- **Overlay attacks** (tapjacking) on the permission and confirm buttons: Android 12 and later blocks
  touches through untrusted overlays by default, and the app targets 37.
- **APK signature** is scheme v2 only. Scheme v3 would allow rotating the key later; not needed yet.
- **The author's e-mail address** appears in commit metadata, as is usual for open-source history.

## Run it again

    scripts/check-apk.sh app/build/outputs/apk/release/app-release.apk
    ./gradlew testDebugUnitTest lintRelease assembleRelease

CI runs these on every change, together with a secret scan and CodeQL.

Releases are built and signed on the maintainer's own machine, so CI cannot attest to the published APK.
The check for that is to build the tag from a clean clone and compare it with the download.

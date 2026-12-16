# Security review of 2.13.0

A review of the app and its build, done on 15 December 2026. It covers what an attacker with another app
on the phone, a malicious calendar invite, or a copy of the repository could do. The shipped code was read,
with most weight on what changed since 2.5.0, and the released APK was checked. It is not an outside audit.

## What was checked, and the result

No high or medium severity vulnerability was found.

| Area | Check | Result |
|---|---|---|
| Permissions and network | `scripts/check-apk.sh` on the released APK | 9 permissions, all on the allowlist; no network; not debuggable; no backups |
| Exported components | Manifest of the released APK and code read | Only the home screen and the notification service (guarded by Android's bind permission); no intent from another app can start, pause or end a block |
| Pending intents | Code read | All explicit and immutable |
| Calendar links | Code read and unit tests | Only https links to a short list of meeting hosts |
| Widgets | Code read | Only apps on the work list; bound through Android's widget host |
| Backup file | Code read and tests | Whole file validated before use; restoring is refused during a block; a running block cannot be restored from a file |
| Signing | `apksigner verify` | One signer, certificate SHA-256 `36909ad1...c2f6`, the same as the F-Droid recipe's |
| Reproducible build | Clean clone of `v2.13.0`, compared file by file | All 19 files match the released APK, signature aside |
| Secrets | File names in the whole history | No keystore or `keystore.properties` ever committed |
| Supply chain | Build files and workflows | No runtime libraries; actions pinned by hash; dependency and Gradle checksums; pull requests run with a read-only token |

The intent fuzzing and `adb` probes of the 2.1.0 review were not repeated.

## Known limits of the block

The block is a strong nudge, not a security boundary. Two rules trust what an app says about itself:

- An app with a call notification is let through while that notification stands, so an app that labels an
  ordinary notification as a call stays open. Since 2.8.3 it is shut again once the notification changes
  into something else.
- With "Banking apps stay open" on, an app that offers NFC card emulation, or has "bank" in its name, is
  treated as a banking app. The Allowed tab lists what was found, and the setting can be switched off.

## Accepted, and why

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

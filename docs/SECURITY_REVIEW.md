# Security review of 2.1.0

A review of the app and its build, done on 9 December 2026 on a Moto Edge 50 Neo (Android 16) with the
release APK. It covers what an attacker with another app on the phone, a malicious calendar invite, or a
copy of the repository could do. It is not an outside audit.

## What was checked, and the result

| Area | Check | Result |
|---|---|---|
| Network | Merged manifest and dex strings | No network permission; no URLs or keys in the code except the meeting-link pattern |
| Permissions | `aapt2 dump permissions` against an allowlist | 10, all used and explained in the manifest; `scripts/check-apk.sh` fails the build on any other |
| Build flags | Manifest | Not debuggable, not test-only, `allowBackup` off, cleartext not allowed; `run-as` is refused on the phone |
| Backups | `adb backup` and the data extraction rules | Off; shared preferences excluded from cloud backup and device transfer |
| Exported components | Manifest, then `am start`, `startservice` and `broadcast` from the shell | Only the home screen and the notification service (guarded by Android's bind permission) are exported; the rest refuse other apps |
| Intents | Eleven malformed intents sent to the home screen (oversized and negative extras, `file:`, `content:` and `javascript:` data, odd actions and flags) | No crash, no wrong screen |
| Calendar links | Code read and unit tests | Only https links to a short list of meeting hosts; look-alike hosts, `http:`, `intent:`, `javascript:` and `file:` are ignored; `openLink` now also refuses any scheme but https |
| Pending intents | Code read | All immutable |
| Notifications | Code read | Only sender and kind are read, never the text; nothing is logged |
| Backup file | Code read and tests | Whole file validated before use; size, type, length and key limits; a bad file changes nothing; restoring is refused during a block |
| Signing | `apksigner verify` | Valid, one signer, certificate SHA-256 `36909ad1...c2f6`, the same as the F-Droid recipe's |
| Secrets | History searched for keystores, passwords and keys | None committed; `keystore.properties`, `keystore/` and `*.jks` are ignored |
| Supply chain | Build files | No runtime libraries. Actions pinned by hash, Gradle dependency checksums in `gradle/verification-metadata.xml`, Gradle distribution checksum in the wrapper, Dependabot |

## Accepted, and why

- **Usage access** shows which app is in front. That is how the lock works, and it is read only while a
  block runs. With a daily limit set it also reads today's time in front of one app, when you open it. Screen
  time in Stats reads every app's time in front and keeps daily totals on the phone, outside backups; a switch
  in Settings turns it off and deletes them.
- **Device admin** is asked for only when double tap to lock is used, with the single policy `force-lock`
  (`res/xml/device_admin.xml`). Its receiver is exported, as Android requires, and guarded by
  `BIND_DEVICE_ADMIN`, so only the system can send to it. Choosing another double-tap action gives it back.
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

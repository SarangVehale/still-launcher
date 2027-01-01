# Security review of 2.16.0

A review and hands-on test of the app and its build, done on 16 December 2026, repeated in part on 20 December, and extended for 2.16.0 on 21 December. It covers what another app
on the phone, a malicious calendar invite, a damaged backup, the owner trying to get out of a block, or a
copy of the repository could do. The app has no internet permission, so there is no network side to test.
It was done by the project itself. **It is not an outside audit or an independent penetration test.**
How it measures up to each OWASP MASVS control is in [MASVS.md](MASVS.md).
Every Android technique in MITRE ATT&CK is gone through in [ATTACK.md](ATTACK.md).

## What was checked, and the result

No high or medium severity vulnerability was found.

| Area | Check | Result |
|---|---|---|
| Permissions and network | `scripts/check-apk.sh` on the released APK | 10 permissions in 2.17.0, all on the allowlist; no network; not debuggable; no backups |
| Exported components | Manifest of the released APK and code read | Only the home screen, the notification service and the Quick Settings tile service, the last two guarded by Android's bind permissions (held by the system alone); the wait screen and the shortcut's activity are not exported; no intent from another app can start, pause or end a block, or name an app to open. The tile starts, pauses or resumes a block when the person taps it in Quick Settings, and cannot end one |
| Pending intents | Code read | All explicit and immutable |
| Calendar links | Code read and unit tests | Only https links to a short list of meeting hosts |
| Widgets | Code read | Only apps on the work list; bound through Android's widget host |
| Backup file | Code read and tests, deeply nested files among them | Read up to 256 KB and validated whole before use; restoring is refused during a block; a running block cannot be restored from a file |
| Sounds | Code read | The recorded sound is a file inside the app; nothing from outside is played |
| Static analysis | CodeQL, security-extended queries | One finding, fixed in 2.15.0: the block's wake receiver acted on any intent sent to it. It was never open to other apps; it now checks the action |
| Signing | `apksigner verify` | One signer, certificate SHA-256 `36909ad1...c2f6`, the same as the F-Droid recipe's |
| Reproducible build | Clean clone of `v2.16.0`, compared file by file | All 20 files match the released APK, signature aside. For `v2.17.0` (22 December) 21 of 22 match: the released `classes.dex` holds one redundant null check, left by building over incremental output. The release script now builds from nothing, and `v2.17.1` (22 December) matches in all 22 files. `v2.18.0` (22 December) matches in all 25 files, and two clean builds of its commit matched each other. `v2.19.0` (1 January 2027) matches in all 24 files |
| Secrets | File names in the whole history | No keystore or `keystore.properties` ever committed |
| Supply chain | Build files and workflows | No runtime libraries; actions pinned by hash; dependency and Gradle checksums; pull requests run with a read-only token |

## Review and penetration test of 2.16.0

The code added in 2.16.0 was read line by line: it adds no permission, component or way in from
outside. Then, on an Android 17 emulator:

| Attempt | Result |
|---|---|
| About 47,000 damaged and hostile backup files against the real list of settings (`BackupFuzzTest`) | Each was refused cleanly or read with values of the right type |
| Junk data, extras and flags sent to the exported home screen | No crash |
| Open the settings, wait or setup screen, or start the lock service, from another user | Refused by Android: not exported |
| During a block: settings, app info, uninstall, usage access, date and time, gallery, recents, assistant, power menu, file picker | Back to Still, or nothing opened that lets the block be left |
| During a block: Android's Default apps screen | **Stayed open. Fixed**, and fixed again for Android 10, which names the screen differently |
| During a block: a tapped notification from a blocked app, and its floating video window tapped | Back to Still |
| A split screen set up in a break, then a focus time starting by itself | Both halves closed |
| Alarms & reminders taken away during a break | Android restarts Still; the block and its alarms were kept |
| Restart during a block | The block carried on and settings were still turned away |
| Still's log lines during a block | No app names, calendar text or other personal data |
| 8,000 random events | No crash and no freeze in Still |

### Findings

| Finding | Effect | State |
|---|---|---|
| A floating video window from a blocked app stays on screen in a block | It can be watched until it is tapped; with notification access its player is paused. No app can close another's window | Open |
| Default apps screen open during a block, because the permission controller is let through | The phone's owner could choose another home app and so end the block. No other app or person gains anything, so it has no CVSS score | Fixed after 2.16.0 |
| Repeating signal timed inside the process, and silent at the end of a session | Repeats stalled on a sleeping phone. A fault, not a security issue | Fixed after 2.16.0 |
| The exact alarm is held back in deep idle (seen on the emulator) | The end signal could be late on a phone lying still on battery, at worst by three quarters of the wait | Fixed after 2.16.0 for those who allow Alarms & reminders: Android lists the alarm as exact and not held back. Not yet heard on a phone on battery |

### Build tools with published advisories

All 203 components in the dependency verification file were checked against [OSV](https://osv.dev)
on 21 December 2026. None of those below is inside the APK: they come with the Android Gradle plugin
and run only while building, on this repository's own files. 9.5.3 was the newest stable plugin.

| Component | Advisory | Severity given |
|---|---|---|
| bcprov-jdk18on 1.80.2 | CVE-2026-8763, CVE-2026-13506 | Critical, High |
| guava 33.4.0 | CVE-2026-102554 | High |
| jose4j 0.9.5 | CVE-2024-29371 | High |
| jdom2 2.0.6 | GHSA-2363-cqg2-863c | High |
| bcpkix-jdk18on 1.80.2 | CVE-2026-5588 | Moderate |
| commons-lang3 3.16.0 | CVE-2025-48924 | Moderate |
| httpclient 4.5.6 | CVE-2020-13956 | Moderate |
| kotlin-gradle-plugin 2.2.10 | CVE-2026-53914 | Moderate |

The library in the app, Kotlin's standard library, had none.

## Repository and release audit, 21 December 2026

| Control | State |
|---|---|
| Two-factor sign-in on the owner's account | On, as reported by the owner |
| Who can write | The owner only; no deploy keys, webhooks or Actions secrets |
| Workflow token | Read-only by default; first-time contributors need approval to run workflows |
| Release tags | Cannot be moved or deleted |
| `main` | Needs passing checks; cannot be force pushed or deleted |
| Actions | All pinned by commit hash, and the repository requires it |
| Secret scanning and push protection | On. Extra patterns for generic secrets are off |
| Alerts | No open code, secret or dependency alerts |
| Website | HTTPS with HSTS; a content security policy that allows no scripts, except one file of the site's own on the home page (`assets/bunny.js`, which animates the bunny and stores and sends nothing) |
| Signing key | Ignored by Git and never committed. **Kept inside the project folder, readable by other users of the machine, with no backup recorded** |

## Tried against 2.15.0 on an emulator

From an unprivileged user, as another app would be:

| Attempt | Result |
|---|---|
| Open the settings or setup screen, start the lock service | Refused by Android: not exported |
| Open the home screen with junk extras and data during a block | No crash; the block and the allowed list unchanged |

During a block, opening each of these came back to Still: system settings, Still's app info page, a web link,
a Play Store link, a freeform window, the assistant key, the settings key, and the recent apps. After a
force stop and after a reboot the block carried on and settings were still turned away.

## Language files (unreleased)

Still is English only. A language is a small text file the person downloads in a browser and picks
with the system file picker, so Still gains no permission and no network access. It is the one new
input the app reads from outside, so it is held to a strict grammar (`LanguagePack.kt`): at most 512 KB,
4000 lines and 2000 characters a line; names are lower case words; only `\n`, `\t` and `\\` escape;
control characters are refused; every placeholder must match the English text (a plural form may leave
the number out, never add one), because an extra one would make formatting throw. Names Still does not
know are skipped. The words are shown as plain text, never as markup. The file is copied into the app's
private storage, a stored file that no longer passes is ignored, and anything missing or refused leaves
English. What a hostile file could still do is show misleading words (for example a wrong label on a
button) to the person who chose to add it; that is accepted, and each release publishes the files'
SHA-256 sums. Tested by `LanguagePackTest` (stray `%`, extra placeholders, bad escapes, size limits)
and `RealPacksTest`; adding a file on a phone is not yet tried.

## Known limits of the block

The block is a strong nudge, not a security boundary. The phone's owner can get past it, and these are not
prevented:

- During a pause or a break the phone is open, so usage access can be taken away, another home app chosen,
  Still uninstalled, or the clock moved forward to end the block.
- In Android's safe mode, apps you installed, Still included, do not run.
- A floating (picture-in-picture) window opened before a block stays on screen until it is tapped.
- Left alone, a block ends within 12 hours of the last round or break it started. One that is waiting
  for play with "Pausing opens the phone" off keeps the phone locked until then, or until it is ended.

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

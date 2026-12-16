# Security

## Reporting a problem

Please report a vulnerability privately, through **Security → Report a vulnerability** on the
[repository page](https://github.com/SarangVehale/still-launcher/security/advisories/new), rather than in a
public issue. You can expect a first reply within a week.

## What Still does and does not do

- No network permission: it cannot send anything off the phone. CI fails if one is ever added
  (`scripts/check-apk.sh`).
- No accessibility service, no analytics, no libraries beyond Kotlin's standard library.
- Backups are off; settings leave the phone only when you make a backup file yourself.
- Only the home screen and the notification service Android binds are exported. Everything else is
  private to the app.
- Which app is in front is read (usage access) while a block runs and, outside blocks, while the
  screen is on so that an app with a wait can ask. It is not stored or sent. Held
  notifications are looked at for their sender and kind, never their text.

## Supported versions

Only the latest release gets fixes.

## How releases are made

Releases are built from a tagged commit on `main` and signed with the author's key. Each APK
comes with a SHA-256 file. The signing certificate's SHA-256 is
`36909ad19bd60b35a029bcec680bf4034c4e5f353b2acc707f5a719c8fbcc2f6`; check it with
`apksigner verify --print-certs`. GitHub Actions are pinned to commit hashes, and Gradle checks the
checksums of its build dependencies.

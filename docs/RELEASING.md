# Releasing

## Versions
`MAJOR.MINOR.PATCH`. MINOR for features or visible changes, PATCH for fixes. `versionCode` in
`app/build.gradle.kts` goes up by one for every release; Android refuses to install a lower one.

## The cycle
1. Branch from `main` (`feat/...`, `fix/...`, `docs/...`).
2. Make the change. Add a line under **Unreleased** in `CHANGELOG.md`.
3. Open a pull request. CI runs unit tests, lint and both builds; merge only when it passes.
4. To release: on the release branch, set `versionName` and `versionCode`, and rename
   **Unreleased** to `[x.y.z] - YYYY-MM-DD`. Merge.
5. Try the release build on a phone (see [TESTING.md](TESTING.md)).
6. On an up-to-date `main`: `scripts/release.sh`. It builds and signs the APK, tags `vx.y.z`,
   and creates the GitHub release with the APK, its SHA-256, the language files
   (`still-lang-*.pack`, with `still-lang.sha256`) and the changelog section. It also leaves
   an app bundle in `dist/` for Google Play (see `docs/play/README.md`).

## Signing
Releases are signed on the maintainer's machine. The key (`keystore/release.jks`) and its
password (`keystore.properties`) are ignored by git and are not stored on GitHub, so CI builds
an unsigned release APK and a debug APK.

**Keep a copy of both files somewhere safe.** Android only installs an update signed with the
same key. If the key is lost, the app must be uninstalled first, which erases its settings.

`keystore.properties` has four entries: `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

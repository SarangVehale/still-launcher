# Contributing

Still is a personal project. Issues and small, focused pull requests are welcome.

## Set up
JDK 17 or later (built with 21), and the Android SDK with `platforms;android-37.0` and
build tools. Point `local.properties` at the SDK (`sdk.dir=/path/to/Sdk`).

```sh
./gradlew testDebugUnitTest lintRelease assembleDebug
```

## Rules of the project
- Kotlin and framework views. No runtime libraries beyond the Kotlin standard library.
- No network permission and no accessibility service (see [docs/PRIVACY.md](docs/PRIVACY.md)).
- Logic that can be plain Kotlin goes in `core/`, with unit tests.
- Colours come from the roles in `ui/Style.kt`.
- Add a line under **Unreleased** in `CHANGELOG.md`.

The release cycle is described in [docs/RELEASING.md](docs/RELEASING.md).

## Dependency checksums

Gradle checks build dependencies against `gradle/verification-metadata.xml`, which here lists the Linux
build of `aapt2`. On macOS or Windows, add yours with
`./gradlew --write-verification-metadata sha256 assembleDebug` and leave that change out of your pull request.

Dependabot does not update that file, so its Gradle pull requests fail the check until someone runs
`./gradlew --write-verification-metadata sha256 testDebugUnitTest lintRelease assembleRelease bundleRelease`
on the branch and commits the result, after looking at what changed.

## The website

The site in `site/` is built from the Markdown documents in this repository and the latest release by `python3 site/build.py`, with no dependencies. Preview it with `python3 site/build.py _site <folder with a release APK>` and `python3 -m http.server -d _site`. Edit the documents, not generated pages. A pull request that touches them builds the site and checks its links; merging to `main` publishes it.

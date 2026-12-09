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

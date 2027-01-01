# Submitting to F-Droid

**Submitted on 9 December 2026 as merge request !61404, whose pipeline passed all jobs. A maintainer closed it the same day because the app is under three months old. Resubmit on or after 9 March 2027.** The [inclusion policy](https://f-droid.org/docs/Inclusion_Policy/)
asks for at least three months of active development in public, and the repository became public
on 9 December 2026. It makes exceptions for apps that already have users and for authors who
maintain other F-Droid apps. Keep releasing in the meantime: the policy looks for activity.

## Ready

* Application ID under a domain the author controls: `io.github.sarangvehale.still`.
* Listing text, icon and screenshots in `fastlane/metadata/android/en-US/`.
* A tag for each release.
* The build recipe: [io.github.sarangvehale.still.yml](io.github.sarangvehale.still.yml).
* A clean clone of `v2.16.0` builds the same files as the released APK, signature aside (checked
  16 December 2026).
* The released `v2.17.0` APK does not pass this check. It was built over leftover incremental
  output, and `classes.dex` differs from a clean build by one redundant null check. The release
  script now builds from nothing, and the released `v2.17.1` APK matches a clean clone of its tag
  in all 22 files, signature aside (checked 22 December 2026). The released `v2.18.0` APK matches a clean
  clone of its tag in all 25 files, signature aside, and two clean builds of that commit matched each other
  (checked 22 December 2026). The released `v2.19.0` APK matches a clean clone of its tag in all 24 files,
  signature aside (checked 1 January 2027). Submit 2.19.0 or later, not 2.17.0.

## To do on the day

1. Point `Builds`, `CurrentVersion` and `CurrentVersionCode` at the latest release only, with the
   full commit hash.
2. Fork [fdroiddata](https://gitlab.com/fdroid/fdroiddata), copy the recipe to
   `metadata/io.github.sarangvehale.still.yml`, and open a merge request titled
   `New app: Still`.
3. Fill in the template: what the app does, why it exists and what it offers over other
   launchers, then the checklist.
4. Watch the pipeline. It passed in December 2026, so the build server copes with this project's
   Android Gradle plugin and SDK 37. The release APK embeds the git revision, so never rewrite
   history after a release: the reproducible-build check compares that line.

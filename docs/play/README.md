# Publishing on Google Play

What the app and repository provide, what to enter in Play Console, and the steps only the account
owner can take. Checked against Google's help pages on 15 December 2026. Google changes these
rules, so read the Console's own wording on the day.

## Ready

* Targets API 37; Play asks for 36 or higher. No native code, no network permission, no
  third-party runtime libraries.
* App bundle: `scripts/release.sh` leaves `dist/still-x.y.z.aab`, signed with the release key
  (RSA, 3072-bit).
* A disclosure with consent before usage access, notification access, Do Not Disturb access and
  the calendar; a privacy policy link in Settings and on the setup screen.
* Privacy policy: <https://sarangvehale.github.io/still-launcher/docs/privacy/>
* Listing text, 512 px icon, 1024 x 500 feature graphic and screenshots in
  `fastlane/metadata/android/en-US/`.
* Video of the foreground service for the declaration: [focus-block.mp4](focus-block.mp4). It shows a
  block being started, and the Settings app, which is not allowed, being opened and sent back to
  Still. It then shows a pause, a skip to the break and the block ending. It was recorded on a phone
  running Android 10, which has no list of active apps, so it does not show one. If a reviewer asks
  for a clearer view, or for Android's own list of active apps, record it by hand on a newer phone,
  opening an app that is not allowed.

## Only the account owner can do these

1. Create the developer account, pay the fee and pass Google's identity checks.
2. **Choose the signing key before the first release.** Under Play App Signing, a new app gets a
   key made by Google unless you supply your own. With Google's key, a copy from Play and a copy
   from GitHub or F-Droid can never update each other. Use your existing key, so that all three
   update each other: the same application ID, the same signing certificate and a version code
   that only ever goes up.
   1. In the Console, when you create the release, choose **Use existing key**, then **Export and
      upload a key from a Java keystore**. It offers `pepk.jar` and an encryption key
      (`encryption_public_key.pem`) to download.
   2. Run this yourself, in the folder holding them. Replace the capitals with your keystore's
      path and alias; it asks for the passwords itself, so none goes in the command:
      `java -jar pepk.jar --keystore=KEYSTORE.jks --alias=ALIAS --output=still-key.zip --include-cert --rsa-aes-encryption --encryption-key-path=encryption_public_key.pem`
   3. Upload `still-key.zip` where the Console asks. Keep the keystore: F-Droid and GitHub
      releases still need it, and it cannot be replaced.
   4. Optional: an upload key, so that a lost upload key can be reset without touching the
      app key: `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 9125`,
      then register its certificate in the Console under App signing.
3. Upload the video somewhere Google can open it (an unlisted video is usual) and paste the link.
4. A personal account created after 13 November 2023 needs a closed test with at least 12 testers
   opted in for 14 days in a row before it can ask for production access.

## Store listing

* **Name:** Still
* **Short and full description:** `short_description.txt` and `full_description.txt`.
* **Category:** Productivity. **Contact:** the issue tracker, and the e-mail address the Console
  requires.
* **Phone screenshots (8):** `1.png`, `2.png`, `4.png`, `16.png`, `3.png`, `5.png`, `6.png`,
  `9.png`.

## App content

| Question | Answer |
|---|---|
| Ads | None |
| App access | Everything works without an account or login |
| Target audience | 13 and over (13 to 15, 16 to 17 and adults); under 13 is not selected, so the Families policy does not apply |
| Content rating | All other app types, every question answered No. Rated for all ages (IARC: ESRB Everyone, PEGI 3, and so on) |
| Data safety: data collected or shared | None. Everything is processed on the device and not sent off it |
| Account deletion | No accounts |
| Government, financial or health app | No |

## Permission declarations

**Foreground service, special use.** Use case: keeping a focus block that the user started.

> Still is a home screen with a focus timer. When the user starts a focus block, the service
> watches which app is in front and brings the user back to Still if they open one they have not
> allowed. It runs only while a block the user started (or scheduled) is running and stops when
> the block ends.

What the user sees: Still is the home screen, so a running block is its full-screen countdown.
Still asks for no notification permission, so on Android 13 and later the service shows in the list
of active apps, not in the notification shade. If Google asks for a notification, that means adding
`POST_NOTIFICATIONS`.

If deferred or interrupted: apps the user chose to shut out stay open, so the block does nothing.
No other foreground service type fits watching the front app.

**Exact alarms.** Still declares `SCHEDULE_EXACT_ALARM`, which the user switches on under Alarms &
reminders, and not the restricted `USE_EXACT_ALARM`. [Play's page](https://support.google.com/googleplay/android-developer/answer/16558241)
points apps that do not qualify for the restricted one to this permission; no declaration form was
found for it. Without it, the signal at the end of a round can be late on a phone in deep idle.

**Usage access, notification access, Do Not Disturb access, calendar.** No declaration form was
found for these in the pages read. If the Console asks, the in-app disclosures in
`ui/Access.kt` and the privacy policy describe each use.

**Installed apps.** A launcher lists apps. Still declares narrow package queries, not
`QUERY_ALL_PACKAGES`.

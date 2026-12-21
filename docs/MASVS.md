# Still against the OWASP MASVS

The [OWASP Mobile Application Security Verification Standard](https://mas.owasp.org/MASVS/) lists 24
controls for mobile apps. This is a self-assessment of Still 2.16.0 against them, done on 20 December 2026 and updated on 21 December
from the code, the built APK and tests on emulators. It is not a certification or an outside audit. The
findings behind it are in the [security review](SECURITY_REVIEW.md).

**Met** means the control holds. **Partly** and **Not met** are explained. **N/A** means Still has nothing
the control applies to.

| Control | What it asks, in short | Status | Why |
|---|---|---|---|
| STORAGE-1 | Store sensitive data securely | Met | Settings and history stay in the app's private storage; Android backup is off. A backup file you export is plain JSON, saved where you choose |
| STORAGE-2 | Do not leak sensitive data | Met | No network. Four error logs, none of which records what you type |
| CRYPTO-1 | Use strong cryptography properly | N/A | The app encrypts nothing itself |
| CRYPTO-2 | Manage keys properly | N/A | The app holds no keys. The release signing key is kept outside the repository |
| AUTH-1 | Secure sign-in protocols | N/A | No account and no server |
| AUTH-2 | Secure local authentication | N/A | The app has no lock of its own |
| AUTH-3 | Extra authentication for sensitive actions | N/A | Ending a block early has its own rule, which is self-control, not authentication |
| NETWORK-1 | Secure network traffic | N/A | No internet permission |
| NETWORK-2 | Pin the identity of your servers | N/A | No servers |
| PLATFORM-1 | Use inter-app communication securely | Met | Only the home screen and the notification service are exported, the latter behind Android's bind permission; pending intents are immutable |
| PLATFORM-2 | Use WebViews securely | N/A | No WebView |
| PLATFORM-3 | Use the interface securely | Met | No passwords or payment details on screen. Android 12 and later blocks touches through untrusted overlays, and the keyboard is asked not to learn from the "What for?" box. Screenshots are allowed |
| CODE-1 | Require a current Android version | Partly | Targets API 37, but still installs on Android 8, which no longer gets security updates, so that old phones can use it |
| CODE-2 | Be able to force updates | Not met | With no network there is no way to. Updates come from the store or GitHub |
| CODE-3 | No components with known vulnerabilities | Partly | None in the app. Some build tools that come with the Android Gradle plugin have published advisories, listed in the [security review](SECURITY_REVIEW.md) |
| CODE-4 | Validate untrusted input | Met | Backup files are size-limited and checked whole; calendar links are limited to known meeting hosts |
| RESILIENCE-1 | Check the phone has not been tampered with | Not met | By choice, see below |
| RESILIENCE-2 | Resist modification | Partly | Releases are signed and can be rebuilt from source; the app does not check itself |
| RESILIENCE-3 | Resist static analysis | Not met | By choice: the source is public |
| RESILIENCE-4 | Resist debugging while running | Partly | Release builds are not debuggable; there is nothing more |
| PRIVACY-1 | Ask for no more than needed | Met | Ten permissions. Each one you have to grant is explained first; calendar, notification access, Do Not Disturb and exact alarms are optional |
| PRIVACY-2 | Do not identify the user | Met | No identifiers, analytics or network |
| PRIVACY-3 | Be open about data | Met | [Privacy policy](PRIVACY.md) and an in-app explanation before each permission |
| PRIVACY-4 | Give the user control | Met | Screen time can be switched off and deleted; preferences can be reset; uninstalling removes everything |

The resilience controls matter for apps that guard money or secrets from the person holding the phone.
Still's block is a promise you make to yourself. Someone determined can get round it (see the known limits in
the security review), and hardening the app against its own owner would not change that.

## Other references checked

- [Target API level for Google Play](https://developer.android.com/google/play/requirements/target-sdk):
  new apps need API 36 from 31 August 2026. Still targets 37.
- [Play's sensitive permissions policy](https://support.google.com/googleplay/android-developer/answer/9888170),
  [package visibility](https://support.google.com/googleplay/android-developer/answer/10158779) and
  [foreground services](https://support.google.com/googleplay/android-developer/answer/13392821): no
  `QUERY_ALL_PACKAGES`, only the user-granted exact-alarm permission, and the special-use service needs the declaration and video
  described in [the Play notes](play/README.md).

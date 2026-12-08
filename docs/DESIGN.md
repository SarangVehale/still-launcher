# Design

## Design and technology

**Kotlin with framework views.** A launcher is a handful of simple tiles that must appear at
once and then stay out of the way. The trade-off is that views are built in code and the
older activity-result API is used.

| Alternative | Why not (a design judgement; these were not benchmarked) |
|---|---|
| Jetpack Compose | Adds a UI runtime to ship, load and keep in memory for a few text rows |
| AppCompat / AndroidX | The framework already covers every feature used from API 26 |
| Flutter, React Native | Bundle their own engine or runtime, and still need native code for launcher APIs |
| Java | Similar runtime cost; Kotlin is safer and shorter, for the price of its standard library |

```
app/src/main/java/app/still/launcher/
  core/   plain Kotlin, unit tested: app model, search ranking, blocks, routines, history, backup format
  data/   SharedPreferences, the app repository (LauncherApps), the icon cache
  ui/     HomeActivity, HomeScreen and Tabs, SearchView, SettingsActivity, drawn controls
```

**Visual rules:** every screen draws from one set of colour roles (background, tile, raised,
text, muted, accent) defined in `ui/Style.kt`. Tiles and pills are plain rounded shapes with
no shadows or gradients. Menus are full-screen sheets with choices near the thumb.

The status bar, navigation bar, keyboard, toasts, file picker and Android's dialogs are styled
by Android. The Android start-up screen is black even on the Paper theme. The dock and allowed apps
show app icons in colour; icons in search are optional, off by default and greyscale.

**Fonts:** [Outfit](https://github.com/Outfitio/Outfit-Fonts) and
[Space Grotesk](https://github.com/floriankarsten/space-grotesk), SIL Open Font License 1.1;
the licences ship in `assets/licenses/`.

## Android limits and deliberate omissions

| Not included | Why |
|---|---|
| Android 15 private space | Listing it needs the `ACCESS_HIDDEN_PROFILES` permission |
| Pinning website or app shortcuts to home | Outside the design; "Add to home screen" in browsers will not target Still |
| Notification dots or previews | Still never reads a notification's text |
| Contact search | Needs contacts permission |

Timing uses the device clock, so moving the clock forward ends a block.

Work-profile apps are listed with Android's own work label. This path has **not** been
tested on a device with a work profile.

Android's own cloud backup and device transfer are disabled. Use **Back up settings** to
write a JSON file you control. Restore validates the whole file before changing anything.

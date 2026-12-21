# Readiness for a wider launch

As of 21 December 2026. "Blocks" means it should be done before testers are asked for their time.

| Item | State | Who | Blocks |
|---|---|---|---|
| Release the fixes made after 2.16.0 | In review | Maintainer | Yes |
| Name: an unrelated [Still launcher](https://play.google.com/store/apps/details?id=com.aispectre.still) is on Google Play, so the store title is "Still: Focus Launcher". No trademark register was searched | Decided | | No |
| Back up the signing key off the build machine and restrict who can read it | Open | Maintainer | Yes |
| Decide whether an end signal that can be up to three quarters of a round late in deep idle is acceptable, or add an exact-alarm permission | Open | Maintainer | Yes |
| Hear the end signal on a real phone, on battery, lying still | Open | Maintainer | Yes |
| Google Play: upload the signing key, declarations, data safety form, a current demonstration video | Open | Maintainer | Yes |
| Block force pushes to and deletion of `main`, and require pinned actions | Done | | No |
| TalkBack, battery drain, picture-in-picture, a split screen set up beforehand, a tapped notification, widgets | Not tested | Project | No |
| Other makers' phones | Only Motorola and LG tried | Closed test | No |
| Independent audit or penetration test | None | | No |
| Languages other than English | None; right-to-left mirrors, with some values unevenly placed | | No |

Google Play may require a closed test with at least 12 testers for 14 days before a new personal
account can publish.

# Readiness for a wider launch

As of 22 December 2026. "Blocks" means it should be done before testers are asked for their time.

| Item | State | Who | Blocks |
|---|---|---|---|
| Release the fixes made after 2.16.0 | Done: 2.17.1 and then 2.18.0, which rebuild exactly from their tags | | No |
| Name: an unrelated [Still launcher](https://play.google.com/store/apps/details?id=com.aispectre.still) is on Google Play, so the store title is "Still: Focus Launcher". No trademark register was searched | Decided | | No |
| Back up the signing key off the build machine and restrict who can read it | Open | Maintainer | Yes |
| Optional exact alarm for the end signal | Done. Delivered on time in forced idle on Android 10 and 16 | | No |
| Hear the end signal on a real phone on battery, lying still, with Alarms & reminders allowed | Open | Maintainer | Yes |
| Google Play: upload the signing key, declarations, data safety form and the demonstration video (`docs/play/focus-block.mp4`, re-recorded on 22 December with the current bunny) | Open | Maintainer | Yes |
| Block force pushes to and deletion of `main`, and require pinned actions | Done | | No |
| TalkBack and battery drain | Not tested | Maintainer | No |
| Other makers' phones | Only Motorola and LG tried; a battery guide and tester checklist are in [DEVICES.md](DEVICES.md) | Closed test | No |
| Independent audit or penetration test | None | | No |
| Languages other than English | Thirteen language files (Hindi, Marathi, Japanese, Spanish, French, German, Portuguese, Italian, Russian, Chinese, Korean, Indonesian, Turkish) written but not yet read by a native reader, and adding one has not yet been tried on a phone; right-to-left mirrors, with some values unevenly placed | Maintainer | No |

Google Play may require a closed test with at least 12 testers for 14 days before a new personal
account can publish.

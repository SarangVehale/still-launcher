# IzzyOnDroid inclusion request (to be submitted by the developer)

[IzzyOnDroid](https://izzyondroid.org/docs/general/AppInclusionPolicy/) takes apps from their
own releases, so Still's signed APKs on GitHub can be used as they are. Requests are made as
public issues on [Codeberg](https://codeberg.org/IzzyOnDroid/repodata/issues), with the
template there. The submitter has to be the developer and answers the questions, including
the one about how large language models were used in the project, so that part is not filled
in here.

What the request would say, from this repository:

| Question | Answer |
|---|---|
| App and licence | Still, a home screen for timed focus blocks; MIT, see `LICENSE`; the bundled fonts are under the SIL Open Font License 1.1 (`NOTICE`) |
| Source | https://github.com/SarangVehale/still-launcher |
| APK | `still-x.y.z.apk` on each GitHub release, with a `.sha256` file; about 1.1 MB, well under the usual 30 MB limit |
| Signing | One release key, the same for every release |
| Network | No `INTERNET` permission; checked on every build by `scripts/check-apk.sh` |
| Permissions | 10, each optional and explained in the app before Android asks; see `docs/SECURITY_REVIEW.md` |
| Trackers, ads, analytics | None |
| Reproducible build | From 2.17.1, a clean clone of the tag rebuilds the published APK exactly, apart from the signature (see `docs/fdroid/README.md`) |
| Anti-features | None expected: no ads, no tracking, no non-free network services or dependencies |

The build already leaves out the dependency-metadata block (`dependenciesInfo` in
`app/build.gradle.kts`), which reviewers often ask for. Read the policy page again before
submitting, as it changes.

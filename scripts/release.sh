#!/usr/bin/env bash
# Builds, signs and publishes the version named in app/build.gradle.kts.
# Run from a clean, up-to-date main branch. See docs/RELEASING.md.
set -euo pipefail
cd "$(dirname "$0")/.."

version=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
tag="v$version"
apk="dist/still-$version.apk"

[[ -f keystore.properties ]] || { echo "keystore.properties is missing: the APK would be unsigned." >&2; exit 1; }
[[ $(git branch --show-current) == main ]] || { echo "Release from main." >&2; exit 1; }
[[ -z $(git status --porcelain) ]] || { echo "The working tree is not clean." >&2; exit 1; }
git fetch -q origin main
[[ $(git rev-parse HEAD) == $(git rev-parse origin/main) ]] || { echo "main differs from origin/main." >&2; exit 1; }
git rev-parse -q --verify "refs/tags/$tag" >/dev/null && { echo "$tag already exists." >&2; exit 1; }

notes=$(awk -v v="[$version]" '$1=="##" {on = ($2==v); next} on' CHANGELOG.md)
[[ -n ${notes//[$'\n ']/} ]] || { echo "CHANGELOG.md has no section for $version." >&2; exit 1; }

# The language files go with the release: the app is English only and adds them from files.
rm -rf dist/packs
scripts/make-packs.py

# From nothing: leftover incremental output once made an APK that a clean clone could not rebuild.
./gradlew --no-build-cache clean testDebugUnitTest lintRelease assembleRelease bundleRelease
scripts/check-apk.sh app/build/outputs/apk/release/app-release.apk
mkdir -p dist
cp app/build/outputs/apk/release/app-release.apk "$apk"
# The bundle is what Google Play takes. It stays here: the APK is the download.
cp app/build/outputs/bundle/release/app-release.aab "dist/still-$version.aab"
(cd dist && sha256sum "still-$version.apk" > "still-$version.apk.sha256")
(cd dist/packs && sha256sum ./*.pack | sed 's|\./||' > still-lang.sha256)

git tag -a "$tag" -m "Still $version"
git push origin "$tag"
gh release create "$tag" "$apk" "$apk.sha256" dist/packs/*.pack dist/packs/still-lang.sha256 --title "Still $version" --notes "$notes"
# A release's tag may not deploy the site, so ask main to, now that there is a new download.
gh workflow run pages.yml --ref main

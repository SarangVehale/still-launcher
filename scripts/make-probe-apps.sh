#!/usr/bin/env bash
# Installs N empty launchable apps to test the launcher with a long app list.
#   scripts/make-probe-apps.sh 150            install
#   scripts/make-probe-apps.sh 150 uninstall  remove
set -euo pipefail
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
BT=$SDK/build-tools/37.0.0
ADB=$SDK/platform-tools/adb
N=${1:-150}
if [[ ${2:-} == uninstall ]]; then
    for i in $(seq 1 "$N"); do "$ADB" uninstall "test.probe.p$i" >/dev/null || true; done
    exit 0
fi
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
words=(Atlas Beacon Cedar Delta Ember Fjord Grove Harbor Iris Juniper Kite Lumen Meadow Nimbus Orbit)
keytool -genkeypair -keystore "$WORK/k.jks" -storepass android -keypass android -alias k \
    -keyalg RSA -keysize 2048 -validity 30 -dname CN=probe >/dev/null 2>&1
for i in $(seq 1 "$N"); do
    cat > "$WORK/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="test.probe.p$i">
  <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
  <application android:label="${words[$((i % ${#words[@]}))]} $i" android:hasCode="false">
    <activity android:name="android.app.Activity" android:exported="true">
      <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
    </activity>
  </application>
</manifest>
XML
    "$BT/aapt2" link -o "$WORK/p.apk" -I "$SDK"/platforms/android-37.0/android.jar --manifest "$WORK/AndroidManifest.xml"
    "$BT/apksigner" sign --ks "$WORK/k.jks" --ks-pass pass:android "$WORK/p.apk"
    "$ADB" install --no-incremental "$WORK/p.apk" >/dev/null
done
echo "installed $N probe apps"

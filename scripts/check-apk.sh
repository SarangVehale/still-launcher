#!/usr/bin/env bash
# Fails if a built APK asks for more than Still is meant to: no network, no debugging, no
# backups, and only the permissions and entry points listed here. Usage: check-apk.sh app.apk
set -euo pipefail
apk=${1:?usage: check-apk.sh app.apk}
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
aapt2=$(ls "$sdk"/build-tools/*/aapt2 | sort -V | tail -1)

allowed_permissions='
android.permission.ACCESS_NOTIFICATION_POLICY
android.permission.EXPAND_STATUS_BAR
android.permission.FOREGROUND_SERVICE
android.permission.FOREGROUND_SERVICE_SPECIAL_USE
android.permission.PACKAGE_USAGE_STATS
android.permission.READ_CALENDAR
android.permission.RECEIVE_BOOT_COMPLETED
android.permission.SCHEDULE_EXACT_ALARM
android.permission.SET_WALLPAPER
android.permission.VIBRATE'

fail=0
problem() { echo "FAIL: $*" >&2; fail=1; }

found=$("$aapt2" dump permissions "$apk" | sed -n "s/^uses-permission.*name='\([^']*\)'.*/\1/p" | sort -u)
extra=$(comm -13 <(printf '%s\n' $allowed_permissions | sort) - <<<"$found")
[[ -z $extra ]] || problem "unexpected permissions: $extra"
grep -qi internet <<<"$found" && problem "the app asks for network access"

# Still ships in English only; other languages are files added later (scripts/make-packs.py).
configs=$("$aapt2" dump configurations "$apk" | sort -u | tr '\n' ' ')
grep -qE '(^| )[a-z]{2}(-r[A-Z]{2})?( |$)' <<<"$configs" && problem "the APK carries other languages: $configs"

manifest=$("$aapt2" dump xmltree --file AndroidManifest.xml "$apk")
grep -q 'debuggable' <<<"$manifest" && problem "the APK is debuggable"
grep -q 'testOnly' <<<"$manifest" && problem "the APK is test only"
grep -q 'allowBackup(0x01010280)=false' <<<"$manifest" || problem "backups are not switched off"
grep -q 'usesCleartextTraffic(0x[0-9a-f]*)=true' <<<"$manifest" && problem "cleartext traffic is allowed"

# Exported entry points: the home screen, and the notification service Android itself binds.
exported=$(awk '/E: (activity|service|receiver|provider) /{name=""} /A: .*:name\(/{n=$0; sub(/.*="/,"",n); sub(/".*/,"",n); name=n} /exported\(0x[0-9a-f]*\)=true/{print name}' <<<"$manifest" | sort | tr '\n' ' ')
[[ $exported == "app.still.launcher.block.FocusTile app.still.launcher.block.NotificationGuard app.still.launcher.ui.HomeActivity " ]] \
  || problem "exported components changed: $exported"

[[ $fail -eq 0 ]] && echo "APK checks passed: $(wc -w <<<"$found") permissions, no network, not debuggable, no backups."
exit $fail

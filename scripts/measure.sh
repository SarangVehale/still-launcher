#!/usr/bin/env bash
# Startup, memory and idle-CPU measurements for an installed build.
# Requires one other home app on the device (so that force-stop gives a real cold start)
# and probe apps from make-probe-apps.sh (test.probe.p1 is the empty-app baseline).
set -euo pipefail
ADB=${ADB:-$HOME/Android/Sdk/platform-tools/adb}
PKG=io.github.sarangvehale.still
ACT=$PKG/app.still.launcher.ui.HomeActivity
BASE=test.probe.p1
RUNS=${RUNS:-10}
sh_() { "$ADB" shell "$@" | tr -d '\r'; }
pause() { read -rt "$1" <> <(:) || true; }
stats() { sort -n | awk '{a[NR]=$1} END {m=(NR%2)?a[(NR+1)/2]:(a[NR/2]+a[NR/2+1])/2; printf "median %s ms (min %s, max %s, n=%d)\n", m, a[1], a[NR], NR}'; }
launch() { sh_ am start -W "${@:2}" -n "$1" | awk -F': ' '/LaunchState/{s=$2} /TotalTime/{print $2, s}'; }
other_home=$(sh_ cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep / | grep -v -e $PKG -e FallbackHome | tail -1 | tr -d ' ')

startup() { # $1 component, $2 package, $3 COLD|WARM|HOT
    for _ in $(seq "$RUNS"); do
        flags=()
        case $3 in
            COLD) sh_ am force-stop "$2" ;;
            # NEW_TASK | CLEAR_TASK recreates the activity while the process stays alive.
            WARM) sh_ am start -W -a android.settings.SETTINGS >/dev/null; flags=(-f 0x10008000) ;;
            HOT) sh_ am start -W -a android.settings.SETTINGS >/dev/null ;;
        esac
        pause 2
        launch "$1" "${flags[@]}"
        pause 1
    done | awk -v want="$3" '$2==want {print $1}' | stats
}

echo "## Startup (another launcher is the temporary default: $other_home)"
sh_ cmd package set-home-activity "$other_home" >/dev/null
echo -n "cold, Still:       "; startup $ACT $PKG COLD
echo -n "cold, empty app:   "; startup $BASE/android.app.Activity $BASE COLD
echo -n "warm, Still:       "; startup $ACT $PKG WARM
launch $ACT >/dev/null
echo -n "hot, Still:        "; startup $ACT $PKG HOT
sh_ cmd package set-home-activity $ACT >/dev/null

mem() { sh_ dumpsys meminfo "$1" | awk '/TOTAL PSS:/{pss=$3; rss=$6} END {printf "PSS %.1f MB, RSS %.1f MB\n", pss/1024, rss/1024}'; }
cpu_ticks() { sh_ cat /proc/"$1"/stat | awk '{print $14+$15}'; }

echo "## Idle on home (60 s)"
sh_ am force-stop $PKG; sh_ input keyevent KEYCODE_HOME; pause 30
pid=$(sh_ pidof $PKG)
echo -n "memory:            "; mem $PKG
sh_ dumpsys gfxinfo $PKG reset >/dev/null; t0=$(cpu_ticks "$pid"); pause 60; t1=$(cpu_ticks "$pid")
echo "CPU time:          $(( (t1 - t0) * 10 )) ms in 60 s"
echo "frames:            $(sh_ dumpsys gfxinfo $PKG | awk -F': ' '/Total frames rendered/{print $2}')"
echo "threads:           $(sh_ ls /proc/"$pid"/task | wc -l)"
echo "## Background footprint (counts of entries naming $PKG)"
echo "services:          $(sh_ dumpsys activity services $PKG | grep -c "ServiceRecord{.*$PKG" || true)"
echo "scheduled jobs:    $(sh_ dumpsys jobscheduler | grep -c "JOB .*$PKG" || true)"
echo "alarms:            $(sh_ dumpsys alarm | grep -c "Alarm{.*$PKG" || true)"
echo "wake locks held:   $(sh_ dumpsys power | grep -c "WAKE_LOCK.*$PKG" || true)"
echo "## Empty app baseline"
sh_ am start -W -n $BASE/android.app.Activity >/dev/null; pause 30
echo -n "memory:            "; mem $BASE
sh_ input keyevent KEYCODE_HOME

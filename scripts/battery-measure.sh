#!/system/bin/sh
# Prints one line for the Still process over a number of seconds: its processor time, the
# processor time of the system server (where checks such as the wait check do their work), frames
# drawn and the average battery current. Push it to the phone and run it there:
#   adb push scripts/battery-measure.sh /data/local/tmp/ && adb shell sh /data/local/tmp/battery-measure.sh 60
# Run it with the same screen, brightness and app in front for each case compared, and repeat each
# case. While charging, a more negative current means more went into the battery, so less was being
# drawn; the current varies by 20 mA or more between identical runs, so trust the processor time.
D=$1; PKG=io.github.sarangvehale.still
pid=$(pidof $PKG)
[ -z "$pid" ] && { echo "no-process"; exit 0; }
sys=$(pidof system_server)
ticks() { set -- $(cat /proc/$1/stat); echo $(( ${14} + ${15} )); }
dumpsys gfxinfo $PKG reset >/dev/null 2>&1
t0=$(ticks $pid); s0=$(ticks $sys); sum=0; n=0; i=0
while [ $i -lt $D ]; do
  v=$(cat /sys/class/power_supply/battery/current_now); sum=$((sum+v)); n=$((n+1)); sleep 1; i=$((i+1))
done
t1=$(ticks $pid); s1=$(ticks $sys)
fr=$(dumpsys gfxinfo $PKG | grep -m1 'Total frames rendered' | sed 's/.*: //')
echo "still_cpu_ms=$(( (t1-t0)*10 )) system_server_cpu_ms=$(( (s1-s0)*10 )) frames=${fr:-0} avg_current_uA=$((sum/n)) secs=$D"

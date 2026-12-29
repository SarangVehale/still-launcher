#!/system/bin/sh
# Prints one line for the Still process over a number of seconds: CPU time, context switches,
# frames drawn and the average battery current. Push it to the phone and run it there:
#   adb push scripts/battery-measure.sh /data/local/tmp/ && adb shell sh /data/local/tmp/battery-measure.sh 60
# Run it with the same screen, brightness and app in front for each case compared. While charging,
# a more negative current means more went into the battery, so less was being drawn.
D=$1; PKG=io.github.sarangvehale.still
pid=$(pidof $PKG)
[ -z "$pid" ] && { echo "no-process"; exit 0; }
ticks() { set -- $(cat /proc/$pid/stat); echo $(( ${14} + ${15} )); }
ctx() { s=0; for f in /proc/$pid/task/*/status; do v=$(grep voluntary_ctxt $f | head -1); n=${v##*:}; s=$((s+${n:-0})); done; echo $s; }
dumpsys gfxinfo $PKG reset >/dev/null 2>&1
t0=$(ticks); c0=$(ctx); sum=0; n=0; i=0
while [ $i -lt $D ]; do
  v=$(cat /sys/class/power_supply/battery/current_now); sum=$((sum+v)); n=$((n+1)); sleep 1; i=$((i+1))
done
t1=$(ticks); c1=$(ctx)
fr=$(dumpsys gfxinfo $PKG | grep -m1 'Total frames rendered' | sed 's/.*: //')
echo "cpu_ms=$(( (t1-t0)*10 )) ctxsw=$((c1-c0)) frames=${fr:-0} avg_current_uA=$((sum/n)) secs=$D"

#!/bin/sh
# Record one animation: rec.sh NAME SECONDS "adb-shell actions run while recording"
# Writes rec/NAME.mp4, rec/NAME-strip.png (frames at 15 fps) and rec/NAME-gaps.txt (frame gaps > 33 ms).
set -eu
NAME=$1; SECS=$2; ACTIONS=$3
HERE=$(cd "$(dirname "$0")" && pwd); OUT=$HERE/rec; mkdir -p "$OUT"
P=$HOME/Library/Android/sdk/platform-tools
S=$($P/adb devices | awk 'NR>1 && $2=="device"{print $1; exit}')
$P/adb -s "$S" shell "screenrecord --time-limit $SECS --bit-rate 8000000 /sdcard/nxrec.mp4" &
REC=$!
sleep 0.8
$P/adb -s "$S" shell "$ACTIONS"
wait $REC || true
$P/adb -s "$S" pull /sdcard/nxrec.mp4 "$OUT/$NAME.mp4" >/dev/null
$P/adb -s "$S" shell rm -f /sdcard/nxrec.mp4
ffprobe -v error -select_streams v:0 -show_entries frame=pts_time -of csv=p=0 "$OUT/$NAME.mp4" \
  | awk -F, 'NR>1 { d=($1-p)*1000; if (d>33.5) { n++; printf "gap %.0f ms at %.2f s\n", d, $1 } } { p=$1; c++ } END { printf "frames %d, gaps>33ms %d\n", c, n+0 }' > "$OUT/$NAME-gaps.txt"
cat "$OUT/$NAME-gaps.txt" | tail -n 1

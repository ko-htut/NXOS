#!/bin/sh
# Measures the All apps motion on a phone: 4 open (swipe up from the dock) / close (Back) cycles, then
# prints NX Home's thread CPU time and every motion's frame gaps from HWUI framestats (NX Home renders into a
# TextureView, so each Flutter frame that reaches the screen is one HWUI frame).
#   tool/drawer_bench.sh [OUT_DIR]      (adb must reach the phone; set ANDROID_SERIAL if more than one)
# Phone: NX Home in front, unlocked, nothing else touching the screen. Swipe coordinates are for the NX1
# (540 x 1168 px): x 270 lies between dock icons. A gap of 33 ms or more inside a motion is a missed vsync;
# the last gap of a motion is the frame after it stopped (not visible).
set -eu
OUT=${1:-/tmp}
DIR=$(cd "$(dirname "$0")" && pwd)
adb shell 'cat > /data/local/tmp/nx_drawer_bench.sh' <<'DEV'
P=$(pidof dev.nx1.home)
st() { for t in /proc/$P/task/*; do n=$(cat $t/comm 2>/dev/null); case "$n" in dev.nx1.home|JNISurfaceTextu|RenderThread) echo "$1 $n $(cat $t/schedstat)";; esac; done; }
dumpsys gfxinfo dev.nx1.home reset >/dev/null
st before
for i in 1 2 3 4; do
  input swipe 270 985 270 585 120; sleep 1.3
  input keyevent 4; sleep 1.3
done
st after
dumpsys gfxinfo dev.nx1.home framestats > /data/local/tmp/nx_drawer_gfx.txt
DEV
adb shell sh /data/local/tmp/nx_drawer_bench.sh > "$OUT/drawer-cpu.txt"
adb shell cat /data/local/tmp/nx_drawer_gfx.txt > "$OUT/drawer-gfx.txt"
python3 "$DIR/frame_report.py" "$OUT/drawer-cpu.txt" "$OUT/drawer-gfx.txt"

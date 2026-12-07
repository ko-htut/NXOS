#!/bin/sh
# NX emulator: an Android 17 AVD shaped like the NX1 (540 x 1168, 270 dpi, the real 220 x 68 camera hole) running
# the NX apps as ordinary apps, plus helpers for fake calls, SMS and battery events. See README.md.
#
#   work/nx-emulator/nx_emu.sh create            make the AVD (once)
#   work/nx-emulator/nx_emu.sh start             open the emulator window and wait for boot
#   work/nx-emulator/nx_emu.sh setup             NX1 cutout + install NX apps + NX default apps (after every boot)
#   work/nx-emulator/nx_emu.sh install           reinstall the NX apps from outputs/ only
#   work/nx-emulator/nx_emu.sh call 0912345678   incoming call     (answer / hangup NUMBER)
#   work/nx-emulator/nx_emu.sh sms 0912345678 "text"                incoming SMS
#   work/nx-emulator/nx_emu.sh battery 15 none   level and charger (ac | usb | none)
#   work/nx-emulator/nx_emu.sh shot FILE.png     screenshot
#   work/nx-emulator/nx_emu.sh stop
#
# NX OS itself (the NX system image in the emulator; NX Island, NX SystemUI and NX Quickstep work there):
#   work/nx-emulator/nx_emu.sh os image          build ~/.android/nx-os-sysimg from work/nx-system/out/system-nx.img
#   work/nx-emulator/nx_emu.sh os create         make the NX1_OS AVD (once)
#   work/nx-emulator/nx_emu.sh os start          boot NX OS (add "fresh" to wipe its data), unlock
#   work/nx-emulator/nx_emu.sh os install A.apk  install newer NX APKs than the image has (same platform key)
#   work/nx-emulator/nx_emu.sh os call|answer|hangup|sms|battery|shot|stop ...   as above, on NX OS
set -eu
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}
PATH=$SDK/platform-tools:$SDK/emulator:$SDK/cmdline-tools/latest/bin:$PATH
AVD=NX1_API37
PORT=5580
OS=0
if [ "${1:-}" = os ]; then OS=1; AVD=NX1_OS; PORT=5582; shift; fi
SYSDIR=$HOME/.android/nx-os-sysimg/arm64-v8a
S=emulator-$PORT
IMAGE="system-images;android-37.2;google_apis_ps16k;arm64-v8a"
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
OUT=$ROOT/outputs
a() { adb -s "$S" "$@"; }

wait_boot() {
  a wait-for-device
  i=0
  until [ "$(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
    i=$((i + 1)); [ $i -gt 100 ] && { echo "boot timed out" >&2; exit 1; }
    sleep 3
  done
}

latest() { ls "$OUT"/$1 2>/dev/null | sort -V | tail -n 1; }

install_apps() {
  for f in "$(latest 'NX-Home-*-release-arm64.apk')" "$OUT/NX-Phone.apk" "$OUT/NX-Messages.apk" "$OUT/NX-Contacts.apk" \
           "$OUT/NX-Calculator.apk" "$OUT/NX-Clock.apk" "$OUT/NX-Calendar.apk" "$OUT/NX-Files.apk" \
           "$OUT/NX-Gallery.apk" "$OUT/NX-Browser.apk" "$(latest 'NX-Themes-2.*.apk')"; do
    [ -f "$f" ] || { echo "missing $f" >&2; continue; }
    printf '%s: ' "$(basename "$f")"
    a install -r -g --no-incremental "$f" 2>&1 | tail -n 1
  done
}

case "${1:-}" in
image) python3 -I "$ROOT/work/nx-emulator/make_nx_os_image.py" ;;
create)
  echo no | avdmanager create avd -n "$AVD" -k "$IMAGE" -d pixel_4a 2>/dev/null || true
  NX_OS=$OS SYSDIR=$SYSDIR python3 - "$HOME/.android/avd/$AVD.avd/config.ini" <<'EOF'
import sys
p = sys.argv[1]
want = {"hw.lcd.width": "540", "hw.lcd.height": "1168", "hw.lcd.density": "270", "skin.name": "540x1168",
        "skin.path": "_no_skin", "skin.dynamic": "yes", "showDeviceFrame": "no", "hw.ramSize": "4096",
        "disk.dataPartition.size": "8G", "hw.keyboard": "yes", "hw.gpu.enabled": "yes", "hw.gpu.mode": "auto",
        "hw.cpu.ncore": "4", "avd.ini.displayname": "NX1 (API 37)"}
import os
if os.environ.get("NX_OS") == "1":
    want["avd.ini.displayname"] = "NX OS (NX1)"
    want["image.sysdir.1"] = os.environ["SYSDIR"] + "/"
out, seen = [], set()
for line in open(p).read().splitlines():
    k = line.split("=", 1)[0].strip()
    out.append(f"{k}={want[k]}" if k in want else line)
    seen.add(k)
out += [f"{k}={v}" for k, v in want.items() if k not in seen]
open(p, "w").write("\n".join(out) + "\n")
EOF
  echo "created $AVD"
  ;;
start)
  if [ $OS = 1 ]; then
    [ -f "$SYSDIR/system.img" ] || { echo "run: $0 os image" >&2; exit 1; }
    wipe=""; [ "${2:-}" = fresh ] && wipe=-wipe-data
    nohup emulator -avd "$AVD" -port "$PORT" -sysdir "$SYSDIR" $wipe -no-snapshot -netdelay none -netspeed full \
      >/tmp/nx-os-emulator.log 2>&1 &
    wait_boot
    a shell 'wm dismiss-keyguard' >/dev/null 2>&1 || true
  else
    nohup emulator -avd "$AVD" -port "$PORT" -no-snapshot-save -netdelay none -netspeed full >/tmp/nx-emulator.log 2>&1 &
    wait_boot
  fi
  echo "$S booted"
  ;;
setup)
  wait_boot
  a root >/dev/null; sleep 2; wait_boot
  # The pixel_4a device profile turns on its own punch-hole overlay; the NX1 hole replaces it. Fabricated
  # overlays do not survive a reboot, so run setup after every boot.
  a shell 'cmd overlay disable --user 0 com.android.internal.emulation.pixel_4a
    cmd overlay fabricate --target android --name nx1cutout android:string/config_mainBuiltInDisplayCutout 0x03 \
      "M -76,21 L 76,21 A 34,34 0 0 1 76,89 L -76,89 A 34,34 0 0 1 -76,21 Z"
    cmd overlay fabricate --target android --name nx1cutoutrect \
      android:string/config_mainBuiltInDisplayCutoutRectApproximation 0x03 "M -110,21 L 110,21 L 110,89 L -110,89 Z"
    cmd overlay enable --user 0 com.android.shell:nx1cutout
    cmd overlay enable --user 0 com.android.shell:nx1cutoutrect'
  install_apps
  a shell 'cmd role add-role-holder android.app.role.HOME dev.nx1.home
    cmd role add-role-holder android.app.role.DIALER dev.nx1.phone
    cmd role add-role-holder android.app.role.SMS dev.nx1.messages
    cmd role add-role-holder android.app.role.BROWSER dev.nx1.browser
    input keyevent 3'
  a shell 'dumpsys display' | grep -o 'DisplayCutout{insets=Rect([^)]*)' | sed -n 1p
  ;;
install)
  if [ $OS = 1 ]; then
    shift
    for f in "$@"; do printf '%s: ' "$(basename "$f")"; a install -r --no-incremental "$f" 2>&1 | tail -n 1; done
  else
    install_apps
  fi
  ;;
call) a emu gsm call "$2" ;;
answer) a emu gsm accept "$2" ;;
hangup) a emu gsm cancel "$2" ;;
sms) a emu sms send "$2" "$3" ;;
battery)
  a emu power capacity "$2"
  case "${3:-none}" in
    ac) a emu power ac on; a emu power status charging ;;
    usb) a emu power ac off; a shell cmd battery set usb 1; a emu power status charging ;;
    *) a emu power ac off; a shell cmd battery set usb 0; a emu power status discharging ;;
  esac
  ;;
shot) a exec-out screencap -p > "$2"; echo "$2" ;;
stop) a emu kill ;;
*) sed -n 2,14p "$0"; exit 1 ;;
esac

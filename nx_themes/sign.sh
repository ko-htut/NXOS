#!/bin/sh
# Signs the release build with the public AOSP platform key that the NX1 GSI's
# framework and  use, so NX Themes gets WRITE_SECURE_SETTINGS, MODIFY_DAY_NIGHT_MODE and SET_WALLPAPER_COMPONENT.
set -eu
cd "$(dirname "$0")"
BT="${ANDROID_HOME:-$HOME/Library/Android/sdk}/build-tools/36.1.0"
KEYS=../work/nx-systemui/aosp-development-signing
IN=app/build/outputs/apk/release/app-release-unsigned.apk
OUT=${1:-../outputs/NX-Themes.apk}
"$BT/zipalign" -f -P 16 4 "$IN" build-aligned.apk
"$BT/apksigner" sign --key "$KEYS/platform.pk8" --cert "$KEYS/platform.x509.pem" \
  --out "$OUT" build-aligned.apk
rm -f build-aligned.apk
"$BT/apksigner" verify --print-certs "$OUT" | grep SHA-256
shasum -a 256 "$OUT"

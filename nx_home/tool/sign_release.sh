#!/bin/sh
# Signs an NX Home release APK with key rotation: v1/v2 keep the original debug
# signer (so existing installs and the system copy accept the update) and the
# v3 block carries the debug -> release lineage plus the release key.
# Keys live outside the repo in ~/.nx1-keys (back that folder up!).
#
# usage: tool/sign_release.sh build/app/outputs/flutter-apk/app-release.apk OUT.apk
set -eu
IN=$1
OUT=$2
K="$HOME/.nx1-keys"
BT="${ANDROID_HOME:-$HOME/Library/Android/sdk}/build-tools/36.1.0"
for f in "$K/nx-home-release.jks" "$K/.release.pass" "$K/nx-home-lineage.bin" "$HOME/.android/debug.keystore"; do
  [ -f "$f" ] || { echo "missing $f" >&2; exit 1; }
done
"$BT/apksigner" sign \
  --ks "$HOME/.android/debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android \
  --next-signer --ks "$K/nx-home-release.jks" --ks-key-alias nxhome --ks-pass "file:$K/.release.pass" \
  --lineage "$K/nx-home-lineage.bin" \
  --out "$OUT" "$IN"
"$BT/apksigner" verify --verbose --print-certs "$OUT" | grep -E "Verified using v3|Signer #1 certificate SHA-256|Signer \(minSdkVersion=.*\) #1 certificate SHA-256" || true
shasum -a 256 "$OUT"

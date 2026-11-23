#!/bin/sh
# Builds the NX recents-provider RRO (config_recentsComponentName → NX Quickstep), platform-signed with the public AOSP test key.
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}
BT=$SDK/build-tools/36.1.0
KEYS=$HERE/../../nx-systemui/aosp-development-signing
OUT=$HERE/out; rm -rf "$OUT"; mkdir -p "$OUT"
"$BT/aapt2" compile --dir "$HERE/res" -o "$OUT/compiled.zip"
"$BT/aapt2" link -I "$SDK/platforms/android-36/android.jar" --manifest "$HERE/AndroidManifest.xml" \
  --min-sdk-version 29 --target-sdk-version 36 --no-resource-removal -o "$OUT/unsigned.apk" "$OUT/compiled.zip"
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --key "$KEYS/platform.pk8" --cert "$KEYS/platform.x509.pem" --out "$OUT/NXRecentsProvider.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$OUT/NXRecentsProvider.apk" | grep -q c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8
rm -f "$OUT/compiled.zip" "$OUT/unsigned.apk" "$OUT/aligned.apk" "$OUT"/*.idsig
shasum -a 256 "$OUT/NXRecentsProvider.apk"

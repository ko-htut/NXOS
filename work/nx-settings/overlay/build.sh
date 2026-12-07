#!/bin/sh
# Builds the NX Settings branding RRO (About NX1), platform-signed with the public AOSP test key.
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}
BT=$SDK/build-tools/36.1.0
KEYS=$HERE/../../nx-systemui/aosp-development-signing
OUT=$HERE/out; rm -rf "$OUT"; mkdir -p "$OUT"
"$BT/aapt2" compile --dir "$HERE/res" -o "$OUT/compiled.zip"
# The home-page XML references Settings' own resources (@com.android.settings:…), so link against the device's
# Settings APK; the overlay takes package id 0x80 so its ids don't collide with Settings' 0x7f.
TARGET=$HERE/../Settings-target.apk
# Link against the phone's framework-res (adb pull /system/framework/framework-res.apk), not the SDK's android.jar:
# the Settings XML copies use private framework drawables, whose ids differ between the SDK and the device.
FRAMEWORK=$HERE/../framework-res-target.apk
"$BT/aapt2" link -I "$FRAMEWORK" -I "$TARGET" --package-id 0x80 --allow-reserved-package-id \
  --manifest "$HERE/AndroidManifest.xml" \
  --min-sdk-version 29 --target-sdk-version 36 --no-resource-removal -o "$OUT/unsigned.apk" "$OUT/compiled.zip"
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --key "$KEYS/platform.pk8" --cert "$KEYS/platform.x509.pem" --out "$OUT/NXSettings.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$OUT/NXSettings.apk" | grep -q c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8
rm -f "$OUT/compiled.zip" "$OUT/unsigned.apk" "$OUT/aligned.apk" "$OUT"/*.idsig
shasum -a 256 "$OUT/NXSettings.apk"

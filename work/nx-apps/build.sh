#!/bin/sh
# Builds the NX core-app RROs (Clock, Files, Calendar), platform-signed. Each links against its target APK in
# targets/ (pulled from the phone) so styles can name the app's private attributes (@*pkg: / ?*pkg:).
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}
BT=$SDK/build-tools/36.1.0
KEYS=$HERE/../nx-systemui/aosp-development-signing
OUT=$HERE/out; mkdir -p "$OUT"
for pair in deskclock:com.android.deskclock documentsui:com.android.documentsui calendar:com.android.calendar; do
  app=${pair%%:*}; target=${pair#*:}
  name=NX$(echo $app | awk '{print toupper(substr($0,1,1)) substr($0,2)}')Overlay
  T=$OUT/tmp-$app; rm -rf "$T"; mkdir -p "$T"
  "$BT/aapt2" compile --dir "$HERE/$app/res" -o "$T/compiled.zip"
  "$BT/aapt2" link -I "$SDK/platforms/android-36/android.jar" -I "$HERE/targets/$target.apk" \
    --package-id 0x80 --allow-reserved-package-id --manifest "$HERE/$app/AndroidManifest.xml" \
    --min-sdk-version 31 --target-sdk-version 36 --no-resource-removal -o "$T/unsigned.apk" "$T/compiled.zip"
  "$BT/zipalign" -f 4 "$T/unsigned.apk" "$T/aligned.apk"
  "$BT/apksigner" sign --key "$KEYS/platform.pk8" --cert "$KEYS/platform.x509.pem" --out "$OUT/$name.apk" "$T/aligned.apk"
  rm -rf "$T" "$OUT/$name.apk.idsig"
  shasum -a 256 "$OUT/$name.apk"
done

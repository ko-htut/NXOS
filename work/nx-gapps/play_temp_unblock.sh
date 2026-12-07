#!/bin/sh
# NX1 dev GApps build: temporary workaround when Google flags the device "isn't Play Protect certified"
# (GMS then disables Play Store). Clears GSF / Play services / Play Store data -> fresh check-in with a NEW
# GSF ID, re-grants GMS runtime permissions, re-enables Play Store, reboots. Only a grace period: the real fix is
# registering the GSF ID at https://www.google.com/android/uncertified (done by the owner, signed in).
# Deletes those three apps' data (not photos/messages/other apps). Run only with the owner's OK.
set -eu
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
S=$("$ADB" devices | awk 'NR>1 && $2=="device"{print $1}' | sed -n 1p)
[ -n "$S" ] || { echo "NX1 not connected"; exit 1; }
for p in com.google.android.gsf com.google.android.gms com.android.vending; do
  printf '%s: ' "$p"; "$ADB" -s "$S" shell pm clear "$p"
done
for perm in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION ACCESS_BACKGROUND_LOCATION READ_PHONE_STATE READ_CONTACTS \
            POST_NOTIFICATIONS ACTIVITY_RECOGNITION BLUETOOTH_CONNECT BLUETOOTH_SCAN NEARBY_WIFI_DEVICES; do
  "$ADB" -s "$S" shell pm grant com.google.android.gms "android.permission.$perm" 2>/dev/null || true
done
"$ADB" -s "$S" shell pm enable com.android.vending
"$ADB" -s "$S" reboot
echo "Rebooting. After boot: open Play Store, sign in if asked."

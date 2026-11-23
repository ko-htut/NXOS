# NX Installer

NX Installer is the NX-themed APK install and uninstall screen for the NX1 AOSP 17 GSI. It replaces the stock
`com.android.packageinstaller` by being installed as an update of that system app. There is no reflash and no system
image change.

## Why this route is safe

- The GSI PackageInstaller (`/system/priv-app/PackageInstaller`) is signed with the public AOSP platform key
  (`c8a2e9bc…`). `sign.sh` signs NX Installer with the same key
  (`../work/nx-systemui/aosp-development-signing`). Android therefore accepts it as an update, and it stays a
  privileged system app.
- At boot, PackageManagerService needs exactly one system activity for `INSTALL_PACKAGE` (content + APK mime) and
  one for `DELETE` (`package:`). If not, system_server stops. `InstallStart` and `UninstallerActivity` keep the stock
  names. Their intent filters were diffed against the stock manifest and are identical.
- Only permissions the factory app already requests are used, so the privileged grants carry over.
- **Rollback (tested 2026-11-23).** Android will not remove updates of the system-required installer:
  `pm uninstall-system-updates` fails with "Attempted to delete system required package". A user build also refuses
  version downgrades. The way back is to install the **stock code as a newer update**.
  `make_rollback.py` raises the stock APK's versionCode, and it is then signed with the same platform key:
  ```
  python3 -I make_rollback.py ../work/nx-installer/stock/PackageInstaller.apk /tmp/rb.apk <code above current NX>
  zipalign -f -P 16 4 /tmp/rb.apk /tmp/rb-aligned.apk
  apksigner sign --key ../work/nx-systemui/aosp-development-signing/platform.pk8 \
    --cert ../work/nx-systemui/aosp-development-signing/platform.x509.pem --out rollback.apk /tmp/rb-aligned.apk
  adb install -r rollback.apk
  ```
  `../outputs/Stock-PackageInstaller-rollback-3900.apk` was installed once to test this, and it worked. It is now
  older than NX 4000, so a new rollback needs a code above the current NX build. If the phone cannot boot, wiping
  data from the bootloader (`fastboot -w`) also removes the update.
- Each NX build must use a higher `versionCode` than whatever is installed (currently 4000).

## What it does

| Request | Behaviour |
|---|---|
| `VIEW` / `INSTALL_PACKAGE` with an APK `content://` URI (Files, browsers) | Checks the requesting app the way the stock installer does. The system Downloads provider is exempt from the declaration check, and `EXTRA_ORIGINATING_UID` is trusted only from it or from privileged apps. The checks cover `REQUEST_INSTALL_PACKAGES`, the "Install unknown apps" app-op and user restrictions. If not allowed, it offers Settings. Then it copies the APK, shows icon, name, new or update version and the requesting app, and installs it with a session. The result screen has Open and Done. |
| `CONFIRM_INSTALL` / `CONFIRM_PRE_APPROVAL` | Another installer's session is waiting. The same source check runs, then the user's answer goes back through `setPermissionsResult`. |
| `DELETE` / `UNINSTALL_PACKAGE` | The caller needs `REQUEST_DELETE_PACKAGES`. The screen offers Uninstall, or Uninstall updates for an updated system app. Factory system apps are refused. `EXTRA_UNINSTALL_ALL_USERS` and `EXTRA_RETURN_RESULT` are supported. |
| Not supported yet | Developer verification (Android 17), restoring archived apps, installing an existing package for another user, and the "app installed" notification. Each shows an NX message instead of failing silently. |

Every screen is the NX bottom sheet: cream card, sprout mascot, rounded app icon and mint pill buttons (pink for
uninstall and errors). The window hides non-system overlays, and the buttons ignore obscured touches, so another
app cannot draw over Install.

## Build

```
./gradlew --offline :app:assembleRelease
./sign.sh          # → ../outputs/NX-Installer-1.0.apk
```

`../outputs/NX-Installer-TestApp.apk` (`dev.nx1.installtest`, no code) is a harmless APK for testing install and
uninstall.

## Phone checks after `adb install -r` (do these before any reboot)

```
adb shell pm path com.android.packageinstaller                # → /data/app/…
adb shell dumpsys package com.android.packageinstaller | grep -E "INSTALL_PACKAGES|DELETE_PACKAGES|PRIVILEGED"
adb shell cmd package resolve-activity --brief -a android.intent.action.INSTALL_PACKAGE \
    -d content://x/y.apk -t application/vnd.android.package-archive   # → .InstallStart
adb shell cmd package resolve-activity --brief -a android.intent.action.DELETE -d package:x   # → .UninstallerActivity
```

# NX Setup

The first-boot setup wizard: welcome and language, Wi-Fi, navigation style (gestures or 3 buttons), colour (NX green or from wallpaper) and a finish page.

| | |
|---|---|
| Package | `dev.nx1.setup` |
| Version | 1.1 (versionCode 5) |
| SDK | min 36, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed as a priv-app in `/system/priv-app/NXSetup` with `/system/etc/permissions/privapp-permissions-nx-setup.xml` (`WRITE_SECURE_SETTINGS`, `CHANGE_CONFIGURATION`, `CHANGE_OVERLAY_PACKAGES`). Runs only on a fresh or factory-reset phone (HOME + `SETUP_WIZARD`, priority 5). Finishing sets `device_provisioned` and `user_setup_complete` and disables `SetupActivity`.

## Components

| Type | Class |
|---|---|
| Activity | `.SetupActivity` |
| Activity | `.PreviewActivity` |

## Permissions

`ACCESS_NETWORK_STATE`, `WRITE_SECURE_SETTINGS`, `CHANGE_CONFIGURATION`, `WRITE_SETTINGS`, `CHANGE_OVERLAY_PACKAGES`

## Build and install

```bash
cd nx_setup
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

## Notes

- `PreviewActivity` replays the pages on a phone that is already set up, without writing those flags.

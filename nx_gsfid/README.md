# NX GSF ID (developer tool)

Reads the Google Services Framework ID so an uncertified device can be registered at google.com/android/uncertified. Only needed on GApps dev builds.

| | |
|---|---|
| Package | `dev.nx1.gsfid` |
| Version | 0.1 (versionCode 1) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English |

## Place in NX OS

Not part of any system image. GmsCore 26.45 hands `android_id` only to its own uid, Google-signed apps or the device / profile owner, so this app has to be the device owner for a moment.

## Components

| Type | Class |
|---|---|
| Activity | `.MainActivity` |
| Receiver | `.Admin` |

## Permissions

`com.google.android.providers.gsf.permission.READ_GSERVICES`

## Build and install

```bash
cd nx_gsfid
./gradlew --offline :app:assembleDebug
```

## Notes

- Procedure (all accounts removed first):
  1. `adb install -t app-debug.apk` (test-only device admin)
  2. `adb shell dpm set-device-owner dev.nx1.gsfid/.Admin`
  3. Launch it; read `NxGsf gsf_id=` from logcat
  4. `adb shell dpm remove-active-admin dev.nx1.gsfid/.Admin`, then uninstall
- Never ship this app; it is a device-owner tool.

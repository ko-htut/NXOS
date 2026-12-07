# NX Phone

Dialpad, call log (Recents), contacts shortcut and the in-call screen (`InCallActivity`, proximity screen-off).

| | |
|---|---|
| Package | `dev.nx1.phone` |
| Version | 1.1.3 (versionCode 7) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXPhone`. Holds the Dialer role (`telecom get-default-dialer` = `dev.nx1.phone`). The stock Dialer stays Telecom's **system dialer** (emergency / fallback in-call UI) via NXIdentity 1.7 (`config_defaultDialer` = `com.android.dialer`). Because Telecom binds `<pkg>/com.android.incallui.InCallServiceImpl` when default = system, NX Phone also answers to that class name. Answers DIAL / `tel:` and the call-log VIEW from missed-call notifications.

## Components

| Type | Class |
|---|---|
| Activity | `.DialerActivity` |
| Activity | `.InCallActivity` |
| Service | `.CallService` |
| Service | `com.android.incallui.InCallServiceImpl` |
| Receiver | `.CallActionReceiver` |

## Permissions

`CALL_PHONE`, `READ_CALL_LOG`, `READ_CONTACTS`, `READ_PHONE_STATE`, `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `WAKE_LOCK`

## Build and install

```bash
cd nx_phone
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

## Notes

- Test calls on the emulator (`work/nx-emulator`) before touching the owner's phone.

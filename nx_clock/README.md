# NX Clock

Alarm, timer, stopwatch and world clock. Alarms use `setAlarmClock`; a full-screen `RingActivity` with a foreground `RingService` plays the alarm.

| | |
|---|---|
| Package | `dev.nx1.clock` |
| Version | 1.1.4 (versionCode 8) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXClock`. `HandleApiCalls` answers `SET_ALARM` and `SET_TIMER`, so other apps and the system open NX Clock. DeskClock's launcher and alarm/timer intents are turned off. Default alarm sound is `NX_Morning.ogg` (`ro.config.alarm_alert`).

## Components

| Type | Class |
|---|---|
| Activity | `.ClockActivity` |
| Activity | `.HandleApiCalls` |
| Activity | `.RingActivity` |
| Service | `.RingService` |
| Receiver | `.ClockReceiver` |
| Receiver | `.ActionReceiver` |

## Permissions

`USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `WAKE_LOCK`, `READ_MEDIA_AUDIO`

## Build and install

```bash
cd nx_clock
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

## Notes

- Alarms are re-armed after boot (`RECEIVE_BOOT_COMPLETED`).

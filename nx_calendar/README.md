# NX Calendar

Month and day views, create / edit events through `CalendarContract`, and reminders (`ReminderReceiver` posts the notifications).

| | |
|---|---|
| Package | `dev.nx1.calendar` |
| Version | 1.0.6 (versionCode 7) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXCalendarApp`. The stock Calendar launcher, event screens and reminder receiver are turned off by component overrides. Answers `VIEW content://com.android.calendar/time/<ms>` (open at a date) in `CalendarActivity`, with and without the provider's `time/epoch` type, and INSERT / VIEW events in `EventActivity`.

## Components

| Type | Class |
|---|---|
| Activity | `.CalendarActivity` |
| Activity | `.EventActivity` |
| Receiver | `.ReminderReceiver` |

## Permissions

`READ_CALENDAR`, `WRITE_CALENDAR`, `POST_NOTIFICATIONS`

## Build and install

```bash
cd nx_calendar
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

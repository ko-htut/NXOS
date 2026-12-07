# NX Quickstep

The system half of NX: recents provider, gesture navigation bar, NX Island, the NX Settings hub (Themes, Gestures, Screen time, Lock screen, What's new), the NX volume panel and the NX charging-clock dream.

| | |
|---|---|
| Package | `dev.nx1.quickstep` |
| Version | 0.14.0 (versionCode 47) |
| SDK | min 36, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXQuickstep`, signed with the platform key (≈40 signature permissions: `MANAGE_ACTIVITY_TASKS`, `MONITOR_INPUT`, `STATUS_BAR_SERVICE`, …). The `dev.nx1.overlay.framework.recents` RRO points `config_recentsComponentName` at it; SystemUI binds `NxQuickstepService` (`QUICKSTEP_SERVICE`). On this SystemUI the provider must draw the navigation bar (`NavBar.kt`). Disable the recents RRO and reboot to get Launcher3 back.

## Components

| Type | Class |
|---|---|
| Activity | `.RecentsActivity` |
| Activity | `.NxSettingsActivity` |
| Activity | `.NxThemesActivity` |
| Service | `.NxClockDream` |
| Activity | `.NxGesturesActivity` |
| Activity | `.NxScreenTimeActivity` |
| Provider | `.NxActionsProvider` |
| Activity | `.NxWhatsNewActivity` |
| Activity | `.NxLockScreenActivity` |
| Service | `.NxVolumePanelService` |
| Service | `.NxQuickstepService` |

## Permissions

`MANAGE_ACTIVITY_TASKS`, `START_TASKS_FROM_RECENTS`, `REMOVE_TASKS`, `REAL_GET_TASKS`, `REORDER_TASKS`, `READ_FRAME_BUFFER`, `QUERY_ALL_PACKAGES`, `VIBRATE`, `START_ACTIVITIES_FROM_BACKGROUND`, `STATUS_BAR`, `STATUS_BAR_SERVICE`, `MONITOR_INPUT`, `INTERNAL_SYSTEM_WINDOW`, `CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS`, `STOP_APP_SWITCHES`, `BROADCAST_CLOSE_SYSTEM_DIALOGS`, `ALLOW_SLIPPERY_TOUCHES`, `SYSTEM_APPLICATION_OVERLAY`, `SYSTEM_ALERT_WINDOW`, `WRITE_SECURE_SETTINGS`, `MODIFY_DAY_NIGHT_MODE`, `SET_WALLPAPER`, `CUSTOMIZE_SYSTEM_UI`, `ACCESS_SURFACE_FLINGER`, `ROTATE_SURFACE_FLINGER`, `WAKEUP_SURFACE_FLINGER`, `READ_DEVICE_CONFIG`, `INTERACT_ACROSS_USERS`, `INTERACT_ACROSS_USERS_FULL`, `MANAGE_KEY_GESTURES`, `RECEIVE_BOOT_COMPLETED`, `DEVICE_POWER`, `PACKAGE_USAGE_STATS`, `MEDIA_CONTENT_CONTROL`, `READ_PRIVILEGED_PHONE_STATE`, `EXPAND_STATUS_BAR`

## Build and install

```bash
cd nx_quickstep
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

## Notes

- A data update cannot gain signature permissions the `/system` copy did not request. New permissions need a reflash.
- NX Island geometry follows the measured camera hole (160,21)–(380,89); see `work/nx-island/GEOMETRY.md`.
- Design: `work/nx-recents/PLAN.md`.

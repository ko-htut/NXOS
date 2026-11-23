# Cute NX startup assets and phone trial

`generate.py` and `render_assets.swift` extend the existing code-native NX sprout artwork.
The 540×1168 lock wallpaper keeps its top 500 pixels clear for native clock and notifications.
The boot ZIP contains a 60-frame introduction and a 90-frame loop at 30fps. Every PNG is
validated and ZIP entries use STORED compression. Sources and hashes are in
`../../outputs/nx-cute-startup/validation.json`.

The current phone has the matching LOCK-only wallpaper, forest-green native clock seed,
and NX Home 0.4.1's foreground arrival animation after system unlock. This does not replace
SystemUI's authentication or native unlock controller. See `phone-verification.json` and
actual phone screenshots/video in that output directory.

The USER_PRESENT receiver listens only to that protected system action. Exporting this
receiver permits delivery from SystemUI's privileged UID; the handler only requests a
focused, one-shot launcher reveal. It does not perform wallpaper or privileged operations.
[Android receiver guidance](https://developer.android.com/develop/background-work/background-tasks/broadcasts)
and the [protected action definition](https://developer.android.com/reference/android/content/Intent#ACTION_USER_PRESENT)
describe these boundaries.

## Boot animation installation is not completed

The prepared ZIP has not been installed on the phone. Live checks found a user build,
ro.debuggable=0 and shell UID 2000, no boot-animation APEX, an empty ro.product.bootanim.file,
and no writable supported system/product/OEM animation directory. The exact retained
bootanimation library contains no /data/local override path.

The pinned [GsiService implementation](https://android.googlesource.com/platform/system/gsid/+/35a92d40f529b605fad8ff622691e76901044cc8/gsi_service.cpp)
requires privileged installation and rejects a running GSI. Normal
[Android 17 DSU installation](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-release/packages/DynamicSystemInstallationService/src/com/android/dynsystem/InstallationAsyncTask.java)
removes the previous guest and creates userdata again. A supported in-place replacement
preserving this guest's data was not established. No guest reinstallation or OS image write
was attempted for this cosmetic asset. The original China OS and bootloader splash/Orange
State remain outside these changes.

## Restoration boundary

The trial originally inherited the Home wallpaper (lock ID -1). Clearing FLAG_LOCK through
WallpaperManager would therefore restore that inherited Home image; an arbitrary positive
old lock ID would not be a backup of its picture. The original clock-setting JSON is saved
in `work/nx-cute-startup/clock-settings-before.json` at the workspace root. Existing Android
wallpaper/clock controls remain available. Do not claim a wallpaper ID alone can restore a
previous private image.

# NX Gallery

Photo and video grid with a zoomable viewer and set-as-wallpaper.

| | |
|---|---|
| Package | `dev.nx1.gallery` |
| Version | 1.1.1 (versionCode 3) |
| SDK | min 33, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXGallery` with default `READ_MEDIA_*` grants. Gallery3D's launcher / VIEW activity is turned off.

## Components

| Type | Class |
|---|---|
| Activity | `.GalleryActivity` |
| Activity | `.ViewerActivity` |

## Permissions

`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `SET_WALLPAPER`

## Build and install

```bash
cd nx_gallery
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

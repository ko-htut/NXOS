# NX Files

File manager: folders, categories (images, video, audio, documents, downloads), copy / move / rename / delete and share.

| | |
|---|---|
| Package | `dev.nx1.files` |
| Version | 1.0.5 (versionCode 6) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXFiles`. DocumentsUI's launcher entry is turned off, but DocumentsUI stays the system file picker. Needs `MANAGE_EXTERNAL_STORAGE` (all-files access).

## Components

| Type | Class |
|---|---|
| Activity | `.FilesActivity` |

## Permissions

`MANAGE_EXTERNAL_STORAGE`

## Build and install

```bash
cd nx_files
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

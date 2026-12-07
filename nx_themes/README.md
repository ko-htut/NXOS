# NX Themes

The NX Theme Store: palettes (NX green, Mint, Lavender, Peach, Pink, Sky, Butter, Mow Mow; Soft / Vivid; Light / Dark), wallpapers including live wallpapers, launcher and system icon packs, fonts, lock-screen clocks, sounds and haptics, bundled into theme packs (Naruto, Erosensi, Rouge, Panda, Mandalay, Bagan, Luffy, Nuclear Cypher, Mow Mow, NX).

| | |
|---|---|
| Package | `dev.nx1.themes` |
| Version | 2.15 (versionCode 28) |
| SDK | min 36, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app` with the platform key. Writes secure settings (`theme_customization_overlay_packages`), switches overlays (`CHANGE_OVERLAY_PACKAGES`), sets day/night mode and wallpapers. `StateProvider` shares the active pack with NX Home and the core apps.

## Components

| Type | Class |
|---|---|
| Activity | `.MainActivity` |
| Activity | `.PackDetailActivity` |
| Activity | `.StoreActivity` |
| Activity | `.EditorActivity` |
| Activity | `.WallpaperActivity` |
| Provider | `.StateProvider` |
| Service | `.NxLiveWallpaper` |
| Service | `.NarutoLiveWallpaper` |
| Service | `.CypherLiveWallpaper` |
| Service | `.LuffyLiveWallpaper` |
| Service | `.ErosensiLiveWallpaper` |
| Service | `.RougeLiveWallpaper` |
| Service | `.PandaLiveWallpaper` |
| Service | `.BaganLiveWallpaper` |
| Activity | `.SoundsActivity` |
| Service | `.PackLiveWallpaper` |
| Activity | `.PackImportActivity` |
| Provider | `.PackImportProvider` |
| Receiver | `.FrroLabReceiver` |

## Permissions

`WRITE_SECURE_SETTINGS`, `WRITE_SETTINGS`, `READ_MEDIA_AUDIO`, `VIBRATE`, `MODIFY_DAY_NIGHT_MODE`, `SET_WALLPAPER`, `SET_WALLPAPER_COMPONENT`, `CHANGE_OVERLAY_PACKAGES`

## Build and install

```bash
cd nx_themes
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

## Notes

- **`.nxtheme` packs** (format v1–v1.2): a zip with `manifest.json`, wallpapers, optional `live.json`, launcher icons and sounds. Import from Files, a share, or `content://dev.nx1.themes.packs/import`. Build one with `work/nx-theme-pro/make_nxtheme.py`.
- `PackLiveWallpaper` is the generic live-wallpaper engine driven by `live.json`.
- Details: `work/nx-theme-pro/THEME-PACKS-AS-DATA.md`, `docs/WHITEPAPER.md` §9.

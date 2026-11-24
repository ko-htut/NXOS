# NX system pipeline

`build_nx_system.py` turns a raw ext4 AOSP GSI `system.img` into an NX1 super:

| Added to the system image | Purpose |
|---|---|
| `/system/media` and `/system/product/media/bootanimation.zip` | Cute NX boot animation |
| `/system/product/app/NXHome/NXHome.apk` | NX Home as a plain system app (no privapp allowlist needed) |
| `/system/product/overlay/NX1Cutout.apk`, `NXStatusBar.apk` | NX1 cutout and status-bar RROs |
| `/system/product/overlay/config/config.xml` | Those RROs enabled by default, also after a factory reset |
| `/system/priv-app/PackageInstaller/PackageInstaller.apk` | NX Installer (platform key). The stock `oat/` is removed. |
| `/system/product/overlay/NXIdentity.apk` | NX squircle icon shape (`config_icon_mask`) and the NX default wallpaper (`../nx-identity/overlay`) |
| `/system/product/overlay/NXShade.apk` | NX quick settings tiles (22dp, icons 14dp) and notification corners (22dp / scrim 26dp), `../nx-shade/overlay` |
| `build.prop` in system, product, system_ext | NX OS identity: brand/manufacturer `NX`, model `NX1`, build number `NX OS 1.0 (CP3A…)`. Device and name props stay generic. Files keep the GSI's 0600 mode. |

It then rewrites the canonical CN20260602 super: `product_a` is removed, `system_a` becomes the new image, and every
other China partition stays byte-identical. Every injected file is checked byte-for-byte, along with owner, mode
and SELinux label. `validate_super.py` checks the super again independently.

```
python3 -I build_nx_system.py --gsi <new GSI system.img>   # out/system-nx.img, out/super-nx-prefix.sparse.img, out/receipt.json
python3 -I validate_super.py
adb reboot bootloader && fastboot flash super out/super-nx-prefix.sparse.img && fastboot reboot
```

There is no data wipe, and the data-installed updates of the same apps keep working (same signers). On a new GSI,
update `INPUTS` if newer NX builds exist.

## Flashed 2026-11-23

- super expanded SHA-256 `8d3b01d47ed53f665d1c38efd3b714506218b8c3ed2a1173230f32fe4a03ac6d`; 38/38 OKAY
- The phone booted in 30 s. The system copies of NX Installer, NX Home and the RROs hash-match the inputs. The
  installer handlers resolve to NX, Home is NX Home, and both overlays are enabled.
- `dumpsys` still shows `versionCode=37` for the system PackageInstaller. That is the stale
  `updated-package` record from packages.xml; the file on `/system` is NX Installer.

Rollback: `fastboot flash super ../nx-bootanim-gsi/super-nx-prefix.sparse.img` (the previous NX super).

## NX OS identity build (2026-11-24)

- super expanded SHA-256 `13d49306fa6ce146c03ea44f5dc8dffa626e8f193c5895d82862f18be39e8e3b`, system `08e26990…`
- Rollback to the 2026-11-23 super: `fastboot flash super out/previous/super-nx-prefix.sparse.img`

## NX shade build (2026-11-24, flashed)

- super expanded SHA-256 `49621b668774d4b58e3d99fb33daa641dc6f44d63cdf734331d2f8b362145462`; adds NXShade and the NX lock
  wallpaper default (NXIdentity 1.1). Rollback: `out/previous-2026-11-24a/super-nx-prefix.sparse.img`.
- The NX green system color is a runtime setting (`theme_customization_overlay_packages`: preset `FF216B48`,
  `TONAL_SPOT`). After a factory reset Monet derives green from the NX default wallpaper instead.

## R4: NX Recents by default (2026-11-24, flashed)

- super expanded SHA-256 `28887b084cc7d076f623900563d2df1fdc3fc71ffa3a0f089031fb987e37c03d`
- Adds NX Quickstep (`/system/app/NXQuickstep`), NXRecentsProvider enabled, gesture nav default,
  and Launcher3's Home activity disabled via `nx-component-overrides.xml`. Rollback: `out/previous-2026-11-24d/`.

## S5: NX Settings (2026-11-24, flashed)

- super expanded SHA-256 `f5329c61e1a142dfacbc67ca5dc07a6a4f81566dc597614fb0523abd3f4c9ff3`
- Adds `NXSettings.apk` (enabled by default) and NX Quickstep 0.8.3 (NX1 hub). Rollback: `out/previous-2026-11-24e/`.

## Step 5: NX Setup wizard (2026-11-24, flashed)

- super expanded SHA-256 `bb59d7136ebe0975cb7b1dcadfc5d4839dea1f02b8c26850b8bc97679f005ce3`
- Adds NX Setup 1.1 as a priv-app (`/system/priv-app/NXSetup`) with
  `/system/etc/permissions/privapp-permissions-nx-setup.xml` (WRITE_SECURE_SETTINGS, CHANGE_CONFIGURATION,
  CHANGE_OVERLAY_PACKAGES). WRITE_SETTINGS is granted to it as a preinstalled app.
- The wizard runs only on a fresh or factory-reset phone (HOME + SETUP_WIZARD, priority 5). Finishing sets
  `device_provisioned` and `user_setup_complete` and disables `SetupActivity`. `PreviewActivity` replays the
  pages on a set-up phone without writing those flags.
- After the flash, the data copy was uninstalled. The system copy has all four permissions granted, and Home is NX Home.
- Rollback: `out/previous-2026-11-24g/` (S5 super). Older: `-e`, `-f`.

## C1–C3: status ring, NX Themes and phone apps (2026-11-24, flashed)

- **Super:** expanded SHA-256 `aa7f6d18bde3846c39bee00baa7db0129eec8ec35bf8f424eea46eaee955c4b9`.
- **What it adds:**
  - SystemUI 0.2.3, the NX combined status build, replaces `/system/system_ext/priv-app/SystemUI/SystemUI.apk`.
    The stale oat is removed.
  - NX Quickstep 0.9.0 with the Themes page. MODIFY_DAY_NIGHT_MODE is granted.
  - NX Home 0.17.0, which follows the theme.
  - The Dialer, Messaging and Contacts RROs, enabled.
- **After the flash:**
  - The data copies of Quickstep, Home and the Messaging RRO were uninstalled.
  - The SystemUI data update cannot be removed, because it is a persistent app. It is the same APK.
- **Rollback:** `out/previous-2026-11-24h/` (step-5 super). Older: `-f`, `-g`.

## C4: NX sound pack (2026-11-24, flashed)

- **Super:** expanded SHA-256 `7229fff324064150c4a31f12b4628ad55084410cbd32d886a96e7dee442db71e`.
- **What it adds:**
  - The 11 NX sounds in `/system/product/media/audio`.
  - `ro.config.ringtone=NX_Hello.ogg`, `notification_sound=NX_Pop.ogg` and an appended `alarm_alert=NX_Morning.ogg`.
    The pipeline's `PROP_APPEND` adds keys that stock does not define.
  - The Contacts overlay 1.2 (accent FAB).
- **Flashing:** the first two attempts failed with USB errors (`e00002ed`/`e000404f`) and left the super
  half-written. After a cable reconnect the third attempt worked.
- **Rollback:** `out/previous-2026-11-24i/` (C1–C3 super), then `-g`, `-h`.

## C5 + C6: volume panel, NX Browser, core-app colours (2026-11-24, flashed)

- **Super:** expanded SHA-256 `cb566021e7f52bc02617a97961bbf76cbf2e33b0a874877dfcaceb14c299254e`.
- **What it adds:**
  - SystemUI 0.3.0 (NX volume panel bridge), NX Status Bar 0.2.1 and NX Quickstep 0.10.1.
  - NXIdentity 1.3, with the framework `ic_audio_*` glyphs and `config_defaultBrowser` = dev.nx1.browser.
  - NX Browser in `/system/app/NXBrowser`.
  - The NXClock, NXFiles and NXCalendar RROs.
  - The WebView test shell's activity disabled through `nx-component-overrides.xml`.
- **Checked on the phone:**
  - Boot is clean and NX Browser holds BROWSER.
  - The five app overlays are enabled.
  - Clock and Files follow the theme.
- **Rollback:** `out/previous-2026-11-24j/` (the C4 super), then `-h`, `-i`.

## P3: NX Gallery, lock screen, charging clock (2026-11-24, flashed)

- **Super:** expanded SHA-256 `51e0d4b8b9a5fae1721f43f4250cc104e5cbc2ef4c8ee050b9a5d60fff02f8d9`.
- **What it adds:**
  - NX Gallery, with default `READ_MEDIA_*` grants. Gallery3D's launcher/VIEW activity is disabled.
  - NX Quickstep 0.11.1: a Lock screen page with shortcuts via SystemUI's customization provider
    (`CUSTOMIZE_SYSTEM_UI`), and the NX charging clock dream.
  - NXIdentity 1.4, which makes the dream the default screensaver.
- **AOD:** the NX1 has no hardware AOD (`config_dozeAlwaysOnDisplayAvailable=false`, no doze component, LCD),
  so the NX charging clock (a screensaver while charging) stands in for it.
- **Known limitation:** `config_keepDreamingWhenUnplugging` and `config_dreamsActivatedOnSleepByDefault` are
  overlaid but DreamManager reads them before dynamic overlays apply, so they need a static overlay later. At 100%
  the MTK charger toggles charging and ends the dream.
- **Rollback:** `out/previous-2026-11-24k/`, then `-i`, `-j`.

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

## NX core apps + 320 dp Settings (2026-11-26, flashed and verified)

- **Super:** expanded SHA-256 `5f7cb989f3c899012d34c5bdf393cef0f121888ef18860128830979587b38e5f`, 274 chunks,
  `validate_super.py` OK (every China partition byte-identical, system_a = system-nx.img `20e5fbba251c…`).
- **What it adds:**
  - NX core apps in `/system/app` (platform key): NXCalculator, NXClock, NXFiles, NXCalendarApp, NXContactsApp,
    NXMessages, NXPhone (`work/nx-core-apps/PLAN.md`).
  - Stock screens off through `nx-component-overrides.xml`: DeskClock (launcher, SET_ALARM, SET_TIMER), Calendar
    (launcher, event screens, reminder receiver: NX Calendar posts reminders), Contacts (PeopleActivity), DocumentsUI
    (launcher only; it stays the system file picker). Dialer and Messaging stay the default phone / SMS apps.
  - NX Home 0.19.1 (no icon reflow while the keyboard is up), NX Themes 2.13, NX Quickstep 0.13.7 (nav bar takes
    touches only in its 24 dp inset), NX Settings 1.13.1 (S6–S11).
- **Flashed** 2026-11-26 11:57 from the bootloader over USB (161 s, 39 sparse chunks), after `dumpsys battery`
  showed `USB powered: true`. The first try at 05:45 was held because the phone was not on USB.
- **Checked after boot:** `sys.boot_completed=1`, NX OS 1.2, slot a, empty crash buffer. All seven core apps have a
  `/system/app` copy. The launcher lists the NX apps and no longer lists stock Clock, Calendar, Contacts or Files.
  SET_ALARM and SET_TIMER open `dev.nx1.clock/.HandleApiCalls`. Calendar INSERT/VIEW events open
  `dev.nx1.calendar/.EventActivity`. HOME is NX Home, the recents RRO is on and `NXNavigationBar` is up.
- **Gap, fixed after the flash:** `VIEW content://com.android.calendar/time/<ms>` (open the calendar at a date) had
  no handler once AllInOneActivity was off. NX Calendar 1.0.4 (versionCode 5) takes it in CalendarActivity, with and
  without the provider's `time/epoch` type, and selects that day.
- **Data updates after the flash** (installed on the phone, not in this super; the next `build_nx_system.py` run picks
  them up from `outputs/`): all seven core apps, for the white band under the nav bar, one font in text fields and
  dialogs, Messages' cut date, Phone's empty Recents, the DEFAULT category on MAIN + APP_* and the notification ask.
  List and checks: `work/nx-core-apps/PLAN.md`, "Flash ပြီးနောက် ပြင်ခဲ့တာ".
  Also NX Themes 2.14 (the INPUTS entry now points at `NX-Themes-2.14.apk`), NX Quickstep 0.13.8, NX Gallery 1.1.1
  and NX Browser 1.0.1, which turn off the same contrast scrim.
- **Rollback:** `out/previous-2026-11-26a/` (the super flashed on 2026-11-25, NX Themes 2.10 / NX Home 0.19.0).

## NX core app fixes in the super (2026-11-26 b, flashed and verified)

- **Super:** expanded SHA-256 `ef7e862c4b45d9056f1ffe029e9bce1e9154d25b9d94f82708f22673384f2f23`, 274 chunks,
  `validate_super.py` OK (China partitions match, system_a = system-nx.img `d6309ab0b5bd…`). Log: `out/build-2026-11-26b.log`.
- **What changed from 2026-11-26 a:** the post-flash data updates above go into `/system`: NX Calculator 1.1.4,
  Clock 1.1.3, Files 1.0.4, Calendar 1.0.5, Contacts 1.0.1, Messages 1.0.1, Phone 1.0.1, NX Themes 2.14,
  NX Quickstep 0.13.8, NX Gallery 1.1.1, NX Browser 1.0.1. The receipt holds the SHA-256 of each of those APKs.
- **Flashed** 12:33–12:36 from the bootloader over USB (163 s), after `USB powered: true` and no call in progress.
- **Checked after boot:** `sys.boot_completed=1`, NX OS 1.2, slot a, empty crash buffer, every app above at its new
  version in `/system`, HOME = NX Home, APP_CONTACTS = NX Contacts, the calendar `time/` link = NX Calendar,
  SET_ALARM = NX Clock, `NXNavigationBar` up, recents and identity RROs on. The phone stayed locked, so the screens
  were not opened again; the same APKs were checked on screen as data updates before the build (PLAN.md).
- **Rollback:** `out/previous-2026-11-26b/` (the 2026-11-26 a super, SHA-256 of the sparse file `7b1e622e…`).

## NX apps replace stock Phone, Messages, Calculator (2026-11-26 c, flashed; on-phone MMS / call tests skipped)

- **Super:** expanded SHA-256 `6dc781aece17bb94eb4b8fd002115143d79194022470306051c59017a8e75246`, 274 chunks,
  `validate_super.py` OK (system_a = system-nx.img `4637f543d58d…`). Log: `out/build-2026-11-26c.log`.
- **What changed from b:** NX Calculator 1.1.5, Clock 1.1.4, Files 1.0.5, Calendar 1.0.6, Contacts 1.0.2 (strict review
  fixes: keyboard inset, Myanmar digits and chips, timer text, one-line titles), NX Messages 1.1 (MMS: download, store,
  send, pictures), NX Phone 1.1 (proximity screen-off in calls), NXIdentity 1.6 (`config_defaultDialer` /
  `config_defaultSms` = NX Phone / NX Messages for a new phone), component overrides for the stock Dialer
  (`main.impl.MainActivity`) and Messaging (`ConversationListActivity`) launchers. The stock Calculator (an adb data
  app) was uninstalled on the phone, at the owner's request.
- **Flashed** 13:29–13:32 from the bootloader over USB (162 s), after `USB powered: true` and no call. USB adb dropped
  after the reboot (known); the checks ran over Wi-Fi adb.
- **Checked after boot:** boot completed, NX OS 1.2, slot a, empty crash buffer, every app at its new version, the drawer
  lists one Calculator / Phone / Messages (the NX ones), `cmd overlay lookup` gives dev.nx1.phone / dev.nx1.messages for
  the default dialer / SMS configs, DIAL and tel: open NX Phone, APP_MESSAGING opens NX Messages.
- **Roles stay as they were:** DIALER = com.android.dialer, SMS = com.android.messaging (the defaults only apply to a new
  phone; the owner switches in NX Phone / NX Messages "Make default"). Until then smsto: links open the stock Messaging
  compose screen, and incoming SMS / MMS go to it.
- **After the flash:** NX Phone 1.1.1 (data update, next super): the call log VIEW (missed-call notifications) opened
  stock Contacts' "not a phone" screen because the stock Dialer's main screen is off; NX Phone now answers it with Recents.
- **Not tested:** a real MMS send / receive and a real call through NX Phone (the owner chose to flash first).
- **Rollback:** `out/previous-2026-11-26c/` (super b, sparse SHA-256 `d6e4fc16…`).
- **After super c (on-phone tests, 14:00–14:35):** NX Phone and NX Messages made the defaults with the owner's OK. Found:
  NXIdentity 1.6's `config_defaultDialer` = NX Phone made NX Phone Telecom's *system dialer* too, and when default = system
  Telecom binds only `<pkg>/com.android.incallui.InCallServiceImpl` — missing in NX Phone, so a real incoming call had no
  screen. NX Phone 1.1.2 answers to that class name (data update, works now); NX Phone 1.1.3 also fixes a crash on every
  incoming call (its call list was shadowed by `InCallService.getCalls()`). NXIdentity 1.7 puts the stock Dialer back as
  the system dialer (the emergency / fallback in-call screen); it is a static RRO, so it needs the next super. NX Messages
  1.1.1: download timeout, stale "downloading" bubble, picture snippet, unreadable shared picture, READ_CELL_BROADCASTS.

## Super d: NX Home 0.19.3 icons, NX Phone 1.1.3, NXIdentity 1.7 (2026-11-28, flashed and verified)

- **Super:** expanded SHA-256 `5dffd9d55311784d54e16394ec952bc7561cb768de4642c33fae3b51eca1bbc4`, 274 chunks,
  `validate_super.py` OK (system_a = system-nx.img `4b38fa9d5f19…`). Log: `out/build-2026-11-28.log`.
- **What changed from c:** NX Home 0.19.3 (every icon pack draws its own icon for 41 third-party and 37 Google apps,
  `work/nx-icons-thirdparty/`), NX Phone 1.1.3 (no crash on an incoming call; Telecom's system-dialer class name),
  NX Messages 1.1.1 (MMS fixes), NXIdentity 1.7 (stock Dialer stays Telecom's system dialer; NX Messages the default
  SMS app for a new phone). The receipt holds the SHA-256 of each.
- **Flashed** 16:58–17:01 from the bootloader (163 s). USB showed power but no USB adb; `svc usb resetUsbPort 0` over
  Wi-Fi brought USB adb back, which proved the data cable before the reboot to the bootloader.
- **Checked after boot:** boot completed, NX OS 1.2, slot a, every NX app at its new version; `telecom
  get-default-dialer` = dev.nx1.phone, `get-system-dialer` = com.android.dialer (System Dialer component
  `com.android.dialer/com.android.incallui.InCallServiceImpl`, the emergency / fallback in-call screen); roles SMS =
  NX Messages, DIALER = NX Phone; `config_defaultDialer` = com.android.dialer, `config_defaultSms` = dev.nx1.messages.
  No NX app crashed. Play services and the Play Store crash at boot on permission denials (data-installed GApps without
  privileged permissions; not from this super).
- **Rollback:** `out/previous-2026-11-26d/` (super c, sparse SHA-256 `52115e64…`).

## Super e: NX Home 0.19.4 smooth All apps motion (2026-11-28, flashed and verified)

- **Super:** expanded SHA-256 `cda78ae45725640c18e5eb00ab6577c2f658b5405b75fa5931ab1890f5670299`, 274 chunks,
  `validate_super.py` OK (system_a = system-nx.img `bc65c2d7b8ae…`). Log: `out/build-2026-11-28e.log`.
- **What changed from d:** only NX Home 0.19.4 (`outputs/NX-Home-0.19.4-release-arm64.apk`, SHA-256 `1f3d4127…`).
  It has Impeller, a finger-following All apps drawer with a spring, Home moved as a snapshot, and icon bitmaps
  (`nx_home/README.md` "Drawer motion and rendering").
- **Flashed** 18:56–18:59 from the bootloader (162 s), after USB adb and `USB powered: true`.
- **Checked after boot** (36 s to boot_completed):
  - NX OS 1.2 on slot a; NX Home 0.19.4 in /system and as the data copy; the Impeller (Vulkan) backend is in use.
  - Telecom: the default dialer is dev.nx1.phone and the system dialer is com.android.dialer.
  - Roles: SMS = NX Messages, DIALER = NX Phone, HOME = NX Home.
  - The only crash was Play services at boot, as before.
- **Rollback:** `out/previous-2026-11-28e/` (super d, expanded SHA-256 `5dffd9d5…`).

## Super g: clean NX OS, no Google apps (2026-12-13, flashed and verified)

- **Super:** expanded SHA-256 `ca0e2d887ee56af945ff5d125edb9d5a344cbe28d94469bb6c15aa04f3f90360`, 274 chunks,
  `validate_super.py` OK (every China partition byte-identical, system_a = system-nx.img `332ef610752d…`).
  Log: `out/build-2026-12-13g.log`. Built with no `--gapps` and no `--microg` (receipt: both `null`).
- **What changed from f:** NX Themes 2.15 (`outputs/NX-Themes-2.15.apk`, `7d689a1e…`) and NX Quickstep 0.14.0 with
  NX Island (`outputs/NX-Quickstep-0.14.0-island.apk`, `915319b2…`), the same APKs the phone had run as data
  updates since 2026-11-28. The /system copy of Quickstep now holds `MEDIA_CONTENT_CONTROL`,
  `READ_PRIVILEGED_PHONE_STATE` and `EXPAND_STATUS_BAR` (island music pill, in-call tap, drag to shade).
- **No Google apps in the image:** all 388 APKs and 44 APEXes in app, priv-app, apex, framework and overlay dirs
  (system, product, system_ext) were dumped and read with `aapt2 dump packagename`: no `com.google.*`, GMS, GSF,
  Play Store or microG package. The only Google-named file is AOSP's own feature flag
  `etc/sysconfig/com.google.android.mainline.patchlevel.2.xml`. NXIdentity still names
  `com.google.android.projection.gearhead` for `config_systemAutomotiveProjection` (a string, inert without that app;
  it keeps the GApps one-tap path working).
- **Flashed** 22:02–22:04 from the bootloader with `flash_resumable.py out/super-nx-prefix.sparse.img --from-mib 2320`
  (22 pieces, 2066 MiB, every piece on the first try; `out/flash-2026-12-13g.log`). No call, USB powered, 28 %.
- **On the phone after boot** (34 s): the six Google data apps left from the GApps dev build (Play services, Android
  Auto, YouTube, Google app, SafetyCore, Contact Keys) were uninstalled with the owner's OK, with their data. No
  `com.google.*` package, no Google APEX and no Google account remain.
- **Checked after a second boot** (31 s): NX OS 1.2, slot a, empty crash buffer (the boot-time GMS crashes are gone),
  HOME = NX Home, DIALER = NX Phone, SMS = NX Messages, BROWSER = NX Browser, NXNavigationBar and NXIsland windows up,
  Themes 2.15 and Quickstep 0.14.0 in /system hash-match `outputs/`.
- **Rollback:** `out/previous-2026-12-13g/` (super f, expanded SHA-256 `4dcd6cd6…`). The removed Google apps come back
  only with the GApps build (`out-gapps/`) and a new sign-in.

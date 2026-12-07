# NX OS — Technical White Paper

**Version 1.0 · 2026-12-07 · Covers NX OS 1.2 (super f) on the BLUEFOX NX1**

| | |
|---|---|
| Status | Working prototype, daily use on one device. Not publicly released. |
| Scope | Design, build pipeline, system components, Google-services strategy, security model, verification, roadmap |
| Evidence | Every claim marked *verified* has a receipt, log or on-phone check in this repository (paths given). Items marked *planned* or *unverified* are not claimed as done. |

---

## မြန်မာ အကျဉ်းချုပ်

NX OS ဟာ BLUEFOX NX1 ဖုန်းအတွက် ကိုယ်ပိုင် Android 17 OS ပါ။ ဖုန်းထုတ်လုပ်သူရဲ့ source code မရှိဘဲ (kernel / vendor
source မရ) ဆောက်ရတာမို့ **"vendor ကို မထိ၊ system ကိုသာ အစားထိုး"** ဆိုတဲ့ နည်းကို သုံးထားပါတယ်။ Google ရဲ့ AOSP 17 GSI ကို
အခြေခံပြီး NX app တွေ၊ RRO ၂၇၀ ခု၊ အသံ၊ font၊ boot animation တွေကို system image ထဲ တိုက်ရိုက် ထည့်ပါတယ်။ ပြီးရင် China ROM
ရဲ့ super partition ကို LP metadata ပြန်ရေးပြီး `system_a` ကိုပဲ အစားထိုးပါတယ်။ China vendor partition တွေက byte တစ်လုံးမှ မပြောင်းပါဘူး။

User ဘက်မှာ NX Home (launcher)၊ NX Recents နဲ့ gesture၊ NX Island၊ NX Settings၊ NX Setup wizard၊ NX Themes (theme pack
store၊ `.nxtheme` ဖိုင်နဲ့ pack အသစ် ထည့်လို့ရ)၊ ဖုန်း/မက်ဆေ့ချ်/အဆက်အသွယ်/ပြက္ခဒိန်/နာရီ/ဂဏန်းတွက်စက်/ဖိုင်/ဓာတ်ပုံ/browser
app တွေ ပါပြီး English နဲ့ မြန်မာ နှစ်ဘာသာ ရပါတယ်။ Google ဝန်ဆောင်မှုအတွက် release မှာ microG ကို သုံးပြီး Android Auto လိုတဲ့
user တွေအတွက် GApps ကို ဖုန်းပေါ်ကနေ ခလုတ်တစ်ချက်နဲ့ ထည့်နိုင်အောင် ဒီဇိုင်းဆွဲထားပါတယ်။ လုံခြုံရေးဘက်မှာ မူလ BLUEFOX ROM
ကိုယ်တိုင်က public AOSP testkey ကို verified-boot root key အဖြစ် သုံးထားတာ တွေ့ရလို့ NX ကိုယ်ပိုင် key နဲ့ bootloader ပြန်ပိတ်ဖို့
roadmap ရှိပါတယ်။

---

## Table of contents

1. [Introduction](#1-introduction)
2. [Goals and non-goals](#2-goals-and-non-goals)
3. [The device](#3-the-device)
4. [Design principles](#4-design-principles)
5. [System architecture](#5-system-architecture)
6. [The build pipeline](#6-the-build-pipeline)
7. [Flashing model](#7-flashing-model)
8. [The NX user layer](#8-the-nx-user-layer)
9. [Theme engine and theme packs](#9-theme-engine-and-theme-packs)
10. [Google services strategy](#10-google-services-strategy)
11. [Security model](#11-security-model)
12. [Performance](#12-performance)
13. [Verification and evidence](#13-verification-and-evidence)
14. [Development history](#14-development-history)
15. [Known limitations](#15-known-limitations)
16. [Roadmap](#16-roadmap)
17. [Glossary](#17-glossary)
18. [References](#18-references)

---

## 1. Introduction

The BLUEFOX NX1 is a low-cost MediaTek phone sold with a China ROM (Android 15, later updated over six official OTAs to
the `CN20260602` build). Its maker publishes no kernel or vendor source. NX OS shows that such a phone can still get a
complete, coherent operating system of its own: a modern Android base, its own look and apps, two languages, its own
update path, and a clear security story — without rebuilding the kernel or the vendor stack.

The project started on 2026-11-16 as a DSU (Dynamic System Update) trial of Google's Android 16 and Android 17 GSIs.
On 2026-11-23 AOSP 17 became the phone's **main OS** on slot A. Since then every system change has been produced by one
reproducible pipeline (`work/nx-system/build_nx_system.py`) and flashed as a single super image.

## 2. Goals and non-goals

**Goals**

- G1 — A daily-usable phone OS: calls, SMS/MMS, contacts, alarms, files, photos, browser, settings.
- G2 — A distinct NX identity at every surface: boot logo, boot animation, launcher, recents, status bar, quick
  settings, lock screen, setup wizard, sounds, icons, fonts.
- G3 — Full Myanmar language support alongside English, designed for the NX1's small 320–360 dp screen.
- G4 — Theme packs that are **data, not code**: a new pack is a file, not an APK update or a reflash.
- G5 — Licensing that allows redistribution: no preinstalled GApps in a release.
- G6 — Reproducibility: every image comes with a receipt of its inputs and checks.
- G7 — Always recoverable: every flash has a tested rollback.

**Non-goals**

- Rebuilding the kernel, vendor HALs or camera stack (no source).
- Supporting phones other than the NX1 (the GSI base would allow it later).
- Root access for users (the base is a `user` build).

## 3. The device

| Item | Value | Source |
|---|---|---|
| SoC | MediaTek MT6768 (Helio G85 class), Mali-G52 GPU | device dumps |
| Display | 540 × 1168 px; ~360 × 779 dp at 240 dpi (NX tuned to 270 dpi / 320 dp) | `nx_home/README.md` |
| Camera hole | 220 × 68 px stadium at (160,21)–(380,89), radius 34 px | `work/nx-island/GEOMETRY.md` |
| Partitions | A/B, Virtual A/B with compression, 9 GiB `super` | `work/nx-gapps/RESEARCH.md` |
| Stock OS | Android 15 China, updated to `CN20260602` (kernel 6.6.50) | `firmware/README.txt` |
| Boot security | SBC / SLA / DAA = **false**; LK reports `secure: no`; AVB root key = AOSP testkey | `work/nx-avb/SECURITY-RESEARCH.md` |
| TEE | Trustonic | same |

Two device quirks shape everything else:

1. **fastbootd never enumerates over USB.** Logical partitions cannot be flashed one by one. NX flashes the whole
   `super` as a sparse image from the OEM bootloader's fastboot instead (§7).
2. **The China `product` partition wins over `/system`.** Its `bootanimation.zip` and overlays are found first. NX
   removes `product_a` entirely, so the GSI's `/product → /system/product` symlink takes effect.

## 4. Design principles

| Principle | What it means in practice |
|---|---|
| **Vendor untouched** | China `vendor`, `system_ext`, `odm`, `*_dlkm`, `boot`, `vendor_boot` stay byte-identical. Only `system_a` is replaced and `product_a` removed. |
| **System, not data** | NX apps ship in `/system` (and RROs in `/system/product/overlay`), so they survive a factory reset. Data updates of the same apps (same signer) work on top for fast iteration. |
| **Overlays before code** | Change a stock component with an RRO first. Replace it with an NX app only when an overlay cannot do the job (e.g. Phone, Messages). |
| **Measure, then claim** | Every injected file is checked byte-for-byte with owner, mode and SELinux label; every super gets an independent validator; phone checks are written down per flash. |
| **One reversible step at a time** | Each feature is built, tested as a data update over adb, then baked into the super. Each super records its rollback. |
| **Small screen first** | Layouts are designed for 320 × 584 dp and large text; decoration gives way before readable content. |
| **Two languages everywhere** | Every NX app ships `values` + `values-my`. |

## 5. System architecture

### 5.1 Boot chain

```mermaid
flowchart LR
    BROM[BROM] --> PL[Preloader<br/>no signature check]
    PL --> LK["LK lk_a<br/>NX patch: Orange State<br/>screen skipped"]
    LK -->|AVB, vbmeta verity off| BOOT["boot / vendor_boot<br/>China kernel 6.6.50"]
    BOOT --> FSM[first-stage mount<br/>super LP metadata]
    FSM --> SYS[system_a<br/>NX system image]
    FSM --> VND[vendor_a & friends<br/>China, unchanged]
    SYS --> INIT[init → zygote → system_server]
    INIT --> BA[NX boot animation]
    BA --> NXH[NX Setup on first boot<br/>NX Home afterwards]
```

- **Power-on logo** — images 0 and 38 of the MTK `logo` partition carry the NX mascot (`work/nx-bootlogo/`).
- **LK patch** — the routine that draws "Orange State" and waits `mdelay(5000)` is replaced by `movs r0,#0; bx lr` at
  file offset `0x4F8E0`. Boot to `sys.boot_completed` went from about 35 s to 30 s. Safe only because the preloader
  does not verify LK (`work/nx-lk/README.md`).
- **vbmeta** — flashed with `--disable-verity --disable-verification`, so the modified `system_a` boots.

### 5.2 Super partition layout

| Logical partition | Source | Changed by NX |
|---|---|---|
| `system_a` | AOSP 17 GSI `CP3A.260905.010` + NX layer | **Replaced** (≈2.0–2.3 GB, raw ext4) |
| `product_a` | China | **Removed** |
| `vendor_a`, `system_ext_a`, `odm_a`, `vendor_dlkm_a`, `odm_dlkm_a` … | China CN20260602 | No (byte-identical, checked) |
| LP metadata (3 slots, primary + backup) | rewritten | `system_a` extent moved right after the last China extent |

The flashed file covers only the prefix of the super up to the end of `system_a` ("prefix-only sparse"). The rest of
the super on the phone is not written.

### 5.3 What lives in the NX system image

| Path | Content |
|---|---|
| `/system/product/app/NXHome/` | NX Home (Flutter launcher, release-key signed) |
| `/system/app/NXQuickstep/` | Recents provider, nav bar, NX Island, NX Settings pages, volume panel, clock dream |
| `/system/app/NX{Calculator,Clock,Files,CalendarApp,ContactsApp,Messages,Phone,Browser,Gallery}` | Core apps (platform key) |
| `/system/priv-app/NXSetup/` | Setup wizard + `privapp-permissions-nx-setup.xml` |
| `/system/priv-app/PackageInstaller/` | NX Installer (stock `oat/` removed) |
| `/system/system_ext/priv-app/SystemUI/` | NX combined SystemUI build (stale oat removed) |
| `/system/product/overlay/*.apk` | 270 RROs: identity, cutout, status bar, shade, settings, recents, per-app colours, fonts, system icon packs |
| `/system/product/overlay/config/config.xml` | Which RROs are enabled by default (also after factory reset) |
| `/system/etc/sysconfig/nx-component-overrides.xml` | Turns off stock screens NX replaces (Launcher3 Home, DeskClock launcher, Dialer main, …) |
| `/system/product/media/audio/` | NX sounds; `ro.config.ringtone=NX_Hello.ogg`, `notification_sound=NX_Pop.ogg`, `alarm_alert=NX_Morning.ogg` |
| `/system/product/media/bootanimation.zip`, `/system/media/bootanimation.zip` | Cute NX boot animation |
| `build.prop` ×3 | Brand / manufacturer `NX`, model `NX1`, display id `NX OS 1.2 (CP3A…)` |

## 6. The build pipeline

### 6.1 Flow

```mermaid
flowchart TB
    GSI[GSI system.img<br/>sha256 e5db44e3…] --> COPY[copy + grow + resize2fs]
    COPY --> UNSHARE["e2fsck -E unshare_blocks<br/>(remove shared_blocks dedupe)"]
    UNSHARE --> DBG["debugfs -w -f edit.debugfs<br/>mkdir / write / chown / chmod / SELinux xattr"]
    INPUTS[INPUTS table<br/>APKs from outputs/, RROs, sounds,<br/>fonts, configs] --> DBG
    OPT{--microg / --gapps} --> DBG
    DBG --> SHRINK[resize2fs -M, truncate]
    SHRINK --> CHECK1[dump every injected file back<br/>compare bytes, owner, mode, label]
    CHECK1 --> SUPER["build_super: canonical CN20260602 super<br/>drop product_a, point system_a at new image"]
    SUPER --> SPARSE[prefix-only sparse super]
    SPARSE --> VALID[validate_super.py<br/>China partitions byte-identical]
    VALID --> RECEIPT[receipt.json]
```

### 6.2 Inputs and receipts

- The `INPUTS` table in `build_nx_system.py` names every APK and asset (≈288 entries for super f). The receipt stores
  each path with its SHA-256.
- The receipt also stores the GSI hash, `system_sha256`, `system_bytes`, the expanded super SHA-256 and chunk count,
  and the list of injected files that passed the read-back check.
- `validate_super.py` is a separate script that re-parses the LP metadata and re-hashes every China partition, so a
  bug in the builder cannot hide itself.

### 6.3 Variants

| Variant | Flag | Google layer | Who gets it |
|---|---|---|---|
| NX OS (plain) | — | none | development baseline |
| NX OS release | `--microg ../../firmware/microg` | microG 0.3.18 + restricted signature spoofing | public release (planned) |
| NX OS GApps dev | `--gapps <MindTheGapps zip>` | MindTheGapps 17.0.0 (SetupWizard, VelvetTitan, addon.d left out) | owner's phone only, for Android Auto tests |

`--microg` and `--gapps` exclude each other.

### 6.4 Notable build problems solved

| Problem | Fix |
|---|---|
| GSI ext4 uses the read-only `shared_blocks` feature | `e2fsck -fy -E unshare_blocks` before writing |
| GSI `build.prop` files are mode 0600 | The pipeline keeps the mode when it rewrites them |
| `debugfs` scripts break on paths with spaces | Run debugfs with relative names from a work dir |
| Stale `oat/` / `odex` next to replaced priv-apps and `services.jar` | Removed; odrefresh recompiles on first boot |
| Keys missing from stock `build.prop` (e.g. `ro.config.alarm_alert`) | `PROP_APPEND` adds keys that stock does not define |

## 7. Flashing model

- From Android: confirm the **data** cable (`dumpsys battery` shows `USB powered: true`, and
  `svc usb resetUsbPort 0` makes the USB adb serial reappear), then `adb reboot bootloader`.
- `fastboot flash super super-nx-prefix.sparse.img` — about 160 s for 39 sparse chunks.
- **No data wipe** between NX builds; data updates of the same apps keep working.
- **Resumable flashing** (`flash_resumable.py`): the Mac's USB stack dropped fastboot transfers repeatedly
  (`e00002ed`, `e000404f`), always before ~800 MiB. The resumable flasher sends 96 MiB sparse pieces, skips the
  unchanged China region (`--from-mib 2320`, 2.7 GB instead of 5.3 GB), resumes at the failed piece and keeps the Mac
  awake. A half-written super from a failed attempt only rewrote bytes that were already identical, so the phone kept
  booting the previous build.

## 8. The NX user layer

### 8.1 Component map

```mermaid
flowchart TB
    subgraph SystemUI process
        SUI[SystemUI + NX combined status cluster]
    end
    subgraph NXQ["NX Quickstep (platform key)"]
        RS[RecentsActivity + NxQuickstepService<br/>ILauncherProxy, input monitor]
        NAV[NavBar.kt — gesture bar]
        ISL[NX Island — calls, timers, charging]
        SET[NX Settings hub · Themes · Gestures ·<br/>Screen time · Lock screen · What's new]
        VOL[NxVolumePanelService]
        DRM[NxClockDream — charging clock]
    end
    HOME["NX Home (Flutter)"]
    TH[NX Themes]
    SUI <-->|ISystemUiProxy / QUICKSTEP_SERVICE| RS
    RS -->|return-to-home animation| HOME
    TH -->|palette, icons, fonts, sounds| HOME
    TH -->|FRRO / RRO enable| SUI
```

### 8.2 NX Home (launcher)

Flutter app `dev.nx1.home` (0.19.4). Three workspace pages, a fixed dock with three slots and All apps, a drawer that
follows the finger and settles with the release velocity, folders by drop-on-centre, Android widgets, and NX cards
(clock/date with sprout companion, Wi-Fi, battery). Icons are NX vector icons for system apps and theme-pack icons for
41 third-party and 37 Google apps; other apps get a sprout character with a stable package-derived colour. Layout is
saved locally. Signed with its own release key using APK v3 key rotation (debug → release), so updates over earlier
debug-signed builds keep working.

### 8.3 NX Quickstep: recents, gestures, island

Android picks the recents provider from `config_recentsComponentName`; SystemUI then binds that package's
`QUICKSTEP_SERVICE` and, in gesture mode, leaves the bottom swipe to it. NX Quickstep takes that role:

- A recents RRO (`dev.nx1.overlay.framework.recents`) points the config at NX Quickstep; gesture navigation is the
  default; Launcher3's Home activity is disabled by a component override.
- On this SystemUI the provider must also draw the navigation bar (`supportsTaskbar()` is always true), so NX
  draws it in `NavBar.kt`.
- The service needs ~40 signature permissions (`MANAGE_ACTIVITY_TASKS`, `MONITOR_INPUT`, `STATUS_BAR_SERVICE`,
  `CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS`, `READ_FRAME_BUFFER` …), hence the platform key.
- A data update cannot gain signature permissions that the `/system` copy did not request; new permissions need a
  reflash.
- **NX Island** draws live activities (call timer, incoming call, charging, low battery, music) around the camera
  hole. Its geometry was corrected on 2026-11-28 after measuring that the China cutout config covered only the top
  of the real hole; NX1Cutout RRO 0.2.0 reports the full (160,21)–(380,89) stadium.
- Every phase is reversible: disabling the recents RRO and rebooting brings Launcher3 back.

### 8.4 System UI

A combined NX status cluster (battery ring, Wi-Fi, cellular, roaming "R", 4G/5G label) ships as an update of
`com.android.systemui` built from the CP3A SystemUI with an NX View/adapter layer and a Compose battery bridge
(`system_ui/nx_status/`). Resource-only RROs supply the cutout, status-bar height, Wi-Fi glyphs, quick-settings tile
shapes (`NXShade`) and the NX volume panel bridge. Hot-disable helpers restore the native icons without a reflash.

### 8.5 Setup, settings and installer

- **NX Setup** runs only on a fresh or factory-reset phone (HOME + `SETUP_WIZARD`, priority 5). Finishing sets
  `device_provisioned` / `user_setup_complete` and disables itself; `PreviewActivity` replays it safely.
- **NX Settings** is a hub inside NX Quickstep plus an RRO that gives AOSP Settings an NX home page.
- **NX Installer** replaces `com.android.packageinstaller` as a platform-signed update. Its intent filters were diffed
  against stock (PackageManagerService stops `system_server` if the required installer activities are missing). The
  install and uninstall sheets hide non-system overlays and ignore obscured touches. Rollback means installing the
  stock code with a higher versionCode (tested 2026-11-23).

### 8.6 Core apps

| App | Replaces | Key integration |
|---|---|---|
| NX Phone | Dialer UI | Dialer role, `InCallServiceImpl` answers to Telecom's system-dialer class name; stock Dialer stays the system / emergency dialer (NXIdentity 1.7) |
| NX Messages | Messaging | SMS role, `SmsDeliverReceiver`, MMS download / send / store, cell broadcasts |
| NX Contacts | Contacts (`PeopleActivity` off) | `ContactsContract`, answers `APP_CONTACTS` |
| NX Calendar | Calendar | `CalendarContract`, reminders, `VIEW content://com.android.calendar/time/<ms>` |
| NX Clock | DeskClock (launcher, `SET_ALARM`, `SET_TIMER` off) | `setAlarmClock`, full-screen ring activity, `HandleApiCalls` |
| NX Calculator | Calculator | — |
| NX Files | DocumentsUI launcher (DocumentsUI stays the system picker) | categories, copy / move / rename / delete, share |
| NX Gallery | Gallery3D | default `READ_MEDIA_*` grants, set wallpaper |
| NX Browser | WebView test shell | `config_defaultBrowser` |

All core apps share the **NX kit** (`nx_common/src`): the same Monet palette as Settings / Themes (light/dark,
following the theme pack), 320 dp sizing, cards, buttons, headers and system-bar handling. No third-party libraries.

## 9. Theme engine and theme packs

### 9.1 What a theme controls

Palette (8 built-in seeds: NX green, Mint, Lavender, Peach, Pink, Sky, Butter, Mow Mow; Soft / Vivid; Light / Dark),
home and lock wallpaper (static or live), launcher icon pack, system icon pack, font style (4 NX fonts), lock-screen
clock style, sounds (ringtone, notification, alarm) and haptics.

### 9.2 From code to data

Up to NX Themes 2.7, adding a pack (e.g. Bagan) touched 29 files across NX Themes, NX Home, the RRO generators and
the super. The `.nxtheme` format (NX Themes 2.8+) turns a pack into a file:

```
<id>.nxtheme                (zip; webp / ogg STORED)
├── manifest.json           {"format":"nxtheme","v":1,"id","version","author","name":{"en","my"},
│                            "seed","style","dark","font","clock", …}
├── wallpaper/home.webp, lock.webp
├── wallpaper/live.json     optional: layered effects (v1.2)
├── icons/…                 launcher icons for NX Home (v1.1)
└── sounds/ring.ogg, notify.ogg, alarm.ogg
```

- **Import** from Files, a share, or `content://dev.nx1.themes.packs/import`. Malformed packs (no manifest, not a
  zip) are refused with a message.
- **Sounds** go through MediaStore + `setActualDefaultRingtoneUri`, so no super is needed. Lock / charging sounds and
  ringtone haptics are read by path in SystemUI / system_server and still need the super.
- **System icons** at runtime use `FabricatedOverlay` (FRRO) where possible; system icon RROs for built-in packs are
  generated into the super.
- **Live wallpapers**: one generic engine (`PackLiveWallpaper`) driven by `live.json`
  (`{"effects":[{type, shape, count, area, color, alpha, size, period}]}`), with presets sea / sakura / night / rain.

Tooling: `work/nx-theme-pro/make_nxtheme.py`. Analysis and test results: `work/nx-theme-pro/THEME-PACKS-AS-DATA.md`.

## 10. Google services strategy

| Question | Decision | Reason |
|---|---|---|
| Preinstall GApps in a release? | **No** | Not licensed for redistribution |
| Default Google layer | **microG 0.3.18** | Apache-2.0, can be bundled |
| Users who need Play / Android Auto | **One-tap GApps installer** on the phone (planned) | End users have no PC tools |
| Owner's phone today | GApps dev build available (`out-gapps`) | Android Auto testing |

### 10.1 microG in the system image

`/system/priv-app/GmsCore` and `MicroGCompanion`, generated privapp permissions (exactly what each APK requests), a
Doze / Data Saver allowlist for push, and default permissions limited to `POST_NOTIFICATIONS`. `services.jar` is
patched (`ComputerEngine.generatePackageInfo`) with **restricted** signature spoofing: only for the gms / vending /
gsf package names, only for `FLAG_SYSTEM` packages, and only when the real signer is microG's key. A round-trip
check requires every other class to stay canonically identical.

### 10.2 One-tap GApps (design)

The chosen path uses the phone's own Virtual A/B machinery:

1. Download MindTheGapps on the phone.
2. Build a new `product.img` on the device (copy of `/system/product` + GApps, `mkfs.erofs`).
3. Wrap it as a partial OTA payload signed with the AOSP testkey (the GSI's `otacerts.zip` trusts it).
4. Apply through `IUpdateEngineStable` from a platform app; untouched partitions are carried over.
5. If the new slot fails to boot, VAB rolls back to slot A.

Open question: whether slot B physical partitions boot on this device. This mechanism is also the base for NX OS's own
OTA updater. Research: `work/nx-gapps/RESEARCH.md`.

### 10.3 Lessons from the GApps dev build

- GmsCore runs from the APEX `com.google.android.gmssystem`; MTG's `GmsOverlay` gets `STATE_NO_IDMAP` on this GSI,
  so NXIdentity sets `config_systemAutomotiveProjection` itself to make Android Auto the projection role holder.
- About two days after first check-in Play Protect reports "uncertified" and disables the Play Store. GmsCore only
  hands `android_id` to Google-signed apps or a device owner, so `nx_gsfid` reads the GSF ID as a temporary device
  owner; the owner then registers it with Google.
- Android Auto cannot run on microG (its `CarService` is an empty stub, and head units verify a Google-signed phone
  certificate). NX Drive (`nx_car`) therefore targets GApps builds.

## 11. Security model

### 11.1 Findings (2026-11-26)

| ID | Finding | Impact |
|---|---|---|
| F1 | BLUEFOX's AVB root key is the **public AOSP `testkey_rsa2048`**; LK embeds its modulus at file offset `0xfd480` | Anyone can sign a "green" OS for this phone, even with the bootloader locked. Replacing the key with an NX key would make NX **stronger than stock**. |
| F2 | SBC / SLA / DAA = false | BROM accepts unsigned DAs: whoever holds the phone can read / write all flash (mtkclient). Also guarantees recovery. Enabling SBC is a one-time eFuse and needs an OEM-signed preloader — not planned. |
| F3 | Trustonic TEE; a 2026 public MediaTek + Trustonic secure-boot issue exists | Not known whether NX1 / CN20260602 is affected. With F2, data protection relies on a strong alphanumeric screen-lock password. |
| F4 | LK supports AVB 2.0, green / orange only, rollback index in RPMB | Relocking is technically possible with a custom key in LK. |

### 11.2 NX OS today

- Verified boot is off (`--disable-verity --disable-verification`), state "orange" (screen hidden by the LK patch,
  still reported to Android as `verifiedbootstate=orange`).
- NX system apps use the public AOSP platform key, like the GSI framework itself.
- The GSI is a `user` build (`ro.debuggable=0`, `ro.secure=1`): no root, no `adb remount`.
- Signature spoofing is limited to microG's own key and three package names.
- NX Installer hides overlays and filters obscured touches on install / uninstall sheets.

### 11.3 Relock roadmap (planned, `work/nx-avb/`)

1. Generate an NX AVB key; sign vbmeta / boot chain with it.
2. Patch LK to trust the NX key instead of the testkey.
3. Re-sign NX system apps with an NX platform key (and keep a migration path for data updates).
4. Lock the bootloader; keep mtkclient BROM recovery as the safety net.

## 12. Performance

| Item | Result |
|---|---|
| Boot to `sys.boot_completed` | ≈30 s (≈35 s before the LK patch); 36 s measured after super e |
| NX Home renderer | Impeller (Vulkan) since 0.19.4; under Skia the drawer dropped about half its frames |
| Drawer motion | Finger-following with spring settle; Home moves as a `SnapshotWidget` image; icons are cached bitmaps |
| Expensive on Mali-G52 | Blurred text shadows, `drawShadow`, scaling live text, stroked vector paths — avoided in moving content |
| Measurement | `nx_home/tool/drawer_bench.sh` (HWUI framestats; Flutter raster thread `JNISurfaceTextu`) |

Rule: measure before and after any launcher animation change. Never enable
`DisableMergedPlatformUIThread` (crashes Flutter 3.41 at start).

## 13. Verification and evidence

| Level | Check | Where recorded |
|---|---|---|
| Image | Read-back of every injected file (bytes, owner, mode, SELinux label) | `receipt.json` → `injected_files_verified` |
| Super | Independent LP parse; China partitions byte-identical; `system_a` = `system-nx.img` | `validate_super.py`, build logs |
| Flash | fastboot transcript, timing, rc | `out/flash-*.log`, `out-gapps/flash-*.log` |
| Boot | `sys.boot_completed=1`, display id, slot, crash buffer empty | `work/nx-system/README.md` per super |
| Roles | HOME, DIALER, SMS, BROWSER, Telecom default / system dialer, overlays enabled | same |
| Apps | `/system` copy at expected version; intents resolve to NX apps | same |
| Unit tests | NX Home `fvm flutter test`; analyzer clean | `nx_home/` |
| Emulator | `NX1_OS` boots the same system image; calls / SMS / battery events on `NX1_API37` | `work/nx-emulator/README.md` |

Firmware inputs are checksummed in `firmware/SHA256SUMS.txt` and `firmware/manifest.json`.

## 14. Development history

| Date | Milestone |
|---|---|
| 2026-11-16 | DSU trials: Android 16 (BP1A) and Android 17 (CP3A) GSIs as guests |
| 2026-11-23 | AOSP 17 becomes the main OS; product removed; Cute NX boot animation; NX boot logo; LK Orange-State patch; NX Installer; NX Home 0.8 |
| 2026-11-24 | NX OS identity (brand NX, model NX1); NX shade; R4 NX Recents by default; S5 NX Settings; NX Setup; C1–C6 (status ring, NX Themes, phone RROs, sounds, volume panel, NX Browser); P3 NX Gallery, lock screen, charging clock |
| 2026-11-25 | NX Theme Store 1.9–2.10: packs, banners, sounds, lock clocks; `.nxtheme` data packs; live wallpaper engine; NX Home 0.19.0 pack icons |
| 2026-11-26 | NX core apps (7) in `/system`; NX Phone / Messages replace stock; GApps dev build flashed; Google-services decision; security research |
| 2026-11-28 | Super d (icons for 78 third-party / Google apps, NX Phone 1.1.3), super e (NX Home 0.19.4, Impeller), super f (NX1Cutout 0.2.0, NX Island geometry); microG build; decision B: microG is the release default |
| 2026-12-07 | Repository cleanup (≈180 GB of stale builds and git garbage removed), pushed to GitHub, this white paper |

Every flashed super and its SHA-256 is listed in `work/nx-system/README.md`.

## 15. Known limitations

- Tested on one NX1 only.
- Static framework configs read before dynamic overlays apply (`config_keepDreamingWhenUnplugging`,
  `config_dreamsActivatedOnSleepByDefault`) need a static overlay; at 100 % the MTK charger toggles charging and ends
  the charging-clock dream.
- No hardware AOD on the NX1 (LCD, no doze component); the charging clock stands in for it.
- Camera: NX1 rear Night JPEG verified; Video, Beauty capture and OEM activation unverified.
- Real MMS send / receive and real calls through NX Phone were tested only after super c; regressions are checked per
  super, not continuously.
- Play Store on GApps dev builds needs manual uncertified-device registration.
- USB fastboot on the build Mac is unreliable; resumable flashing works around it.
- Verified boot is off; keys are public (§11).

## 16. Roadmap

| Track | Next step |
|---|---|
| Release | First microG super flashed and verified on the NX1; clear GMS / GSF / Vending data on migration (ask the owner first) |
| Updates | NX OTA updater on Virtual A/B (shared with the one-tap GApps path) |
| Google | One-tap GApps installer: confirm slot B boots, then build the on-device product + payload flow |
| Security | NX AVB key, LK key swap, NX platform key, relock (§11.3) |
| Themes | Convert all built-in packs to `.nxtheme`; remove hard-coded pack code |
| Car | NX Drive on Android Auto (GApps), and the projection-based NX Car for Android head units (`work/nx-car/PLAN.md`) |
| Polish | Static overlay for dream configs; remaining stock surfaces from `work/nx-complete/PLAN.md` |

## 17. Glossary

| Term | Meaning |
|---|---|
| GSI | Generic System Image — Google's device-independent `system.img` |
| DSU | Dynamic System Update — boot a GSI as a temporary guest |
| super | The dynamic-partition container holding system, vendor, product … |
| LP metadata | The partition table inside super |
| Prefix-only sparse | A sparse image covering only the start of super up to the last changed byte |
| RRO / FRRO | Runtime Resource Overlay / Fabricated RRO (created at runtime) |
| VAB | Virtual A/B — A/B updates using snapshots on a single super |
| AVB / vbmeta | Android Verified Boot and its signed metadata |
| LK | Little Kernel, MediaTek's bootloader |
| BROM | Boot ROM; with SBC off it accepts unsigned download agents |
| Platform key | The key `/system/framework` is signed with; apps with it get signature permissions |

## 18. References

Internal:

- `README.md` — setup, build and flash instructions
- `work/nx-system/README.md` — pipeline and every flashed super
- `work/nx-bootanim-gsi/README.md` — first main-OS flash, product removal, China restore
- `work/nx-recents/PLAN.md`, `work/nx-complete/PLAN.md`, `work/nx-core-apps/PLAN.md`
- `work/nx-theme-pro/THEME-PACKS-AS-DATA.md`, `work/nx-theme-pro/OS-THEME-FEATURES-PLAN.md`
- `work/nx-gapps/RESEARCH.md`, `work/nx-microg/README.md`
- `work/nx-avb/SECURITY-RESEARCH.md`
- `work/nx-lk/README.md`, `work/nx-bootlogo/README.md`, `work/nx-island/GEOMETRY.md`
- `work/nx-emulator/README.md`, `nx_home/README.md`, `nx_installer/README.md`, `system_ui/README.md`

External (public projects the design relies on): AOSP (GSI, update_engine, libavb, Launcher3 Quickstep), microG,
MindTheGapps, mtkclient, scrcpy (projection reference for NX Car).

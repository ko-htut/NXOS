# NX OS

**NX OS** is a custom Android 17 operating system for the **BLUEFOX NX1** (MediaTek MT6768, 540 × 1168 display).
It is built on Google's AOSP 17 GSI and keeps the NX1's China vendor stack, then gives the phone its own launcher,
recents, system UI, settings, setup wizard, theme engine and core apps, all in English and Myanmar.

> **မြန်မာ အကျဉ်း** — NX OS ဟာ BLUEFOX NX1 ဖုန်းအတွက် Android 17 (AOSP GSI) ကို အခြေခံပြီး ဆောက်ထားတဲ့ OS ပါ။
> ဖုန်းရဲ့ China vendor အပိုင်း (kernel, driver, camera) ကို မူလအတိုင်း ထားပြီး system partition ကိုသာ NX ပုံစံ ပြန်ဆောက်ပါတယ်။
> NX Home (launcher)၊ NX Recents၊ NX Settings၊ NX Setup၊ NX Themes (theme pack store)၊ ဖုန်း/မက်ဆေ့ချ်/နာရီ စတဲ့ core app ၁၁ ခု ပါဝင်ပြီး
> English + မြန်မာ နှစ်ဘာသာ အပြည့်အစုံ ရပါတယ်။ အသေးစိတ်ကို [White paper](docs/WHITEPAPER.md) မှာ ဖတ်ပါ။

| | |
|---|---|
| Device | BLUEFOX NX1 (`TLF2608A000083`), MT6768, A/B + Virtual A/B, 9 GiB super |
| Base | AOSP 17 QPR1 GSI `aosp_arm64-exp CP3A.260905.010` (user build), China vendor `CN20260602` |
| Current build | **NX OS 1.2, super g** — flashed 2026-12-13 22:04: clean, no Google apps and no microG. NX Home 0.19.4, NX Themes 2.15, NX Quickstep 0.14.0 (NX Island), SystemUI Combined 0.3.2, NX1Cutout 0.2.0, 270 RROs |
| Google services | None in super g and in release `nxos-1.2g`. Planned for a public release: microG 0.3.18 by default, real GApps as a one-tap option for Android Auto |
| Languages | English, မြန်မာ (`values-my` in every NX app) |
| Status | Daily-driver prototype on one phone. Not a public release. Private release `nxos-1.2g` for other NX1 phones. |

> **Install NX OS on another NX1:** follow [docs/INSTALL-NEW-NX1.md](docs/INSTALL-NEW-NX1.md) (step by step, in
> Burmese). The tool is [`tools/nxkit`](tools/nxkit/README.md). The prebuilt inputs and the CN20260602 firmware kit are
> in the private GitHub release [`nxos-1.2g`](https://github.com/ko-htut/NXOS/releases/tag/nxos-1.2g).

---

## Contents

1. [What is in NX OS](#what-is-in-nx-os)
2. [Architecture at a glance](#architecture-at-a-glance)
3. [Repository layout](#repository-layout)
4. [What git holds and what stays on disk](#what-git-holds-and-what-stays-on-disk)
5. [Setting up a build machine](#setting-up-a-build-machine)
6. [Building the apps](#building-the-apps)
7. [Building the system image (super)](#building-the-system-image-super)
8. [Flashing the NX1](#flashing-the-nx1)
9. [Rollback and recovery](#rollback-and-recovery)
10. [Testing without the phone (emulator)](#testing-without-the-phone-emulator)
11. [Signing keys](#signing-keys)
12. [Documentation index](#documentation-index)
13. [Known limitations](#known-limitations)

Installing on another NX1: [docs/INSTALL-NEW-NX1.md](docs/INSTALL-NEW-NX1.md).

---

## What is in NX OS

### Apps built in this repository

| Directory | App | Package | Version | Language | Role in the OS |
|---|---|---|---|---|---|
| [`nx_home/`](nx_home/README.md) | NX Home | `dev.nx1.home` | 0.19.4+54 | Flutter (FVM) + Kotlin | Default launcher: pages, dock, drawer, widgets, folders, theme-pack icons |
| `nx_quickstep/` | NX Quickstep | `dev.nx1.quickstep` | 0.14.0 | Kotlin | Recents provider, gesture nav bar, NX Island, NX Settings hub, Themes / Lock screen / Screen time pages, volume panel, charging-clock dream |
| [`nx_themes/`](nx_themes/README.md) | NX Themes | `dev.nx1.themes` | 2.15 | Kotlin | Theme Store: palettes, wallpapers (live too), icon packs, fonts, sounds, lock clocks; `.nxtheme` packs as data |
| [`nx_installer/`](nx_installer/README.md) | NX Installer | `com.android.packageinstaller` | NX 1.2 | Kotlin | Replaces the stock package installer (same platform key) |
| [`nx_setup/`](nx_setup/README.md) | NX Setup | `dev.nx1.setup` | 1.1 | Kotlin | First-boot setup wizard (priv-app) |
| [`nx_phone/`](nx_phone/README.md) | NX Phone | `dev.nx1.phone` | 1.1.3 | Kotlin | Dialer role, `InCallService`, call log |
| [`nx_messages/`](nx_messages/README.md) | NX Messages | `dev.nx1.messages` | 1.1.1 | Kotlin | SMS role, MMS send / receive |
| [`nx_contacts/`](nx_contacts/README.md) | NX Contacts | `dev.nx1.contacts` | 1.0.2 | Kotlin | Contacts list, detail, edit |
| [`nx_calendar/`](nx_calendar/README.md) | NX Calendar | `dev.nx1.calendar` | 1.0.6 | Kotlin | Month / day, events, reminders |
| [`nx_clock/`](nx_clock/README.md) | NX Clock | `dev.nx1.clock` | 1.1.4 | Kotlin | Alarm, timer, stopwatch, world clock; answers `SET_ALARM` |
| [`nx_calculator/`](nx_calculator/README.md) | NX Calculator | `dev.nx1.calculator` | 1.1.5 | Kotlin | Calculator with history |
| [`nx_files/`](nx_files/README.md) | NX Files | `dev.nx1.files` | 1.0.5 | Kotlin | File manager with categories |
| [`nx_gallery/`](nx_gallery/README.md) | NX Gallery | `dev.nx1.gallery` | 1.1.1 | Kotlin | Photos and videos, set wallpaper |
| [`nx_browser/`](nx_browser/README.md) | NX Browser | `dev.nx1.browser` | 1.0.1 | Kotlin (WebView) | Default browser |
| [`nx_car/`](nx_car/README.md) | NX Drive | `dev.nx1.car` | 0.1.0 | Kotlin (Car App Library, GLES 3) | Android Auto navigation-category app (needs GApps) |
| [`nx_gsfid/`](nx_gsfid/README.md) | NX GSF ID | `dev.nx1.gsfid` | 0.1 | Kotlin | Dev tool: reads the GSF ID for Play Protect registration |
| [`nx_common/`](nx_common/README.md) | NX kit | — | — | Kotlin source | Shared palette, sizes and widgets compiled into every core app |
| [`system_ui/`](system_ui/README.md) | NX System UI | `com.android.systemui` update + RROs | Combined 0.3.x | Kotlin / smali | Combined status cluster, cutout and status-bar overlays, boot animation sources |

### Pieces baked into the system image only

| Work area | What it adds |
|---|---|
| `work/nx-identity/` | `NXIdentity` RRO: squircle icon mask, default wallpaper, default dialer / SMS / browser configs, NX brand |
| `work/nx-shade/` | `NXShade` RRO: quick-settings tiles and notification corners |
| `work/nx-settings/` | Settings RRO: NX home page of AOSP Settings |
| `work/nx-apps/`, `work/nx-phone/` | Colour RROs for the stock apps that remain |
| `work/nx-sounds/` | 11 NX sounds plus `ro.config.*` ringtone / notification / alarm defaults |
| `work/nx-fonts/`, `work/nx-home-icons/`, `work/nx-icons-thirdparty/` | Font overlays and icon packs (system and third-party apps) |
| `work/nx-cute-startup/`, `system_ui/nx_startup/` | Cute NX boot animation |
| `work/nx-bootlogo/` | NX mascot in the MTK `logo` partition (power-on logo) |
| `work/nx-lk/` | LK patch that skips the 5 s "Orange State" screen |
| `work/nx-microg/` | microG + restricted signature spoofing patch for `services.jar` |

---

## Architecture at a glance

```mermaid
flowchart TB
    subgraph Boot["Boot chain (MT6768)"]
        PL[Preloader<br/>SBC off] --> LK["LK (lk_a)<br/>NX patch: no Orange State"]
        LK --> K["China kernel 6.6.50<br/>boot / vendor_boot (CN20260602)"]
    end
    subgraph Super["super (9 GiB, prefix-only sparse flash)"]
        SYS["system_a = NX system-nx.img<br/>(AOSP 17 GSI + NX)"]
        VEN["vendor_a, system_ext_a, odm_a, *_dlkm_a<br/>China CN20260602, byte-identical"]
        PRD["product_a — removed<br/>(/product → /system/product)"]
    end
    K --> SYS
    K --> VEN
    subgraph NX["NX layer inside system_a"]
        HOME[NX Home] --- QS[NX Quickstep<br/>Recents · Nav · Island · Settings]
        QS --- SUI[SystemUI update + RROs]
        TH[NX Themes] --- CORE[Core apps ×11]
        INS[NX Installer] --- SET[NX Setup]
        GMS["microG (default)<br/>or GApps (one-tap / dev)"]
    end
    SYS --> NX
```

The build pipeline never edits the China partitions. It takes the canonical CN20260602 super, rewrites the LP
metadata so `product_a` is gone and `system_a` points at the new NX image, and writes only the prefix of the super
that changed. `validate_super.py` re-checks every China partition byte-for-byte. Full detail:
[docs/WHITEPAPER.md](docs/WHITEPAPER.md).

---

## Repository layout

```
.
├── README.md                 ← this file
├── docs/WHITEPAPER.md        ← NX OS technical white paper
├── NX1-RESUME.txt            ← old resume checkpoint (2026-11-23)
├── nx_*/                     ← one Android / Flutter project per NX app (table above)
├── system_ui/                ← SystemUI combined status work + boot animation generator
├── work/                     ← research, build scripts and receipts, one folder per topic
│   ├── nx-system/            ← build_nx_system.py: GSI → NX super (the main pipeline)
│   ├── nx-bootanim-gsi/      ← build_super.py: LP metadata rewrite used by nx-system
│   ├── nx-emulator/          ← NX OS in the Android emulator
│   ├── nx-avb/               ← verified-boot security research and relock roadmap
│   ├── nx-gapps/, nx-microg/ ← Google services strategy
│   ├── nx-car/               ← NX Car / NX Drive plan
│   ├── nx-theme-pro/         ← theme packs, .nxtheme format, theme white paper builder
│   └── …                     ← one folder per feature (recents, settings, sounds, camera, …)
├── outputs/                  ← built APKs and evidence (APKs and images are not in git)
└── firmware/                 ← firmware library: China ROMs, GSIs, GApps, microG (only text in git)
```

---

## What git holds and what stays on disk

Git holds **source, scripts, docs and text evidence** only. See [`.gitignore`](.gitignore).

| In git | Not in git (local disk only) |
|---|---|
| App sources (`nx_*/`), Gradle files, Flutter code | `build/`, `.gradle/`, `.dart_tool/` |
| `work/**` scripts and docs (`.py .sh .md .kt .xml .json .txt …`) | Disk images (`*.img`), sparse supers, zips, dumps |
| `outputs/**` receipts (`.md .txt .json .tsv`) | APKs in `outputs/` |
| `firmware/**` README, `manifest.json`, `SHA256SUMS.txt` | The firmware itself (≈31 GB) |
| — | Signing keys (`*.pk8`, `*.jks`, `*.keystore`, `~/.nx1-keys/`) |
| `tools/nxkit/release.json`: SHA-256 of every release file | **Private GitHub release** `nxos-1.2g`: the 381 build inputs: APKs, boot animation, sound pack (`nx-inputs-nxos-1.2g.zip`) and the CN20260602 firmware kit (`nx1-cn20260602-kit.tar.xz.part00`) |

The firmware library can be re-checked at any time:

```bash
cd firmware && shasum -a 256 -c SHA256SUMS.txt
```

> ⚠️ The firmware library has **no backup** other than this disk. Keep a copy on an external drive.

---

## Setting up a build machine

Tested on macOS (Apple Silicon).

| Tool | Version used | Why |
|---|---|---|
| Android SDK + build-tools | 36.1.0, platform-tools | Gradle builds, `zipalign`, `apksigner`, `adb`, `fastboot` |
| JDK | 17 | Gradle / Android Gradle Plugin |
| Flutter via **FVM** | Flutter 3.41.5 stable | NX Home (always run `fvm flutter …`) |
| Python | 3.12+ | All pipeline scripts (run with `python3 -I`) |
| e2fsprogs (Homebrew) | 1.47.4 | `debugfs`, `resize2fs`, `e2fsck` for the system image |
| erofs-utils, lpunpack/lpmake | optional | Product / super inspection |
| mtkclient | local copy | BROM-level recovery only |

```bash
brew install e2fsprogs
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
```

Notes:

- The project path contains spaces. `debugfs` scripts break on such paths, so the pipeline runs debugfs with relative
  names from a work directory. Keep that pattern in new scripts.
- In this shell `head` is aliased to a Perl `HEAD` tool; use `sed -n '1,20p'` instead.

---

## Building the apps

### Kotlin apps (`nx_phone`, `nx_messages`, `nx_clock`, `nx_themes`, `nx_quickstep`, …)

Every Kotlin app has the same shape: a Gradle project plus a `sign.sh` that zipaligns, signs with the AOSP platform
key and writes to `outputs/`.

```bash
cd nx_calculator
./gradlew --offline :app:assembleRelease
./sign.sh                       # → ../outputs/NX-Calculator.apk, prints SHA-256
adb install -r ../outputs/NX-Calculator.apk
```

Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.

### NX Home (Flutter)

```bash
cd nx_home
fvm flutter pub get
fvm flutter analyze
fvm flutter test
fvm flutter build apk --release --target-platform android-arm64
tool/sign_release.sh            # v3 key rotation (debug → release); never sign with the debug key alone
```

Performance check for the app drawer: `nx_home/tool/drawer_bench.sh` (see `nx_home/README.md`).

### NX Installer

Has its own rollback rules. Read [`nx_installer/README.md`](nx_installer/README.md) before installing a new build.

### SystemUI

SystemUI is a persistent app. Install an update with a staged session (`pm install-create --staged` … reboot),
not `adb install -r`. See [`system_ui/README.md`](system_ui/README.md).

---

## Building the system image (super)

Everything goes through [`work/nx-system/build_nx_system.py`](work/nx-system/README.md).

```bash
cd work/nx-system

# Default NX OS (no Google services)
python3 -I build_nx_system.py --gsi ../dsu-android17/system.img            # → out/

# Release variant: microG
python3 -I build_nx_system.py --out out-microg --microg ../../firmware/microg

# Dev variant: real GApps (not redistributable; owner's phone only)
python3 -I build_nx_system.py --out out-gapps \
    --gapps ../../firmware/gapps/MindTheGapps-17.0.0-arm64-20261022_132445.zip

python3 -I validate_super.py                                             # independent re-check
```

Each run writes:

| File | Meaning |
|---|---|
| `system-nx.img` | Raw ext4 NX system image |
| `super-nx-prefix.sparse.img` | Sparse super covering only the changed prefix (metadata + system) |
| `receipt.json` | SHA-256 of every input APK, the GSI, the system image and the expanded super; every injected file verified (owner, mode, SELinux label) |
| `work/` | Generated configs: `config.xml`, `nx-component-overrides.xml`, permissions, `edit.debugfs` |

The **inputs** (which APK versions go in) are the `INPUTS` table at the top of `build_nx_system.py`. Update it when a
newer app build exists in `outputs/`.

> **`--gapps` and `--microg` are exclusive.** Both provide `com.google.android.gms`.
> **Never publish an `out-gapps` image.** GApps cannot be redistributed. Release images use microG.

---

## Flashing the NX1

The phone's fastbootd never appears over USB, so logical partitions are flashed as **one prefix-only sparse super
from the OEM bootloader**. No data wipe is needed between NX builds.

```bash
# 1. Prove the USB data cable first (a charger also shows "USB powered: true")
adb shell dumpsys battery | grep USB                 # → USB powered: true
adb shell svc usb resetUsbPort 0                     # over Wi-Fi adb; USB serial must reappear

# 2. Flash
adb reboot bootloader
fastboot flash super work/nx-system/out/super-nx-prefix.sparse.img
fastboot reboot
```

If USB drops mid-flash (errors `e00002ed` / `e000404f`), use the resumable flasher. It sends 96 MiB pieces, skips the
unchanged China region and resumes at the piece that failed:

```bash
python3 work/nx-system/flash_resumable.py work/nx-system/out-gapps/super-nx-prefix.sparse.img --from-mib 2320
```

After boot: `adb shell getprop sys.boot_completed` → `1`, check `ro.build.display.id` (NX OS 1.2), and that HOME is
NX Home. USB adb tends to drop ~30 s after boot; use Wi-Fi adb (mDNS name `adb-TLF2608A000083-*`) and turn Wireless
debugging back on after every reboot. Close Chrome, Brave, ChatGPT and 3uTools on the Mac; they hold the USB device.

---

## Rollback and recovery

| Situation | What to do |
|---|---|
| New NX super misbehaves | `fastboot flash super work/nx-system/out/previous-2026-12-13g/super-nx-prefix.sparse.img` (super f). `previous-2026-11-28f/` is super e, `previous-2026-11-28e/` is super d. |
| Back to a no-GApps build | `out/` (super g, clean) or `out/previous-2026-12-13g/` (super f) |
| NX Installer update is broken | Install the stock installer with a raised versionCode (`nx_installer/make_rollback.py`) |
| SystemUI / status icons | `outputs/restore-native-status-icons.py`, `outputs/restore-stock-status-bar.py` |
| Back to the China OS | Flash `work/nx-camera/cn20260602-update/recovery-sparse/super-required-prefix-only.sparse.img` as super plus the CN `vbmeta` (verification on), then wipe. See `work/nx-bootanim-gsi/README.md`. |
| LK will not start | Preloader / BROM mode + mtkclient: `python3 mtk.py w lk_a lk-june-stock.img` (`work/nx-lk/README.md`) |
| Logo partition | `fastboot flash logo work/nx-bootlogo/stock/logo.bin` |

The preloader does not check signatures (SBC / SLA / DAA = false), so the phone can always be recovered over BROM.

---

## Testing without the phone (emulator)

`work/nx-emulator/nx_emu.sh` runs two AVDs shaped like the NX1 (540 × 1168, 270 dpi, the real camera-hole cutout):

- **`NX1_OS`** boots NX OS itself from the same system image (`nx_emu.sh os …`). NX Island, NX Quickstep and the NX
  SystemUI work there.
- **`NX1_API37`** runs the NX apps on stock Android 17, for app-only tests (calls, SMS, battery, dark mode, Myanmar).

See [`work/nx-emulator/README.md`](work/nx-emulator/README.md).

---

## Signing keys

| Key | Used for | Where |
|---|---|---|
| AOSP public **platform** key | NX system apps (Quickstep, Installer, Setup, core apps, Themes), RROs | `work/nx-systemui/aosp-development-signing/` (not in git) |
| NX Home release key + v3 lineage | NX Home | `~/.nx1-keys/` + `~/.android/debug.keystore` (not in git) |
| AOSP **testkey** | The NX1's own AVB root key and OTA cert (stock BLUEFOX!) | Public; see `work/nx-avb/SECURITY-RESEARCH.md` |

Key files are ignored by git (`*.pk8`, `*.jks`, `*.keystore`, `*.p12`). Never commit them. NX OS uses public AOSP keys
today, which is fine for a prototype but is **not** a secure release. The relock roadmap is in `work/nx-avb/`.

---

## Documentation index

| Topic | Document |
|---|---|
| **Overall design** | [docs/WHITEPAPER.md](docs/WHITEPAPER.md) |
| System pipeline, every flashed super and its rollback | [work/nx-system/README.md](work/nx-system/README.md) |
| First GSI flash, product removal, China restore | [work/nx-bootanim-gsi/README.md](work/nx-bootanim-gsi/README.md) |
| NX Home design and performance | [nx_home/README.md](nx_home/README.md) |
| Recents provider design | [work/nx-recents/PLAN.md](work/nx-recents/PLAN.md) |
| OS completeness phases C1–C6 | [work/nx-complete/PLAN.md](work/nx-complete/PLAN.md) |
| Core apps plan | [work/nx-core-apps/PLAN.md](work/nx-core-apps/PLAN.md) |
| Theme packs as data (`.nxtheme`) | [work/nx-theme-pro/THEME-PACKS-AS-DATA.md](work/nx-theme-pro/THEME-PACKS-AS-DATA.md) |
| OS theme features | [work/nx-theme-pro/OS-THEME-FEATURES-PLAN.md](work/nx-theme-pro/OS-THEME-FEATURES-PLAN.md) |
| Google Play one-tap installer research | [work/nx-gapps/RESEARCH.md](work/nx-gapps/RESEARCH.md) |
| microG build | [work/nx-microg/README.md](work/nx-microg/README.md) |
| Verified boot / relock | [work/nx-avb/SECURITY-RESEARCH.md](work/nx-avb/SECURITY-RESEARCH.md) |
| NX Car | [work/nx-car/PLAN.md](work/nx-car/PLAN.md), [nx_car/README.md](nx_car/README.md) |
| Boot logo, LK patch | [work/nx-bootlogo/README.md](work/nx-bootlogo/README.md), [work/nx-lk/README.md](work/nx-lk/README.md) |
| Emulator | [work/nx-emulator/README.md](work/nx-emulator/README.md) |
| Firmware library | [firmware/README.txt](firmware/README.txt) |
| **Install on another NX1** (Burmese, step by step) | [docs/INSTALL-NEW-NX1.md](docs/INSTALL-NEW-NX1.md) |
| nxkit (fetch, build, flash, release) | [tools/nxkit/README.md](tools/nxkit/README.md) |

---

## Known limitations

- One device, one owner. The install path for another NX1 (`tools/nxkit`) was checked from a fresh clone on the
  build Mac (fetch, a byte-identical build, and every flash mode against a simulated bootloader), but no second phone
  has been flashed with it yet. It supports phones on slot a only.
- The system image is a `user` GSI: no root, no `adb remount`. Every system change is a reflash.
- Verified boot is off (`--disable-verity --disable-verification`), and the stock root key is the public AOSP testkey.
- Play Protect marks GApps dev builds "uncertified" after about two days; the GSF ID must be registered by hand
  (`nx_gsfid`).
- Android Auto works only on GApps builds. microG has no car service.
- Some static config (`config_keepDreamingWhenUnplugging`, dream-on-sleep) is read before dynamic overlays apply and
  needs a static overlay.
- Camera: the NX1 rear Night JPEG is verified; Video, Beauty and OEM activation are not.
- No license has been chosen for this repository yet. GApps, the China firmware and third-party icons are not
  redistributable.

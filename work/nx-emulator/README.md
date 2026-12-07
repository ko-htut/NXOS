# NX emulator

The NX emulator is an Android 17 emulator (AVD) shaped like the NX1, running the NX apps. It is for tests that should
not touch the owner's phone: incoming calls, SMS, battery and charging events, layouts, dark mode and the Myanmar
language.

There are two emulators:
- **`NX1_API37`** runs the NX apps on stock Android 17. Its platform key is Google's, so NX's system parts do not
  run there (see "Not possible here").
- **`NX1_OS`** boots NX OS itself, from the same NX system image as the NX1 super. NX Island, NX Quickstep and the
  NX SystemUI all work there. See "NX OS in the emulator" below; use this one for system features.

| | |
|---|---|
| AVD | `NX1_API37` (`~/.android/avd/NX1_API37.avd`) |
| Image | `system-images;android-37.2;google_apis_ps16k;arm64-v8a`: Android 17, build CP41.260831.007, userdebug, 16 KB pages, already on this Mac |
| Screen | 540 x 1168 px, 270 dpi, no frame: the NX1's size |
| Camera hole | NX1's real 220 x 68 stadium at (160,21)–(380,89), from the `NX1Cutout` 0.2.0 values, as a fabricated overlay; status bar inset 89 px |
| adb serial | `emulator-5580` (fixed port, so it never collides with other projects' emulators) |

## Commands

```bash
work/nx-emulator/nx_emu.sh create                  # make the AVD (once)
work/nx-emulator/nx_emu.sh start                   # open the window, wait for boot
work/nx-emulator/nx_emu.sh setup                   # after every boot: NX1 hole, install NX apps, NX default apps
work/nx-emulator/nx_emu.sh call 0912345678         # incoming call
work/nx-emulator/nx_emu.sh answer 0912345678       # then: hangup 0912345678
work/nx-emulator/nx_emu.sh sms 0912345678 "text"   # incoming SMS
work/nx-emulator/nx_emu.sh battery 15 none         # 15 %, unplugged
work/nx-emulator/nx_emu.sh battery 80 ac           # charging (ac or usb)
work/nx-emulator/nx_emu.sh shot /tmp/x.png
work/nx-emulator/nx_emu.sh stop
```

`setup` does the following:
- installs the latest NX Home and NX Themes from `outputs/`, plus Phone, Messages, Contacts, Calculator, Clock,
  Calendar, Files, Gallery and Browser;
- sets NX Home as HOME, NX Phone as DIALER, NX Messages as SMS and NX Browser as BROWSER;
- turns off the Pixel 4a punch-hole overlay that the device profile turns on, and adds the NX1 hole.

Fabricated overlays do not survive a reboot, so run `setup` again after each start. Other useful commands:
- `adb -s emulator-5580 shell cmd uimode night yes` for dark mode;
- `cmd locale set-app-locales <pkg> --locales my-MM` for the Myanmar language.

## Checked on 2026-11-28

| Test | Result |
|---|---|
| Boot | 18 s; `wm size` 540x1168, density 270; cutout insets top 89 |
| NX Home 0.19.4 | Runs as the home app: NX icons, dock, page dots and search bar |
| `call` | NX Phone shows "Incoming call" with Decline / Answer; `answer` shows "Call in progress" with Hang up and a timer |
| `sms` | NX Messages shows a notification, and the thread appears in the Messages list |
| `battery` | `dumpsys battery`: AC off, level 15, discharging; then charging |
| Crashes | No dev.nx1 crash |

## Not possible on `NX1_API37` (use `NX1_OS` or the NX1)

- **Platform-signed system parts.** NX's platform key is the AOSP test key (`c8a2e9bc…`), but the emulator's is
  Google's (`301aa3cb…`). So the following lack signature permissions here:
  - NX Quickstep (recents, nav bar) and **NX Island**;
  - the NX SystemUI;
  - NX Themes' system apply (colours, icons in Settings, fonts);
  - NX Settings;
  - NX Setup.
- **Performance.** The emulator draws with the Mac's GPU, so jank numbers mean nothing for the Mali-G52.
  Measure on the NX1 (`nx_home/tool/drawer_bench.sh`).
- **Hardware:** NX Camera (MTK camera port, and its native libraries are not 16 KB aligned), vibration and haptics,
  fingerprint.
- **Carrier:** real MMS (no MMSC), roaming, ATOM APN.
- **Flashing:** super flash, boot, LK.

## NX OS in the emulator (`nx_emu.sh os …`)

The NX system image itself (`work/nx-system/out/system-nx.img`, the same `system` that goes into the NX1 super) also
boots in the emulator. This brings in NX's own platform key, so the following work here as on the phone:
- NX Island;
- NX Quickstep (recents and nav bar);
- the NX SystemUI with its status ring;
- the NX1Cutout RRO;
- NX Themes' system apply.

```bash
work/nx-emulator/nx_emu.sh os image        # after every new system-nx.img (super build)
work/nx-emulator/nx_emu.sh os create       # once
work/nx-emulator/nx_emu.sh os start fresh  # "fresh" wipes its data (first boot, or a new image)
work/nx-emulator/nx_emu.sh os install outputs/NX-Quickstep-0.14.0-island.apk outputs/NX-Themes-2.15.apk
work/nx-emulator/nx_emu.sh os battery 85 ac        # NX Island charging pill
work/nx-emulator/nx_emu.sh os call 0912345678      # NX Island call pill (answer / hangup)
```

How `make_nx_os_image.py` builds it:
- **Clone.** The Android 17 emulator image is cloned into `~/.android/nx-os-sysimg/arm64-v8a` with an APFS clone,
  so it costs about 2 GB of disk. The SDK copy that other AVDs share is never touched.
- **System partition.** The image's `system.img` is a GPT disk (vbmeta + super). The NX system goes into free space
  at the end of super, and the LP metadata (both slots, both copies) points `system` at it.
  - The emulator's own `system_ext` and `product` stay in super, but NX OS skips them: the GSI's `skip_mount.cfg`
    lists `/product` and `/system_ext`, as on the NX1.
  - The emulator's fstab has no dm-verity for `system`, so vbmeta needs no change.
- **Emulator-only edits.** These are made in a clone of `system-nx.img`; the NX1's image is never changed.
  - `/system/build.prop`: `ro.adb.secure=0` and `persist.sys.usb.config=adb`. The emulator's adb setup lives in
    its skipped `system_ext`, so adb has to be turned on from here.
  - `/system/product/etc/security/adb_keys` (the target of `/adb_keys`): this Mac's `~/.android/adbkey.pub`.
    NX OS is a user build (`ro.debuggable=0`), so adbd always wants a key, as on the NX1.

### Checked on 2026-11-28 (AVD `NX1_OS`, `emulator-5582`)

| Test | Result |
|---|---|
| Boot | `boot_completed` in 24 s. `NX OS 1.2 (CP3A.260905.010)`, model NX1, 540x1168, density 270 |
| Cutout | The NX1Cutout RRO from the system gives insets top 89, as on the phone (no fabricated overlay needed) |
| Lock screen and Home | NX lock clock and wallpaper. NX Home 0.19.4 with the NX status ring (NX SystemUI) |
| Newer APKs | NX Quickstep 0.14.0 (island) and NX Themes 2.15 install over the system copies, because the platform key matches |
| NX Island, charging | `battery 85 ac`: the pill widens out of the camera row with the bolt on the left and 85% on the right, then folds back |
| NX Island, call | `call`: ringing pill; `answer`: pill with a call timer (0:03) |
| Crashes | None (`logcat -b crash` empty) |

**Found:** on a fresh NX OS the DIALER role is empty (`telecom get-default-dialer` = null), so no app is the default
phone app.
- The cause: `config_defaultDialer` is the stock Dialer, whose launcher activity NX turns off.
- NX Phone handles DIAL but is not chosen automatically.
- On the NX1 the owner set NX Phone by hand.
- A factory reset or a new phone would come up without a default phone app.

**Limits** (test these on the NX1):
- the emulator's modem (T-Mobile 5G simulator);
- no MTK camera, haptics or real cutout hardware;
- the Mac GPU, so performance numbers mean nothing;
- the emulator's own `system_ext` apps (EmulatorRadioConfig, MultiDisplayProvider) are skipped.

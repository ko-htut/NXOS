# NX combined status component

Version 0.2 is installed and enabled in the NX1's temporary Android 17 CP3A.260905.010 guest. It combines the battery ring, Wi-Fi marks and four cellular-strength dots in the real global status bar. This now includes a Java View, service-state adapter, reversible native-icon ownership, and a narrowly retargeted Compose battery call. It is no longer only a drawable prototype.

The applied APK SHA256 is `8e10b1b0a9b5ecca649a724ee90f03765a8468f70fc60393e894342270c2316f`. The recorded boot is `8f864655-7dc4-4767-a144-b9af8ee0adbd`; SystemUI PID 1846 remained unchanged through activation and interaction checks. This describes the observed field trial, not a general compatibility claim for other Android builds.

## Verified field behavior

- [Home enabled](../../outputs/nx-combined-status/phone-home.png) and [final Home](../../outputs/nx-combined-status/phone-home.png): one combined cluster, without duplicate native Wi-Fi/battery icons.
- [Settings light](../../outputs/nx-combined-status/phone-settings.png) and [Settings dark](../../outputs/nx-combined-status/phone-settings-dark.png): native dark-area tint produces dark/light marks appropriately.
- [Quick Settings](../../outputs/nx-combined-status/phone-quick-settings.png): native Wi-Fi and charging battery remain visible. Shade transitions logged ownership 4 → 0 → 4.
- [Hot-disabled Home](../../outputs/nx-combined-status/phone-native-fallback.png): native Wi-Fi and green charging battery returned; tuner blacklist and both ownership journals returned to raw null. A fresh [timing receipt](../../work/nx-systemui-integration/field-v02/hot-disable-timing.json) measured 3.76seconds. Hot-disable can wait for one 10 second worker poll; it is not guaranteed on the next frame.

The final receipt has feature 1, ownership journal `wifi,mobile,stacked_mobile`, light mode, font scale 1.0, gesture navigation, and both existing NX RROs still enabled. See [final state](../../work/nx-systemui-integration/field-v02/final-state.json), [interaction log](../../work/nx-systemui-integration/field-v02/interaction-logcat.txt), and [activation monitor](../../work/nx-systemui-integration/field-v02/activation-monitor.json).

Physical field evidence covers full validated Wi-Fi, no SIM, and a healthy 100% charging battery. Lock-screen behavior, live SIM/subscription switching, roaming/satellite, low battery/saver/defender/incompatible-charger warnings, and landscape have not been established by this trial. Those conditions have native-preservation guards in code; their physical behavior remains unclaimed. Accessibility descriptions are currently English and have not been TalkBack-tested.

## Component API and geometry

`NxStatusDrawable` remains passive: no polling or permission logic. `NxStatusView` owns actual SDK reads, events, a 10 second worker poll, tint callbacks and lifecycle cleanup. `NxTunerPlan` is a pure ownership planner. `NxComposeState` and the typed `NxComposeBridge` affect only the unlocked status-bar battery call; the original renderer is still invoked.

`NxStatusDrawable.setStatus(NxStatusState)` accepts immutable validated inputs. Use `setColor(int)`/`setTint(int)` for actual native tint, or `setPalette(...)`/`setLightBackground(boolean)` for standalone hosts. Alpha and color filters affect every mark. Its coordinate space is 32 units; intrinsic size is 32 pixels. The installed View reserves 32dp width, matches its parent's height and draws a centered square capped at 32dp, shrinking when space is shorter.

The ring is centered at (16,15), radius 13, start 140 degrees/sweep 260 degrees, stroke 1.8. Four bottom dots at x 11/14.3/17.6/20.9,y27,r1 represent one selected cellular subscription's strength, not four SIMs. Three Wi-Fi arcs plus a dot represent levels 0..4; inactive marks use 25% opacity. Unknown battery is dashed; unknown RSSI is not silently treated as measured zero. Disconnected/unvalidated Wi-Fi, absent/unknown SIM signal and charging have distinct marks.

```java
new NxStatusState(batteryPercent, charging,
    wifiConnected, wifiLevel, wifiValidated, wifiSignalKnown,
    simPresent, simLevel, signalKnown);
```

Battery accepts -1 or 0..100; levels accept0..4. Unknown signal carries level 0 and its known flag false. `wifiSignalKnown` concerns RSSI, independently of validation; `signalKnown` concerns cellular. The older eight-argument constructor treats a connected Wi-Fi level as known; new integrations should use all nine arguments. The schema does not encode every native warning, so unsupported conditions must retain native presentation.

## Rollback

[restore-native-status-icons.py](../../outputs/restore-native-status-icons.py) requires explicit `--target`, verifies this phone/build/user 0, disables the feature and waits for tuner ownership release. It retains the cutout fix and NX Home. Its optional `--remove-update` runs only after that release is confirmed.

[restore-stock-status-bar.py](../../outputs/restore-stock-status-bar.py) first performs the same verified hot-disable, then disables both NX resource overlays. It retains NX Home and the inactive SystemUI update. Neither helper uses a cached wireless endpoint. They were source-reviewed and host-tested with fake transports for this documentation update; they were not executed against the phone by the documentation agent.

See [INTEGRATION.md](INTEGRATION.md) for the exact integration boundary and source/proof records. `compile.sh` builds the Android-only sources; Flutter work elsewhere in this project must continue through FVM.

Current logical cutout/insets were verified after a reversible framework-overlay refresh following the staged guest boot. A later explicit DSU boot may need the same refresh; automatic boot persistence is not claimed. Ordinary one-shot DSU reboot fallback to China OS is unchanged. See [final phone verification](../../outputs/nx-combined-status/phone-verification.json).

## Later portrait alignment update

The resource-only status-bar overlay v0.1.1 moves shared portrait contents down 4dp and the end group right 6dp, preserving start padding, corner protection and the 60dp bar. Actual bounds changed from `[444,0][492,90]` to `[453,12][501,90]`; the centered glyph moved +9,+6px. A normal explicit guest reboot was required to apply this update to the retained SystemUI instance. The v0.2.0 SystemUI APK hash is unchanged. Current proof and screenshots are in [alignment verification](../../outputs/nx-status-alignment/verification.json). Earlier field-trial receipts remain historical records.

## 0.2.2: battery level colours (2026-11-24)

- The battery ring stroke is 2.0, which is 0.2 thicker than the 1.8 Wi-Fi marks.
- The filled ring takes an NX colour by level (`NxStatusDrawable.levelColor`). There are light variants for dark
  backgrounds and deep variants for light backgrounds:

  | Level | Colour |
  |---|---|
  | above 50% | NX green |
  | 31–50% | butter / amber |
  | 16–30% | peach / orange |
  | 15% and below | red |
  | charging | mint |

- At 15% and below the ring keeps the battery, because it turns red itself. Before, the native battery came back
  beside it. Saver, incompatible charger, defender and bad health still hand the battery back to native.
- Packaging: `outputs/NX-SystemUI-CP3A-Combined-0.2.2.apk` is the 0.2.0 APK with only `classes4.dex` replaced
  by `integration/out/dex/classes.dex`. It is zipaligned (`-P 16 4`) and signed with the AOSP development key
  (c8a2e9bc…). It was installed as a staged session followed by a reboot, and the on-device SHA256 is
  `bf8a3c18460592b7bbae654d9cc5e11c1610bb5b9a3cb1b4c2b4cf6819dc982f`.
- Checked on the phone with `dumpsys battery set` at 80/40/20/10% and while charging. It is still a data update;
  it is not baked into the super yet.

## 0.2.3: SIM, roaming and mobile data (2026-11-24)

- `NxStatusState` adds `roaming` and `dataType`. The old constructors default to not roaming and no data type.
- **Roaming** is drawn as a small "R" after the signal dots. The native mobile icon is no longer handed back
  while roaming. Before, a roaming SIM (dtac, international) showed a duplicate native "▂▄▆█R" beside the ring.
- **Mobile data:** while cellular is the active transport and Wi-Fi is off, the ring centre shows the network
  type label in place of the Wi-Fi marks and their grey track:

  | Network | Label |
  |---|---|
  | NR | 5G |
  | LTE / IWLAN | 4G |
  | UMTS / HSPA family | 3G |
  | EDGE | E |
  | GPRS / GSM | G |

- **Tested on the phone** with a dtac SIM (international roaming, 4/4 signal):
  - Wi-Fi on: arcs, dots and R.
  - Wi-Fi off: 4G with dots and R.

  The APK is `outputs/NX-SystemUI-CP3A-Combined-0.2.3.apk`, on-device SHA256 `6c127e82…6bf6ec8a6`.

## 0.3.0: NX volume panel (C5, 2026-11-24)

The stock Android 17 volume panel is a full-screen bottom sheet with five sliders. NX replaces it with
`dev.nx1.quickstep.NxVolumePanelService`, a One UI / HyperOS-style card at the volume-key edge:
- four vertical pill sliders (media, ring, alerts, alarm), with a tick haptic on each step;
- a ringer switch for ring, vibrate and silent, using `setRingerModeInternal` as SystemUI does;
- a Sound settings link;
- Monet colours.

**SystemUI side:** `NxVolumeBridge.setVisible` takes over the single invoke in
`VolumeDialogSettingsButtonViewBinder$bind$4.onClick`. It was retargeted from `invoke-virtual` to `invoke-static`
with the same registers, by `work/nx-systemui-integration/dex-tooling/NxVolumeInvokeRetarget.java`. The audit is in
`apply-volume-v03/retarget-audit.txt`: one class changed, and all counts are equal.

**Fallback to the stock panel:** this happens when the NX service is missing or fails, or when
`Settings.Secure nx_volume_panel_enabled=0`.

**Packaging:** the 0.2.0 APK with `classes2.dex` (battery + volume retargets) and `classes4.dex` replaced.
SHA256 `641125f8…feacf4`.

# NX System UI

The NX1's temporary CP3A.260905.010 Android 17 guest uses the NX1 cutout/resource overlays and the applied version 0.2 combined status component. NX Home remains a separate launcher.

## Cutout and resource overlays

- `dev.nx1.overlay.framework.cutout` supplies the exact China ROM cutout path and 60dp portrait status-bar height.
- `dev.nx1.overlay.systemui` supplies the cute Wi-Fi resource family and status-icon sizing/spacing/palette resources.

These resource-only APKs contain no DEX code or permissions. Their intentionally public AOSP development certificate matches this guest's framework/SystemUI, using the supported target-signature RRO route. The actual display/window services report cutout bounds `[160,20][380,58]`, 58px top safe inset and status-bar frame `[0,0][540,90]` on the 540×1168, 240dpi NX1. See `work/nx-systemui/` for signing/policy/runtime evidence.

## Applied combined component

`nx_status/` now includes an installed Android-only View/adapter/drawable, reversible native-icon ownership and an exact Root-only Compose battery bridge. The applied SystemUI APK update SHA256 is `8e10b1b0a9b5ecca649a724ee90f03765a8468f70fc60393e894342270c2316f`. Its manifest/permissions/resources.arsc and unrelated code remain unchanged; only the reviewed layout, one classes2 battery method-reference and appended classes4 are involved. The China OS was not replaced, and this implementation did not use root or remount.

Actual [Home](../outputs/nx-combined-status/phone-home.png) shows one combined battery/Wi-Fi/cellular cluster without duplicates. [Settings light](../outputs/nx-combined-status/phone-settings.png) and [Settings dark](../outputs/nx-combined-status/phone-settings-dark.png) verify native tint. [Quick Settings](../outputs/nx-combined-status/phone-quick-settings.png) retains native Wi-Fi and charging battery. SystemUI PID 1846 stayed unchanged through the recorded interactions.

[Hot-disable](../outputs/nx-combined-status/phone-native-fallback.png) restored native Wi-Fi/battery and cleared tuner journals; a fresh measurement took 3.76seconds. Allow up to one 10 second worker poll rather than assuming next-frame restoration. The feature was re-enabled afterward. [Final receipt](../work/nx-systemui-integration/field-v02/final-state.json) records light mode, font 1.0, gesture navigation and both RROs retained.

The physical trial covers full validated Wi-Fi, no SIM and a healthy 100% charging battery. Lock-screen, live SIM/roaming/satellite, warning-state, landscape, accessibility and long-duration behavior remain unclaimed. See [component API and field evidence](nx_status/README.md) and [implementation boundary](nx_status/INTEGRATION.md).

## Restore helpers

`outputs/restore-native-status-icons.py --target CURRENT_ADB_TARGET` hot-disables the component and waits for tuner release, retaining the cutout and NX Home. The optional `--remove-update` runs only after release is verified.

`outputs/restore-stock-status-bar.py --target CURRENT_ADB_TARGET` performs that verified hot-disable first, then disables both resource overlays. It leaves NX Home and the inactive SystemUI APK update installed. Both helpers require the exact phone/build/user 0 and an explicit current target; no wireless endpoint is cached. Helper edits were tested offline, not executed against the phone by the documentation agent.

Design previews remain in `outputs/nx-combined-status/`; current field evidence is under `work/nx-systemui-integration/field-v02/`. Flutter work elsewhere in the project uses FVM.

Current logical cutout/insets were verified after a reversible framework-overlay refresh following the staged guest boot. A later explicit DSU boot may need the same refresh; automatic boot persistence is not claimed. Ordinary one-shot DSU reboot fallback to China OS is unchanged. See [final phone verification](../outputs/nx-combined-status/phone-verification.json).

# Applied CP3A SystemUI integration

Version 0.2 has been installed and exercised on the owned BLUEFOX NX1 running the temporary Google Android 17 GSI `CP3A.260905.010`. It is a build-specific field trial using the existing SystemUI permissions and the verified public AOSP development signer. No root, remount, firmware write, replacement of the China OS, or whole-SystemUI source rebuild was used for this integration.

## Applied package and exact edit

The retained base SystemUI APK SHA256 is `8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789`. The applied package SHA256 is `8e10b1b0a9b5ecca649a724ee90f03765a8468f70fc60393e894342270c2316f`. The original manifest, permissions, resources.arsc, classes.dex, classes3.dex and all unrelated entry payloads are preserved. It is an APK update on this DSU guest, separate from the resource-only NX overlays.

The reviewed changes are:

1. An initially GONE `dev.nx1.status.NxStatusView` is appended after the unchanged `system_icons` include in `status_bar_end_side_content`. It is 32dp wide and MATCH_PARENT high, outside `StatusIconContainer` and its 22sp legacy include. Existing XML nodes, resource IDs and original string indices remain stable.
2. Extra classes are appended in classes4.dex. The Java View reads actual SDK battery/network/telephony state, owns lifecycle/tint callbacks and feeds the passive immutable-state drawable.
3. Exactly one original classes2 method-reference is retargeted: `StatusBarRootKt.SystemStatusIconsContainer` invokes the typed `NxComposeBridge.UnifiedBattery` instead of the original owner, with the identical five-argument/void ABI, instruction/opcode/registers and width. The bridge reads a real Compose snapshot state and calls the original `UnifiedBatteryKt` renderer after conditionally applying a zero-size Modifier. It retains the original native composition rather than bypassing it.

The actual original classes2 SHA is `ac9ae2cc6498ad362afa74adfce374e1287c1005b7b28f39e90352cd7476f006`. An unchanged Google dexlib 3.0.10 rewrite produced zero differences across 17,241 canonical class files. The feature rewrite then required the complete canonical DEX to differ by exactly the one reviewed reference in StatusBarRootKt. Keyguard and QS battery callsites were not edited. [Reviewed input pins](../../work/nx-systemui-integration/reviewed-v02-inputs.json) bind the bridge, patched DEX, producer and success audit. The host tools, full audits and source provenance are in `work/nx-systemui-integration/`; normal packaging success alone is not a runtime proof.

## Live ownership and native preservation

`NxStatusView` starts hidden and waits for service inputs. Battery/network/SIM events and a 10 second poll refresh its worker snapshot. A5second read timeout, lifecycle generation checks and a 20 second freshness gate prevent stale or detached reads from continuing ownership. Native dark-area callbacks supply the tint; there is no fixed-white assumption. The View publishes one read-only accessibility description from its snapshot; current strings are English.

Legacy status-slot ownership uses only the container's existing ignored-slot methods and removes only entries it acquired. The active modern Wi-Fi/mobile path additionally uses `NxTunerPlan` and durable secure-setting journals. Only `wifi`, `mobile` and `stacked_mobile` may enter this journal. Original native defaults and pre-existing exclusions are preserved, including raw-null semantics; unrelated slots are not claimed. The wrapper writes original/transitional ownership before changing the native setting and clears journals only after committing release. It restores ownership when hidden, disabled, detached or failed.

The native Compose battery is handled by the exact Root-only bridge because this device's active battery has no legacy id/battery node. The bridge observes actual Compose snapshot state on every composition and restores the original Modifier unless the View remains attached, visible, enabled, fresh and battery-safe. Battery ownership requires a healthy/present battery above 15%, no saver/defender/invalid or incompatible-charger condition, and known native USB policy. These are preservation conditions, not a claim that every warning has been physically tested.

Cellular ownership is conservative: the component does not replace unsupported multi-subscription, roaming, airplane or unknown-service cases. Four dots show one eligible selected subscription's strength; they are not SIM-count indicators. Unknown Wi-Fi RSSI is distinct from a weakest measured link, and an unvalidated connection is not labelled as Internet access. The model does not encode every satellite, roaming, carrier-change or battery attribution state; native presentation remains necessary outside the supported ownership conditions.

Notification icons, clock, VPN, airplane, alarms, Bluetooth and privacy indicators remain in their normal owners. No entire status-icon container is hidden. Native QS/keyguard implementations are not replaced by the Root-only battery bridge. Current QS preservation is observed; physical keyguard verification is still pending.

## Observed field trial

The recorded boot ID is `8f864655-7dc4-4767-a144-b9af8ee0adbd`. SystemUI PID 1846 stayed unchanged through activation and the subsequent interaction checks. [Home enabled](../../outputs/nx-combined-status/phone-home.png) and [Home final](../../outputs/nx-combined-status/phone-home.png) show only the combined cluster. Actual logs report battery 100, charging true, validated Wi-Fi level 4, no SIM and Compose ownership 4.

[Settings light](../../outputs/nx-combined-status/phone-settings.png) and [Settings dark](../../outputs/nx-combined-status/phone-settings-dark.png) show the combined icon receiving dark/light native tint without duplicates. [Quick Settings](../../outputs/nx-combined-status/phone-quick-settings.png) retains native Wi-Fi and 100% charging battery; shade logs show ownership 4 → 0 → 4. Gesture navigation remained selected, and light mode/font scale 1.0 were restored.

[Hot-disabled Home](../../outputs/nx-combined-status/phone-native-fallback.png) shows the original Wi-Fi and green charging battery restored. A fresh [timing receipt](../../work/nx-systemui-integration/field-v02/hot-disable-timing.json) measured 3.76seconds until raw blacklist and both journals were null, with the same PID. This is asynchronous: the worker may take one 10 second poll. The earlier immediate/one-frame assumption is not supported.

[Final state](../../work/nx-systemui-integration/field-v02/final-state.json) records the feature re-enabled, original journal `@NX:null`, owned journal `wifi,mobile,stacked_mobile`, original exclusions `rotate,headset` preserved, both NX RROs enabled, and NX Home foreground. [Activation monitor](../../work/nx-systemui-integration/field-v02/activation-monitor.json) and [interaction log](../../work/nx-systemui-integration/field-v02/interaction-logcat.txt) retain the process/state evidence.

This physical trial covers the specific healthy charging/full-Wi-Fi/no-SIM state. It does not establish lock-screen, landscape, live SIM switching, multi-SIM, roaming/satellite, offline/captive Wi-Fi, low-battery/saver/defender/incompatible-charger behavior, TalkBack or long-duration stability. Guards and host tests for those paths do not replace physical verification.

## Recovery boundary

`outputs/restore-native-status-icons.py --target CURRENT_ADB_TARGET` hot-disables the component and verifies durable tuner release before optional update removal. `outputs/restore-stock-status-bar.py --target CURRENT_ADB_TARGET` performs that same hot-disable first, then disables the two NX resource overlays. Both require the exact phone serial, CP3A build and user 0; neither guesses an old wireless port. They never manually delete ownership journals or rewrite icon_blacklist. If the component cannot release its state in the bounded window, they stop before further rollback.

The helpers themselves were changed offline for this documentation update and have not been run by this agent. The observed phone fallback above came from the root agent's separate controlled field trial. Root owns final device state and verification receipts.

## Cutout refresh after an explicit guest boot

After the staged guest boot, the physical display cutout was correct but the logical WindowManager cutout was empty. The root agent used the supported reversible disable→enable cycle of the NX framework cutout overlay; current WindowManager then reported safeTop 58 and bounds `[160,20][380,58]` again, with SystemUI PID 1846 unchanged. Cache or boot-order behavior is an inference, not a proven cause. See [window receipt](../../work/nx-systemui-integration/field-v02/window-after-cutout-refresh.txt) and [display receipt](../../work/nx-systemui-integration/field-v02/display-after-cutout-refresh.txt).

The published final Home/Settings screenshots were captured after that refresh. Do not assume this overlay automatically persists correctly across a later explicit DSU boot; verify actual logical insets and refresh if required. The ordinary one-shot DSU reboot fallback to China OS is unchanged. [Published phone verification](../../outputs/nx-combined-status/phone-verification.json) is the final receipt.

## Later portrait alignment update

The resource-only status-bar overlay v0.1.1 moves shared portrait contents down 4dp and the end group right 6dp, preserving start padding, corner protection and the 60dp bar. Actual bounds changed from `[444,0][492,90]` to `[453,12][501,90]`; the centered glyph moved +9,+6px. A normal explicit guest reboot was required to apply this update to the retained SystemUI instance. The v0.2.0 SystemUI APK hash is unchanged. Current proof and screenshots are in [alignment verification](../../outputs/nx-status-alignment/verification.json). Earlier field-trial receipts remain historical records.

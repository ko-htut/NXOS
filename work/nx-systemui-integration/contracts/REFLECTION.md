# Exact CP3A adapter contract

Evidence: `SystemUI-android17.apk` SHA256 `8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789`. This is a DEX-derived ABI report, not proof that an adapter has resolved or received callbacks at runtime. Full signatures, access flags and code offsets are in `exact-cp3a-contracts.json`; selected initialization instructions are in `exact-callback-initialization-dexdump.txt`.

## Discovery boundary

`Dependency` defines static `setInstance(Dependency)` and instance `getDependencyInner(Object)` / `createDependency(Object)`, but **does not define static `get(Class)`**. `sDependency`, `mProviders`, `mDependencies` and `mDarkIconDispatcher` are present. The battery and network controller interfaces are absent; their Impl classes remain. Registration of either Impl class as a dependency key is unproved. Missing keys throw. Do not assume an upstream source interface or add a failing lookup to startup. Any adapter failure must leave native icons visible.

## Exact registration and callbacks

| Class | Exact methods / fields relevant to the adapter |
| --- | --- |
| `BatteryControllerImpl` | `addCallback(Object):void`, `removeCallback(Object):void` |
| `BatteryController$BatteryStateChangeCallback` | `onBatteryLevelChanged(int,boolean,boolean)`; boolean callbacks for unknown, defender, incompatible charging, power save, wireless charging; `dump(PrintWriter,String[])` |
| `NetworkControllerImpl` | `addCallback(Object):void`, `removeCallback(Object):void` |
| `SignalCallback` | `setWifiIndicators(WifiIndicators)`, `setMobileDataIndicators(MobileDataIndicators)`, `setSubs(List)`, `setNoSims(boolean,boolean)`, `setIsAirplaneMode(IconState)`, `setConnectivityStatus(boolean,boolean,boolean)`, `setMobileDataEnabled(boolean)`, `setEthernetIndicators(IconState)` |
| `DarkIconDispatcher` | `addDarkReceiver(DarkReceiver)`, `removeDarkReceiver(DarkReceiver)`, `applyDark(DarkReceiver)`, `setIconsDarkArea(ArrayList)` |
| `DarkIconDispatcher$DarkReceiver` | abstract `onDarkChanged(ArrayList,float,int)`; default `onDarkChangedWithContrast(ArrayList,int,int)` |

Battery registration immediately emits its snapshot only when `mHasReceivedBattery` is true. Otherwise there is no initial callback. A delivered snapshot includes level/plugged/charging, power save, unknown, wireless, defender and incompatible charging.

Network registration immediately emits subscriptions, airplane, no-SIM, connectivity, current Wi-Fi, Ethernet, then mobile notifications. These separate callbacks do not form an atomic snapshot. Initialize all adapter state before registration; marshal UI updates to the UI thread and remove the same proxy on detach. A proxy must return correct values for Object `equals`, `hashCode` and `toString`, and tolerate default/void callbacks without throwing.

Dark receiver registration invokes both callbacks with current tint information. The optimized APK contains no static `getTint` or `isInArea` helpers: do not reflect them. Use the exact receiver callbacks and preserve area-dependent tint semantics; a single global color can be wrong behind light status regions.

## Exact indicator fields and meaning

* `IconState`: public final `contentDescription:String`, `icon:int`, `visible:boolean`.
* `WifiIndicators`: public mutable `activityIn:boolean`, `activityOut:boolean`, `enabled:boolean`, `description:String`, `statusLabel:String`, `qsIcon:IconState`, `statusIcon:IconState`. There is **no numeric Wi-Fi level or validation field**. An icon resource ID is not a reliable RSSI measurement, and `visible` is presentation policy rather than a general connectivity state.
* `MobileDataIndicators`: public final activityIn/activityOut/roaming/showTriangle booleans; qsIcon/statusIcon IconState; qsType/statusType/subId ints; qsDescription/typeContentDescription/typeContentDescriptionHtml CharSequences. `statusIcon.icon` is not established here as a raw 0..4 level; do not treat it as one without decoding the exact producer.

Four dots must describe one explicitly selected subscription, not four SIMs or the strongest subscription. Unknown, disconnected, no-SIM and zero bars need distinct states. The standalone state does not encode every airplane, emergency, roaming, satellite, saver or attribution condition; retain native indicators for unsupported conditions. Never hide the native cluster before real data sources and truthful semantics are established. Notification icons, privacy indicators and unrelated status slots remain outside the replacement scope.

## Install and reboot boundary

See `manifest-update-policy.md` for the exact manifest and primary persistent-package guard, staged admission, asynchronous session/abandon, and rollback request restrictions. Ordinary replacement is blocked despite a matching signer. A staging commit is a real state change, not a read-only dry-run; READY is not APPLIED, and requested rollback is not established availability.

See `dsu-one-shot-contract.json` for prior evidence and primary native command semantics. `--single-boot` (short `-s`) means one-shot; bare `enable` defaults to persistent enable. A running-guest re-enable operation has not been proved by the retained device logs. The proposed explicit command is not an execution receipt. A staged SystemUI update must return to the same DSU guest on activation; a China fallback boot is a different environment.

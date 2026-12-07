# NX Island (prototype)

**NX Island** is a black pill that grows out of the NX1's camera notch. It shows four things:
- charging
- low battery
- calls
- the song that is playing

The design comes from the China ROM's 「灵动岛」 (`com.wtwd.dynamicIsland`, see `../nx-notch-china/FINDINGS.md`). The code is NX's own.

**Status (2026-11-28):**
- The release build is clean.
- It is signed to `outputs/NX-Quickstep-0.14.0-island.apk` (sha256 `b5c4f154…`, geometry round).
- **It is installed on the NX1 as a data update over the 0.13.8 copy in `/system`, and all demo states work (see "Phone results").**
- It is not yet in the system image, and nothing is committed.

## Where

| File | What |
|---|---|
| `nx_quickstep/app/src/main/kotlin/dev/nx1/quickstep/NxIsland.kt` | The whole feature: the window, the events, the scenes and the drawing view |
| `nx_quickstep/.../NxQuickstepService.kt` | `NxIsland.attach/detach` next to `NavBar.attach/detach` |
| `nx_quickstep/app/src/main/res/drawable/nx_island_{bolt,battery_low,call,music}.xml` | Icons, tinted at runtime. The call and music icons follow the Material Icons shapes (Apache 2.0). |
| `nx_quickstep/app/src/main/res/values{,-my}/strings.xml` | `island_*` strings in English and Burmese |
| `nx_quickstep/app/src/main/AndroidManifest.xml` | `MEDIA_CONTENT_CONTROL`, `READ_PRIVILEGED_PHONE_STATE`, `EXPAND_STATUS_BAR` |
| `nx_quickstep/app/build.gradle.kts` | 0.13.8 (46) → 0.14.0 (47) |

## How it works

**The window**
- The window type is `TYPE_STATUS_BAR_ADDITIONAL` (2041). It needs `STATUS_BAR_SERVICE`, which NX Quickstep already holds.
- It sits above the status bar and apps, but below the notification shade and the keyguard.
- It is full width and about 170 px tall at the top of the screen, and it uses `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`.
- Only the pill takes touches. This uses the hidden `OnComputeInternalInsetsListener` touch region, the same trick as `NavBar`. The rest of the status bar and the shade's pull-down edge are untouched.

**Geometry**
- Shapes are built around the **physical camera hole**, not the reported cutout. The NX1 reports (160,20)–(380,58), but that is only the top of the hole.
- The real hole is a 220 × 68 px stadium at **(160,21)–(380,89)**. China's own island is exactly this, and the official render agrees within ±5 px. See `GEOMETRY.md` for the evidence and the phone's size.
- `NxIsland.hole()` uses it when it sees the NX1 report. `settings put secure nx_island_hole l,t,r,b` overrides it.
- **Nothing is drawn inside the hole, because there are no pixels there.**
- The NX1 values:

| State | Shape (NX1, px) | When |
|---|---|---|
| Idle | Nothing drawn; the hole (160,21)–(380,89) is the island | — |
| Compact | The hole plus a 2 dp margin and a 28 dp (47 px) wing each side: (110,18)–(430,92), a stadium that only widens sideways out of the hole's row. Icon or art in the left wing. The right wing holds the battery level or timer (12.5 sp, with a trailing % at 70 % size; shrinks to fit), bars, or a ringing pulse. Both sit on the hole's middle (y 55), the status bar clock's line. It stays clear of the clock (ends ≈ x 80) and the right-hand icons (start ≈ x 435). | Plugged in (3 s: green bolt and level), ringing (the handset shakes), call timer, the song playing |
| Card | Screen width − 16 dp: (13,18)–(527,≈173), corners 28 dp. A 34 dp tile left of the camera and an 18 sp value or bars right of it, both on y 55. Title 14 sp and subtitle 12 sp start under the hole (y ≈ 97). | 3 s for battery low or a new song |

**Motion**
- Width and height follow damped springs (stiffness 380): about 0.3 s, with a soft ~3 % overshoot when growing and none when shrinking.
- Springs are stepped on Choreographer frames.
- A new state in the middle of a morph keeps the current speed, so interruptions never jump.
- The top corners widen with the shape, and no frame is drawn smaller than the notch, so the hole never shows.
- Content is laid out on the final shape, so it never slides. It appears once the shape is half-way there, with a 0.2 s fade and a 0.9 → 1 scale. Old content fades in 0.12 s.
- Animator duration scale is honoured: with animations off, states snap.

**Priority**
- ringing > 3 s card > call timer > music > idle.
- In landscape, or when the off switch is set, it shows nothing.

**Touch**
- Tap opens the target:
  - ringing or call: `TelecomManager.showInCallScreen`
  - music: the session activity, or the app
  - battery low: Battery Saver settings
- Long-press hides the card, or hides the music pill until the next song.
- Dragging down opens the notification shade.

**Events (no runtime permission prompts)**

| Event | Source | Permission |
|---|---|---|
| Plugged in, battery low | `ACTION_POWER_CONNECTED`, `ACTION_BATTERY_LOW`, `BatteryManager` (capacity, `computeChargeTimeRemaining`) | none |
| Ringing, call timer | `AudioManager.OnModeChangedListener`: `MODE_RINGTONE`, `MODE_IN_CALL`, `MODE_IN_COMMUNICATION` | none |
| Song | `MediaSessionManager.getActiveSessions(null)` plus a callback per controller. It skips video and browser apps, and waits 1 s before hiding on pause. | `MEDIA_CONTENT_CONTROL` (platform signature). Without it the music pill is off and the log says so. |
| Open the in-call screen | `TelecomManager.showInCallScreen` | `READ_PRIVILEGED_PHONE_STATE` (platform signature) |
| Drag down → shade | `StatusBarManager.expandNotificationsPanel` (hidden) | `EXPAND_STATUS_BAR` |

**Robustness**
- NX Quickstep also draws the NX navigation bar.
- Every callback goes through `safe {}`, and drawing is wrapped too, so an Island bug only logs `NXIsland` and cannot take the navigation bar down.

**Differences from the China ROM**
- There is no AccessibilityService and no `enabled_accessibility_services` default.
- Telecom does not write the caller number into `Settings.Secure`.
- The pill grows out of the notch itself, not from a 1 dp dot.
- The lasting states stay inside the status bar's free middle instead of covering the clock and icons.

## Build, install, roll back

**Build and sign.** `sign.sh` writes `outputs/NX-Quickstep.apk`, which is the super build's input. Sign the prototype to its own file instead:

```bash
cd nx_quickstep && ./gradlew --offline assembleRelease
```

```bash
BT=~/Library/Android/sdk/build-tools/36.1.0; K=../work/nx-systemui/aosp-development-signing; "$BT/zipalign" -f -P 16 4 app/build/outputs/apk/release/app-release-unsigned.apk /tmp/q.apk && "$BT/apksigner" sign --key $K/platform.pk8 --cert $K/platform.x509.pem --out ../outputs/NX-Quickstep-0.14.0-island.apk /tmp/q.apk
```

**Install** (owner's go-ahead needed). This updates the running NX Quickstep. SystemUI rebinds it, and the navigation bar comes back.

```bash
adb install -r outputs/NX-Quickstep-0.14.0-island.apk
```

**Roll back** to the 0.13.8 copy in `/system`:

```bash
adb shell pm uninstall-system-updates dev.nx1.quickstep
```

**Off switch**, without a reinstall:

```bash
adb shell settings put secure nx_island_enabled 0
```

**Demo.** The receiver only accepts senders that hold DUMP (shell, system). Each `kind` shows one state, and `idle` clears it.

```bash
adb shell am broadcast -a dev.nx1.quickstep.ISLAND_DEMO --es kind charging
```

The other kinds are `low`, `ringing`, `call`, `music` and `idle`.

**Logs:**

```bash
adb logcat -s NXIsland
```

## Phone results (NX1, NX OS 1.2, 2026-11-28, Wi-Fi adb)

Screenshots are in `phone/`: `0-idle`, `1-charging`, `1-low`, `1-music`, `2-ringing` and `2-call`.

**Window**
- After `adb install -r`, SystemUI rebound NX Quickstep. The logs show `NX navigation bar added` and `NX Island added, notch=RectF(160.0, 20.0, 380.0, 58.0) height=169`.
- `dumpsys window` shows `ty=STATUS_BAR_ADDITIONAL`, `TRUSTED_OVERLAY` and frame `[0,0][540,169]`, above the StatusBar window.
- While idle, input reports `touchableRegion=<empty>`.

**Demo states**
- All render correctly.
- The card covers the status bar for 3 s.
- The compact pill is exactly the cutout's width.

**Charging round (2026-11-28 20:14)**
- The owner asked for charging to stay small: the island only widens sideways out of its row, with the bolt in the left wing and the level in the right. No card.
- The wing went from 26 to 28 dp, so "85%" and "0:42" fit at 12.5 sp. The % sign is drawn at 70 %, so "100%" keeps a readable number.
- `gfxinfo`: 456 frames, 0 janky, 99th percentile 18 ms.

**Geometry round (2026-11-28 20:00)**
- Moved from the reported cutout to the physical hole (`GEOMETRY.md`). In the earlier rounds, the compact text and the card's title fell inside the hole, which is invisible on the real phone.
- Calibration overlay added: `--es kind calibrate`, which shows for 2 min. It draws a red ring 2.5 dp outside the assumed hole, the reported cutout as a cyan dashed box, px rulers, and a `+` where the lens should be. Screenshot: `phone/9-calibrate.png`.
- **Confirmed by eye on the phone (20:05):** the owner reports that the black hole sits evenly inside the red ring, so (160,21)–(380,89) holds and no `nx_island_hole` override is needed.
- `gfxinfo`, warm, 24 demo transitions including interrupted ones: 729 frames, 0 janky, 99th percentile 17 ms, 0 missed vsync. Right after an install, the first frames are slower (7 of 780 janky).

**Polish round (2026-11-28 19:40)**
- The card layout changed to tile, two lines, then value.
- The compact pill went from 17 px wider than the cutout on each side (it nearly touched the status icons) to exactly the cutout's width.
- The timed 420 ms overshoot morph was replaced by springs.
- `gfxinfo` over all demo states plus three rounds of interrupted morphs (card → call pill → idle → card, 0.15 s apart): 745 frames, 1 janky (0.13 %), 0 missed vsync, 99th percentile 18 ms, GPU 99th 15 ms.

**Touch**
- A tap on the pill takes the touch: the demo pill was dismissed and the touch region went back to empty.
- A swipe down beside the pill reaches SystemUI and opens the shade, with the island drawn under it.
- A drag down on the pill also opens the shade.
- No crash: the process pid stayed the same, and there were no `AndroidRuntime` errors.

**Fix found on the phone**
- NX Quickstep's per-app locale is `[my]`, but the island's window context follows the system locale (`en-US`).
- `DateUtils.formatElapsedTime` used the process locale, so the call timer read "၀၀:၄၂" next to English text.
- Numbers now use the window context's locale, the same one the strings use. The timer reads "0:42".

**Permissions on the data update**
- `MEDIA_CONTENT_CONTROL` and `READ_PRIVILEGED_PHONE_STATE` are requested but not granted. This matches the manifest comment: a data update cannot gain them.
- The media session listener registered anyway: there was no "music pill off" log. MediaSessionService also accepts `STATUS_BAR_SERVICE`, so the music pill should work now.
- Tap-to-in-call needs the system image copy.

## Not done / to check

- **Real events.** Only the demo states have been seen. Still to check:
  - a real plug-in (the cable was connected during the test, but the log had just been cleared)
  - battery low
  - a real incoming call and call
  - a real song
- **Burmese strings.** Not seen on the phone, because the system locale is `en-US` and the island follows it.

**Known gaps**
- No caller name. It would need the phone state or contacts, or the NX Phone app (`dev.nx1.phone`) telling the island.
- `MODE_IN_COMMUNICATION` is also set by some VoIP or voice-chat apps, so the call timer can show outside real calls.
- The island stays over fullscreen apps and is hidden under the keyguard.
- There is no Settings toggle yet (only the secure setting), no TalkBack labels, and no per-event switches.

# NX OS animation audit (2026-11-24)

The NX1 has a 60 Hz panel (540×1168) and stock animation scales (window/transition/animator = 1.0).
Each animation is recorded with `screenrecord`, cut into frames, and checked for:
- smoothness: frame gaps over 33 ms (dropped frames) in the recording timestamps;
- motion: whether the path, timing curve and end state look right and match the NX feel
  (soft, springy, never abrupt);
- consistency: the same kind of motion behaves the same everywhere.

## Inventory

| # | Animation | Owner | How it is driven |
|---|---|---|---|
| A1 | Boot animation | `nx-cute-startup/bootanimation.zip` | bootanim frames |
| A2 | App open / close from NX Home | WM Shell default transitions (NX Home gives no remote animation) | system |
| A3 | Back gesture (in app, to Home) | WM Shell predictive back | system |
| A4 | Shade / quick settings pull-down | SystemUI | system |
| A5 | Lock / unlock | SystemUI keyguard | system |
| A6 | Keyboard show / hide | IME insets | system |
| A7 | Heads-up notification | SystemUI | system |
| B1 | Swipe up to Home: app shrinks and flies into its NX Home icon | NX Quickstep `SwipeGesture` | ValueAnimator + SurfaceControl |
| B2 | Swipe up and hold: NX Recents | NX Quickstep `RecentsActivity`, `SwipeGesture` | ValueAnimator |
| B3 | Recents card dismiss / clear all / open app | NX Quickstep `RecentsActivity` | ViewPropertyAnimator |
| B4 | Quick switch (swipe along the bar) | NX Quickstep `QuickSwitch` | recents transition |
| B5 | NX Home: page swipe, app drawer, folder, long-press menu | NX Home (Flutter) | Flutter animations |
| B6 | NX volume panel open / close, slider fill | NX Quickstep `NxVolumePanelService` | ViewPropertyAnimator |
| B7 | NX Gallery viewer paging and zoom | NX Gallery `ViewerActivity` | ValueAnimator / Matrix |
| B8 | NX Setup page changes | NX Setup | — |
| B9 | NX charging clock drift | NX Quickstep `NxClockDream` | ViewPropertyAnimator |

## Findings

### Round 1 (2026-11-24, adb-driven: tap, `input swipe`)

| # | What the frames show | Verdict |
|---|---|---|
| A2 | Tapping a NX Home icon starts a full-screen **crossfade**, then a **blank white window for ~0.3 s** (a 262 ms gap with no frames while Dialer starts), then the content fades in. There is no motion from the tapped icon. | **Fix (P1).** Launch from the icon (scale-up from its bounds) and show an icon splash instead of blank white |
| B1 | The app card shrinks and flies to the bottom-left, but behind it only the **wallpaper** shows: NX Home's clock, widgets and dock are not drawn during the flight, so the card lands on nothing. After landing, the wallpaper stays alone for several frames. In this adb run the app then **came back** (the gesture was cancelled) | **Investigate with a real finger**: adb swipes are known to differ. The empty home behind the card is real and needs fixing |
| B2 | `input swipe` cannot hold at the end, so Recents never opened | Needs a real gesture |
| A3 | Back gesture: default system motion | Re-check with a real gesture |
| A4 | Shade pull-down is smooth (only 2 small drops of 119/140 ms at the start and end). On the first frames the QS tiles **flash the previous theme's colours** (butter/brown) before turning NX green | **Fix (P2):** stale theme colours in SystemUI after a theme change |


### Round 2 (real finger)

| # | What the frames show | Verdict |
|---|---|---|
| B1 | After the card flies into the icon, NX Home's content does not appear: only the wallpaper shows until the next touch. The user tapped the invisible dock and Phone opened. The cause: NX Home renders into a transparent TextureView whose surface is recreated after the recents transition, and Flutter only draws when the tree is marked dirty | **Fixed** in NX Home 0.17.1. `scheduleForcedFrame()` runs on `visible` (onStart, window focus), `resumed` and `homePressed`. The user confirmed Home shows at once |
| B1 | During the swipe, NX Home is not visible behind the card (wallpaper only). NX Recents is the transient recents activity, so Home stays occluded by the app task | Open (P1): draw a Home snapshot behind the card |
| A2 | App launch: crossfade plus blank white starting window | Open (P1) |

### Round 3: app launch (A2)

- **Tried and kept out:**
  - `ActivityOptions.makeScaleUpAnimation` from the icon bounds: Android 17 Shell ignores it for plain launches
    and still crossfades.
  - An NX-drawn card that grows out of the icon (Flutter overlay, then launch with no window animation):
    - The first overlay frame stalls (~0.8 s), so the card jumps to ~90%.
    - NX Home's surface drops while the splash fades in, so the wallpaper flashes.
    - The result was worse than stock, so it was removed.
- **Kept (NX Home 0.17.3):** `setSplashScreenStyle(SPLASH_SCREEN_STYLE_ICON)`. The app's icon splash replaces the
  blank white window, and the system crossfade/scale stays. Recording `a2-open-v4` is clean.
- **Still open (P2):** a real icon-to-window launch motion needs a Shell remote transition
  (`ActivityOptions.makeRemoteTransition`, an IRemoteTransition runner in NX Quickstep, which holds
  CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS).

### Round 4: the swipe-home backdrop (B1)

- **Cause:** during the swipe, NX Recents (the transient recents activity) sits between the app card and the wallpaper.
  WM keeps NX Home hidden, because the app task still occludes it, and keeps **no task snapshot for the Home task**
  (`getTaskSnapshot(home)` returns null).
- **Fix:**
  - NX Home 0.17.4 copies its own window with PixelCopy on pause into `cache/home_snapshot.webp`. Its icon-bounds
    provider serves the file to NX Quickstep only, at `content://dev.nx1.home.iconbounds/home`.
  - NX Quickstep 0.12.1 decodes it off the main thread when a swipe starts (`HomeBackdrop`) and shows it behind
    the card in NX Recents.
- **Result:** recording `b1-home-v4` shows the card shrinking over the real-looking Home (clock, widgets, dock) and
  flying into its dock icon. The real Home then takes over without a jump.

### Rounds 5–6: Recents (real finger)

| # | What the frames show | Verdict |
|---|---|---|
| B2 | Swipe up and hold from an app gave only a haptic; the card hovered ~8 s and Recents appeared only after lifting | **Changed** in Quickstep 0.12.2: Recents is revealed behind the card as soon as the hold is detected. The user has not re-checked it yet (in round 6 all three swipes were flings → Home) |
| B1 | Three fling-home swipes (Camera, Messages, Phone): the card flies into the right dock icon over the Home backdrop | OK |
| B2 | Recents opened from Home: horizontal card scroll is smooth | OK; cards do not snap to centre (P3 polish) |
| B3 | Tapping a Recents card: the card grows to full screen behind a grey dim layer (stock `startActivityFromRecents` motion) | Acceptable; an NX card-to-app motion needs the same remote transition as A2 (P2) |
| B3/B4/A3 | Card dismiss, quick switch, back | Not captured yet |

### Round 7 (real finger): drawer, folder, pages, quick switch, home flash

| # | Found | Fix |
|---|---|---|
| B5 | The app drawer opened and closed **instantly** (no motion) | NX Home 0.17.5: the drawer rises 48 dp and fades in over Home (240 ms, emphasized curve). Home scales to 96%, fades, and stays mounted so pages keep their state. **Close** animates smoothly. **Open** shows only ~2 frames because building the drawer stalls its first frame (polish later: pre-build the drawer) |
| B5 | Folder sheet slides up and down with a dim; page swipe is smooth | OK |
| B4 | Quick switch **cut instantly**: `startActivityFromRecents` drops the custom slide animations | Quickstep 0.12.3 uses `moveTaskToFront` with the custom slide (falling back to startActivityFromRecents). Recording `b4-switch` shows the old app sliding out and the new one sliding in |
| B1 | Just before Home, the **app flashed back** for a frame or two: NX Recents was finished before Home started, so the app under it resumed | Quickstep 0.12.3 starts Home first and finishes NX Recents 400 ms later |

### Round 8 (real finger): volume panel, NX Gallery, back, lock

| # | Found | Fix |
|---|---|---|
| B6 | Volume sliders drag smoothly, but after a swipe home the panel **stayed over Home** until its timeout | Quickstep 0.12.4: the panel closes on `ACTION_CLOSE_SYSTEM_DIALOGS` (Home, Recents, shade) |
| B7 | Opening a photo from the grid was a plain cut; paging photo ↔ video is smooth; the video shows the stock "Viewing full screen" hint | NX Gallery 1.1: the viewer zooms in from the grid (92% → 100% with a fade, 220 ms) and zooms back out on close (180 ms) |
| B7 | Relaunching Gallery first shows its last task snapshot, then the grid | Normal system behaviour |
| A3/A5 | Back gesture and lock/unlock were not clearly captured | Re-recorded in round 8b |

Round 8b (`r8b`) checks the fixes:
- **B6:** swiping home now closes the volume panel within about 0.2 s. OK.
- **B7:** the viewer zooms in from the grid and back out. OK.
- **A3:** the back gesture from the viewer shows the predictive-back card shrinking to the grid. OK.
- **A5:** lock fades Home to black. On wake the lock clock fades in, and swiping up shows the NX lock page and then Home. Smooth. OK.
- The large frame gaps (up to 3 s) are still screens, because screenrecord writes no frames while nothing changes.

### Round 9: drawer pre-build and QS colours

| # | Found | Result |
|---|---|---|
| B5 | Drawer open showed ~2 frames: the grid was built on the first frame and rebuilt every animation frame | NX Home 0.17.6 keeps the drawer mounted offstage (pre-built) and builds both views once per state change. Recording `drawer2`: the open now runs about 8 frames with no frame gaps (opening is still front-loaded by the emphasized curve). Close is smooth |
| A4 | Stale QS colours, checked with adb pulls (`qs1`–`qs3`) | Only on the **first** shade pull after a theme change: the tiles show the old theme for ~150 ms (with a 154 ms stall) and then cross to the new colours. Later pulls are clean. A fix needs a SystemUI dex patch of the QS tile colours |

### Round 9b: QS colour patch (SystemUI 0.3.1)

- **Cause:** the QS tiles animate their colours with `animateColorAsState`. After a theme change the hidden tiles keep
  the old palette and spring to the new one only when the shade opens.
- **Fix:** the 5 tile colour calls (TileKt 1, CommonTileKt 4) are retargeted to `dev.nx1.status.NxQsColorBridge`.
  - The bridge snaps colours for 1.5 s after the system palette changes.
  - At all other times it keeps the original spring.
  - Tool: `NxQsColorRetarget`. Audit: `dex-tooling/apply-qscolor-v031`. Exactly 5 calls changed. One unrelated
    `const-string` widened to `/jumbo` because of string-index growth.
- **Result (`qs7`, `qs8`):** tiles show the new colours from the first full shade frame, in both directions.
  One earliest frame still shows the whole old shade, which the system draws.
- **Found while testing:** NX Home crashed on theme change. The snapshot callback ran after `onDestroy` had shut the
  worker down. Fixed in NX Home 0.17.7.
- **Not yet checked by finger:** the tile-tap animation (adb taps do not toggle tiles).

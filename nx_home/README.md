# NX Home

A compact offline launcher for the BLUEFOX NX1, built with Flutter through FVM.

## Current design

- The launcher displays Android's home wallpaper behind the workspace.
  Workspace labels and system bar icons follow the wallpaper's contrast hint.
- Light app drawer with custom cute NX vector icons.
- Pastel, rounded symbols with small character faces; Home, dock and drawer use
  the same icon family. The installed AOSP apps have category-specific designs.
  Other apps receive a sprout character with a stable package-derived colour.
- The third page starts with the NX clock/date card with a sprout companion,
  lavender Wi-Fi, and peach battery cards. Tap the clock to open the installed Clock app, or Wi-Fi
  to open network settings. Battery fill and percentage reflect Android's value;
  unavailable readings stay distinct from an empty battery.
- Large text gets a wider clock area and vertically arranged status cards;
  the decoration gives way before readable content. The dock stays fixed while
  Home content scrolls.
- Swipe sideways between three workspace pages. Shortcuts sit above the dock
  and can use three or four columns.
- Swipe up from the dock (or past the end of a Home page) to open the searchable
  app drawer. The drawer follows the finger and settles with the release velocity;
  pull its handle or the top of the list down to close it the same way. Three
  configurable dock slots and the All apps button stay in place as the pages change.
- Hold and drag a Home shortcut or the handle on an Android widget to move it.
  Hold the NX clock, Wi-Fi, or battery card itself to drag that card.
  Pause at either side to turn to another page, then release on that page.
  Drop an app on the centre of another shortcut to create a folder. Drop more
  apps onto the folder to add them. Drop near a shortcut's edge to reorder.
- Tap a folder to open its apps. Hold a folder to rename it or ungroup it.
- Hold an app in the drawer to add it to Home or pin it to the dock.
- Hold an empty part of any page and choose Widgets to add an Android widget
  to that page.
- Local layout persistence, live battery/Wi-Fi status, and a default-home settings shortcut.
- Screen/nav/cutout insets and Android text scaling are preserved.
- Customize home can apply the bundled Cute NX sprout wallpaper to the lock screen.
  This uses Android's normal SET_WALLPAPER permission and FLAG_LOCK; Home wallpaper stays unchanged.
- After system unlock, a focused NX Home gently reveals over 340ms. Each event is consumed
  once and reduced-motion preferences are respected. This is a launcher arrival effect,
  separate from Android's native Keyguard/authentication transition.

The NX1 runtime reports 540×1168 pixels at 240 dpi, approximately 360×779 dp.
Stock Launcher3 remains installed and enabled for Recents and as an alternate Home.

## Development

The project uses FVM's stable SDK; the implementation was built with Flutter 3.41.5.

```sh
fvm flutter pub get
fvm flutter analyze
fvm flutter test
fvm flutter build apk --release --target-platform android-arm64
```

The Android package is `dev.nx1.home`. The release APK uses the local development
signing key for device testing; production distribution needs its own signing setup.

## Android behaviour

Select NX Home under Settings → Apps → Default apps → Home app. The launcher's
Customize home → Default home app shortcut also opens this picker. Select Launcher3
to switch back.

Gesture navigation is an Android system setting, configured separately for the
current DSU trial. NX Home itself does not request overlay-management permissions.
Keep Launcher3 enabled so Android's stock Quickstep/Recents integration can run.

App discovery uses a scoped MAIN/LAUNCHER query. The release app has network-state
access but no Internet, contacts, media, or broad package-list permission. Layout
preferences stay in the app's private storage.

Icons are drawn locally in Flutter; Android sends app identity and labels without
rasterising every installed app icon. (Since 0.19.4 Flutter caches each drawn icon as
a bitmap at its on-screen size; see Drawer motion and rendering.) Package identity controls the icon style,
so renaming or translating an app label does not change its design. The adaptive
Android launcher icon uses the matching NX sprout character.

The current phone installation is inside the temporary Android 17 DSU guest.
An ordinary full reboot is configured to return to the original China OS; this
launcher installation does not replace the ROM.

## Validation

Twenty-nine tests cover horizontal paging, cross-page drag and cancellation,
folder creation and persistence, app and widget placement, drawer gestures,
exact activity launching, search with a keyboard, empty home
persistence, favourite changes across remounts, Home-event reset, and a full
16-favourite layout at 1.5× text on a 360×779 screen. A cutout regression checks
that a missing 24dp OS inset uses the 64dp minimum, while a real 90dp inset is
honoured without adding the minimum again. Icon checks cover all 11 installed
app categories, stable fallback designs after label changes, drawing at the
32/40/42/48dp sizes, and integration with Home/dock/drawer, accessible tap/hold
actions, and Unicode search at larger text sizes. Home widget coverage includes
midnight/month changes, low/unknown/empty battery, Wi-Fi states, separate Clock
and Wi-Fi actions, accessible tap targets, single-line time at 1×/1.5× text, a fixed
dock during scrolling, minute-boundary/resume clock refresh, and independent
NX card moves that survive reopening Home.

Version 0.3.0 was previously installed on the NX1. Live checks confirmed the new clock/status
cards, Clock and Wi-Fi settings launching, all 11 custom app icons, existing
favourites surviving a cold process launch, and gesture navigation remaining
enabled. Phone screenshots are saved in `outputs/` at the workspace root.

## Drawer motion and rendering (0.19.4)

Measured on the NX1 (MT6768, Mali-G52 MC2, 540 x 1168 at 60 Hz) with `tool/drawer_bench.sh`
(4 open/close cycles; frame gaps from HWUI framestats, since NX Home draws into a TextureView):

| Build | Flutter raster thread CPU | Missed vsyncs while moving |
|---|---|---|
| 0.19.3 (Skia, TweenAnimationBuilder + Opacity/scale) | 1944 ms | 69 in 8 motions (about 8 of 15 frames per motion) |
| Impeller on | 1715 ms | 40 in 8 |
| + snapshot motion | 605 ms | 16 in 6 |
| + icon bitmaps | 326 ms | 6 in 6 |
| 0.19.4 (Home snapshot kept under the drawer, drawer slides live) | 630 ms | 1–5 in 6 |

What each step fixed:

- **Impeller** (`EnableImpeller` = true in the manifest). The Skia opt-out is deprecated in Flutter 3.41.
- **Drawer motion** (`_drawerMotion`, `_settleDrawer` in `lib/main.dart`). An AnimationController follows the
  finger. On release, a critically damped spring takes over with the release velocity, started one frame in so the
  hand-off has no still frame. The drawer slides up as one retained layer (RepaintBoundary + translate).
  Home fades and settles back as one snapshot image (`SnapshotWidget`, `_HomeMotionPainter`). Opacity is the image
  paint's alpha, so a frame has no offscreen layer.
- **Home snapshot is kept while the drawer covers Home.** After Home was hidden, its blurred label shadows and the
  paper-note clock take about 30 ms to render again on this GPU. Re-rendering Home at the start of a close was
  the last big stall. A key of what Home shows (`_homeKeyOf`) retakes the snapshot, unseen, when Home changes
  behind the drawer, for example on a clock minute or after Add to Home.
- **Icon bitmaps** (`NxIconPainter` with `pixelRatio`). Each icon's vector art is rendered once to a bitmap at its
  on-screen pixel size. Impeller would otherwise tessellate dozens of stroked paths per icon on every frame.
- **Keyboard:** the Scaffold no longer resizes for the keyboard. The app list pads itself instead, so the All apps
  search keyboard neither throws away Home's snapshot nor relays out Home on every keyboard frame.

Tried and dropped:

- SurfaceView render mode: no fewer hitches, and a risk of a blank Home while the surface is recreated after an
  app.
- `DisableMergedPlatformUIThread`: Flutter 3.41 refuses it at start, and NX Home crashes.
- Flipping the status bar icons only at rest: it was not the cause of the remaining hitches.

The remaining odd frame is in the TextureView hand-off (Flutter frames themselves stay under 10 ms while moving).
To see per-frame build and raster times in a release build, register `SchedulerBinding.instance.addTimingsCallback`
and `debugPrint` the `FrameTiming`s temporarily.

## NX1 camera island

The original generic ROM did not report the physical camera island. NX Home
keeps a 64dp minimum top safe area while honouring any larger Android inset.
A separate, installed framework RRO now reports the NX1's stock cutout globally
and supplies a 60dp portrait status bar; the app's existing safe-area fallback
remains in place. See `../system_ui/README.md` for the global theme evidence and
combined-status prototype's current integration boundary.

Version 0.4.1 added the lock theme in the same guest. Actual LOCK wallpaper IDs changed
while the Home wallpaper ID remained 3. Native clock seed color was set separately
through the existing shell route to NX forest green. A real swipe-unlock delivered
the protected USER_PRESENT broadcast and foreground launcher reveal; phone video and
screenshots are retained in `../outputs/nx-cute-startup/`. The new test covers one-shot
reveal behavior across drawer remount and reduced motion. Boot animation artwork is
prepared but is not installed in the protected system image.

## Release signing (key rotation)

Since 0.14.1, release APKs are signed with `tool/sign_release.sh`. It uses APK Signature Scheme v3 key rotation.
The v2 block keeps the original debug signer, so installs and the system-image copy from before the rotation
still accept updates. The v3/v3.1 block carries the lineage debug → `CN=NX Home, O=NX1`
(SHA-256 `1ae0df0c…fb06`) and the release key, which Android 13+ uses.

```
fvm flutter build apk --release --target-platform android-arm64 --no-pub
tool/sign_release.sh build/app/outputs/flutter-apk/app-release.apk ../outputs/NX-Home-<version>-arm64.apk
```

The keys live outside the repo in `~/.nx1-keys/` (`nx-home-release.jks`, `nx-home-release.properties`,
`nx-home-lineage.bin`) together with `~/.android/debug.keystore`. **Back up both.** Losing them means NX Home can
no longer be updated in place.


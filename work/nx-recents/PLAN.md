# NX Recents (step 3b): plan

Goal: NX owns Recents and the home/recents gestures, replacing Launcher3 Quickstep's role.

## How Android picks the recents provider (checked on NX1, 2026-11-24)

- `android:string/config_recentsComponentName` = `com.android.launcher3/com.android.quickstep.RecentsActivity`.
  ActivityTaskManager treats that package as "recents" (it may start recents transitions and launch tasks from recents).
- SystemUI (live copy is the NX data update of `com.android.systemui`, versionCode 37) binds a service in that package
  with action `android.intent.action.QUICKSTEP_SERVICE`. The service is guarded by `STATUS_BAR_SERVICE` and
  implements `com.android.systemui.shared.recents.ILauncherProxy`. SystemUI hands it an `ISystemUiProxy`
  (all oneway; ids 1..58 in AOSP main) plus the WM Shell interfaces (recent tasks, back animation, etc.).
- In gesture navigation, SystemUI does NOT handle the bottom swipe. The provider's service watches input with an
  input monitor (`MONITOR_INPUT`) and drives the recents transition itself. Back is still SystemUI's.
- Launcher3 Quickstep needs about 40 permissions, mostly signature/privileged: MANAGE_ACTIVITY_TASKS,
  START_TASKS_FROM_RECENTS, REMOVE_TASKS, MONITOR_INPUT, STATUS_BAR(_SERVICE), CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS,
  READ_FRAME_BUFFER, INTERNAL_SYSTEM_WINDOW, …

## Design

A new system app, **NX Quickstep** (`dev.nx1.quickstep`), Kotlin with no Flutter, signed with the platform key.
- NX Home stays a Flutter app on the release key, so its update chain is untouched.
- Platform signing grants the signature permissions and exempts the app from hidden-API restrictions, which it needs
  for the recents transition, task snapshots and `RemoteAnimationTarget`.
- Recents cards are drawn with native Views/SurfaceControl. Flutter cannot hold window leashes.
- NX Home is told when to play its "return to home" icon animation through a small bound interface.

## Phases (each one is reversible: disabling one RRO and rebooting brings back Launcher3)

| Phase | Content | Nav mode | Device change |
|---|---|---|---|
| R1 | NX Quickstep service connects to SystemUI. NX Recents screen: task cards with snapshots, swipe up to dismiss, tap to open, Clear all, NX style. The Recents button opens it. | 3-button (safe) | data install + `config_recentsComponentName` RRO, reboot |
| R2 | Gesture nav: input monitor, swipe up → home, swipe and hold → recents. The app window shrinks into the card live (recents transition). | gesture | data install |
| R3 | Quick switch (swipe along the bottom), fling physics, NX Home icon return animation, Launcher3 hidden from the Home chooser | gesture | data install |
| R4 | Bake into the system image (`/system/system_ext/priv-app/NXQuickstep` + privapp permissions), Launcher3 kept only as a fallback | — | flash super |

Risk control: R1 runs with 3-button navigation, so a bug cannot take away the Home or Back buttons. R2 and R3 are
tested with Wi-Fi adb up, and the rollback (`cmd overlay disable` the recents RRO, then reboot) is one command.

## R1 findings (2026-11-24)

- Android 17 refuses signature permissions to a platform-signed app that is not preloaded ("not in signature
  permission allowlist"), and a data update of a preloaded app cannot gain permissions its /system copy did not
  request. NX Quickstep therefore lives in `/system/app/NXQuickstep`, and 0.2.0 already requests everything R2/R3
  need (MONITOR_INPUT, STATUS_BAR(_SERVICE), START_ACTIVITIES_FROM_BACKGROUND, …). Later builds go in with adb.
- SystemUI resolves the QUICKSTEP_SERVICE during direct boot, so the service must be `directBootAware`.
- ILauncherProxy calls seen live: 7 toggle, 13 init, 14 assistant, 17 sysui state, 19 rotation proposal,
  21 system bar attrs, 35 app transition pending. onInitialize hands over ISystemUiProxy, IRecentTasks,
  IShellTransitions, IBackAnimation, ISplitScreen, IPip, IBubbles, IOneHanded, IDragAndDrop, IStartingWindow,
  ISysuiUnlockAnimationController.
- Snapshots: `android.window.TaskSnapshotManager.getInstance().getTaskSnapshot(taskId, RESOLUTION_ANY=3)` and
  `TaskSnapshot.wrapToBitmap()` (getHardwareBuffer is deprecated in 17).
- **The navigation bar belongs to the recents provider.** This SystemUI's
  `NavigationBarControllerImpl.supportsTaskbar()` is hard-wired to `true`: it never draws a phone navigation bar
  and delegates to the provider's Taskbar window (Launcher3 adds a `Taskbar` window even in gesture mode). With
  NX Quickstep connected there was no navigation bar at all, so Recents could not be pressed. NX Quickstep must
  draw the NX navigation bar itself: a TYPE_NAVIGATION_BAR window with provided insets, Back through
  ISystemUiProxy.onBackEvent (44), Home, Recents, and later the gesture handle.
- Rolled back to Launcher3 + gesture nav after the test; NX Quickstep stays installed and idle.

## R2 progress (2026-11-24)

- Gesture mode: NX handle in the NX navigation bar (height from the window context's `navigation_bar_height`;
  `Resources.getSystem()` misses navbar-mode overlay changes).
- Live swipe: `IRecentTasks.startRecentsTransition` (6) with an NX `IRecentsAnimationRunner` (3 start, 2 cancel)
  and `IRecentsAnimationController.finish(toRecents, userLeaveHint, cb)` (2). The closing app leash is scaled,
  lifted and rounded with the finger (SurfaceControl.Transaction).
- Ends: swipe up → Home (finish to NX Recents, which hands to Home), swipe up and hold → NX Recents,
  short swipe → back to the app. On cancel Shell reorders the app and then the recents task to top, so NX Recents
  moves itself back (`dismissOnNextOpen`).
- Verified with adb-injected swipes on NX1. Not yet: quick switch, NX Home icon-return animation, landscape.
- By hand every swipe was cancelled at first: Shell sends the recents PendingIntent as uid 1000, but Android 14+
  also needs the creator to opt in (`setPendingIntentCreatorBackgroundActivityStartMode(ALLOWED)` in the options
  of `PendingIntent.getActivity`), and the mode is recorded only when the PendingIntent record is created
  (use FLAG_CANCEL_CURRENT). adb-injected swipes hid this because they were allowed as BAL_ALLOW_VISIBLE_WINDOW.
  Now BAL_ALLOW_PERMISSION. Confirmed by hand on NX1: swipe-up Home and swipe-and-hold Recents work (0.4.5).
- Gesture touch area is 48dp (mandatorySystemGestures) while navigationBars stays 24dp; release rules are
  Pixel-like (fast fling → Home, slow release high up or a short hold → Recents).

## R4 (2026-11-24, flashed)

- The system image carries NX Quickstep 0.6.2 and NX Home 0.16.0. The overlay config enables
  `dev.nx1.overlay.framework.recents` and gesture navigation by default, so this survives a factory reset.
- `/system/product/etc/sysconfig/nx-component-overrides.xml` disables Launcher3's QuickstepLauncher.
  The Home chooser lists only NX Home (and Settings' FallbackHome at priority -1000). Launcher3 stays as the
  fallback recents engine.
- Rollback: `adb shell cmd overlay disable dev.nx1.overlay.framework.recents` + reboot (Launcher3 recents). The
  Launcher3 Home activity stays off unless re-enabled with `pm enable`.

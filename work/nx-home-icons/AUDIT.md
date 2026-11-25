# NX Home icon audit (2026-11-25)

The audit is based on two things:
- NX Home 0.18.0 on NX OS 1.2, after Mi Remote, Calculator, Sound Recorder and Compass were installed;
- the drawer as the user sees it, compared with `cmd package query-activities` (MAIN/LAUNCHER) and `nx_home/lib/nx_icons.dart`.

## How NX Home picks an icon

`nxIconForApp` in `nx_home/lib/nx_icons.dart` does not use the app's own icon. It draws an NX vector icon:
1. It checks for **substrings of the package name**, in order: `dialer`/`phone`, `messaging`/`messages`/`mms`, `camera`, `settings`, `documentsui`/`filemanager`, `gallery`/`photos`, `deskclock`/`clock`, `calendar`, `contacts`, `browser`/`webview`, `search`.
2. If nothing matches, it uses the **generic** icon: a rounded tile with a leaf and a face. Its colour is FNV-1a(package) % 6, so there are only 6 colours.

This leads to two kinds of problem:
- **False match:** the package name contains a keyword it has nothing to do with.
- **Generic collision:** different apps get the same shape, and the same colour 1 time in 6.

## Per-entry results (drawer, 15 entries)

| # | Label shown | Package / activity | Icon drawn | Status |
|---|---|---|---|---|
| 1 | Calculator | `com.android.calculator2/.Calculator` | generic, butter (variant 5) | **No own icon.** Generic shape, same as #6 and #14 apart from colour |
| 2 | Calendar | `com.android.calendar/.AllInOneActivity` | calendar | OK |
| 3 | Camera | `com.mediatek.camera/.CameraLauncher` (NX Camera) | camera | OK. See "Camera2" below |
| 4 | Clock | `com.android.deskclock/.DeskClock` | clock | OK |
| 5 | Contacts | `com.android.contacts/.activities.PeopleActivity` | contacts | OK |
| 6 | **DefaultBo…** | `com.wtwd.compass/.CompassActivity` | generic, peach (variant 2) | **Duplicate icon** with #14 (same shape and colour). **Bad label:** the APK's only non-Chinese label is "DefaultBootActivity" (zh-CN is 指南针) |
| 7 | Files | `com.android.documentsui/.LauncherActivity` | files | OK |
| 8 | Messaging | `com.android.messaging/...ConversationListActivity` | messaging | OK |
| 9 | Mi Remote | `com.duokan.phone.remotecontroller/...HoriWidgetMainActivityV2` | **phone** | **Duplicate icon** with #15 Telephone. False match: the package name contains `phone` |
| 10 | NX Browser | `dev.nx1.browser/.BrowserActivity` | browser | OK |
| 11 | NX Gallery | `dev.nx1.gallery/.GalleryActivity` | gallery | OK |
| 12 | Search | `com.android.quicksearchbox/.SearchActivity` | search | OK icon. Does the same job as the drawer's own "Search apps" bar (worth reviewing) |
| 13 | Settings | `com.android.settings/.Settings` | settings | OK |
| 14 | Sound Rec… | `com.android.soundrecorder/.SoundRecorder` | generic, peach (variant 2) | **Duplicate icon** with #6 Compass |
| 15 | Telephone | `com.android.dialer/.main.impl.MainActivity` | phone | OK icon. The label is "Telephone", not "Phone" (worth checking against the dialer overlay) |

## Hidden duplicate: Camera2

- The system lists **two** launcher cameras:
  - `com.mediatek.camera/.CameraLauncher`;
  - `com.android.camera2/com.android.camera.CameraLauncher`.
- The super's `nx-component-overrides.xml` turns off Camera2's launcher. But the phone's saved per-user package state has Camera2's launcher in `enabledComponents`, and that saved state overrides the system default.
- NX Home still shows only one Camera, because its own filter drops Camera2. Other places that list launcher apps would show Camera2.
- Photo intents (`STILL_IMAGE_CAMERA`) go to NX Camera, so camera intents are fine.
- Fix (no new icon needed): `pm disable-user` / `pm default-state` on that component. After a factory reset the override applies by itself.

## Problems found

| Problem | Entries | Cause | Fix direction (not done yet) |
|---|---|---|---|
| A. Same icon as Telephone | Mi Remote | `phone` substring in `com.duokan.phone.remotecontroller` | Match package names exactly (or on a whole segment) and give Mi Remote its own kind. Until then, map it to generic |
| B. Identical generic icons | Compass, Sound Recorder (and Calculator in the same shape) | No NX icon kind for calculator / recorder / compass / remote; only 6 generic colours | NX icon kinds for calculator, recorder, compass and remote (new icon work; on hold as asked) |
| C. Bad label | Compass "DefaultBootActivity" | The APK has no English app label | Label override in NX Home (by package), or an RRO for `com.wtwd.compass` |
| D. Hidden second camera | Camera2 CameraLauncher | Saved user state overrides the component override | `pm default-state` for that component on this phone |
| E. Two search entries | Search app + the drawer search bar | quicksearchbox stays in the launcher | Optional: leave it as is or hide it from the drawer |
| F. "Telephone" label | Dialer | Dialer label in en-US | Check whether NX wants "Phone" |

## Fixes applied (NX Home 0.18.1, same day)

- **A:** `nxIconForApp` skips the phone kind for packages containing `remotecontrol`. Mi Remote now gets the generic
  mint tile instead of the phone (test: "a remote-control app does not borrow the phone icon").
- **C:** `MainActivity.LABEL_OVERRIDES` shows `com.wtwd.compass` as "Compass" / "သံလိုက်အိမ်မြှောင်"
  (`res/values*/strings.xml`).
- **D:** Shell cannot change a component state of Camera2 (SecurityException for states 0 and 3), so the whole package
  is `pm disable-user --user 0 com.android.camera2` on this phone. Undo with `pm enable com.android.camera2`. All four
  camera intents resolve to NX Camera. On a fresh install the super's component override already hides it.
- **B:** fixed in NX Home 0.18.2 with four new NX vector kinds in the same family (ink outline, pastel fill, face,
  sparkle): `calculator` (butter body, screen face, key grid), `recorder` (pink mic on a stand), `compass` (sky dial,
  pink north and lavender south pointers), `remote` (lavender remote with IR waves). Matching is by package:
  `remotecontrol` (checked before `phone`), `calculator`, `soundrecorder`/`recorder`, `compass`.
  The drawer now shows 15 distinct icons. E and F are left as they are.

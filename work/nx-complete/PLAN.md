# NX OS completeness plan (2026-11-24)

Steps 1–5 made NX1 look like its own OS at the main surfaces: identity, shade/lock, Recents, Settings and Setup.
This plan covers the places that still show stock AOSP, or that are missing for a daily phone.

## Survey of the phone (2026-11-24)

| Area | Now | Gap |
|---|---|---|
| Status bar | NX Wi-Fi glyphs (`dev.nx1.overlay.systemui`), NX battery pill | Signal/mobile, clock, other icons stock. Lock-screen carrier text clips ("M — Emerg…") |
| Theme | NX green preset (`theme_customization_overlay_packages`), "Wallpaper & style" = stock ThemePicker 17 | Only one NX palette. No NX theme picker. Dark mode not tuned |
| Phone / SMS | Dialer role `com.android.dialer` 23.0 (old AOSP), SMS `com.android.messaging`, stock Contacts | Stock look, including the in-call screen. **No SIM in the phone now** (`gsm.sim.state=ABSENT`), so calls are untested |
| Sounds | AOSP defaults | No NX ringtone, notification, alarm or UI sounds |
| Volume / power menu | Stock | No NX look |
| Browser | `org.chromium.webview_shell` holds the BROWSER role | This is a test shell, not a real browser |
| Keyboard | AOSP LatinIME 17 | Myanmar input needs checking |
| Core apps | Camera2, Gallery3D, DeskClock, Calendar, Music, Files: stock | Stock look |
| Myanmar fonts | Noto Sans/Serif Myanmar present | OK |

## Phases (each: build, adb test on the phone, then bake into the super)

| Phase | Content | Method |
|---|---|---|
| C1 Status bar | NX mobile-signal and data icons, battery with %, clock style, icon spacing, fix the carrier-text clip | Extend the SystemUI RRO |
| C2 NX Themes | 6 NX palettes (mint, lavender, peach, pink, sky, butter, plus NX green) with paired wallpapers. Tuned dark mode. A Themes page in the NX1 hub. NX Home follows the theme | NX Quickstep (Settings writes) and the identity RRO |
| C3 Phone | NX look for Dialer, the in-call screen, Contacts and Messaging. Then test calls and SMS with a SIM | RROs on those apps first. An own NX Phone app (dialer role and InCallService) only if RROs are not enough |
| C4 Sounds | NX ringtone, notification, alarm and UI sounds as system defaults | `/system/media/audio` and `ro.config.*` props in the pipeline |
| C5 Volume and power | NX volume dialog and power menu | SystemUI RRO |
| C6 Essentials | A real browser, Myanmar keyboard, and a look pass on Camera, Gallery, Clock and Files | Choose apps or RROs per app |

## Progress

| Phase | State | Notes |
|---|---|---|
| C1 Status bar | Done (data update) | SystemUI 0.2.3: battery ring level colours and a thicker ring; SIM roaming "R" and a 4G/5G label without duplicate native icons. The carrier text "clipping" is stock marquee scrolling |
| C2 NX Themes | Done (data update) | NX Quickstep 0.9.0 adds the Themes page with 8 themes, Soft/Vivid, Light/Dark and a matching wallpaper. NX Home 0.17.0 takes its colours from Monet for non-NX themes. Light/Dark needs MODIFY_DAY_NIGHT_MODE from the next super |

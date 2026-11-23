# NX Settings redesign: research and plan (2026-11-24)

## What we can change without rebuilding Settings

Settings (`/system/system_ext/priv-app/Settings`, platform key) cannot be recompiled here, because there is no
AOSP build tree. A platform-signed RRO on `com.android.settings` (like `dev.nx1.overlay.settings`) can replace any
**resource**. On this build that covers a lot:

| Surface | Resource (live NX1 Settings) | What an RRO can do |
|---|---|---|
| Home page structure | `xml/top_level_settings_expressive` (the active one: `UntitledPreferenceCategory` cards) | Regroup and reorder entries, change titles/icons, add a native NX entry (`<intent>` to NX pages), hide entries |
| Home page icons | `drawable/ic_homepage_*` (32 of them). Each is a layer-list: `AdaptiveIconShapeDrawable` (already the NX squircle via `config_icon_mask`) + `@color/…` + glyph | NX colour per entry (NX Home pastels) and NX glyphs |
| Home header / search | `layout/settings_homepage`, `settings_homepage_container`, `search_bar` | Restyle; NX header above search, as long as view IDs used by code stay |
| Entry rows | `layout/homepage_preference_expressive` | Row height, text sizes, icon size (Myanmar needs taller lines) |
| All pages | SettingsLib colors/dimens/styles (cards, switches, app bar) | NX paper background, 22dp cards, NX green switches, title sizes |
| Strings | any (already: About NX1) | NX wording in English and Myanmar |

Limits: behaviour stays stock (controllers, fragments). Layout overrides must keep every view ID the code finds,
or Settings crashes; each override is tested on the phone, and the RRO can be disabled with one command.

## References

- **Pixel / Android 16–17 Material 3 Expressive** (the current base): untitled card groups, coloured icon shapes,
  search pill on top. Clean but generic; every entry has a different hue.
- **Samsung One UI**: a big title area that compresses as you scroll (easy one-hand reach), few top-level groups,
  each row has a short summary of the most used sub-settings.
- **iOS**: a personal/device card first, then fixed groups (connectivity / notifications & sound / system). Calm,
  consistent icon tiles.
- **Xiaomi HyperOS / Nothing OS**: a device/brand card at the top; Nothing uses a single monochrome icon language.

What NX takes from them: a **device/brand card first** (iOS/HyperOS), **one-hand header** (One UI), **few clear
groups**, and **one icon language** that matches NX Home (pastel squircle tiles with the NX ink glyph style),
instead of stock's rainbow.

## Proposed NX Settings home

```
 [NX header]   NX mascot · "NX1" · NX OS 1.0          (tap → NX page)
 [ Search settings ................................ ]
 ┌ Connections ───────────────┐   mint
 │ Network & internet · Connected devices │
 ├ Look & sound ──────────────┤   lavender / peach
 │ Display · Wallpaper & style · Sound · Notifications · Modes │
 ├ Apps & power ──────────────┤   butter / sky
 │ Apps · Battery · Storage │
 ├ Privacy & safety ──────────┤   pink
 │ Security & privacy · Location · Passwords · Safety │
 └ System ────────────────────┘   paper
   System · Accessibility · Accounts · About NX1
```

- The **NX** entry becomes a native first card (no more grey injected tile).
- Icon tiles use the 6 NX Home pastels (mint, lavender, peach, pink, sky, butter) by group, with NX ink glyphs.
- Taller rows and line spacing for Myanmar; titles 17sp, summaries 14sp.

## Phases (each: RRO in `work/nx-settings/overlay`, adb install, check on phone, then bake)

| Phase | Content |
|---|---|
| S1 | Home page: regroup/reorder, NX native entry first, NX pastel icon colours |
| S2 | NX glyph set for the home icons (about 20 vectors) |
| S3 | Whole-app look: background, card radius, switches, app bar, Myanmar line height |
| S4 | Home header (NX device card above search) through the homepage layout |
| S5 | Bake into the system image with the other NX overlays |

## Merging "NX" and "About NX1" (2026-11-24)

Two entries described the same thing (the device and its OS), one at the top and one at the bottom.

How others do it:
- **Xiaomi HyperOS**: one "My device" card at the top. A hero (device + OS version), a grid of key specs
  (storage, RAM, battery, display), then "All specs" for the long list (IMEI, legal, build number).
- **Samsung One UI**: "About phone" at the bottom; its page opens with a device-name header and short facts, then
  details below.
- **iOS**: the device facts live in General › About, and the account card stays at the top.
- **Pixel**: "About phone" at the bottom, a long flat list.

NX follows HyperOS, because the device *is* the NX product here:
- **One top entry, "NX1"**, which opens the NX hub. "About NX1" leaves the System group.
- **Hub layout:**
  - Hero card: mascot, device name, "NX OS 1.0 · Android 17".
  - 2×2 spec tiles: storage, RAM, battery, display.
  - NX controls: system colour as a two-way switch, plus navigation.
  - Device: device name, plus "All specs & legal", which opens the stock About page. IMEI, SIM status, legal
    and the build-number tap for developer options stay there and keep working.
  - NX components as a quiet footer.
- Back arrow at the top, like other Settings sub-pages. English and Myanmar.

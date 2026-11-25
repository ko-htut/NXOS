# NX icon and wallpaper coverage audit (2026-11-25, NX OS 1.2, NX Home 0.18.2)

**Question:** have application icons, system icons, theme and wallpaper icons, and wallpapers all reached the NX icon
standard? Where not, what is the criterion they must meet?

**Sources:**
- phone screenshots: drawer, quick settings, notification shade, Settings home, All apps, Recents, the
  SET_WALLPAPER chooser;
- the NX overlays in the super (`work/nx-system/build_nx_system.py`) and their `res/` trees.

The phone run stopped early because a call came in, so a few surfaces are marked "not captured".

## The NX icon standard (criteria)

**N1. App icon (full colour).** This is the family in `nx_home/lib/nx_icons.dart`:
- vector on a 64-unit canvas, no bitmaps;
- ink outline `#35594D`, 2.1 wide, round caps and joins;
- fills from the NX pastels: mint, lavender, peach, pink, sky, butter, plus cream;
- a face (two eyes, pink cheeks, smile) on the main shape;
- one sparkle or heart accent;
- the shape must say what the app does at 48 dp, and no two apps may share a look.

**N2. System glyph (one colour, tinted by the system).**
- Rounded stroke ends.
- Soft corners. The glyph must sit inside a 24 dp grid.
- Same weight as the NX Settings glyphs (`nx_ic_*_expressive`).
- "Hero" glyphs (Wi-Fi, battery, NX1) may carry the small face. Other glyphs stay plain.

**N3. Icon tile.** Where a system surface puts a glyph on a tile (Settings rows, QS tiles), the tile uses the NX
pastel set and the 28 dp NX corner. The glyph is ink on pastel.

**N4. Wallpaper.**
- NX soft hills in a theme pastel, with sparkles.
- Home and lock must match the active NX theme.
- Every wallpaper entry point must offer the NX set first.

**N5. Reach.** An icon counts as converted only if it is NX on **every** surface that shows it:
- launcher;
- Recents header;
- notifications;
- Settings > Apps and app info;
- share sheet and app chooser;
- splash screen.

## Results

### 1. Application icons

| Surface | Status | Evidence |
|---|---|---|
| NX Home drawer, dock, folders | **Done (N1)**: 15 of 15 distinct NX icons | `drawer3` screenshot, NX Home 0.18.2 |
| Recents card header | **Not done**: Settings shows the stock blue gear | `recents` |
| Notifications | **Not done**: Phone shows the stock blue handset on white; Android System shows the stock debug spiral | `shade` |
| Settings > All apps / app info | **Not done**: every app is stock (AOSP keyboard, calculator, calendar, both cameras, clock …) | `apps` |
| App chooser | **Not done**: Wallpapers, Gallery and Live Wallpaper Picker are stock | `wallpaper` |
| Splash screen (icon style launch) | **Not done**: it uses the package icon, so it is stock | follows from the above |

**Why:**
- NX Home draws its own icons. The rest of the system reads each package's `android:icon` / `roundIcon`.
- The NX app overlays (Dialer, Messaging, Contacts, DeskClock, DocumentsUI, Calendar) change only colours, not icons.

**Criterion to meet:** N1 and N5. Each launcher package's icon resource must be the NX icon:
- for system apps, a product RRO that overrides its `mipmap/ic_launcher*`;
- for NX's own apps, the icon set in their own APK.

Packages affected:
- **Stock system apps:** Dialer, Messaging, Contacts, Calendar, DeskClock, DocumentsUI, Settings, QuickSearchBox.
- **China ports:** Calculator, Sound Recorder, Compass, Mi Remote, NX Camera (MediaTek).
- **NX's own apps:** NX Browser, NX Gallery, NX Quickstep, NX Setup, NX Installer. Their own launcher icons were not
  captured in this run.

### 2. System icons

| Area | Status | Notes |
|---|---|---|
| Status bar Wi-Fi | **Done (N2)** | NX Wi-Fi levels with a face (`nx-statusbar` `ic_wifi_*`) |
| Status bar battery | Partial | Pill with a number; check it against N2 |
| Status bar signal, roaming "R", vibrate, other system icons | **Not done** | Stock glyphs |
| QS: Wi-Fi tile | **Done** | NX face glyph |
| QS: other tiles (Bluetooth, Mobile data, Cast, Modes, Wallet, Airplane, Auto-rotate, Flashlight, Battery saver) | **Not done** | Stock Material glyphs |
| QS: footer (edit, settings gear, power) | **Not done** | Stock. The footer also shows the stock "17 (CP3A…)" build text |
| Tile colours (N3) | **Done** | NX greens; snap fix in SystemUI 0.3.1 |
| Notification small icons | **Not done** | Stock system icons (debug, charging) |
| Volume panel and audio icons | **Done** | NX volume panel (Quickstep) plus NX audio drawables (identity overlay) |
| Settings home rows | **Done (N2+N3)** | 24 NX glyphs on pastel tiles, plus the NX1 mascot row |
| Settings subpages, dialogs | Not captured | Expected stock |
| Lock screen shortcuts, keyguard icons | Not captured | — |

**Criterion to meet:**
- QS tiles, status bar, footer and notification icons need N2 glyphs.
- Most can come from the existing `nx-statusbar` SystemUI RRO (drawable overrides), as was done for Wi-Fi.
- Compose QS tiles that take icons from code would need the dex bridge instead.

### 3. Theme and wallpaper app icons

| Item | Status |
|---|---|
| NX Themes (Quickstep `NxThemesActivity`): 7 NX palettes plus "From wallpaper" | **Done**. NX UI |
| Stock "Wallpapers" picker (`com.android.wallpaper`) | **Not done**: stock black palette icon and stock UI |
| Live Wallpaper Picker | **Not done**: stock icon |
| Gallery3D "set wallpaper" activity | **Not done**: still enabled, with a stock icon. It is a duplicate route next to NX Gallery |

**Criterion to meet:**
- One NX entry point for wallpapers (N4).
- Pickers that stay in the system get N1 icons through RROs.
- Routes that duplicate NX features get hidden, as was done for Gallery3D's launcher.

### 4. Wallpapers

| Item | Status |
|---|---|
| Default home and lock wallpaper | **Done (N4)**: `nx_default_wallpaper` / `nx_lock_wallpaper` in NXIdentity |
| Theme-matched wallpaper | **Done**: NX Themes generates NX hills in the theme pastel (system wallpaper) |
| Lock wallpaper follows the theme | **Not done**: `applyWallpaper` sets `FLAG_SYSTEM` only, so the lock screen keeps the default |
| NX wallpaper collection in the stock picker | **Not done**: no partner wallpaper set, so the picker offers only stock categories |
| Live wallpapers | **Not done**: stock only, with no NX live wallpaper |

## Other finding

- The Settings NX1 row says **"NX OS 1.0 · Android 17"**, but the build is NX OS 1.2.
- The cause is the hard-coded summary in `work/nx-settings/overlay/res/xml/top_level_settings_expressive.xml:17`.

## Summary

| Area | Done | Not done |
|---|---|---|
| App icons | NX Home (launcher) | Every other surface (N5): Recents, notifications, Settings, chooser, splash |
| System icons | Wi-Fi, Settings home, volume, tile colours | QS glyphs, status bar (signal, vibrate …), footer, notification icons |
| Theme / wallpaper app icons | NX Themes | Wallpapers picker, Live Wallpaper Picker, Gallery3D wallpaper route |
| Wallpapers | Default home + lock, theme hills (home) | Lock follows theme, NX collection in picker, NX live wallpaper |

# NX Theme Store: UX research (2026-11-25)

Sources: how the built-in theme stores on other phones work. These notes come from knowledge of those products as they
shipped up to 2025, not from a fresh survey, so treat them as patterns to borrow, not exact current behaviour.

## What other stores do

| Store | Patterns worth borrowing |
|---|---|
| Xiaomi Themes (MIUI / HyperOS) | Tabs for Themes, Wallpapers, Icons, Fonts. A theme opens a **detail page** with swipeable full-screen previews (home, lock, settings). One big **Apply** button. **Theme mixer** applies only some parts (icons, lock screen, wallpaper, fonts). "My" page lists applied and downloaded items and brings back the default. |
| Samsung Galaxy Themes | Featured banner, category tabs (Themes, Wallpapers, Icons, AODs). Detail page with screenshots, then Apply. **Trial / preview before committing**. "My stuff" with applied items and a quick way back to the default theme. |
| OPPO / realme / OnePlus Theme Store | Grid of compact cards with a phone-shaped thumbnail. Detail page: previews, a list of what the theme contains, Apply. "Mine" tab. Separate **Fonts** and **Icons** sections with live samples. |
| Huawei Themes | Same tab structure. Detail page shows the components; **mix and match** under "Me > Mix and match". |
| Pixel "Wallpaper & style" | Not a store: one page with a live phone preview at the top. Every choice (colours, icons, grid, font) **updates the preview first**, then applies. No undo, but every change is one tap to revert. |

## Patterns, and what NX already had

| Pattern | Before (NX Themes 1.8) | Decision |
|---|---|---|
| Tabs by content type (Themes, Icons, Fonts, Mine) | One long list | **Add tabs**: Themes, Icons, Fonts, Mine |
| Featured row | None | **Featured row** of character packs at the top of Themes |
| Compact grid of cards | Very tall cards, one per row | **Two-column grid** with a phone thumbnail, name in the pack's font, colour dots |
| Detail page with swipeable previews | Preview only on the card | **Detail page**: swipe Home, Lock screen, Icons and Font previews |
| What's inside | Bullet list | **Component rows** with a switch each |
| Mix and match (apply only some parts) | Customize page, separate controls | **Choose parts on the detail page** (colours, wallpaper, icons, font), all on by default |
| One clear primary action | Apply on every card | **One Apply** at the bottom of the detail page; it shows "Applied" when the pack is active |
| Feedback while applying | Toast or text | **Progress state on the button**, then a summary of what changed |
| Easy way back | None | **Restore previous look**: a snapshot taken before each apply; also in Mine |
| Mine / My stuff | None | **Mine tab**: current look (theme, icons, font), restore, your own packs, make a pack |
| Separate icon and font browsing | Rows in Customize | **Icons tab** (pack grids with 8 sample icons) and **Fonts tab** (live samples in each style) |

## Not borrowed (and why)
- Downloads, ratings, paid themes, accounts: NX packs ship in the system image; there is nothing to download.
- Time-limited trials: every apply can be undone with Restore, which covers the same need without a timer.
- Ads and banners for promotions: not part of NX.

## Round 2: critique of Theme Store 1.9 and the design spec for 2.0

### What feels wrong in 1.9 (from the phone screenshots)
1. **Every thumbnail is a fake phone** with "12:30" and a "Wi-Fi" pill. Across a grid the same mock UI repeats and
   hides the artwork, which is what sells a theme. Real stores show the wallpaper art itself.
2. **The page opens with a big title, a back arrow and a pill row.** Store home is a destination (launcher entry), so it
   needs a compact top bar, not a settings-style header. Tabs at the top also scroll away.
3. **Featured cards are as tall as the screen**; only one and a half fit, and they look like the grid tiles.
   Stores use a **wide banner carousel** (art cropped landscape, title on a soft scrim, page dots).
4. **Colour-only packs take the same space as character packs.** They are variations, better as a compact row.
5. **The pack page puts Apply at the very bottom** after four switch rows; the main action should always be visible.
   Component switches read like Settings, not like a store.
6. Icons and fonts are only reachable by tab, not discoverable from the home page.

### Spec for 2.0
- **Bottom navigation** (Themes, Icons, Fonts, Mine), fixed above the gesture bar, active item in the pack accent.
- **Top bar**: "Theme Store" at 22sp, no back arrow on the launcher entry.
- **Banner carousel**: full-width cards, 16:10, art cropped to fill, bottom scrim with the pack name in its own font and
  "Wallpaper · Icons · Font" underneath; snaps page by page; dots below; auto-advances every 5 s while idle.
- **Theme packs grid**: two columns of **art thumbnails** (wallpaper art only, 9:16, 20dp corners) with the pack's four
  icons sitting on the art like a dock; name in the pack font below; an "In use" badge on the active one.
- **Colour packs**: one horizontal row of round swatches with names; tap opens the pack page.
- **Icon packs** and **Fonts** rows on the home page (horizontal), each with "See all" into its tab.
- **Pack page**: a large snapping preview pager (Home, Lock, Icons, Font) with dots; name, "In use" badge and one-line
  summary; **component chips** (Colours, Wallpaper, Icons, Font) that toggle with a check mark; a **sticky bottom bar**
  with Apply (or "In use") and Restore when there is something to undo.

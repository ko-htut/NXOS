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

# NX Theme Store ကို ပိုကောင်းအောင် — Research နဲ့ အစီအစဉ်

ရက်စွဲ: 2026-11-28 · NX Themes 2.14 (versionCode 27, `outputs/NX-Themes-2.14.apk`, 6.8 MB) · NX Home 0.19.4 (super e)

ဒီစာတမ်းက research နဲ့ အစီအစဉ်ပဲ ဖြစ်ပါတယ်။ Code မပြင်ထားပါ။ Build၊ install၊ flash နဲ့ commit လည်း မလုပ်ထားပါ။
Code ကို `nx_themes/` (2.14 ရဲ့ commit မလုပ်ရသေးတဲ့ ပြင်ဆင်ချက်တွေ ပါ)၊ `nx_home/lib/nx_icons.dart`၊ `work/nx-theme-pro/*.md`၊
`work/nx-icons-thirdparty/README.md` နဲ့ `git log -- nx_themes` ကနေ ဖတ်ထားပါတယ်။ တခြား store တွေအကြောင်းကို web ကနေ ရှာထားပြီး
ရင်းမြစ်တွေကို အောက်ဆုံးမှာ `[S#]` နဲ့ ပြထားပါတယ်။

---

## ၁. လက်ရှိ NX Themes ဘယ်လို အလုပ်လုပ်လဲ (အကျဉ်း)

### 1.1 အစိတ်အပိုင်းများ

| အပိုင်း | ဘာလဲ | ဖိုင် |
|---|---|---|
| Theme Store | Launcher entry (`dev.nx1.action.THEMES`)။ Tab ၄ ခု: Themes၊ Icons၊ Fonts၊ Mine။ Banner carousel၊ pack grid (column ၃)၊ colour swatch row | `StoreActivity.kt`, `StoreArt.kt` |
| Pack page | Preview pager (Home၊ Lock၊ Icons၊ Font၊ Sounds)၊ component chip ၆ ခု၊ အောက်ခြေမှာ Apply နဲ့ Restore | `PackDetailActivity.kt` |
| Customize / Editor | Style၊ dark၊ wallpaper ကို တစ်ခုချင်း ပြင်တာ၊ ကိုယ်ပိုင် colour theme၊ `NXTHEME1:` share code | `MainActivity.kt`, `EditorActivity.kt` |
| Sounds (2.14) | Ringtones & vibration စာမျက်နှာ။ NX Settings RRO ကနေ ဖွင့် | `SoundsActivity.kt` |
| Data pack | `.nxtheme` ကို import၊ remove၊ apply | `DataPacks.kt`, `ImportedSounds.kt` |
| State provider | `content://dev.nx1.themes.state`: `iconPack`၊ `homeIcons`၊ `homeIconsStamp`၊ `/icon/<kind>` PNG။ NX Home က ဖတ်ပါတယ် | `IconPacks.kt` (`StateProvider`) |
| Live wallpaper | Built-in pack တစ်ခုချင်းအတွက် class ၈ ခု၊ data pack အတွက် `PackLiveWallpaper` (`live.json`) တစ်ခု | `*LiveWallpaper.kt` |

Theme တစ်ခုက `NxThemeSpec` (id, name, seed, style, dark, wallpaper, iconPack, font, sounds, clock) ဖြစ်ပါတယ်။
ရင်းမြစ် ၃ ခုကနေ လာပါတယ်။ `ThemeStore.all() = builtIns + DataPacks.all + custom`

- **Built-in ၁၇ ခု:** character pack ၁၀ ခု၊ colour pack ၆ ခု နဲ့ "From wallpaper"။ Code ထဲမှာ ရေးထားပါတယ်။
- **Data pack:** `pack-<id>`။
- **Custom:** prefs JSON ထဲမှာ သိမ်းပါတယ်။

### 1.2 Apply လုပ်တဲ့အခါ system ထဲမှာ ဘာဖြစ်လဲ (`ThemeStore.apply`)

| အဆင့် | နည်းလမ်း | သက်ရောက်တဲ့ နေရာ |
|---|---|---|
| အရောင် + style + font | `Settings.Secure theme_customization_overlay_packages` JSON (preset seed, `theme_style`, `android.theme.customization.font`) | SystemUI ThemeOverlayController က Monet palette (FRRO) ကို ထုတ်ပြီး font overlay ၅ ခုထဲက တစ်ခုကို ဖွင့်ပါတယ်။ App၊ SystemUI၊ QS (dex retarget 0.3.1) နဲ့ charging ripple က accent ကို လိုက်ပါတယ် |
| Settings font | `FontStyles.syncSettings` → `.settings` companion RRO (2.14) | Settings app |
| Dark | `UiModeManager.setNightMode` | System တစ်ခုလုံး |
| Wallpaper | `WallpaperManager.setStream` (home/lock)၊ live wallpaper အတွက် hidden `setWallpaperComponentWithFlags` (`SET_WALLPAPER_COMPONENT`) | Home, Lock |
| System app icon | `OverlayManager.setEnabledExclusiveInCategory` (category `dev.nx1.iconpack`)။ Pack ၁၀ × app ၂၅ = super ထဲက static RRO ၂၅၀ ခုအထိ | Settings၊ Recents၊ app info စသည် |
| NX Home icon | State provider ရဲ့ `iconPack` → Dart painter (`nx_<pack>_icons.dart`, pack တစ်ခု ~110–155 KB) + third-party/Google table (`nx_thirdparty_icons.dart`, kind ၇၈ × pack ၁၀, 817 KB)။ Data pack ရဲ့ PNG (kind ၂၁) က `/icon/<kind>` ကနေ လာပါတယ် | NX Home (dock, drawer, folder) |
| Ringtone / notify / alarm | `RingtoneManager` (MediaStore ထဲက pack ogg) | Telecom, notification, alarm |
| UI sound | `Settings.Global` path → `/product/media/audio/ui/nx/<pack>/` | Lock, charging, low battery |
| Haptic | Ringtone URI ရဲ့ `vibration_uri` → `/product/media/audio/vibrations/nx/<style>.ahv` (NXIdentity 1.5) | ဖုန်းဝင်ချိန် တုန်ခါမှု |
| Lock clock | `Settings.Secure lock_screen_custom_clock_face` → `DIGITAL_CLOCK_FLEX` + axis (style ၈ မျိုး) | Lock screen |
| Restore | Apply မလုပ်ခင် snapshot **တစ်ခု** (monet, iconPack, homeIcons, sounds, clock, themeId) | — |

**မရနိုင်တာ:** Boot animation ကို pack အလိုက် မပြောင်းနိုင်ပါ (`ro.` prop နဲ့ SELinux ကြောင့်၊ `OS-THEME-FEATURES-PLAN.md` မှာ ရှင်းထားပါတယ်)။
NX1 မှာ AOD မရှိပါ။ အနီးစပ်ဆုံးက NX Quickstep ရဲ့ charging clock (`NxClockDream`) ပါ။

### 1.3 `.nxtheme` pack (v1 → v1.1 → v1.2)

```
<id>.nxtheme (zip, data ပဲ ပါ၊ code မပါ)
├── manifest.json        format, v:1, id, version, author, name{en,my}, seed, style, dark,
│                        iconPack, font, clock, uiSounds, haptics   ← နောက်ဆုံး ၅ ခုက image ထဲက library id
├── banner.webp          1080×675 (မဖြစ်မနေ)
├── wallpaper/home.webp, lock.webp (မဖြစ်မနေ), live.json (v1.2, effect ၈ ခု၊ particle ၁၂၀ အထိ)
├── sounds/ring.ogg, notify.ogg, alarm.ogg   (MediaStore ထဲ ထည့်ပါတယ်)
└── icons/<kind>.png     (v1.1) NX Home kind ၂၁ မျိုး
```

- **ကန့်သတ်ချက်များ:**
  - ပုံတစ်ပုံ 8 MB၊ အသံတစ်ခု 4 MB၊ စုစုပေါင်း 32 MB၊ အမြင့်ဆုံး 4096 px။
  - Icon တစ်ခု ≤512 KB၊ square ≤1024 px။
  - သိတဲ့ ဖိုင်နာမည်တွေကိုပဲ ဖတ်ပါတယ် (path traversal ကို ပိတ်ထားပါတယ်)။
- **ထည့်တဲ့ လမ်း:**
  - Mine → "Theme pack ဖိုင် ထည့်ရန်" (SAF)။
  - Files ဒါမှမဟုတ် share ကနေ ဖွင့်တာ (`PackImportActivity`)။
  - adb (`content://dev.nx1.themes.packs/import`)။
- **Update:** Id တူတာကို ပြန် import လုပ်ရင် အစားထိုးပါတယ်။
- **တကယ့် pack အရွယ်အစား:**
  - `sea_lab` 873 KB (icon ၂၀ နဲ့ အသံ ၃ ခု)။
  - `dusk_lab` 1.49 MB။
  - Built-in art တစ်ပုံ 841×1870 webp က 20–33 KB ပဲ ရှိပါတယ်။
- **Tool:** `work/nx-theme-pro/make_nxtheme.py` (Mac မှာ)။ `--from <builtin>`၊ `--icons-dir`၊ `--tint-nx-icons`၊ `--live-preset` ပါပါတယ်။

### 1.4 ကွာဟချက်များ (gaps)

| # | ကွာဟချက် | အထောက်အထား |
|---|---|---|
| G1 | **Built-in pack တွေက code ထဲမှာ ရေးထားဆဲ ဖြစ်လို့ code လမ်းကြောင်း ၂ ခု ရှိနေပါတယ်။** `builtInSpecs`၊ `illustratedPair`၊ LiveWallpaper class ၈ ခု၊ `StoreArt.BANNERS`၊ `LockClocks.forPack`၊ `IconPacks.previewIcons`၊ `label` တွေ ပါပါတယ်။ Plan အဆင့် 7 ("built-in → .nxtheme") ကို မလုပ်ရသေးပါ | `ThemeStore.kt:109`, `THEME-PACKS-AS-DATA.md` §အဆင့် 7 |
| G2 | **Library id တွေက စာရင်းပိတ် ဖြစ်ပါတယ်။** Data pack က icon library ၁၀ ခု၊ font ၅ ခု၊ clock ၈ ခု၊ UI sound နဲ့ haptic set ၁၀ ခုထဲကပဲ ရွေးနိုင်ပါတယ်။ အသစ်ထည့်ရင် super flash လိုပါတယ် | `IconPacks.ALL`, `FontStyles.ALL`, `LockClocks.ALL` |
| G3 | **Data pack ရဲ့ system app icon ကို မပြောင်းနိုင်ပါ။** FRRO က PNG ကိုပဲ အစားထိုးလို့ legacy icon အဖြစ် အဝိုင်းထဲမှာ သေးသေးလေး ပေါ်ပါတယ်။ Pack APK (RRO) လမ်းကြောင်းကိုလည်း မလုပ်ရသေးပါ | `THEME-PACKS-AS-DATA.md` E1 |
| G4 | **Data pack icon က NX kind ၂၁ မျိုးပဲ ရှိပါတယ်။** NX Home မှာ third-party နဲ့ Google app ကို kind ၇၈ မျိုး ဆွဲနိုင်ပေမဲ့ data pack က ဒါတွေကို မပေးနိုင်ပါ (library pack ကပဲ ဆွဲပါတယ်)။ ဒါကြောင့် pack icon နဲ့ library icon ရောနေပြီး ပုံစံမတူ ဖြစ်နိုင်ပါတယ် | `DataPacks.ICON_KINDS`, `nx_icons.dart:80` |
| G5 | **Online catalogue မရှိပါ။** Built-in နဲ့ ကိုယ်တိုင် ထည့်တဲ့ ဖိုင်ပဲ ရှိပါတယ်။ NX Themes မှာ `INTERNET` permission မရှိပါ။ Update စစ်တာ၊ signature စစ်တာ ("နောက်မှ" လို့ ရေးထားတာ) နဲ့ author/credit စာမျက်နှာ မရှိသေးပါ | `AndroidManifest.xml`, `DataPacks.kt` |
| G6 | **Store မှာ ရှာဖွေရေး (search)၊ category/tag၊ sort မရှိပါ။** "Character" နဲ့ "Colour" ၂ မျိုးပဲ ခွဲထားပါတယ်။ Wallpaper၊ lock clock၊ sound ကို သီးသန့် browse လို့ မရပါ | `StoreActivity.home()` |
| G7 | **Preview တွေက code နဲ့ ဆွဲထားတဲ့ mock ပုံ ဖြစ်ပါတယ်** (`HomePreview`, `LockPreview`)။ Pack ရဲ့ တကယ့် screenshot၊ full-screen preview နဲ့ "စမ်းကြည့်ပြီးမှ ဆုံးဖြတ်" (trial) flow မရှိပါ | `PackDetailActivity.kt:342` |
| G8 | **Restore က အဆင့် ၁ ဆင့်ပဲ ရှိပါတယ်။** History မရှိပါ။ Editor နဲ့ ကိုယ်ပိုင် mix သိမ်းရင် sounds နဲ့ clock မပါပါ | `ThemeStore.snapshot`, `EditorActivity.spec()` |
| G9 | **Apply ရလဒ် စာကြောင်း ပျောက်ပါတယ်။** Monet ပြောင်းလို့ activity ပြန်စတာကြောင့်ပါ (docs မှာ မှတ်ထားပါတယ်) | `THEME-PACKS-AS-DATA.md` |
| G10 | **`application/octet-stream` intent filter ကြောင့် ဘေးထွက်ဆိုးကျိုး ရှိပါတယ်။** အမျိုးအစားမသိတဲ့ ဖိုင်တိုင်းကို ဖွင့်ရင် NX Themes ပွင့်ပါတယ် | `AndroidManifest.xml:164` |
| G11 | **Creator kit မရှိပါ။** Format spec က `DataPacks.kt` comment နဲ့ Burmese doc ထဲမှာပဲ ရှိပါတယ်။ Linter၊ template၊ ဖုန်းပေါ်က pack builder မရှိပါ | — |
| G12 | **Banner ကို အရွယ်အပြည့် decode လုပ်ပါတယ်** (1080×675 ARGB = ~2.9 MB တစ်ခု၊ LruCache 16 MB မှာ ၅ ခုပဲ ဆံ့)။ Pack ၁၀ ခုထက် များရင် carousel ကို scroll လုပ်တိုင်း ပြန် decode ဖြစ်နိုင်ပါတယ် (ဖုန်းမှာ မတိုင်းရသေးပါ) | `DataPacks.banner`, `StoreArt.banner` |
| G13 | **NX Quickstep ထဲမှာ theme စာမျက်နှာ အဟောင်း (palette ၇ ခု) ကျန်နေပါတယ်။** NX Settings ကနေ NX Themes ကို ဖွင့်လို့ မရရင် အဲဒီ စာမျက်နှာကို ပြပါတယ် | `nx_quickstep/.../NxSettingsActivity.kt:189` |
| G14 | **Manifest မှာ description၊ tag၊ changelog၊ license၊ minimum NX version field မရှိပါ** | `DataPacks.kt` header |

---

## ၂. တခြား theme store တွေနဲ့ နှိုင်းယှဉ်ချက်

**သတိ:** ရင်းမြစ်အချို့က ရက်စွဲဟောင်းပါတယ်။ Xiaomi designer guide က 2020 ပါ။ Samsung support page တွေက 2022 ပါ။
Trial ကြာချိန်လိုမျိုး တိကျတဲ့ ကိန်းဂဏန်းတွေကို ရင်းမြစ်မှာ မတွေ့ရင် "မတွေ့" လို့ ရေးထားပါတယ်။

| Feature | NX Themes 2.14 | Xiaomi HyperOS Themes | Samsung Galaxy Themes | OPPO/realme ColorOS | Huawei Themes | Pixel / Nothing |
|---|---|---|---|---|---|---|
| **ပါတဲ့ အမျိုးအစား** | Theme pack၊ icon pack၊ font ၅ ခု၊ colour၊ wallpaper၊ sound၊ lock clock | Theme (module အများကြီး: home, lockscreen, icons, wallpaper, systemui, framework, contacts, mms, settings, clock widget) [S1] | Theme၊ wallpaper၊ icon၊ AOD [S7][S9] | Theme၊ font၊ wallpaper (static/dynamic)၊ video ringtone [S13] | Wallpaper၊ font၊ icon၊ live wallpaper၊ watch face [S15] | Pixel: store မဟုတ်ပါ။ Wallpaper & style → icon shape၊ themed icon [S20]။ Nothing: monochrome icon pack app [S21] |
| **Catalogue အရွယ်** | Built-in ၁၇ + ဖိုင် | HyperOS 3 မှာ theme ၁၀,၀၀၀ ကျော် [S5] | အများကြီး (ကိန်းဂဏန်း မတွေ့) | 110+ နိုင်ငံ (secondary) | Category: animation, cartoon, art, landscape … [S15] | — |
| **ရှာဖွေရေး / category** | မရှိ (character/colour ၂ မျိုး) | Tag ချထားရ: style tag ၁–၂ ခု၊ content tag ၃–၆ ခု (review rule) [S2] | Search၊ "top free" filter (community tip) | "free" လို့ ရှာ [S14] | Category ရှိ [S15] | — |
| **Preview** | Code နဲ့ ဆွဲတဲ့ Home/Lock/Icons/Font/Sounds pager | Theme detail page မှာ screenshot | Detail page + Description ("item အားလုံး မပြောင်းနိုင်ပါ") [S7] | Detail page | Theme Studio ရဲ့ "Screenshot all" နဲ့ preview ပုံ ထုတ် [S17] | Pixel: apply မလုပ်ခင် live preview ပြ (`theme-store-ux.md`) |
| **Trial** | မရှိ (Restore ပဲ ရှိ) | Paid theme မှာ trial ရှိပေမဲ့ ကြာချိန်ကို ရင်းမြစ်မှာ မတွေ့ | Paid theme မှာ "Download trial" [S9]။ 2018 က ၁၀ မိနစ် [S11]။ Free theme ၁၄ ရက် policy ကို ပြန်ရုတ်သိမ်းခဲ့ [S22] | Paid theme မှာ "Try Out" [S13] | EMUI 10 ကစပြီး trial ရှိ [S18] | — |
| **Component တစ်ခုချင်း apply** | ✅ Chip ၆ ခု (colours, wallpaper, icons, font, sounds, clock) | Theme အပြည့် apply ပြီးမှ icon/font/wallpaper ကို ပြင်ဖို့ အကြံပြု [S6] | My stuff → Themes/Wallpapers/Icons/AODs tab တစ်ခုချင်း [S7] | Theme ရိုးရိုးမှာ wallpaper၊ icon၊ lock wallpaper module ပဲ ပါ [S14] | "Lock screen, wallpaper, icon ကို ရောစပ်" [S15] | Pixel: icon shape နဲ့ colour ကို သီးသန့် |
| **Default ကို ပြန်သွား / undo** | Restore (၁ ဆင့်) | — | Apply ပြီးရင် "undo မရ"။ Default ကို ပြန် apply ရ။ My stuff → tab တစ်ခုချင်း → Default [S7][S9] | — | — | — |
| **Rating / review** | မရှိ | ရင်းမြစ်မှာ မတွေ့ | ရင်းမြစ်မှာ မတွေ့ (Top/Featured section ရှိ) | မတွေ့ | မတွေ့ | — |
| **Update** | Id တူ ပြန် import | Update မှာ changelog မဖြစ်မနေ [S2] | Creator က version အသစ် ထုတ်မှ My stuff ကနေ update။ ဝယ်ထားရင် device ၁၀ လုံးအထိ ပြန်ဒေါင်း [S8][S9] | — | — | Play Store update |
| **Creator tool** | `make_nxtheme.py` (Mac) | Theme Editor (Windows/macOS, Java)၊ USB debugging နဲ့ ဖုန်းမှာ စမ်း [S1] | Galaxy Themes Studio: code မလို၊ APK ထုတ်၊ Galaxy Store မှာပဲ ရောင်း၊ ရွေးချယ်ခံ designer ပဲ (portfolio draft ၃ ခု၊ ၂ နှစ်တစ်ခါ ခေါ်) [S10] | Public portal မတွေ့ | Theme Studio: WYSIWYG၊ real-time preview၊ global colour sync၊ spec ကို auto စစ်၊ ဖုန်းကို one-click sync [S16][S17] | Icon pack app (appfilter.xml standard) [S23] |
| **Pack format** | `.nxtheme` zip (data ပဲ) | `.mtz` (zip ပုံစံ၊ module folder + `description.xml`) [S1] | APK [S10] | — | `.hwt` = zip ကို နာမည်ပြောင်း [S19][S16] | APK + `appfilter.xml` [S23] |
| **Review rule** | — | Real device နဲ့ စမ်းရ၊ plagiarism ဆို ဖယ်ပြီး ၁ လ ban၊ ခွင့်မရတဲ့ IP မရ၊ iOS ကို မကူးရ၊ lock screen မှာ external URL မထည့်ရ၊ 12/24h ကို လိုက်ရ [S2] | Portfolio review [S10] | — | Spec ကို auto စစ် [S16] | — |
| **App coverage rule** | System app ၂၅ ခု + Home kind ၂၁ (library ဆိုရင် ၇၈) | **မဖြစ်မနေ:** basic app ၃၇ ခု + Google app ၁၀ ခု၊ weather/clock/calendar animated icon [S2] | "Icon set က app အားလုံးကို မပြောင်းနိုင်"၊ ကိုယ့်ပုံကို icon အဖြစ် မသုံးနိုင် [S9] | — | Icon template [S17] | Nothing pack က home icon အားလုံးကို ပြောင်း [S21] |
| **Size / performance** | Pack ≤32 MB (တကယ့် pack 0.9–1.5 MB) | Package ≤80 MB [S2] | Design 1440×3040 [S12] | — | — | — |
| **Online/offline** | Offline ပဲ | Online | Online + Samsung account [S9] | Online | Online + ဖိုင် (`.hwt` ကို `Huawei/Themes` folder ထဲ ထည့်ပြီး apply) [S19] | — |

### NX အတွက် ယူသုံးသင့်တဲ့ pattern များ

1. **Pack တစ်ခုက ဘာတွေ ပြောင်းမလဲ ဆိုတာကို ရိုးရိုးသားသား ပြတာ** (Samsung: "Not every item … will change", Description ကို ကြည့်ပါ [S7])။
   NX မှာ "System icon: library ကနေ" "UI sound: Luffy library ကနေ" လိုမျိုး ပြသင့်ပါတယ်။
2. **Component တစ်ခုချင်းအတွက် "My stuff" tab နဲ့ default ကို ပြန်သွားတာ** (Samsung [S7])။ NX မှာ chip ရှိပြီးသား ဖြစ်လို့ Mine ထဲမှာ
   component အလိုက် "အခု သုံးနေတာ / Default" row ထည့်ရုံပါပဲ။
3. **Tag နဲ့ category ကို review rule အဖြစ် သတ်မှတ်တာ** (Xiaomi: style tag ၁–၂ ခု၊ content tag ၃–၆ ခု [S2])။
4. **Update လုပ်ရင် changelog မဖြစ်မနေ ပါရတာ** (Xiaomi [S2])။
5. **App coverage checklist** (Xiaomi: basic app ၃၇ ခု + Google app ၁၀ ခု [S2])။ NX မှာ kind ၇၈ မျိုး ရှိပြီးသားမို့ pack linter က coverage % ကို ပြလို့ ရပါတယ်။
6. **Creator tool ထဲမှာ spec ကို auto စစ်ပြီး ဖုန်းကို one-click sync လုပ်တာ** (Huawei [S16])။ `make_nxtheme.py --check --push` ဖြစ်ပါမယ်။
7. **Trial:** Paid store တွေမှာ ဝယ်ခင် စမ်းဖို့ ဖြစ်ပါတယ်။ NX မှာ ပိုက်ဆံ မယူလို့ မလိုပေမဲ့ **"၁၀ မိနစ် စမ်းပြီး Keep မနှိပ်ရင် အလိုလို ပြန်ပြောင်း"** ကို
   မသိတဲ့ ရင်းမြစ်က pack အတွက် လုံခြုံရေး feature အဖြစ် သုံးလို့ ရပါတယ်။
8. **NX မှာ မလိုတာ:** account၊ ပိုက်ဆံပေးချေမှု၊ ကြော်ငြာ၊ device limit (Samsung ၁၀ လုံး [S8])။

---

## ၃. အဆင့်လိုက် roadmap (quick win ကို အရင်)

**Effort:**
- **S**: session တစ်ခုလောက်။ NX Themes APK ပဲ ပြင်ရပါတယ်။
- **M**: session ၂–၃ ခု။
- **L**: session များစွာ၊ ဖုန်းမှာ စမ်းသပ်ရပြီး super flash လိုနိုင်ပါတယ်။

**Flash:** NX Themes က super ထဲမှာ ပါပါတယ်။ APK update ကိုတော့ adb ကနေ install လုပ်ပြီး စမ်းလို့ ရပါတယ်။ "Super" လို့ ရေးထားတာက RRO၊ library ဒါမှမဟုတ် တခြား system app ကို ပြင်ရတာပါ။

### အဆင့် A: Quick win (NX Themes 2.15, APK ပဲ၊ NX Home နဲ့ super မလို)

| # | ဘာလဲ | ဘာကြောင့် | Effort | ထိမယ့် နေရာ |
|---|---|---|---|---|
| A1 | **Apply ရလဒ် sheet:** ရလဒ်ကို prefs ထဲ သိမ်းပြီး activity ပြန်စရင် ပြမယ် ("Colours ✓ · Icons 25/25 · Sounds 3/3 · Clock ✓")။ မအောင်မြင်တဲ့ အပိုင်းကို "ပြန်ကြိုးစား" ခလုတ်နဲ့ ပြမယ် | G9။ Apply ပြီး ဘာဖြစ်သွားလဲ မသိရပါ | S | `ThemeStore.apply/ApplyResult`, `PackDetailActivity.apply`, `NxPage` |
| A2 | **"ဒီ pack က ဘာတွေ ပြောင်းမလဲ" နဲ့ pack info:** chip တစ်ခုချင်းမှာ ရင်းမြစ်ကို ပြမယ် (pack ကိုယ်ပိုင် / library `luffy` / မပါ)။ Version၊ author၊ အရွယ်အစား၊ built-in လား ဖိုင်လား ဆိုတာကိုလည်း ပြမယ် | Samsung "Description" pattern [S7]၊ G3၊ G4 | S | `PackDetailActivity`, `DataPacks` (manifest getter), strings `my`/`en` |
| A3 | **Search + tag + category chip:** Top bar မှာ search (en/my နာမည်၊ tag)။ Chip တွေ: Anime၊ မြန်မာ၊ Cute၊ Dark၊ Minimal၊ Colour။ Built-in တွေမှာ tag ထည့်ပြီး data pack ကတော့ manifest `tags` ကနေ ယူမယ် | G6၊ Xiaomi tag rule [S2]၊ catalogue ကြီးလာရင် မရှိမဖြစ် | S–M | `StoreActivity.home()`, `ThemeStore.builtInSpecs`, `DataPacks.spec`, `make_nxtheme.py --tags` |
| A4 | **Restore history:** နောက်ဆုံး look ၅ ခုကို banner thumb နဲ့ အချိန်နဲ့ Mine ထဲမှာ ပြမယ် | G8။ အခု ၁ ဆင့်ပဲ ရှိလို့ ၂ ခါ apply ရင် မူလ look ပျောက်ပါတယ် | S | `ThemeStore.snapshot/previous/restorePrevious` (JSON array), `StoreActivity.mineTab`, `PackDetailActivity.renderBar` |
| A5 | **"ကိုယ့် mix ကို သိမ်း":** အခု look (A ရဲ့ colour + B ရဲ့ icon + C ရဲ့ clock + D ရဲ့ sound) ကို နာမည်ပေးပြီး theme အဖြစ် သိမ်းမယ်။ Editor မှာ sounds နဲ့ clock ကိုလည်း ထည့်မယ် | G8။ Huawei "style combination" [S15] | S | `ThemeStore.save/current`, `EditorActivity.spec()`, `StoreActivity.mineTab` |
| A6 | **Banner နဲ့ thumbnail ကို ပြမယ့် အရွယ်အတိုင်း decode:** NX1 မှာ banner ကို inSampleSize 2 နဲ့ ဖတ်မယ်။ Import လုပ်ချိန်မှာ `thumb.webp` (270×584) ကို disk ပေါ် ထုတ်ထားမယ် | G12။ Memory ၄ ဆ လျော့ပြီး catalogue ကြီးလာရင်လည်း scroll ချောမွေ့မယ် | S | `DataPacks.bitmap/banner/import`, `StoreArt.banner` |
| A7 | **"၁၀ မိနစ် စမ်းကြည့်":** Apply လုပ်ပြီး notification မှာ Keep / Restore ပြမယ်။ ၁၀ မိနစ်ကြာရင် snapshot ကို အလိုလို ပြန်ထားမယ်။ မသိတဲ့ ရင်းမြစ်က pack မှာ default ဖွင့်ထားမယ် | Samsung/ColorOS/Huawei trial pattern [S9][S13][S18]၊ လုံခြုံရေး | S–M | `ThemeStore` (snapshot ရှိပြီး), `TrialReceiver` + AlarmManager အသစ်, `PackDetailActivity` |
| A8 | **Component browse row:** Lock clock style ၈ ခု (အခု seed နဲ့ preview၊ clock တစ်ခုတည်း apply)၊ Sounds (play/apply)၊ Wallpaper (pack art အားလုံး၊ home/lock/နှစ်ခုလုံး) | G6။ Samsung "My stuff" tab တစ်ခုချင်း [S7] | M | `StoreActivity` (row ဒါမှမဟုတ် tab), `LockClocks`, `SoundPacks`, `WallpaperActivity` |
| A9 | **Import error ကို ရှင်းရှင်း ပြ:** "Zip မဟုတ်ပါ"၊ "NX Themes version အသစ် လိုပါတယ်" စတာတွေကို မြန်မာလို ပြမယ် | Docs မှာ "no manifest.json" message မရှင်းဘူးလို့ မှတ်ထား | S | `DataPacks.import`, `PackImportActivity`, strings |

**အကြံပြုချက်:** A1–A6 ကို **NX Themes 2.15** တစ်ခုတည်းမှာ စုလုပ်ပါ။ A7 နဲ့ A8 ကို 2.16 မှာ လုပ်ပါ။

**အခြေအနေ (2026-11-28 ညနေ):** A1–A6 ကို code ထဲ ထည့်ပြီး build လုပ်ပြီးပါပြီ။
`outputs/NX-Themes-2.15.apk` (versionCode 28, sha256 `7d689a1e…7dae12`) ကို 2.14 နဲ့ platform cert တူတူ သုံးပြီး sign လုပ်ထားပါတယ်။ နောက်ဆုံး build မှာ UI ထဲက ရှင်းလင်းချက် စာတွေကို ဖယ်ပြီး label တွေကို တိုထားပါတယ်။
NX1 မှာ Wi-Fi adb နဲ့ install လုပ်ပြီး စမ်းပြီးပါပြီ (19:37–19:47)။ Commit မလုပ်ရသေးပါ။

**ဖုန်းမှာ စမ်းခဲ့တာ**

| စမ်းတာ | ရလဒ် |
|---|---|
| Store home | ✅ Search box နဲ့ chip (All, Anime, Myanmar, Cute, …) ပေါ်ပါတယ်။ Banner တွေ ကြည်ပါတယ် |
| Search "luffy" / "script" | ✅ Luffy pack နဲ့ Luffy icon set၊ Midnight Rouge နဲ့ Script font ကို တွေ့ပါတယ် |
| Myanmar chip | ✅ Mandalay၊ Bagan (၂ ခု) |
| Cypher pack page | ✅ "ဒီ pack က ပြောင်းမယ့် အရာများ" အပိုင်း ၉ ခု၊ "Built into NX OS" |
| Cypher apply (အရောင် + dark + font) | ✅ Activity ပြန်စပြီးလည်း ရလဒ် card ကျန်ပါတယ်: ✓ Colours, Wallpaper, Font Clean, Sounds 8/8, Clock Tech၊ ◐ Icons 24/25 |
| ဒီပုံစံကို သိမ်းရန် | ✅ "My look saved"၊ page မှာ Cypher set၊ Tech၊ "Made on this phone"။ စမ်းပြီး Customize → Delete နဲ့ ပြန်ဖျက်ထားပါတယ် |
| History | ✅ Erosensi (အခု) နဲ့ Naruto (2.14 snapshot ကို ပြောင်းယူထားတာ) |
| "Go back to erosensi" | ✅ Monet JSON၊ dark ပိတ်၊ ringtone/notify/alarm၊ UI sound၊ lock clock၊ state provider အားလုံး install မလုပ်ခင်က အတိုင်း **တစ်ထပ်တည်း** ပြန်ဖြစ် (၂ ကြိမ် စစ်ပါတယ်) |
| Fonts tab မှာ font ပြောင်း | ✅ (ပြန် build ပြီး) Activity ပြန်စပေမဲ့ Fonts tab မှာပဲ ဆက်ရှိပြီး "Soft applied" ကျန်ပါတယ် |
| Logcat | ✅ NX Themes ရဲ့ crash ဒါမှမဟုတ် error မရှိပါ |

**သိထားရန်:**
- Icons 24/25 ဖြစ်တာက `dev.nx1.overlay.iconpack.cypher.calculator` ကို ဒီ image မှာ ဖွင့်လို့ မရတာကြောင့်ပါ (2.14 ကတည်းက ရှိပြီးသားပါ)။
- Search ကို မြန်မာလို မစမ်းရသေးပါ (adb `input text` က ASCII ပဲ ရိုက်လို့ ရပါတယ်)။
- Bagan live picker flow ကို မစမ်းရသေးပါ။
- History ထဲမှာ စမ်းသပ်တုန်းက look တွေ ကျန်နေပါတယ်။

| # | ဘယ်မှာ ပြင်ထားလဲ |
|---|---|
| A1 | `ApplyState.kt` (အသစ်): apply work နဲ့ ရလဒ်ကို process အဆင့်မှာ ထားပါတယ်။ `PackDetailActivity.report/reportCard`: ✓ ◐ ✕ – နဲ့ "မအောင်မြင်တဲ့ အပိုင်းကို ထပ်စမ်းရန်" (history ထဲ မထည့်ပါ) |
| A2 | `PackDetailActivity.changes/aboutPack`: အပိုင်း ၉ ခုနဲ့ ရင်းမြစ်၊ version၊ author၊ size၊ description |
| A3 | `StoreSearch.kt` (အသစ်): en/my နာမည်၊ tag၊ icon set နာမည်နဲ့ font နာမည်ကို ရှာပါတယ်။ Category chip ၆ ခု ပါပါတယ်။ Built-in tag တွေ (`ThemeStore`)၊ manifest `tags` နဲ့ `make_nxtheme.py --tags/--description` |
| A4 | `ThemeStore.history/restore(index)`: ၅ ဆင့်ပါ။ Restore လုပ်ရင် အခု ပုံစံက ထိပ်ကို ရောက်ပါတယ်။ Dark mode နဲ့ wallpaper ရင်းမြစ်လည်း ပြန်ရပါတယ်။ 2.14 ရဲ့ snapshot ကို အလိုလို ပြောင်းယူပါတယ် |
| A5 | `ThemeStore.currentMix/saveMix`၊ Mine → "ဒီပုံစံကို သိမ်းရန်"။ Editor က sounds၊ clock နဲ့ pack Home icon ကို မဖျက်တော့ပါ |
| A6 | `DataPacks.bitmap(targetWidth)`၊ `StoreArt.banner`: banner ကို screen width အတိုင်း၊ icon ကို 96 dp အတိုင်း decode လုပ်ပါတယ်။ Disk thumbnail ကိုတော့ မလုပ်ရသေးပါ (decode sampling နဲ့ လုံလောက်ပါတယ်) |

ဘေးထွက် ပြင်ဆင်ချက်: Store မှာ ကိုယ်ပိုင် theme တစ်ခုက built-in icon ကို သုံးရင် grid ထဲမှာ ၂ ခါ ပေါ်တဲ့ bug ကို ပြင်ထားပါတယ် (`storePacks`)။

### အဆင့် B: Pack format v1.3 + creator kit (format ကို ထပ်တိုးရုံ၊ `"v":1` ကို မပြောင်း)

Importer က မသိတဲ့ key တွေကို ကျော်ပါတယ်။ ဒါကြောင့် field အသစ်တွေကို ထပ်တိုးရုံနဲ့ version ဟောင်းကလည်း pack အသစ်ကို ဖတ်နိုင်ပါတယ်။
`v` ကို breaking change ရှိမှပဲ 2 ပြောင်းပါ။

| # | ဘာလဲ | ဘာကြောင့် | Effort | ထိမယ့် နေရာ |
|---|---|---|---|---|
| B1 | **Manifest field အသစ်:** `description{en,my}`, `tags[]`, `author{name,contact}`, `license`, `changelog`, `minThemes` နဲ့ `preview/1..4.webp` (540×1168 = NX1 native) | G7၊ G14။ Xiaomi changelog rule [S2]။ တကယ့် screenshot preview | S | `DataPacks.FILES/spec`, `PackDetailActivity` (preview pager ရှေ့ဆုံး + full screen), `make_nxtheme.py` |
| B2 | **Icon v1.3:** Third-party နဲ့ Google kind ၇၈ မျိုးကို pack ထဲမှာ `icons/<kind>.png` အဖြစ် ထည့်ခွင့်ပြုမယ်။ Option အနေနဲ့ `icons/pkg/<package>.png` (appfilter ပုံစံ [S23]) ကိုလည်း ခွင့်ပြုမယ်။ Icon မပါတဲ့ app အတွက် `icons/mask.png` + tint fallback ထည့်မယ် | G4။ Xiaomi coverage rule [S2]။ Data pack ကလည်း library pack လို app အားလုံးကို ဆွဲနိုင်ဖို့ | M | `DataPacks.ICON_KINDS` (gen_dart ကနေ kind list ထုတ်)၊ `StateProvider.openFile` whitelist၊ `nx_icons.dart` (`NxAppIcon` override က third-party kind အတွက် `nxPackIcons` ကို အရင် ကြည့်)၊ `make_nxtheme.py`၊ Python art ကနေ PNG ထုတ်တဲ့ tool။ **NX Home release တစ်ခု လိုပါတယ်** |
| B3 | **Creator kit:** `FORMAT.md` (spec တစ်ခုတည်း)၊ `make_nxtheme.py --check` (size၊ icon coverage %၊ lock art ပေါ်က clock contrast၊ ogg `TITLE` tag၊ စုစုပေါင်း size)၊ `--push` (adb import)၊ template folder၊ contact sheet preview | G11။ Huawei auto-review + one-click sync [S16] | S–M | `work/nx-theme-pro/make_nxtheme.py`, `work/nx-icons-thirdparty/preview.py` ကို ပြန်သုံး |
| B4 | **Signed pack:** `META/files.sha256` + Ed25519 signature။ NX Themes ထဲမှာ ယုံကြည်ရတဲ့ publisher key တွေကို ထည့်ထားမယ်။ UI မှာ "NX မှ စစ်ပြီး" / "မသိတဲ့ ရင်းမြစ်" (= A7 trial ကို default ဖွင့်) ပြမယ် | G5။ Online catalogue မလုပ်ခင် မဖြစ်မနေ လိုပါတယ် | M | `DataPacks.import`, `PackDetailActivity`, `make_nxtheme.py --sign` |
| B5 | **Built-in pack တွေကို `.nxtheme` ပြောင်း** (plan အဆင့် 7): Built-in pack တွေကို APK assets ဒါမှမဟုတ် `/product/etc/nx/themes/` ထဲမှာ ဖိုင်အဖြစ် ထားမယ်။ Pack အလိုက် ရေးထားတဲ့ code (`illustratedPair`၊ LiveWallpaper class ၈ ခု၊ `BANNERS`၊ `forPack`၊ `previewIcons`) ကို ဖယ်မယ်။ `live.json` engine v2 (layer၊ parallax၊ sprite frame) လိုပါတယ်။ Bagan/Luffy effect တွေနဲ့ တူအောင် စစ်ရပါမယ် | G1။ Code လမ်းကြောင်း တစ်ခုတည်း ဖြစ်မယ်၊ built-in pack တွေကိုလည်း ဖိုင်နဲ့ update လို့ ရမယ် | L | `DataPacks`, `ThemeStore`, `PackLiveWallpaper`, `AndroidManifest.xml`, `build_nx_system.py`။ **Super** |

### အဆင့် C: Online catalogue (owner ဆုံးဖြတ်ပြီးမှ)

| # | ဘာလဲ | ဘာကြောင့် | Effort | ထိမယ့် နေရာ |
|---|---|---|---|---|
| C1 | **Static catalogue (server code မလို):** Static hosting ပေါ်မှာ `index.json` (id, version, size, sha256, tags, thumb URL) + thumb/banner ပုံတွေ တင်မယ်။ Store မှာ "Online" section ထည့်မယ်။ Download → sha256 + signature (B4) စစ် → ပုံမှန် import။ Size ပြမယ်။ Wi-Fi ပဲ သုံးတဲ့ option ထည့်မယ်။ Account နဲ့ telemetry မထည့်ပါ | G5။ Pack တွေကို flash မလိုဘဲ ဖြန့်ဝေ | M–L | `CatalogClient` အသစ်၊ `INTERNET` permission (အခု မရှိ)၊ `StoreActivity`, `DataPacks.import` ကို ပြန်သုံး |
| C2 | **Update:** Catalogue version နဲ့ နှိုင်းယှဉ်ပြီး "Update" badge နဲ့ changelog ပြမယ်။ Option အနေနဲ့ ရက်တိုင်း JobScheduler နဲ့ စစ်မယ် | Samsung/Xiaomi update flow [S8][S2] | S (C1 ပြီးရင်) | `CatalogClient`, `StoreActivity.mineTab` |
| C3 | **Rating / like / download count:** Server (ဒါမှမဟုတ် third-party backend) နဲ့ abuse ကို ကိုင်တွယ်တာ လိုပါတယ်။ အစားထိုးနည်း: "Editor's picks"၊ static host ရဲ့ download count၊ ဖုန်းပေါ်က favourite | ကြီးတဲ့ store တွေမှာ ရှိပေမဲ့ NX မှာ user နည်းသေးပါတယ် | L / ကျော်ထားနိုင် | Server + `StoreActivity` |
| C4 | **Creator submission နဲ့ review rule:** Xiaomi rule တွေကို ယူသုံးမယ် (နာမည်၊ tag၊ changelog၊ IP/copyright၊ real device test၊ lock screen မှာ URL မထည့်ရ [S2])။ Submit လုပ်တာကို GitHub PR ဒါမှမဟုတ် ဖိုင်ပို့တာနဲ့ လုပ်မယ် | Community pack လက်ခံမယ်ဆိုရင် | S (doc) | `work/nx-themes-store/REVIEW-RULES.md` |

### အဆင့် D: System အနက်ပိုင်း (super flash၊ အန္တရာယ် ရှိ)

| # | ဘာလဲ | ဘာကြောင့် | Effort | ထိမယ့် နေရာ |
|---|---|---|---|---|
| D1 | **System icon အတွက် pack APK:** `hasCode=false` resource-only RRO APK ကို NX Themes က PackageInstaller နဲ့ install လုပ်ပြီး ဖွင့်မယ်။ **E3 စမ်းသပ်ချက် အရင်လိုပါတယ်:** `/data` ထဲက NX key နဲ့ sign လုပ်ထားတဲ့ RRO ကို platform-signed target app တွေအတွက် ဖွင့်လို့ ရလား။ အစားထိုး: super ထဲမှာ generic "icon style" library (shape + tint) ထည့်ထားမယ် | G3။ Samsung/Xiaomi က theme ကို APK/module အဖြစ် ထုတ်ပါတယ် [S10][S1] | L | `FabricatedIcons.kt`, `IconPacks`, PackageInstaller, overlay policy |
| D2 | **Library ကို ချဲ့:** Pack နာမည်နဲ့ မချိတ်တဲ့ generic UI sound နဲ့ haptic style တွေ၊ lock clock style အသစ်တွေ၊ **မြန်မာစာ ပါတဲ့ font style** (OFL license ရှိတဲ့ Padauk / Noto Sans Myanmar အမျိုးမျိုး) | G2။ Data pack တွေက ပိုရွေးနိုင်မယ်။ မြန်မာ user အတွက် ထူးခြားချက် ဖြစ်မယ် | M (flash တစ်ခါစီ) | `work/nx-sounds`, `work/nx-fonts/build_font_overlays.py`, `SoundPacks`, `FontStyles`, `LockClocks` |
| D3 | **Pack အလိုက် charging clock (AOD အစားထိုး):** `NxClockDream` က pack ရဲ့ clock style၊ seed နဲ့ art ကို state provider ကနေ ဖတ်မယ် | Samsung/Huawei မှာ AOD ကို သီးသန့် ရောင်းပါတယ် [S7]။ NX1 မှာ AOD မရှိပါ | M | `nx_quickstep/.../NxClockDream`, `StateProvider` (clock, seed, pack ထုတ်ပေး) |
| D4 | **Lock clock plugin APK (1b) နဲ့ pack ပုံစံ charging animation (2b)** | `OS-THEME-FEATURES-PLAN.md` အဆင့် D | L | SystemUI plugin, dex retarget |
| D5 | **Quickstep ထဲက theme စာမျက်နှာ အဟောင်းကို ဖယ်ပြီး NX Themes ဆီ လွှဲ** | G13 | S (flash လို) | `nx_quickstep/.../NxSettingsActivity.kt`, `NxThemesActivity.kt` |

### အကျဉ်း: ဘယ်အစဉ်နဲ့ လုပ်မလဲ

1. **2.15:** A1–A6 (APK ပဲ၊ အန္တရာယ် နည်း)။
2. **2.16:** A7, A8 + B1, B3 (format ကို ထပ်တိုး + creator kit)။
3. **NX Home 0.20 + Themes 2.17:** B2 (data pack icon ကို app အားလုံးအထိ)။
4. **ဆုံးဖြတ်ချက် ယူပြီးမှ:** B4 → C1 → C2 (online)။ မဟုတ်ရင် local-only ဆက်သွားမယ်။
5. **Flash တစ်ခါတည်းမှာ စုလုပ်:** B5, D2, D3, D5။ D1 နဲ့ D4 ကို E3 စမ်းသပ်ချက်အရ ဆုံးဖြတ်မယ်။

---

## ၄. Owner ဆုံးဖြတ်ရမယ့် မေးခွန်းများ

1. **Online catalogue လုပ်မလား၊ local-only ဆက်ထားမလား။** Online လုပ်ရင် NX Themes မှာ `INTERNET` permission ထည့်ရပါမယ် (အခု offline သက်သက် ဖြစ်ပါတယ်)။
   ဘယ်မှာ host လုပ်မလဲ (GitHub Releases/Pages၊ ကိုယ်ပိုင် domain၊ …)။
2. **Server လိုလား။**
   - Static ဖိုင် (C1, C2) ဆိုရင် server code မလိုပါ။
   - Rating၊ like၊ account၊ creator upload ဆိုရင် server လိုပါတယ် (C3)။
   - ဘယ်အဆင့်အထိ လိုချင်လဲ။
3. **Pack ကို ဘယ်သူ လုပ်မလဲ။** Owner တစ်ယောက်တည်းလား၊ community creator တွေပါ လက်ခံမလား။ လက်ခံရင် signing key၊ review rule (C4) နဲ့
   "မသိတဲ့ ရင်းမြစ်" ကို ဘယ်လို ကိုင်တွယ်မလဲ ဆုံးဖြတ်ရပါမယ်။
4. **Copyright ရှိတဲ့ character တွေ** (Naruto၊ Luffy/One Piece)။ ကိုယ့်ဖုန်းမှာ သုံးတာ ပြဿနာ မရှိပေမဲ့ online မှာ အများကို ဖြန့်ရင် အန္တရာယ် ရှိပါတယ်
   (Xiaomi review rule က ခွင့်မရတဲ့ IP ကို တားပါတယ် [S2])။ ဒီ pack တွေကို built-in အဖြစ်ပဲ ထားမလား၊ ကိုယ်ပိုင် character
   (Mow Mow၊ Panda လိုမျိုး) ကိုပဲ online မှာ တင်မလား။
5. **အခမဲ့ပဲလား။** (အခမဲ့လို့ ယူဆထားပါတယ်။ ဒါကြောင့် trial ကို ငွေကြေးအတွက် မဟုတ်ဘဲ လုံခြုံရေးအတွက်ပဲ ထားပါတယ်)
6. **"၁၀ မိနစ် စမ်းကြည့်" (A7) ကို လိုချင်လား။** မသိတဲ့ ရင်းမြစ်က pack မှာ default ဖွင့်ထားမလား။
7. **Data pack ရဲ့ system app icon။** Library icon ပဲ သုံးတာကို လက်ခံမလား၊ ဒါမှမဟုတ် pack APK (D1, E3 စမ်းသပ်ချက်) မှာ အချိန်ပေးမလား။
8. **Font:** Pack တွေမှာ မြန်မာစာ font ပါချင်လား။ ဘယ် font ကို သုံးမလဲ (license ကို စစ်ရပါမယ်)။
9. **Built-in → `.nxtheme` (B5)။** Super flash လိုပါတယ်။ နောက် flash မှာ ထည့်မလား။
10. **ဘာသာစကား:** Pack description မှာ မြန်မာလို မဖြစ်မနေ ပါရမလား။ English ကော optional ပဲလား။

---

## ၅. ရင်းမြစ်များ

**NX ထဲက ဖိုင်များ:**
- `nx_themes/app/src/main/kotlin/dev/nx1/themes/{ThemeStore,DataPacks,StoreActivity,PackDetailActivity,IconPacks,SoundPacks,LockClocks,FontStyles,EditorActivity,SoundsActivity,StoreArt}.kt`
- `nx_themes/app/src/main/AndroidManifest.xml`
- `nx_home/lib/nx_icons.dart`
- `work/nx-theme-pro/{THEME-PACKS-AS-DATA.md, OS-THEME-FEATURES-PLAN.md, theme-store-ux.md, make_nxtheme.py}`
- `work/nx-icons-thirdparty/README.md`
- `git log --oneline -- nx_themes` (a0c61ebb → 0e29de3f)

**Web:**
- [S1] Xiaomi Themes designer guide (package directory, Theme Editor): https://zhuti.designer.intl.xiaomi.com/tutorial/guide/
- [S2] Xiaomi Themes Review Guidelines (80 MB, tag, changelog, coverage, ban rule): https://zhuti.designer.intl.xiaomi.com/tutorial/audit/
- [S3] Xiaomi Themes in-app purchase notice (device ၅ လုံး၊ refund မရ): https://thm.market.intl.xiaomi.com/thm/privacy/en_US.html
- [S5] HyperOS 3 themes, 10,000+: https://gadgets.beebom.com/news/xiaomi-hyperos-3-themes-launched-india
- [S6] HyperOS theme ကို အပြည့် apply ပြီးမှ ပြင်ဖို့ အကြံ: https://dtptips.com/how-to-get-the-new-hyperos-3-0-style-control-center-on-your-xiaomi-phone-theme-crying-verse
- [S7] Samsung: What changes are applied with Galaxy Themes: https://www.samsung.com/sg/support/apps-services/what-changes-are-applied-with-galaxy-themes
- [S8] Samsung: check and update purchased themes: https://www.samsung.com/ie/support/apps-services/how-can-i-check-and-update-purchased-themes
- [S9] Samsung: change the theme and icons (trial, undo မရ, icon limit): https://www.samsung.com/us/support/answer/ANS10001905
- [S10] Galaxy Themes Studio overview: https://developer.samsung.com/galaxy-themes/overview.html
- [S11] PhoneArena 2018: 10-minute paid trials: https://www.phonearena.com/news/Samsung-might-have-backtracked-on-a-controversial-recent-policy_id112150
- [S12] Samsung: How to become a themes designer (1440×3040): https://developer.samsung.com/sdp/blog/en-us/2020/02/07/how-to-become-a-samsung-mobile-ui-themes-designer
- [S13] ColorOS paid themes + "Try Out": https://www.mobigyaan.com/coloros-no-longer-offers-free-themes-fonts
- [S14] realme theme store modules / "free": https://www.realme.com/in/support/kw/doc/2068415
- [S15] HUAWEI Themes (content, combinations, categories, developer steps): https://consumer.huawei.com/sg/mobileservices/themes
- [S16] Huawei Theme Studio: https://developer.huawei.com/consumer/en/huawei-theme-studio/
- [S17] Huawei Theme Studio codelab: https://developer.huawei.com/consumer/en/codelab/theme/
- [S18] Huawei Themes trial function (EMUI 10): https://consumer.huawei.com/en/support/content/en-us00748307
- [S19] .HWT file format (zip): https://fileinfo.com/extension/hwt
- [S20] Android 16 icon shapes (Wallpaper & style → Icons): https://www.androidauthority.com/android-16-best-new-trick-icon-shape-themes-3622140/
- [S21] Nothing monochrome icon pack: https://9to5google.com/2023/07/20/nothing-phone-2-monochrome-icon-pack/
- [S22] Samsung free-theme 14-day trials (later reversed): https://www.androidcentral.com/samsung-will-limit-free-device-themes-14-day-trials-android-pie, https://www.sammobile.com/2018/12/20/samsung-backtracked-time-limit-free-galaxy-themes/
- [S23] Lawnchair icon pack docs (appfilter.xml, drawable.xml): https://docs.lawnchair.app/developers/concepts/icon-packs
- [S24] Android `FabricatedOverlay` / `OverlayManagerTransaction` (API 34): https://developer.android.com/reference/android/content/om/FabricatedOverlay, https://developer.android.com/reference/android/content/om/OverlayManagerTransaction

**စစ်လို့ မရခဲ့တာ:**
- Xiaomi နဲ့ ColorOS ရဲ့ trial ကြာချိန်။
- Store တွေရဲ့ rating UI။
- OPPO designer portal။
- `.mtz` နဲ့ `.hwt` ရဲ့ အတိအကျ schema။

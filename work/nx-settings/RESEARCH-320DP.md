# NX Settings: 320 dp ဖုန်းအတွက် ပြန်လည် research (2026-11-25)

ဖုန်း: BLUEFOX NX1, 540×1168 px, 270 dpi → **320 × 584 dp**, font scale 1.0, en-US, dark theme, pack = erosensi (Classic font)။
Settings ရဲ့ home row ၁၈ ခုလုံးကို ဖွင့်ပြီး အပေါ်နဲ့ တစ်ခါ scroll ဆင်းပြီး screenshot ရိုက်ခဲ့ပါတယ် (`crawl.py`)။
ပြီးခဲ့တဲ့ S1–S4 (NX home, NX glyph, 24 dp card, ခေါင်းစဉ်ကြီး) ပြီးပြီး super ထဲမှာ ပါပြီးသားပါ။

## ဘာကြောင့် 320 dp က အရေးကြီးလဲ

- ပုံမှန် Android ဖုန်းတွေက 360–412 dp ပါ။ Pixel Settings (Material 3 Expressive) ကို အဲဒီ အကျယ်အတွက် ညှိထားပါတယ်။
- 320 dp မှာ card margin (12+12) နဲ့ row padding (16+16) ကို နုတ်ရင် စာအတွက် **~250 dp** ပဲ ကျန်ပါတယ်။
  Icon (24 dp + 16 dp ကွာ) ပါရင် ~210 dp၊ two-target row (divider + switch) ပါရင် ~140 dp ပဲ ကျန်ပါတယ်။
- iPhone SE (1st gen, 320 pt) က ဒီအကျယ်နဲ့ အတူတူပါ။ iOS က row တွေကို တစ်ကြောင်းတည်း (title + value ညာဘက်) ထားပြီး
  ရှင်းပြချက်ကို group ရဲ့ အောက်မှာ (footer) ထားလို့ ကျဉ်းတဲ့ screen မှာ ရှင်းပါတယ်။
- Material 3 list: တစ်ကြောင်း 56 dp၊ နှစ်ကြောင်း 72 dp၊ သုံးကြောင်း 88 dp၊ အနည်းဆုံး touch target 48 dp၊ ဘေး padding 16 dp။
  Compact width (<600 dp) မှာ ဘေး margin ကို 16 → 12 dp လျှော့ခွင့်ရှိပါတယ်။
- Samsung One UI: ခေါင်းစဉ်ကြီး (တစ်ဖက်လက်နဲ့ ကိုင်ရလွယ်)၊ group နည်းနည်း၊ summary တိုတို။

## တစ်ခုလုံးမှာ တွေ့တဲ့ ပြဿနာ (G)

| # | ပြဿနာ | သက်သေ | ဘယ်လို ပြင်မလဲ |
|---|---|---|---|
| G1 | **Font ရောနေ** | Pack font (Classic = serif) ကို သုံးထားရင် row title က sans၊ section header၊ summary တချို့၊ button၊ "Developer options" က serif ဖြစ်နေပါတယ် | Font overlay က `config_headline/bodyFontFamily` ၄ ခုပဲ ပြောင်းပါတယ်။ Settings expressive row တွေက ကိုယ်ပိုင် family သုံးပါတယ်။ Settings/SettingsLib text appearance တွေကို pack font ညွှန်အောင် overlay ထပ်လုပ်မလား၊ Settings မှာ NX sans ပဲ ထားမလား ဆုံးဖြတ်ရမယ် |
| G2 | **Dark mode မညီ** | Wallpaper row က ဖွင့်တဲ့ Theme Store နဲ့ NX1 hub က အလင်းပဲ။ Home ရဲ့ search bar က အမည်းတုံးကြီး | NX Themes/NX Setup မှာ dark palette၊ `SearchBarStyle` နဲ့ search bar အရောင်ကို overlay |
| G3 | **ကျဉ်းလို့ စာကြောင်းခွဲ** | Two-target row (Adaptive brightness, Storage manager, Dark theme) မှာ title ၂ ကြောင်း ဖြစ်။ Summary အများစု ၃ ကြောင်း | `two_target_min_width`၊ divider padding၊ card margin 12→8 dp၊ row padding 16→14 dp (dimen overlay)။ ရှည်တဲ့ summary တွေကို တိုအောင် string overlay |
| G4 | **Icon ဘာသာစကား ၂ မျိုး** | Home မှာ NX glyph၊ အတွင်းစာမျက်နှာ (Network, Storage, System …) မှာ stock icon၊ Accessibility မှာ stock အရောင်စုံ icon | ဒုတိယ အဆင့် glyph set (~40 ခု) ကို S2 ပုံစံအတိုင်း |
| G5 | **Button ပုံစံ** | Safety: "OPEN EMERGENCY INFORMATION" က စာလုံးကြီး + serif နဲ့ ၂ ကြောင်း | `ActionPrimaryButton` style overlay (textAllCaps false, sans) |
| G6 | **NX1 hub ဘာသာ** | System ဘာသာ English ဖြစ်ပေမဲ့ hub က မြန်မာလိုပဲ ပြ | NX Setup strings (values / values-my) ကို စစ်ရမယ် |
| G7 | **Pack အရောင် မလိုက်** | Settings icon နောက်ခံတွေက NX pastel ပုံသေ | Monet color (`@android:color/system_accent1_*`) နဲ့ icon tint |

## စာမျက်နှာ တစ်ခုချင်း

| စာမျက်နှာ | အခြေအနေ | ပြင်ရမယ့်အချက် | ဦးစားပေး |
|---|---|---|---|
| Home | NX1 card၊ group ၆ ခု၊ NX glyph | Search bar dark (G2)၊ font (G1)၊ pack အရောင် (G7) | 2 |
| NX1 hub | Card ကြီး၊ spec tile ၄ ခု | Dark mode နဲ့ ဘာသာ (G2, G6)၊ "NX OS 1.2" version | 2 |
| Network & internet | ကောင်းပါတယ် | Stock icon (G4) | 3 |
| Connected devices | ကောင်းပါတယ် | — | — |
| Display | Brightness, Lock, Appearance | Adaptive brightness / Dark theme ၂ ကြောင်း (G3) | 2 |
| Wallpaper | Theme Store ကို ဖွင့် | Store dark mode (G2) | 2 |
| **Sound & vibration** | **"Phone ringtone" နဲ့ "Notification sound" row ပျောက်** | Haptic flag (`config_ringtoneVibrationSettingsSupported`) ဖွင့်ရင် `PhoneRingtonePreferenceController` နဲ့ `NotificationRingtonePreferenceController` က row ကို ဖျောက်ပါတယ်။ ဒီ build မှာ အစားထိုး row မရှိပါ | **1** |
| Notifications | ကောင်း | Summary ရှည် (G3) | 3 |
| Modes | ကောင်း | — | — |
| Apps | NX icon နဲ့ ကောင်း | — | — |
| Battery | ကောင်း | — | — |
| Storage | ကောင်း | Storage manager two-target (G3) | 3 |
| Security & privacy | Screen lock မရှိလို့ "Device may be at risk" | (stock အတိုင်း မှန်ပါတယ်) | — |
| Location | ကောင်း | — | — |
| Safety & emergency | Button ပုံစံ ဆိုး | G5 | 2 |
| System | ကောင်း | Font (G1) | 3 |
| Accessibility | Stock အရောင်စုံ icon | G4 | 3 |
| Passwords / Accounts | စာမျက်နှာ ဗလာ | — | — |

## ပြင်ဆင်မယ့် အဆင့်များ (တစ်ခုချင်း, တစ်ခုပြီးတိုင်း ဖုန်းမှာ စစ်)

| အဆင့် | အကြောင်း | ကိရိယာ | Flash |
|---|---|---|---|
| **S6** | Ringtone row ပြန်ရ: Sound စာမျက်နှာမှာ "Ringtones" row → NX Themes "Sounds" စာမျက်နှာ (ringtone / notification / alarm ကို pack + system အသံ အားလုံးထဲက ရွေး၊ haptic pattern ပါ) | NX Themes activity + Settings RRO (`sound_settings` XML) | မလို |
| S7 | 320 dp density pass: margin၊ padding၊ two-target၊ search bar အမြင့် | Settings RRO dimen | မလို |
| S8 | Font ညီအောင် (G1) နဲ့ button (G5) | Settings RRO style / font RRO | Font RRO (static) ဆိုရင် လို |
| S9 | Dark mode: Theme Store၊ NX1 hub၊ search bar | NX Themes, NX Setup, Settings RRO | မလို |
| S10 | ဒုတိယ အဆင့် NX glyph (G4) | Settings RRO drawable | မလို |
| S11 | Pack အရောင် လိုက် (G7) | Settings RRO color | မလို |

NX Settings RRO (1.7) က `isStatic="false"` ဖြစ်ပြီး Settings လိုပဲ platform key နဲ့ sign ထားလို့ **adb install နဲ့ update လုပ်လို့ ရပါတယ်**။
ဒါကြောင့် အဆင့်တိုင်းကို ဖုန်းမှာ ချက်ချင်း စမ်းနိုင်ပြီး၊ အားလုံးပြီးမှ super ထဲ တစ်ခါတည်း ထည့် flash လုပ်ပါမယ်။

## S6 ရလဒ် (NX Themes 2.11 + NX Settings 1.8, 2026-11-25) ✅

- **Settings → Sound & vibration → Sound patterns** မှာ "Ringtones & vibration" row (မြန်မာ: "Ringtone နဲ့ တုန်ခါမှု") ပါလာပါပြီ။
  - `res/xml/sound_settings.xml` ကို stock အတိုင်း (`xmltree2xml.py` နဲ့ binary XML ကနေ ပြန်ထုတ်, stock copy: `stock-sound_settings.xml`)
    overlay လုပ်ပြီး row တစ်ခုပဲ ထည့်ပါတယ်။ Key, controller တွေ မပြောင်းပါ။
  - Overlay ထဲက XML က overlay ရဲ့ ကိုယ်ပိုင် string ကို မဖတ်နိုင်ပါ (`@-2147090429` လို့ ပေါ်)။ ဒါကြောင့် Settings ထဲက
    မသုံးတဲ့ `string/sound_category_call_ringtone_vibrate_title` ကို ခေါင်းစဉ်အဖြစ် သုံးပြီး overlays.xml က `nx_sounds_title` ကို ညွှန်ပါတယ်။
  - Converter က framework နာမည်ကို SDK ကနေ ရှာမိလို့ icon မှားခဲ့ပါတယ် (alarm → `ic_bt_pointing_hid`)။ ဖုန်းရဲ့
    `framework-res-target.apk` နဲ့ ရှာ/link လုပ်အောင် ပြင်ပြီးပါပြီ (`build.sh` က android.jar အစား အဲဒါကို သုံး)။
- **NX Themes `SoundsActivity`** (`dev.nx1.action.SOUNDS`):
  - Ringtone / Notification / Alarm: RingtoneManager ရဲ့ အသံ အားလုံး (pack အသံ ♪ နဲ့ ထိပ်ဆုံး၊ data pack အသံက "· pack နာမည်")၊
    ရွေးရင် preview ဖွင့်၊ "Use" နှိပ်မှ သတ်မှတ်။ Ringtone ပြောင်းရင် vibration pattern ကို ဆက်ထား။
  - Ring vibration: "Standard" + pack pattern ၁၀ ခု၊ ရွေးရင် တစ်ပတ် တုန်ပြ။ `vibration_uri` ကိုပဲ ပြောင်း။
- ဖုန်းမှာ စမ်းပြီး: row → page ပွင့်၊ picker၊ Cancel (setting မပြောင်း)၊ Luffy pattern (`…/luffy.ahv`, preview 1726 ms) → erosensi ပြန်၊
  ringtone cache မပြောင်း၊ Settings home မပြောင်း။
- တွေ့ပြီး ပြင်ခဲ့တာ: `VIBRATE` permission မပါလို့ dialog ပိတ်ရင် crash (`cancelVibrate`)။
- ကျန်တာ: Sounds page က အလင်းပဲ (S9)၊ ခေါင်းစဉ် ၂ ကြောင်း (S7/S9)။ Super ထဲ မထည့်ရသေးပါ (data update နဲ့ပဲ ရှိ)။

## S7 ရလဒ် (NX Settings 1.9, 2026-11-26) ✅

ဖုန်းမှာ တိုင်းထားတာ (px ÷ 1.6875 = dp)။ ပြောင်းခဲ့တာ:

| အရာ | Stock | NX | ဘယ်လို |
|---|---|---|---|
| Row card အတွင်း padding | 16 dp (screen edge ကနေ 32) | **12 dp** (28) | `settingslib_round_background*` drawable ၁၂ ခု (padding 32 → 28) |
| Two-target divider ဘေး | 16 + 12 dp | **8 + 8 dp** | `ExpressiveTwoTargetDividerStyle` (`style2xml.py`) |
| Volume slider row | 32 dp (code) | 28 dp | `preference_volume_slider` layout, title/slider နဲ့ icon ကို −4 dp margin |
| Search bar | 72 dp, 20 sp | **56 dp, 18 sp** | `search_bar_min_height`, `search_bar_text_size` |

- Two-target row ရဲ့ စာအကျယ် 251 → 285 px ဖြစ်လို့ "Adaptive brightness" က တစ်ကြောင်းတည်း ဖြစ်သွားပါပြီ။
- Card margin (16 dp) ကို မပြောင်းပါ။ 12 dp ကိုလည်း စမ်းခဲ့ပါတယ် (`Theme.SettingsBase.Expressive` ရဲ့ `listPreferredItemPaddingStart`)။
  - Row card တွေ၊ home နဲ့ search bar က 12 dp ဖြစ်သွားပါတယ်။
  - ဒါပေမဲ့ layout ကနေ ဒီ attr ကို ဖတ်တဲ့ အစိတ်အပိုင်းတွေက 16 dp မှာပဲ ကျန်ပါတယ်: category header၊ main switch bar (Use location)၊ card row (Free up space)။
  - Base theme ၂ ခုကို override လုပ်လည်း မပြောင်းပါ။ Safety Center (Security & privacy) ကလည်း Settings မဟုတ်လို့ overlay လုပ်လို့ မရပါ။
  - အဲဒါကြောင့် margin ကို မထိဘဲ card အတွင်း padding ကို လျှော့ပါတယ်။ စာ နေရာက အတူတူ ရပြီး အားလုံး တန်းညီပါတယ်။
- Row padding ကို code (`SettingsPreferenceGroupAdapter.updateBackground`) က ၂ နည်း သတ်မှတ်ပါတယ်:
  - Expressive row: background drawable ရဲ့ padding ကို ယူပါတယ်။
  - တခြား row: `settingslib_expressive_space_small1` ကနေ ယူပါတယ်။ Volume slider က ဒီ အမျိုးအစားပါ။
- `homepage_preference_min_height` (88 sp) ကို လျှော့ကြည့်ပေမဲ့ home row က စာ ၂ ကြောင်းကြောင့် 72 dp ရှိပြီးသားဖြစ်လို့ ဘာမှ မပြောင်းပါ။ ဒါကြောင့် ပြန်ဖြုတ်ပါတယ်။
- ဖုန်းမှာ စစ်ခဲ့တဲ့ စာမျက်နှာ:
  - Home၊ Network၊ Connected devices၊ Display၊ Sound၊ Notifications၊ Modes၊ Apps၊ Battery
  - Storage၊ Security၊ Location၊ Safety၊ System၊ Accessibility
  - အားလုံး မပျက်ပါ။
- ကိရိယာ:
  - `style2xml.py` (style ကို overlay source အဖြစ် ကူးပြီး item တချို့ ပြောင်း)
  - `xmltree2xml.py` ကို enum နာမည် ပြန်ပြောင်းအောင် ပြင်ထားပါတယ် (gravity, orientation, layout_*, visibility …)။
- ကျန်တာ:
  - Icon ပါတဲ့ two-target row ("Storage manager") က ၂ ကြောင်း ဖြစ်နေတုန်းပါ (icon 40 dp ကြောင့်)။
  - Summary ရှည်တာတွေကို string နဲ့ တိုအောင် လုပ်တာက နောက်မှ လုပ်ပါမယ်။

## S8 ရလဒ် (NX Settings 1.10 + NX Themes 2.12 + font companion ၄ ခု, 2026-11-26) ✅

**G1 font ရောနေတာ**
- အကြောင်းရင်း: Settings ရဲ့ expressive စာလုံး style (`TextAppearance.SettingsLib.*`, ၃၀ ခု) တွေက font family ကို
  `variable-title-medium` စသဖြင့် ကိုယ်တိုင် နာမည်ပေးထားပါတယ်။ NX font overlay က framework ရဲ့ `config_*FontFamily` ၄ ခုကိုပဲ
  ပြောင်းလို့ category header၊ home summary၊ search bar ကပဲ pack font ကို လိုက်ပြီး row title တွေက stock ကျန်ပါတယ်။
- ပြင်ပုံ: font တစ်မျိုးချင်းအတွက် Settings companion RRO `dev.nx1.overlay.font.<style>.settings` (category
  `dev.nx1.font.settings`) ကို `work/nx-fonts/build_font_overlays.py` က ထုတ်ပါတယ်။
  - Display/Headline → headline family၊ Title/Label/Body → body family။ Emphasized → weight 600၊ Title/Label → 500။
  - Body font မပြောင်းတဲ့ style (Soft, Script) ဆိုရင် Title/Body ကို stock အတိုင်း ထားပြီး Display/Headline ကိုပဲ ပြောင်းပါတယ်။
  - `settingslib_config_headlineFontFamily` ကိုလည်း headline family ညွှန်ပါတယ်။
  - Style ကူးတာက `style2xml.render()` ကို ပြန်သုံးပါတယ်။
- NX Themes `FontStyles.syncSettings`: font ပြောင်းတိုင်း (`ThemeStore.apply`, `restorePrevious`) companion ကို
  `setEnabledExclusiveInCategory` နဲ့ ဖွင့်ပြီး Default ဆိုရင် အားလုံး ပိတ်ပါတယ်။
  - Package visibility ကြောင့် `<queries>` ထဲ companion ၄ ခု ထည့်ရပါတယ် (မထည့်ရင် ဘာ error မှ မပြဘဲ ဘာမှ မလုပ်ပါ)။
- Font pack မရွေးထားရင် Settings က stock font အတိုင်းပါပဲ (companion အားလုံး ပိတ်)။
- Home ခေါင်းစဉ်ကြီး "Settings" (S4 layout) ကို `sans-serif-medium` ပုံသေ အစား `@*android:string/config_headlineFontFamilyMedium` ညွှန်ပါတယ်။
  Default မှာ အရင်အတိုင်းပဲ ဖြစ်ပါတယ်။
- ဖုန်းမှာ စမ်းပြီး (lab: `am broadcast -n dev.nx1.themes/.FrroLabReceiver -a dev.nx1.themes.FONT_SET --es target <style>`):
  Default → Clean → Soft → Classic။ Companion တစ်ခုပဲ ဖွင့်ထားပြီး Display စာမျက်နှာ တစ်ခုလုံး font တစ်မျိုးတည်း ဖြစ်ပါတယ်။
  Soft/Script မှာ စာမျက်နှာ ခေါင်းစဉ်က framework ActionBar title (body font) ကို လိုက်လို့ stock ကျန်ပါတယ်။ တခြား app တွေလည်း ဒီအတိုင်းပါ။
- Serif (Classic) က ပိုကျယ်လို့ "Adaptive brightness" ၂ ကြောင်း ပြန်ဖြစ်ခဲ့ပါတယ်။ Row စာရဲ့ နောက်က padding
  (`ExpressivePreferenceTextFrameStyle` paddingEnd) ကို 16 → 8 dp လျှော့ပြီး တစ်ကြောင်းတည်း ပြန်ဖြစ်ပါပြီ။

**G5 button**
- `ActionPrimaryButton`: all caps ဖြုတ်ပြီး 14 sp (Material 3 label) ဖြစ်ပါတယ်။
- Safety & emergency ရဲ့ `more_settings_button` layout မှာ 16 dp margin ထပ်ပါနေလို့ ဖြုတ်ပြီး padding 12 dp ထားပါတယ်။
  "Open Emergency information" က card တွေနဲ့ တန်းညီပြီး တစ်ကြောင်းတည်း ဖြစ်ပါပြီ။

**ကျန်တာ**
- Super ထဲ ထည့်ရင် `build_nx_system.py` မှာ NX Themes 2.12 path ပြောင်းရပါမယ်။ Companion တွေကတော့ `outputs()` ကနေ disabled အနေနဲ့ အလိုအလျောက် ပါပါတယ်။
- Font overlay ဖွင့်ထားပြီး companion ပိတ်နေတဲ့ အခြေအနေ (ဥပမာ system အသစ်) ဆိုရင် font တစ်ခါ ပြန်ရွေးမှ ညီပါမယ်။

## S9 ရလဒ် (NX Themes 2.12, NX Quickstep 0.13.4, NX Settings 1.11, 2026-11-26) ✅

**G2 dark mode**
- **NX Themes** (Store, pack detail, Customize, editor, Sounds):
  - `NxPage` palette ကို night-aware လုပ်ပါတယ်။ Light က NX အစိမ်း အတိုင်းပါ။
  - Dark မှာ Settings နဲ့ တူတဲ့ Monet surface တွေ သုံးပါတယ်: page `system_surface_container_dark`၊ card `system_surface_bright_dark`၊ စာ `on_surface`၊ accent `primary`။
  - ပုံသေ အဖြူ card တွေကို `surface`၊ မျဉ်းတွေကို `line` နဲ့ အစားထိုးပါတယ်။
  - Pack ရဲ့ ကိုယ်ပိုင် အလင်း card ပေါ်က စာတွေ (preview panel, Customize tile) ကို `inkLight` ပုံသေ ထားပါတယ်။
  - Dark မှာ primary က ဖျော့လို့ fill ပေါ်က စာကို `onFill()` (luminance) နဲ့ ရွေးပါတယ်။
  - App theme ကို `NxTheme` (values / values-night) လုပ်လို့ dialog တွေလည်း dark ဖြစ်ပါမယ်။
- **NX1 hub နဲ့ quickstep စာမျက်နှာ** (NX1, What's new, Lock screen, Screen time, Themes fallback):
  - Shared `NxPalette` (palette အတူတူ) ထည့်ပါတယ်။
  - Spec tile နဲ့ pastel တွေကို dark မှာ card အရောင်ထဲ ရောပြီး ဖျော့ပါတယ်။
  - Hero gradient ကို dark မှာ `surface_container_high → secondary_container` ပြောင်းပါတယ်။
- **Settings search bar** (G2, "အမည်းတုံး"):
  - အတွင်းက `search_bar_selected_background` က `SurfaceContainerLowest` (dark မှာ အမည်းနီးပါး) ဖြစ်နေပါတယ်။
  - အဲဒါကို `SurfaceBright` (row card အရောင်) ပြောင်းပြီး `SearchBarStyle_v2` card background ကိုလည်း တူအောင် ထားပါတယ်။
- ဖုန်းမှာ စစ်ပြီး:
  - Dark: Store၊ Customize၊ Sounds၊ hub၊ What's new၊ Lock screen၊ Screen time၊ Settings home။
  - Light: Settings home၊ hub၊ Store က အရင်အတိုင်းပါ။
  - Tap မလုပ်ဘဲ `am start` + screenshot နဲ့ပဲ စစ်ပါတယ်။

**G6 hub ဘာသာ**
- Bug မဟုတ်ပါ။ `dev.nx1.quickstep` မှာ per-app ဘာသာ `[my]` သတ်မှတ်ထားလို့ပါ (`cmd locale get-app-locales`)။
- Settings → System → Languages → App languages ကနေ ပြန်ပြောင်းနိုင်ပါတယ်။ ကျွန်တော် မပြောင်းထားပါ။

**ကျန်တာ**
- Dialog (picker) တွေ dark ဖြစ်လားကို tap လုပ်ရမှာမို့ မစစ်ရသေးပါ။
- Light mode မှာ Settings က pack ရဲ့ Monet (ဥပမာ Naruto ပီချ်) ကို လိုက်ပေမဲ့ hub နဲ့ NX Themes က NX အစိမ်း ပုံသေ ဖြစ်နေပါတယ် → S11။
- "Ringtones & vibration" ခေါင်းစဉ် (30 sp) က ၂ ကြောင်း ဖြစ်နေတုန်းပါ။
- `nx_quickstep/sign.sh` က output path argument ကို မယူဘဲ `outputs/NX-Quickstep.apk` (0.13.4) ကို တိုက်ရိုက် ရေးပါတယ်။

## S10 ရလဒ် (NX Settings 1.12.1, 2026-11-26) ✅

**G4 icon ဘာသာစကား တစ်မျိုးတည်း**
- `glyphs/make_inner_glyphs.py` (အသစ်) က home set (S2) နဲ့ တူတဲ့ လိုင်းပုံစံ (24 grid, 2-unit rounded stroke) နဲ့ icon ၅၄ ခု ထုတ်ပါတယ်။
  ဖိုင်: `overlay/res/drawable/nx2_*.xml`၊ mapping က `overlays.xml` ရဲ့ `NX-GLYPHS-INNER` marker ကြား။
- **Row icon ၃၇ ခု** (stock လိုပဲ 24 dp, `?android:attr/colorControlNormal` tint):
  - Network & internet: Wi-Fi, SIM, Airplane, Hotspot, Data Saver, VPN, Calls & SMS
  - Connected devices: Add (+), Cast, NFC
  - Sound: volume slider icon (media, call, ring, notification)
  - Storage: header, Apps, Images, Videos, Games, Documents, Other, Trash/Delete, Android system, Temporary files
  - System: Languages, Keyboard, Gestures (၂ ခု), Date & time, Users, Reset, System update, Diagnostics, Game controller, Mouse, Touchpad
- **Accessibility tile ၁၇ ခု**: stock က မီးခိုး/ပန်းရောင် squircle + အဖြူ glyph ပါ။
  NX မှာ home ရဲ့ Accessibility row နဲ့ အရောင်တူ tile + glyph (`AdaptiveIconShapeDrawable`, stock size အတိုင်း) ဖြစ်ပါတယ်။
  - အရောင်ကို Settings ရဲ့ `homepage_accessibility_background/foreground` ကနေ ယူပါတယ်။ ဒါကြောင့် home နဲ့ အမြဲ တူပါမယ်။
  - 1.12 မှာ overlay ရဲ့ ကိုယ်ပိုင် `@color/nx_sky_bg` ကို ညွှန်ခဲ့လို့ Accessibility စာမျက်နှာ crash ဖြစ်ပါတယ်
    (`AdaptiveIconShapeDrawable.inflate`: "Can't convert value … to color")။ ဒီ custom drawable ထဲမှာ overlay ကိုယ်ပိုင် id ကို မဖြေရှင်းနိုင်ပါ။
- ဖုန်းမှာ (light, erosensi) စစ်ပြီး: Network & internet၊ Sound (slider icon)၊ Storage၊ System၊ Accessibility တစ်ခုလုံး။ Crash မရှိတော့ပါ။
- Connected devices ကို `am start` နဲ့ ဖွင့်ရင် home ကို ပြန်သွားလို့ မစစ်ရပါ (Add / Cast / NFC)။
- မပြောင်းတာ:
  - Code က ထည့်တဲ့ icon (Internet row ရဲ့ Wi-Fi signal, alarm volume ရဲ့ framework icon)
  - App ရဲ့ ကိုယ်ပိုင် icon (Accessibility Menu, TalkBack)
  - Lock type picker, Modes စာမျက်နှာ icon
- ပုံကြမ်း စစ်ဖို့: `python3 make_inner_glyphs.py preview.html`။

## S11 ရလဒ် (NX Settings 1.13.1, NX Themes 2.13, NX Quickstep 0.13.6, 2026-11-26) ✅

**G7 pack အရောင် လိုက်**
- **Settings home tile** (`overlay/res/values/nx_colors.xml` + `values-night/`):
  - NX group ၅ ခုစလုံးက pack ရဲ့ Monet palette တစ်ခုစီကို ယူပါတယ်: Network → accent1၊ Display/Sound → accent3၊ Apps/Storage → accent2၊ Security → accent1၊ System → accent3။
  - Stock လိုပဲ tile က tone 90 (dark: tone 80)၊ glyph က tone 30 ပါ။
  - Accessibility tile (S10) နဲ့ NX1 tile ရဲ့ squircle လည်း တူတူ လိုက်ပါတယ်။ Mascot ကိုယ်တိုင်ကတော့ NX brand အစိမ်း အတိုင်းပါ။
- **NX1 hub / What's new / NX Themes light mode**:
  - S9 dark palette လိုပဲ light မှာလည်း Monet (`system_*_light`) သုံးပါတယ်: page surface container၊ card surface bright၊ စာ on surface၊ accent primary။
  - Hub spec tile ၄ ခုနဲ့ What's new tile တွေက `system_accent1/2/3_100` (dark မှာ card အရောင်ထဲ ရော) ဖြစ်ပါတယ်။
  - Pack art ပေါ်က စာ (`inkLight`) နဲ့ theme data (pack seed, editor swatch) ကိုတော့ မပြောင်းပါ။
- ဖုန်းမှာ (erosensi) စစ်ပြီး: Settings home light/dark၊ Accessibility light/dark၊ hub light/dark၊ What's new၊ Store၊ Customize။

**သင်ခန်းစာ**
- Settings က inflate လုပ်တဲ့ drawable (`AdaptiveIconShapeDrawable` tile, `ic_homepage_device` vector) ထဲမှာ overlay ရဲ့ ကိုယ်ပိုင် `@color/…` ကို ညွှန်ရင် resolve မရဘဲ Settings crash ဖြစ်ပါတယ်။
  Settings ရဲ့ color (`@*com.android.settings:color/homepage_*`, overlays.xml က overlay လုပ်ထားတာ) ဒါမှမဟုတ် `@android:color/…` ကို ညွှန်ရပါမယ်။
  (`overlays.xml` mapping ကနေ ညွှန်တဲ့ value ကတော့ ကိုယ်ပိုင် resource ဖြစ်လို့ရပါတယ်။)

# NX1 camera island ရဲ့ တကယ့်အရွယ်အစားနဲ့ NX Island size တွေ

2026-11-28 · သုတေသနရလဒ် · NX Quickstep 0.14.0 (NX Island) ရဲ့ geometry ကို ဒီရလဒ်အတိုင်း ပြန်ဆွဲထားပါတယ်။

## အကျဉ်းချုပ်

**တကယ့် camera hole**
- 220 × 68 px ရှိတဲ့ stadium (ထိပ်နှစ်ဖက် အဝိုင်းအပြည့်) ပုံစံ ဖြစ်ပါတယ်။
- တည်နေရာက **(160,21)–(380,89)** ဖြစ်ပြီး အဝိုင်း radius က 34 px ပါ။
- Screen အလယ်တည့်တည့်မှာ ရှိပြီး camera lens လည်း pill ရဲ့ အလယ်မှာ ရှိပါတယ်။

**Android က report လုပ်တဲ့ cutout**
- China ROM ရဲ့ `config_mainBuiltInDisplayCutout` (NX1Cutout RRO 0.1.0 က ကူးယူထားတာ) က **(160,20)–(380,58)** ပါ။ ဆိုလိုတာက hole ရဲ့ **အပေါ်ပိုင်း 38 px ကိုပဲ** report လုပ်ပါတယ်။
- ဒါကြောင့် y 58–89 ကြားက hole ရဲ့ အောက်ပိုင်း 31 px ကို Android က မသိပါ။
- RRO 0.2.0 မှာ hole အစစ်အတိုင်း ပြင်ထားပါတယ် (အောက်ဆုံး section)။

**အရင် design ရဲ့ အမှား**
- အရင် NX Island က report cutout ကို အခြေခံခဲ့ပါတယ်။
- ဒါကြောင့် compact pill ရဲ့ "0:42" / "Incoming call" စာ (y≈75) နဲ့ card ရဲ့ title တန်း (y≈70–95) တို့ဟာ **hole အထဲမှာ ကျနေခဲ့ပါတယ်**။ အဲဒီနေရာမှာ pixel မရှိလို့ ဖုန်းအစစ်ပေါ်မှာ မမြင်ရပါ။
- Screenshot မှာတော့ framebuffer ကို ရိုက်တာမို့ မြင်နေရလို့ အမှားကို အရင်က မသိခဲ့ပါ။

## ဖုန်းအရွယ်အစား

| | တန်ဖိုး | Source |
|---|---|---|
| Screen | **4.0"** LCD, 540 × 1168 px, ≈ **321 PPI** | [Notebookcheck](https://www.notebookcheck.net/Bluefox-NX1-Ultra-compact-4-inch-smartphone-with-Android-15-and-3-000-mAh-battery-now-available-globally.1051403.0.html), [Smartprix](https://us.smartprix.com/mobiles/bluefox-nx1-ppd1251vscw3) |
| 1 px | ≈ 0.079 mm | √(540²+1168²) ÷ 4.0" = 321.7 PPI |
| Screen အကျယ် × အမြင့် | ≈ 42.6 × 92.2 mm | |
| Android density | 270 (1 dp = 1.6875 px ≈ 0.133 mm) | `wm density`၊ ဖုန်းပေါ် live |
| dp အရွယ် | 320 × 692 dp | Phone သေးလို့ 1 dp က standard dp (0.159 mm) ရဲ့ ~84% ပဲ ရှိပါတယ် |
| Panel DPI report | xDpi 279.9, yDpi 333.3 | တစ်ခုနဲ့တစ်ခု မကိုက်လို့ မသုံးပါ |
| Status bar | 101 px (60 dp)။ clock က x≈20–80၊ ညာဘက် icon တွေက x≈435 ကစ | ဖုန်းပေါ် `dumpsys`၊ screenshot |
| Camera hole | **17.4 × 5.4 mm**၊ screen ထိပ်ကနေ 1.7 mm | 220×68 px × 0.079 |

## Hole အရွယ်အစား၏ အထောက်အထား

| # | Source | တွေ့ချက် | Hole (px) |
|---|---|---|---|
| 1 | China SystemUI `com.wtwd.dynamicIsland` | pill `LinearLayout` 439 × 68 px၊ `scaleX` 0.5 ↔ 1.0၊ `scaleY` အမြဲ 1.0 (dex array-data)၊ window `y=21`၊ TOP\|CENTER_HORIZONTAL | **219.5 × 68 @ (160.25,21)–(379.75,89)** |
| 2 | Official front render ([Liliputing nx1_02.jpg](https://liliputing.com/bluefox-nx1-is-a-cheap-phone-with-a-4-inch-display/)) | Pill ကို ×5 ချဲ့ပြီး outline ထပ်ကြည့်တော့ 86 × 27 render px၊ radius 13.5 ရပါတယ်။ Display အကျယ် 219 render px ကို 540 px နဲ့ ညှိပြီး ×2.466 နဲ့ ပြောင်းထားပါတယ်။ | **≈ 212 × 67 @ top 23**၊ radius ≈ 33 (± 5 px) |
| 3 | Review ဓာတ်ပုံအစစ် ([Rozetked](https://rozetked.me/reviews/44853)) | Stadium ပုံ၊ lens က အလယ်မှာ၊ ဘယ်ဘက်မှာ sensor ရောင်ပြန်။ စောင်းရိုက်ထားလို့ အချိုးကို တိုင်းလို့ မရပါ (≈ 3.2:1)။ | ပုံစံကို အတည်ပြု |
| 4 | China framework-res | `M 0,20 L -110,20 L -110,58 L 110,58 L 110,20 Z`၊ hole ရဲ့ အပေါ်ပိုင်း | (160,20)–(380,58) |
| 5 | China status bar | `status_bar_height` 60 dp = 101 px။ Hole အောက်ခြေ 89 + 12 px ကို ဖုံးဖို့ပါ။ | အောက်ခြေ ≈ 89 နဲ့ ကိုက် |
| 6 | NX Home (အရင် research) | Top safe area အနည်းဆုံး 64 dp = 108 px | အောက်ခြေ < 108 |
| 7 | China `res/raw/dynamic_island.json` | 150×26 ထိပ်ပြား shape၊ 1dp×1dp view ထဲ ထည့်ထားလို့ မမြင်ရပါ။ အသုံးမပြုတဲ့ asset ဖြစ်တဲ့အတွက် **ချန်ထားပါတယ်**။ | — |

**ကောက်ချက်**: Hole = (160,21)–(380,89), 220 × 68 px, radius 34။

**ဖုန်းအစစ်ပေါ်မှာ အတည်ပြုပြီး (2026-11-28 20:05)**: Calibration overlay ကို ပြပြီး owner က ဖုန်းကို မျက်စိနဲ့ ကြည့်ပါတယ်။ Hole က အနီရောင် ring (hole အပြင်ဘက် 2.5 dp) ထဲမှာ **အညီအမျှ ကိုက်** ပါတယ်။ ဒါကြောင့် `nx_island_hole` override မလိုပါ။
- #1 က hole နဲ့ အတိအကျ ကိုက်ပြီး #2 က ±5 px အတွင်းမှာ ကိုက်ပါတယ်။
- Super f (NX1Cutout 0.2.0) ကစပြီး Android report ကိုယ်တိုင်က ဒီ hole ဖြစ်ပါတယ်။ `NxIsland.hole()` က report ကို တိုက်ရိုက် သုံးပါတယ်၊ အရင်က NX1 special case (220 wide, 20–58) ကို ဖြုတ်ပြီးပါပြီ။
- `nx_island_hole` setting နဲ့ override လုပ်လို့ ရပါတယ်။

## NX Island အရွယ်အစားအသစ် (NX1 px)

ပုံသဏ္ဌာန်တိုင်းက hole ကို 2 dp (3.4 px) margin နဲ့ အပြည့်ဖုံးပါတယ်။ **Hole အထဲမှာ ဘာမှ မဆွဲပါ။**

| State | ပုံသဏ္ဌာန် | Content |
|---|---|---|
| Idle | ဘာမှ မဆွဲပါ (hole ကိုယ်တိုင်က island ပါ) | — |
| Compact (charging ၃ စက္ကန့် / ringing / call / music) | hole + ဘေးတစ်ဖက်စီ wing 28 dp (47 px) = **320 × 75 px**၊ (110,18)–(430,92)၊ stadium r 37။ Hole ရဲ့ တန်းကနေ **ဘေးဘက်ကိုပဲ** ကားထွက်ပါတယ်။ | ဘယ် wing (133,55): icon 15 dp (charging မှာ အစိမ်း bolt) / album art 18 dp။ ညာ wing (407,55): battery % ဒါမှမဟုတ် call timer 12.5 sp ("%" ကို 70% အရွယ်၊ ကျယ်ရင် 9.5 sp အထိ ချုံ့)၊ music bars၊ ringing pulse။ **Clock တန်း (y 55) နဲ့ တန်းတူ**။ |
| Card (၃ စက္ကန့်: battery low၊ သီချင်းအသစ်) | Screen − 16 dp = **513 × ~155 px**၊ (13,18)–(527,~173)၊ ထောင့်ဝိုင်း 28 dp | Camera ဘေးမှာ: ဘယ်ဘက် tile 34 dp (85,55)၊ ညာဘက် value 18 sp / bars (455,55)။ Hole အောက် (y ≈ 97 ကစ): title 14 sp၊ subtitle 12 sp။ |

- **Compact wing** ကို 28 dp မှာ ပုံသေထားပါတယ်။ Clock (≈ x 80 မှာ ဆုံး) နဲ့ ညာဘက် icon (≈ x 435 က စ) ကြားထဲ ဝင်ဖို့ပါ။ Owner ရဲ့ တောင်းဆိုချက်အတိုင်း charging က card မဟုတ်တော့ဘဲ ဒီ compact ပုံစံ (ဘယ်မှာ bolt၊ ညာမှာ %) ကို သုံးပါတယ်။
- **China နဲ့ ယှဉ်ရင်**:
  - China က 220×68 ကနေ 439×68 အထိ တစ်တန်းတည်း ချဲ့ပြီး စာ 14–18 px (≈ 8–11 dp) နဲ့ ပြပါတယ်။
  - NX compact က hole နဲ့ အမြင့်တူ (+ margin) ဖြစ်ပြီး China ရဲ့ collapsed ပုံနဲ့ တူပါတယ်။
  - NX card က စာကို hole အောက်ထားလို့ ပိုကြီးပြီး ဖတ်ရပိုလွယ်ပါတယ်။
- **Spring**: stiffness 380၊ ကြီးလာရင် damping 0.74 (~3% overshoot)၊ ကျုံ့ရင် 1.0။ ဘယ် frame မှာမှ hole + margin ထက် မသေးပါ။
- **Frame stats** (warm, demo ၂၄ ခု): frame 729 ခု၊ janky 0၊ 99th percentile 17 ms။

## ဖုန်းပေါ်မှာ စစ်ရန် (calibration)

```bash
adb shell am broadcast -a dev.nx1.quickstep.ISLAND_DEMO --es kind calibrate
```

- Overlay က ၂ မိနစ် ပေါ်ပါတယ်။ အနီရောင် ring (hole အပြင်ဘက် 2.5 dp)၊ cyan အစက်ချ box (Android report)၊ px ruler (5 px တစ်ချက်) နဲ့ အလယ်မှာ `+` ပါပါတယ်။
- **ဖုန်းကို မျက်စိနဲ့ ကြည့်ပါ**။ အမည်းရောင် hole က အနီ ring ထဲမှာ အညီအမျှ ရှိရပါမယ်၊ lens က `+` မှာ ရှိရပါမယ်။ Screenshot မှာ hole မပေါ်လို့ ဖုန်းအစစ်နဲ့ပဲ စစ်လို့ရပါတယ်။
- မကိုက်ရင် ruler နဲ့ px ဘယ်လောက်ကွာလဲ ဖတ်ပြီး ဒီ command နဲ့ ပြင်ပါ:

```bash
adb shell settings put secure nx_island_hole 160,21,380,89
```

- Island က ချက်ချင်း ပြန်ဆွဲပါတယ်။ Default ကို ပြန်သုံးချင်ရင်:

```bash
adb shell settings delete secure nx_island_hole
```

## NX1Cutout RRO 0.2.0: hole အစစ်ကို Android ကို ပြောခြင်း

2026-11-28 · RRO build ပြီး · **super f နဲ့ flash ပြီး၊ ဖုန်းပေါ်မှာ live စစ်ပြီး** (owner ခွင့်ပြုချက်နဲ့)

**ဘာကြောင့်**
- 0.1.0 က Android ကို cutout y 58 အထိပဲ ပြောပါတယ်။
- ဒါကြောင့် fullscreen app တွေက y 58–89 ကြား (screen အလယ်) မှာ content ထားမိပြီး hole အောက်မှာ ပျောက်နိုင်ပါတယ်။
- 0.2.0 က hole (160,21)–(380,89), radius 34 ကို သုံးပါတယ်။ ဒီ number တွေကို owner က ဖုန်းအစစ်ပေါ်မှာ calibration ring နဲ့ အတည်ပြုပြီးပါပြီ (20:05၊ အထက်က "အတည်ပြုပြီး" စာကြောင်း)။

**ဘယ်မှာ**
- Source: `work/nx-systemui/overlays/nx1-framework` (`res/values/strings.xml`, `build_overlay.py`)
- APK: `outputs/nx-global-status/NX1-Cutout-0.2.0.apk`
  - versionCode 2, sha256 `2bc867ee912d95f0453eee362606a03b66d286b41a37ca99c47be8eb5e1b40f4`
  - အရင်အတိုင်း platform key (public AOSP testkey) နဲ့ sign ထားပါတယ်။
  - `/system/product/overlay/NX1Cutout.apk` အဖြစ် super f ထဲမှာ ပါပါတယ်။

| Resource | 0.1.0 (China) | 0.2.0 |
|---|---|---|
| `config_mainBuiltInDisplayCutout` | `M 0,20 L -110,20 L -110,58 L 110,58 L 110,20 Z` | `M -76,21 L 76,21 A 34,34 0 0 1 76,89 L -76,89 A 34,34 0 0 1 -76,21 Z` |
| `config_mainBuiltInDisplayCutoutRectApproximation` | path နဲ့ အတူတူ | `M -110,21 L 110,21 L 110,89 L -110,89 Z` |
| `status_bar_height_default` / `_portrait` | 60 dp | 60 dp (မပြောင်းပါ) |

- **Rect approximation**: Android က bounding rect နဲ့ safe inset ကို ဒီ string ကနေ တွက်ပါတယ် (`DisplayCutout.pathAndDisplayCutoutFromSpec`)။ ဒါကြောင့် stadium ကို အပြည့်ဖုံးတဲ့ ထောင့်မှန်စတုဂံကို ထည့်ထားပါတယ်။
- **Stadium path ကိုယ်တိုင်**ကို app တွေက `DisplayCutout.getCutoutPath()` ကနေ ရပါတယ်။

**Parse စစ်ချက်** (ဖုန်းပေါ်မှာ framework code အစစ်နဲ့)
- `app_process` နဲ့ `PathParser.createPathFromPathData` နဲ့ `DisplayCutout.pathAndDisplayCutoutFromSpec` ကို တိုက်ရိုက် ခေါ်ကြည့်ပါတယ်။ တွက်ချက်မှု သက်သက်ပါ၊ ဖုန်းရဲ့ setting ဘာမှ မပြောင်းပါ။
- Arc (`A`) ကို လက်ခံပါတယ်။ Path bounds က (-110,21)–(110,89) ဖြစ်ပြီး `Path.approximate()` ရဲ့ အမှတ် 35 ခုဟာ stadium အစစ်နဲ့ 0.000 px ကွာပါတယ်။
- Bounding rect **(160,21)–(380,89)**၊ safe inset top **89** (အရင် 58)။
- Landscape (`ROTATION_90`): left rect (21,160)–(89,380)၊ safe inset left 89။
- Control: 0.1.0 spec ကို ထည့်ကြည့်တော့ flash မလုပ်ခင် ဖုန်းရဲ့ `dumpsys` တန်ဖိုး (160,20)–(380,58)၊ inset 58 နဲ့ အတိအကျ ကိုက်ပါတယ်။

**မပြောင်းတာ**
- **Status bar**: 101 px (60 dp)။ Status bar အမြင့်က max(cutout inset, 60 dp) ဖြစ်ပြီး 89 < 101 မို့ တူတူပါပဲ။
- **NX Home**: `SafeArea(minimum: top 64)` = 108 px။ Padding က max(101, 89) = 101 px မို့ 64 dp fallback ကပဲ နိုင်ပါတယ်။ Status bar ဖျောက်ထားရင်လည်း 89 < 108 မို့ ဘာမှ မပြောင်းပါ။

**Super f** (2026-11-28, flash ပြီး၊ live စစ်ပြီး)
- **Super**: expanded SHA-256 `4dcd6cd6c062d3acd3010422b3667202d22a89009f789563ba4a6a8037e014bc`, 274 chunks
  - `validate_super.py` OK (system_a = system-nx.img `f9714a9de325…`)
  - Log: `work/nx-system/out/build-2026-11-28f.log`, `flash-2026-11-28f.log`
- **Super e နဲ့ ကွာတာ**: `INPUTS["rro_cutout"]` = `NX1-Cutout-0.2.0.apk` တစ်ခုတည်းပါ။ Receipt မှာ input တခြား အားလုံး၊ inject လုပ်တဲ့ file တခြား အားလုံး byte-identical ဖြစ်ပါတယ်။
- **Flash**: 20:15–20:18 bootloader ကနေ (162 s, 39/39 OKAY)။ Flash မလုပ်ခင် USB adb နဲ့ `USB powered: true`၊ call မရှိတာ စစ်ထားပါတယ်။ 20:18:23 မှာ boot ပြီးပါတယ်။
- **ဖုန်းပေါ်မှာ live**:
  - `dumpsys window displays`: `insets=Rect(0, 89 - 0, 0)`၊ `boundingRect` top = `Rect(160, 21 - 380, 89)`၊ `cutoutSpec` = stadium path။
  - `displayCutout` inset frame `[0,0][540,89]`၊ `statusBars` frame `[0,0][540,101]` (60 dp, မပြောင်းပါ)။
  - Overlay က `/system/product/overlay/NX1Cutout.apk` (versionName 0.2.0) ကနေ enabled ဖြစ်ပါတယ်။ NX OS 1.2၊ slot a။
  - Crash buffer မှာ Play services (data-installed GApps) ပဲ ရှိပါတယ်၊ အရင်အတိုင်းပါ။
- **NX Island**: `NxIsland.hole()` ရဲ့ NX1 special case ကို source ထဲကနေ ဖြုတ်ပြီးပါပြီ။ ဖုန်းပေါ်မှာ ရှိနေတဲ့ NX Quickstep 0.14.0 မှာလည်း အဲဒီ case က (top 20, bottom 58) ကို စစ်တာမို့ အခု ကိုက်တော့မှာ မဟုတ်ပါ။ ဒါကြောင့် report (160,21)–(380,89) ကိုပဲ သုံးပြီး island geometry က အရင်အတိုင်းပါ။ Source ပြောင်းလဲမှုက နောက် NX Quickstep release မှာ ပါသွားပါမယ်။
- **Calibrate demo** မှာ cyan box (Android report) က အခု hole တစ်ခုလုံးကို ဝန်းရံတဲ့ rect (160,21)–(380,89) ဖြစ်ရပါမယ်။ အရင်က hole ရဲ့ အပေါ်ပိုင်းကိုပဲ ဖုံးခဲ့ပါတယ်။
- **Rollback**: `work/nx-system/out/previous-2026-11-28f/` (super e, sparse SHA-256 `d76cd028…`)

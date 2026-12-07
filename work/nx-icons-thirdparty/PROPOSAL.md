# NX icon pack: third-party app icons (အဆိုပြုချက်)

2026-11-28 · Google apps မပါ (Google apps ကို တခြား session က လုပ်နေသည်)

**အခြေအနေ (2026-11-28 ညနေ)**
- NX Home 0.19.2+52 ထဲ ထည့်ပြီးပါပြီ။ ဖုန်းမှာလည်း install လုပ်ပြီးပါပြီ။ Commit မလုပ်ရသေးပါ။
- ဖုန်းပေါ်မှာ Erosensi pack နဲ့ စစ်ကြည့်တော့ TrueMoney က သူ့ကိုယ်ပိုင် icon (ဒင်္ဂါးပုံ) ပေါ်ပါတယ်။
- Pack ၁၀ ခုလုံးအတွက်တော့ test နဲ့ စစ်ထားပါတယ်။
- အောက်က ၅ (ဖုန်းပေါ်မှာ ကျန်တဲ့ pack တွေနဲ့ app တွေ စစ်ဖို့) ကတော့ ပိုင်ရှင် ဆုံးဖြတ်ချက် လိုပါသေးတယ်။

## ၁။ ဘာကြောင့် app အသစ်တွေ icon တစ်မျိုးတည်း ဖြစ်နေလဲ

- NX Home (`nx_home/lib/nx_icons.dart` ထဲက `nxIconForApp`) က package name ထဲမှာ `phone`, `camera`, `clock`
  စတဲ့ စကားလုံး ပါမပါကို ကြည့်ပြီး icon kind ကို ရွေးပါတယ်။
- မသိတဲ့ app မှန်သမျှကို `generic_0` … `generic_5` ပုံစံ ၆ မျိုးထဲက တစ်ခု ပေးပါတယ်။ Package hash နဲ့ ရွေးပါတယ်။
- Pack တစ်ခုစီထဲမှာ ဒီ ၆ မျိုးဟာ ပုံသဏ္ဌာန်တူပြီး အရောင်ပဲ ကွဲပါတယ်။ ဥပမာ Luffy ဆိုရင် ဦးထုပ်ပါ tile၊ Bagan ဆိုရင် အုတ်လှေကား tile ပါ။
  ဒါကြောင့် Facebook၊ Viber၊ KBZPay စတာတွေ အားလုံး ပုံစံတူ icon တွေ ဖြစ်နေပါတယ်။
- Data pack (`.nxtheme`) တွေက `generic` icon ကို ကိုယ်တိုင်မထည့်ပါဘူး။ သူ့ library pack ရဲ့ generic ကိုပဲ သုံးပါတယ်။
- ချို့ယွင်းချက်တစ်ခုလည်း တွေ့ပါတယ်။ KBZ Mobile Banking ရဲ့ package `com.ofss.fcdb.mobile.android.phone.kbz.launcher`
  ထဲမှာ `phone` ပါနေပါတယ်။ ဒါကြောင့် NX Home က အဲဒီ app ကို **ဖုန်း app icon** နဲ့ ဆွဲမှာပါ။
- System ဘက်ခြမ်း (Settings၊ Recents၊ notification) မှာတော့ third-party app တွေက သူတို့ကိုယ်ပိုင် icon အတိုင်းပဲ ပေါ်ပါတယ်။
  RRO (`work/nx-home-icons/build_icon_overlays.py`) တွေက system app ၂၅ ခုကိုပဲ ပြင်ပါတယ်။

## ၂။ App စာရင်း

App ၄၁ ခု (package ၄၉ ခု) ရှိပါတယ်။ အသေးစိတ်ကို `INVENTORY.md` မှာ ကြည့်ပါ။

| အမျိုးအစား | Apps |
|---|---|
| စကားပြော / social | Facebook, FB Lite, Messenger, Viber, Telegram, WhatsApp, WA Business, Instagram, WeChat, LINE, Signal, X, Zoom |
| ဗီဒီယို / သီချင်း | TikTok, TikTok Lite, CapCut, Netflix, Mahar, Spotify, MX Player |
| ငွေ / ဘဏ် | KBZPay, KBZ mBanking, WavePay, AYA PAY, AYA mBanking, CB Pay, uabpay, Yoma Bank Next, MytelPay, TrueMoney |
| Telco | MPT4U, ATOM Store, Mytel MyID, U9 |
| ဈေးဝယ် | Shopee (`com.shopee.*`), Lazada, Temu |
| Tools | Psiphon, 1.1.1.1 WARP, Bagan Keyboard, Frozen Keyboard |

- ဖုန်းထဲမှာ ဒီနေ့ ရှိတာက TrueMoney (`th.co.truemoney.wallet`) တစ်ခုတည်းပါ။
- Myanmar app တွေရဲ့ package name တွေကို Google Play (`gl=MM`) မှာ စစ်ထားပါတယ်။

## ၃။ ဘယ်လို ဆွဲလဲ (pack တိုင်း)

- App တစ်ခုစီကို NX object တစ်ခုအဖြစ် ဆွဲထားပါတယ်။ ဥပမာ:
  - Viber: ဖုန်းခွက်ပါ bubble
  - KBZPay: K ဒင်္ဂါးပါ ပိုက်ဆံအိတ်
  - Yoma: ဝက်ပုံ ပိုက်ဆံစု
  - ATOM: အက်တမ်
  - MPT4U: ဆက်သွယ်ရေး တာဝါ
  - Bagan Keyboard: "က" ခလုတ်ပါ keyboard
- N1 စံ (ink အနားသတ်၊ NX pastel၊ မျက်နှာ၊ sparkle) အတိုင်း ဆွဲထားပါတယ်။ Brand ရဲ့ logo အစစ်ကို မကူးပါဘူး။ Brand အရောင်မျိုးနဲ့ အက္ခရာတစ်လုံးပဲ သုံးပါတယ်။
- ပုံ (base art) တစ်ခုတည်းကို pack ၁၀ ခုရဲ့ canvas class (`luffy.py`, `bagan.py` …) တွေက
  သူ့အရောင်၊ သူ့ seal (Luffy ဦးထုပ်၊ Naruto ဦးခေါင်းပုံ၊ Cypher trefoil …) နဲ့ ပြန်ဆွဲပါတယ်။
  Built-in kind တွေ (calendar, contacts …) ကို ဆွဲတဲ့ နည်းအတိုင်းပါပဲ။
- Mow Mow pack မှာ နားရွက်၊ အမြီးနဲ့ ကြောင်မျက်နှာ ထပ်ပါပါတယ်။
- ပုံကြမ်း: `out/sheet-1.png` … `out/sheet-5.png` (app × pack ၁၀ ခု)
- Data pack (`.nxtheme`) တွေမှာ `icons/<kind>.png` မပါရင် သူ့ library pack ရဲ့ third-party icon ကို ပြပါမယ်။

## ၄။ NX Home ထဲ ထည့်ပုံ (shared ဖိုင်တွေ မပြင်ရသေးပါ)

- **ဖိုင်အသစ်** `nx_home/lib/nx_thirdparty_icons.dart`
  - `gen_dart.py --install` နဲ့ ထုတ်ပါတယ်။
  - Package ကနေ kind ကို ရှာတဲ့ map နဲ့ `paintThirdPartyIcon(canvas, pack, kind)` ပါပါတယ်။
  - Icon ၄၁၀ ခု (၄၁ × pack ၁၀) ကို op string အဖြစ် သိမ်းထားလို့ 470 KB ပဲ ရှိပါတယ်။
    Code အဖြစ်ထုတ်ရင် 1.7 MB (စာကြောင်း ၄ သောင်း) ဖြစ်မှာပါ။
  - ပထမဆုံးဆွဲတဲ့အခါ Picture အဖြစ် cache လုပ်ထားပါတယ်။
- **`nx_icons.dart` ကို ၄ နေရာ ပြင်ပါမယ်** (`nx_icons.dart.patch`)
  - import တစ်ကြောင်း ထည့်ပါမယ်။
  - `nxIconForApp` ထဲမှာ third-party app ကို substring စည်းမျဉ်းတွေ မတိုင်ခင် ဖယ်ထုတ်ပါမယ်။ ဒါက KBZ mBanking ချို့ယွင်းချက်ကို ပြင်ပါတယ်။
  - `NxAppIcon` ရဲ့ override မှာ `nxThirdPartyKind` ကို ထည့်ပါမယ်။
  - `NxIconPainter.paint` ထဲမှာ third-party kind ကို အရင်ဆွဲပါမယ်။
- **စစ်ပြီးသား**
  - Scratch Flutter project ထဲမှာ `flutter test` နဲ့ ပုံ ၄၁၀ ခုလုံး parse လုပ်ပြီး ဆွဲကြည့်ပါပြီ။
  - Python sheet တွေနဲ့ ပုံ တူညီပါတယ်။

## ၅။ နောက်တစ်ဆင့် (ခွင့်ပြုချက် လိုသည်)

1. Google apps session ပြီးမှ patch ကို ထည့်ပါမယ်။ ပြီးရင် `gen_dart.py --install` run ပြီး NX Home version ကို တိုးပါမယ်။
   Build ပြီးရင် `nx_home/tool/sign_release.sh` နဲ့ sign လုပ်ပြီး Wi-Fi adb နဲ့ install လုပ်ပါမယ်။
2. ဖုန်းပေါ်မှာ ဒီလို စစ်ပါမယ်:
   - TrueMoney ကို pack ၁၀ ခုလုံးမှာ screenshot ရိုက်ပြီး စစ်ပါမယ်။ ဖုန်းကို ကိုင်မနေချိန်ကိုပဲ ရွေးပါမယ်။
   - ကျန်တဲ့ app တွေက ဖုန်းထဲမှာ မရှိပါဘူး။ ဒါကြောင့် နည်းလမ်း ၂ ခုထဲက တစ်ခု ရွေးပေးပါ:
     - (က) ပိုင်ရှင်က Play Store ကနေ Facebook၊ Messenger၊ Viber၊ Telegram၊ TikTok၊ KBZPay၊ WavePay စတာတွေကို ထည့်ပေးတာ
     - (ခ) ကျွန်တော်က package name တူတဲ့ test APK အလွတ်တွေ (icon စစ်ဖို့သက်သက်) ကို ခဏထည့်ပြီး စစ်ပြီးရင် ပြန်ဖျက်တာ။
       ဒီ APK တွေ ရှိနေတုန်း app အစစ်ကို Play Store ကနေ ထည့်လို့ မရပါဘူး။
3. Commit / flash ကို ပိုင်ရှင် ပြောမှပဲ လုပ်ပါမယ်။

## ၆။ နောက်ထပ် လုပ်သင့်တာ (ဒီအလုပ်ထဲ မပါ)

- **စာရင်းထဲ မပါတဲ့ app တွေ**: generic tile ပေါ်မှာ app နာမည်ရဲ့ ပထမ စာလုံး (monogram) ကို ထည့်ဆွဲရင် app တိုင်း ကွဲပြားသွားပါမယ်။
  Pack ၁၀ ခုရဲ့ generic ပုံကို ပြင်ရပါမယ်။
- **System ဘက် (Settings, Recents, share sheet)**: third-party app တွေအတွက် RRO လုပ်ရင် app တစ်ခုစီရဲ့ resource name ကို သိရပါမယ်။
  App update တိုင်း ပြောင်းနိုင်လို့ မလုပ်သင့်ပါဘူး။

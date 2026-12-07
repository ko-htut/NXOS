# NX Car — NX style ကားမျက်နှာပြင် (Plan v0)

ရက်စွဲ: 2026-11-26 · ရွေးချယ်ချက်: (ခ) UI တစ်ခုလုံးကို NX ကိုယ်တိုင်ဒီဇိုင်းဆွဲ
ကန့်သတ်ချက်: app install လုပ်လို့ရတဲ့ **Android head unit** လိုတယ် (ကားကုမ္ပဏီ မူလ screen မှာ မရ)

## Architecture: Projection (ဖုန်းက UI ဆွဲ၊ head unit က ပြရုံ)

```
NX1 (NX OS)                                   Android head unit
┌──────────────────────────────┐   Wi-Fi / USB  ┌───────────────────────┐
│ NX Car service (platform app)│ ── H.264 ────▶ │ NX Car Receiver app    │
│  • VirtualDisplay (HU res)   │                │  • MediaCodec decode   │
│  • NX Car Launcher ပေါ်မှာ run │ ◀── touch ──── │  • touch → ဖုန်းဆီ ပို့  │
│  • apps (music, maps…) ကို    │                │  • auto-start on connect│
│    အဲဒီ display ပေါ် launch    │                └───────────────────────┘
│  • input inject (platform)   │   Bluetooth: A2DP (သီချင်း) + HFP (ဖုန်းခေါ်)
└──────────────────────────────┘
```

**ဘာကြောင့် projection လဲ:** NX OS က ဖုန်းကို ကိုယ်တိုင်ထိန်းထားလို့ platform permission တွေ (trusted virtual display, input inject) ကို တရားဝင်သုံးလို့ရတယ်။ UI/update အားလုံး ဖုန်းဘက်မှာ ရှိလို့ head unit မတူလည်း UI တစ်ပုံစံတည်း။ Google Play Services မလို → Security mode မှာလည်း ရ။
**Reference:** scrcpy (Apache 2.0) — virtual display + encoder + input injection ပုံစံတူ။

## UI (NX style)
- Home: ကြီးတဲ့ tile တွေ (Maps · Music · Phone · Messages · Apps), NX ရဲ့ အရောင်နဲ့ theme pack ကို လိုက်ပြောင်း
- ဗမာစာ အပြည့်အစုံ၊ ကားမောင်းရင်း သုံးဖို့ touch target ကြီး၊ စာနည်း
- Maps: Google Maps (Play mode) / Organic Maps·OsmAnd (Security mode) ကို virtual display ပေါ်မှာ run
- Messages: notification ကို အသံနဲ့ ဖတ်ပြ

## အဆင့်များ
| # | အလုပ် | ပြီးမြောက်ရင် |
|---|---|---|
| C0 | Head unit အချက်အလက် (model, Android version, resolution, USB host/Wi-Fi) | ✅ ရွေးမယ့် transport သိ |
| C1 | Prototype (Wi-Fi): NX1 → VirtualDisplay → H.264 → receiver app → touch ပြန် | latency < 100 ms |
| C2 | USB transport (AOA accessory mode, head unit = USB host) | ကြိုးနဲ့ ချိတ်တာနဲ့ အလိုလိုစ |
| C3 | NX Car Launcher UI (design → build) | |
| C4 | Audio / call / voice, auto-connect | |
| C5 | Pairing security (QR + key exchange, TLS, trusted head unit စာရင်း) | |

## Target ကား: BYD Atto 3 (2026-11-26)
- Head unit = BYD **DiLink** (Android အခြေခံ၊ factory)။ Community app တွေ (Yoldaş, OverDrive, BYDMate) က DiLink ပေါ်မှာ APK sideload လုပ်ပြီး **ကင်မရာ ၄ လုံး (360°)** ကို ဖတ်နိုင်ကြောင်း ပြထားတယ် → NX Car Receiver ကို DiLink app အဖြစ် run လို့ရနိုင်။
- ကင်မရာ: တစ်ချိန်မှာ app တစ်ခုပဲ သုံးနိုင် (Yoldaş docs)။ **Reverse (R gear) camera ကို BYD မူလအတိုင်း ထား** — safety-critical (UN R158/FMVSS 111)၊ NX က မဖုံးရ/မအစားထိုးရ။
- NX Car ထဲမှာ လုပ်လို့ရမယ့်ဟာ: 360° view tile, dashcam, sentry, ရပ်ထားချိန် camera ကြည့်။
- စစ်ရမယ်: DiLink version, Myanmar market firmware, screen resolution, unknown-sources/ADB ရ/မရ, BYD OTA က sideload ကို ပိတ်လား, warranty။
- Reference: OverDrive (open source) ရဲ့ camera API သုံးပုံကို ဖတ်ပြီး လေ့လာ။

## မသိရသေးတာ
- NX1 ရဲ့ hardware encoder (MT6768) က head unit resolution မှာ 30–60 fps ရလား
- Head unit ရဲ့ Android version / decoder

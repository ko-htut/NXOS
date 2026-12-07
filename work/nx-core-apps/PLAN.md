# NX core apps: Phone, Messages, Contacts, Calendar, Clock, Calculator, Files (2026-11-26)

ရည်ရွယ်ချက်: stock AOSP app ၇ ခုကို NX Gallery / NX Browser ပုံစံ NX ကိုယ်ပိုင် app တွေနဲ့ အစားထိုးဖို့ပါ။
C6 (`work/nx-apps`) မှာ stock app တွေကို အရောင်ပဲ overlay လုပ်ခဲ့ပါတယ်။ ဒီတစ်ခါတော့ app အသစ်တွေပါ။

## ပုံစံ (NX app အားလုံး တူတူ)

- Kotlin, Android View ကို code နဲ့ ဆောက်ပါတယ်။ Library မသုံးပါ (NX Gallery လို)။ minSdk 33, target 36။
- AOSP public platform key နဲ့ sign ပါတယ်။ ဒါကြောင့် ဖုန်းမှာ `adb install` နဲ့ စမ်းနိုင်ပြီး နောက်မှ `/system/app` ထဲ ထည့်ပါမယ်။
- **NX kit** (`nx_common/src`): app တိုင်းက source အနေနဲ့ ထည့်သုံးပါတယ်။
  - Settings / NX Themes (S9, S11) နဲ့ တူတဲ့ Monet palette (light/dark၊ pack အရောင် လိုက်)
  - 320 dp အတွက် အရွယ်အစား၊ card၊ ခလုတ်၊ header၊ system bar
- စာ: English + မြန်မာ (`values-my`)။
- 320 × 584 dp (NX1) ကို အဓိက ထားပြီး ဒီဇိုင်းဆွဲပါတယ်။

## အစဉ် (လွယ်တာ → ခက်တာ၊ ခေါ်ဆိုမှုကို အန္တရာယ်မရှိအောင် Phone နောက်ဆုံး)

| # | App | Package | အဓိက လုပ်ဆောင်ချက် | အခက် |
|---|---|---|---|---|
| A1 | Calculator | `dev.nx1.calculator` | + − × ÷ %, ( ), live result, history | လွယ် |
| A2 | Clock | `dev.nx1.clock` | Alarm (`setAlarmClock`, အချိန်ကျ မြည်တဲ့ screen, `SET_ALARM` intent), Timer, Stopwatch, World clock | အလယ် |
| A3 | Files | `dev.nx1.files` | Folder ကြည့်၊ category (ပုံ, video, အသံ, document, download)၊ copy/move/rename/delete၊ share | အလယ် |
| A4 | Calendar | `dev.nx1.calendar` | လ / ရက် ကြည့်၊ event ထည့်/ပြင် (`CalendarContract`)၊ reminder | အလယ် |
| A5 | Contacts | `dev.nx1.contacts` | စာရင်း၊ ရှာ၊ အသေးစိတ်၊ ထည့်/ပြင် (`ContactsContract`) | အလယ် |
| A6 | Messages | `dev.nx1.messages` | SMS role (deliver receiver, compose, thread)၊ MMS က နောက်အဆင့် | ခက် |
| A7 | Phone | `dev.nx1.phone` | Dialer role, `InCallService` (ဖုန်းဝင်/ထွက် screen), dialpad, call log | ခက် |

## အန္တရာယ်နဲ့ စည်းကမ်း

- Phone နဲ့ Messages က role (default dialer / SMS app) ယူရပါတယ်။ Role ပြောင်းတာကို ဖုန်းပိုင်ရှင်က ဖုန်းမှာ ကိုယ်တိုင် လုပ်ပါမယ်။
- Stock Dialer / Messaging ကို super ထဲမှာ အရန် အဖြစ် ထားပါမယ်။ NX app မှာ ပြဿနာရှိရင် role ကို ပြန်ပြောင်းလို့ ရပါတယ်။
- Stock app တွေကို super ထဲက ဖယ်တာ ဒါမှမဟုတ် ဖျောက်တာက NX app တစ်ခုချင်း ဖုန်းမှာ အလုပ်ဖြစ်ပြီးမှ လုပ်ပါမယ်။
- NX Home / icon pack တွေမှာ package အသစ်တွေအတွက် icon ထည့်ရပါမယ်။ App အားလုံး ပြီးမှ တစ်ခါတည်း လုပ်ပါမယ်။

## ရလဒ်

### NX kit (`nx_common/src/dev/nx1/common/NxKit.kt`)
- `NxColors`: Monet role အပြည့် (page, card, ink, primary, secondary/tertiary container, error) light/dark။
- `NxKit`: dp, edge-to-edge, bar padding, rounded / ripple drawable, pack font (`headline(c)`, `body(c)`)။
- Font ကို app ရဲ့ ကိုယ်ပိုင် `Resources` ကနေ ဖတ်ရပါတယ်။ `Resources.getSystem()` မှာ runtime overlay (NX font) မပါလို့ pack font ကို မမြင်ပါ။
- App တစ်ခုချင်းက `sourceSets["main"].java.srcDir("../../nx_common/src")` နဲ့ ထည့်သုံးပါတယ်။

### A1 Calculator — NX Calculator 1.0.1 (`nx_calculator`, `outputs/NX-Calculator.apk`) ✅
- 4 × 5 keypad (key 60 dp, 320 dp အကျယ်နဲ့ ကွက်တိ)၊ ပုံသေ display + live result၊ pack font နဲ့ Monet အရောင်။
- BigDecimal နဲ့ တွက်ပါတယ်: 0.1 + 0.2 = 0.3၊ 1 ÷ 3 × 3 = 1 (အဖြေကို ဂဏန်း ၃၄ လုံး တိကျမှုနဲ့ သိမ်းပြီး ၁၂ လုံးပဲ ပြ)။
- ဖုန်း calculator လို "200 + 10%" = 220၊ "2(3)" = 6၊ ကွင်း ပိတ်ဖို့ မေ့ရင် အလိုအလျောက် ပိတ်ပါတယ်။
- 1 ÷ 0 = "Can't divide by 0" (မြန်မာ: "သုညနဲ့ စားလို့ မရပါ")။ အကြီးကြီး/အသေးလေးတွေကို 9.999988e19 ပုံစံနဲ့ ပြပါတယ်။
- History: နောက်ဆုံး ၃၀ ခု၊ နှိပ်ရင် အဖြေ ပြန်သုံး၊ Back နဲ့ ပိတ် (target 36 predictive back → `OnBackInvokedCallback`)။
- ⌫ ကို ဖိထားရင် အားလုံး ရှင်း၊ display ကို ဖိထားရင် copy။
- ဖုန်းမှာ tap နဲ့ စမ်းပြီး: ရလဒ် ၁၄ မျိုး၊ light/dark၊ history၊ Back။
- ကျန်: stock Calculator က launcher မှာ ရှိနေဆဲ (super ထဲမှာ ဖယ်မယ်)၊ NX Home / icon pack မှာ `dev.nx1.calculator` icon မထည့်ရသေး။

### A1 Calculator 1.1 — ပြင်ဆင်ချက် (၂၀၂၆-၁၁-၂၆)
- **ပုံစံ**: အပေါ်မှာ History ခလုတ် (icon)၊ mode ရွေးတဲ့ pill (Basic / Sci / Units)၊ ⋮ menu။ Display မှာ မြန်မာ ပမာဏ စာကြောင်း ထပ်ပါ။
- **Scientific**: DEG/RAD, sin, cos, tan, ln, log, √, x², xʸ, !, π, e ပါတဲ့ row ၂ ခု (40 dp)၊ keypad ကို 50 dp ထိ လျှော့။
  - Degree မှာ 90° ရဲ့ အဆတွေ တိကျ (sin 180 = 0၊ tan 90 = "သတ်မှတ်ချက် မရှိပါ")။ −2^2 = −4၊ 2^3^2 = 512၊ 2π၊ 3sin(30)။
  - ⌫ က `sin(` လို function တစ်ခုလုံးကို တစ်ခါတည်း ဖျက်ပါတယ်။
- **Units**: အလျား၊ အလေးချိန်၊ ဧရိယာ၊ ထုထည်၊ အပူချိန်၊ အမြန်နှုန်း၊ ဒေတာ၊ အချိန်။
  - မြန်မာ ယူနစ်: ပိဿာ (1.632932532 kg = ကျပ်သား ၁၀၀)၊ ကျပ်သား၊ ပဲ (ကျပ်သား ၁/၁၆)၊ တောင် (18 in)၊ ဖာလုံ၊ ဧက။
  - ရွှေဆိုင် "ကျပ်" (16.6 g) နဲ့ ရွေး ကို မထည့်ပါ (ကျပ်သား 16.329 g နဲ့ မတူလို့)။ လိုရင် နောက်မှ ထည့်ပါမယ်။
  - ပြောင်းမယ့် ယူနစ်ကို chip နဲ့ ရွေး၊ ⇅ နဲ့ လဲ၊ "1 ပိဿာ = 1.632932532 kg" ပုံစံ ညီမျှခြင်း ပြ။
- **မြန်မာ ဂဏန်း** (⋮ menu, ဖုန်းဘာသာ မြန်မာဆိုရင် default ဖွင့်): display, key, history, units အားလုံး ၀–၉။
  - ၁၀,၀၀၀ နဲ့ အထက် အဖြေအောက်မှာ "၁၂ ကုဋေ ၃၄ သိန်း ၅၆,၇၈၉"၊ "၂ သောင်း ၅,၀၀၀" ပုံစံ ပြပါတယ်။
- **အလုပ်လုပ်ပုံ**: history row ကို ဖိထားရင် ဖျက်၊ live result ကို ဖိထားရင် copy၊ mode/unit/DEG/မြန်မာ setting ကို မှတ်ထား။
- **Unit test** (`app/src/test`, `./gradlew testReleaseUnitTest`): ၄ စု အားလုံး အောင် (basic, scientific, units, Myanmar)။
- ဖုန်းမှာ tap နဲ့ စစ်ပြီး (1.1.2):
  - Sci: sin(30) = 0.5၊ 2π = 6.28318530718၊ 5! = 120၊ 2^10 = 1,024၊ √2 = 1.41421356237၊ tan(90) = "Not defined"။
  - Units: ယူနစ်ရွေးတဲ့ dialog၊ 2.5 ပိဿာ = 4.08233133 kg၊ "1 ပိဿာ = 1.632932532 kg"။
  - မြန်မာ ဂဏန်း: ၁,၂၃၄,၅၆၇ × ၂ → ၂,၄၆၉,၁၃၄ နဲ့ "၂၄ သိန်း ၆၉,၁၃၄"။
- ပြင်ခဲ့တာ:
  - Live result စာကြောင်းကို 36 dp ပုံသေ အမြင့်ကနေ wrap ပြောင်းပါတယ်။ မြန်မာ ဂဏန်း (fallback font) က မြင့်လို့ ပြတ်နေခဲ့ပါတယ်။
  - Setting ပြောင်းတာနဲ့ ချက်ချင်း သိမ်းပါတယ်။ App update က process ကို onPause မခေါ်ဘဲ ပိတ်လို့ မြန်မာ setting ပျောက်ခဲ့ပါတယ်။
- စမ်းပြီးနောက် app data ကို ရှင်းထားပါတယ် (`pm clear`)။

### A2 Clock — NX Clock 1.0.2 (`nx_clock`, `outputs/NX-Clock.apk`) ✅
- Tab ၄ ခု (NX bottom bar): **Alarm, Timer, Stopwatch, World**။ Pack အရောင်/font၊ English + မြန်မာ။
- **Alarm** (`Alarms.kt`, `RingService.kt`, `RingActivity.kt`):
  - Device-protected storage မှာ သိမ်းလို့ reboot ပြီး unlock မလုပ်ရသေးခင်လည်း မြည်ပါတယ် (`directBootAware`)။
  - အနီးဆုံး alarm တစ်ခုကိုပဲ `setAlarmClock` နဲ့ ထားပါတယ် (status bar alarm icon၊ Settings/lock screen "next alarm")။ မြည်ပြီးတိုင်း နောက်တစ်ခု ထားပါတယ်။
  - မြည်ရင်: foreground service (mediaPlayback) က alarm stream နဲ့ အသံ (၂၀ စက္ကန့်အတွင်း တဖြည်းဖြည်း ကျယ်)၊ တုန်ခါမှု၊ full-screen notification → lock screen ပေါ်မှာ Ring screen (Snooze ၁၀ မိနစ် / Dismiss)။ ၁၀ မိနစ်ကြာရင် အလိုလို ရပ်။
  - ထပ်ခါ ရက် (တနင်္လာ–တနင်္ဂနွေ)၊ အမည်၊ အသံ (system ringtone picker)၊ တုန်ခါ ဖွင့်/ပိတ်၊ ဖျက်။ တစ်ခါတည်း alarm က မြည်ပြီးရင် အလိုလို ပိတ်။
  - Boot, အချိန်/time zone ပြောင်း, app update မှာ ပြန်ထား (`ClockReceiver`)။
  - AlarmClock intent: SET_ALARM, SET_TIMER, SHOW_ALARMS, SHOW_TIMERS, DISMISS/SNOOZE_ALARM (`HandleApiCalls` alias, SET_ALARM permission လို)။
- **Timer**: ဂဏန်း keypad နဲ့ ထည့် (hh mm ss)၊ 1/5/10 မိနစ် နဲ့ နောက်ဆုံးသုံးတာ preset၊ ring ပုံ countdown၊ Pause / Reset / +1:00၊ countdown notification (Cancel)။ Exact alarm နဲ့ မြည်။
- **Stopwatch**: Start/Pause, Lap/Reset, lap စာရင်း (lap အချိန် + စုစုပေါင်း)၊ app ပိတ်ထားလည်း ဆက်ရေ။
- **World**: ဒီနေရာ အချိန်/ရက်စွဲ အကြီး၊ မြို့ card (ICU မြို့အမည်၊ "ဒီနေ့ · ၃၀ မိနစ် နောက်ကျ")၊ + နဲ့ မြို့ရှာထည့်၊ ဖိထားရင် ဖယ်။ Default: ရန်ကုန်, စင်္ကာပူ, တိုကျို, လန်ဒန်, နယူးယောက်။
- Unit test (`AlarmTest`): တစ်ခါတည်း၊ ထပ်ခါ ရက်၊ snooze၊ day bit — ၄ စု အောင်။
- Permission: `USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` install မှာ ရပြီး။ Notification ခွင့်ကို ဖုန်းပိုင်ရှင်က ဖုန်းမှာ ပေးရပါတယ်။
- ဖုန်းမှာ စစ်ပြီး (2026-11-26):
  - Notification ခွင့်ကို ဖုန်းပိုင်ရှင်က ပေးပြီး။
  - Timer ၁၀ စက္ကန့်: alarm stream နဲ့ မြည်၊ heads-up (+1 MIN / STOP)၊ နှိပ်ရင် Ring screen၊ Stop နဲ့ အသံ/service/notification အားလုံး ရပ်။
  - Alarm (SET_ALARM intent, ၉၀ စက္ကန့်အကြာ): status bar / Settings "next alarm" (Thu 4:34 AM) ပေါ်၊ အချိန်ကျ မြည် (Snooze / Dismiss)၊ Dismiss ပြီး တစ်ခါတည်း alarm အလိုလို ပိတ်၊ next alarm ရှင်း။ စမ်း alarm ကို ဖျက်ပြီး။
  - Stopwatch lap ၂ ခု၊ World (ရန်ကုန် "30 min behind")၊ alarm ပြင်တဲ့ dialog (ထပ်ခါ ရက်၊ အမည်၊ pack အသံ "Erosensi Morning Desk"၊ တုန်ခါ)။
- ပြင်ခဲ့တာ: Timer preset ၄ ခု 320 dp ထက် ကျယ်လို့ scroll၊ Ring screen icon ကြီး၊ "0 h 30 min" → "30 min"။
- ကျန်: Screen ပိတ်/lock ထားချိန် full-screen Ring screen ကို မစမ်းရသေး (ဖုန်းကို lock မလုပ်ချင်လို့)။ Stock Clock ရှိနေလို့ SET_ALARM က app ရွေးခိုင်းပါတယ် (super ထဲမှာ DeskClock ဖယ်ရင် ပြေလည်)။

### A2 Clock 1.1 — ပုံစံနဲ့ alarm function အသစ် (2026-11-26)
- **ပုံစံ**:
  - Alarm tab: "Next alarm" hero card (primary container, အချိန်အကြီး, ရက် · ကျန်ချိန် · အမည်, **Skip this one** / **Turn off**)၊ ⚙ setting ခလုတ်။
  - Alarm card: အမည် အပေါ်၊ အချိန်အကြီး + switch၊ ရက် ၇ ရက်ရဲ့ စာလုံး (ရွေးထားတာ pill)၊ "Once · Tomorrow"၊ status pill ("Snoozed until …", "Skipping Thu 7:00 AM")။
  - Ring screen: primary container gradient၊ ခေါင်းလောင်း + လှိုင်းပုံ animation၊ အချိန်/ရက်စွဲ အကြီး၊ အမည် pill၊ "Snooze 10 min" ခလုတ်။
- **Alarm function အသစ်**:
  - **Quick alarm** +15 / +30 မိနစ်၊ +1 / +2 နာရီ (တစ်ခါ alarm, "Quick alarm" အမည်)။
  - **Skip next**: ထပ်ခါ alarm ရဲ့ နောက်တစ်ခါကိုပဲ ကျော် (hero card, edit dialog switch, upcoming notification)။
  - **Upcoming notification**: ၂ နာရီ အလိုမှာ "Upcoming alarm · 4:56 AM" + **Dismiss now** (ကျော်/ပိတ်)။
  - **Setting**: snooze ကြာချိန် 5–30 မိနစ်၊ မြည်ပြီး ရပ်ချိန် 5–20 မိနစ်၊ တဖြည်းဖြည်းကျယ် (၃၀ စက္ကန့်) ဖွင့်/ပိတ်၊ ၂ နာရီ အလို အသိပေး ဖွင့်/ပိတ်၊ alarm volume slider။
  - Edit dialog မှာ Once / Weekdays / Every day အမြန်ရွေး။
- **လုံခြုံရေး**: notification action တွေ (timer cancel, upcoming, dismiss now) ကို export မလုပ်တဲ့ `ActionReceiver` ကို ရွှေ့။ Export လုပ်ထားတဲ့ `ClockReceiver` က system broadcast ပဲ လက်ခံ (တခြား app က alarm မကျော်နိုင်)။
- Unit test ၅ စု (skip ပါ) အောင်။ ဖုန်းမှာ: hero, quick row, card (ရက် pill, Skipping status), edit dialog, setting sheet, upcoming notification စစ်ပြီး။
- စမ်းဖို့ ထည့်ခဲ့တဲ့ alarm (7:00 Work, 9:30) ကို ဖျက်ပြီး။ ဖုန်းပိုင်ရှင် ကိုယ်တိုင် ထည့်ထားတဲ့ alarm (3:00, 4:56 Quick alarm) တွေကို မထိပါ။

### Font: NX app အားလုံး sans တစ်မျိုးတည်း (2026-11-26)
- NX kit က pack font (`config_*FontFamily`, အခု Classic serif) ကို လိုက်သုံးခဲ့လို့ app စာတွေ serif ဖြစ်ပြီး system dialog / picker / ခလုတ်တွေ sans ဖြစ်နေလို့ ရောနေပါတယ်။
- ပြင်ပြီး: `NxKit.headline()` = sans-serif-medium၊ `NxKit.body()` = sans-serif (NX Gallery / Browser / system နဲ့ တူ)။ Pack font ကို NX app တွေမှာ မသုံးတော့ပါ။
- Calculator 1.1.3၊ Clock 1.1.2၊ Files 1.0.2 ပြန် build ပြီး ဖုန်းမှာ screenshot နဲ့ စစ်ပြီး။
- Clock: alarm notification ရဲ့ "Snooze 10 min" က ခလုတ်ထဲ မဆံ့လို့ "Snooze" ပဲ ပြ (ring screen မှာတော့ မိနစ် ပြဆဲ)။

### A3 Files — NX Files 1.0.3 (`nx_files`, `outputs/NX-Files.apk`) ✅
- **Home**: ရှာဖွေ pill၊ သိုလှောင်ခန်း card (Settings → Storage နဲ့ တူတဲ့ `StorageStatsManager` ဂဏန်း: 16 GB of 64 GB · 25%)၊ အမျိုးအစား ၆ ခု (ပုံ, ဗီဒီယို, အသံ, စာရွက်, ဒေါင်းလုဒ်, APK) + ဖိုင်အရေအတွက်၊ ရက် ၃၀ အတွင်း ဖိုင်။
- **Browse**: folder စာရင်း (folder အရင်၊ အမည်/အသစ်/အကြီး စီ၊ ဖျောက်ထားတဲ့ ဖိုင်)၊ breadcrumb၊ ပုံ/ဗီဒီယို thumbnail၊ folder ထဲ ပစ္စည်း အရေအတွက်။
- **ရွေး** (ဖိထား): မျှဝေ, ကူး, ရွှေ့ ("ဒီမှာ ထည့်" bar, progress dialog, အမည်တူရင် "(1)")၊ အမည်ပြောင်း, ဖျက် (အတည်ပြု dialog)၊ အားလုံးရွေး။ Folder အသစ်။ ရွေးနေတုန်း list scroll မပျက်။
- **ဖွင့်/မျှဝေ**: MediaStore content uri နဲ့ (FileProvider မလို)၊ မသိသေးတဲ့ ဖိုင်ကို scan ပြီးမှ ဖွင့်။ APK → NX Installer။
- ဖျက်/ရွှေ့ပြီး MediaStore ကို scan နဲ့ update (ဖျက်ခင် path စာရင်း ယူထား)။
- All files access ကို ဖုန်းပိုင်ရှင်က Settings မှာ ဖွင့်ပေးပြီး။
- Unit test (`FsTest`): အမည်တူ "(1)"၊ copy/move (folder ပါ၊ ကိုယ့်ထဲ ကိုယ် မကူး)၊ rename/mkdir၊ sort — ၄ စု အောင်။
- ဖုန်းမှာ စစ်ပြီး: Home, Internal storage, Download စာရင်း (APK, zip icon)။
- ဖုန်းမှာ စမ်း folder (Download/NX-test) နဲ့ စစ်ပြီး (2026-11-26):
  - ဖိထား ရွေး → Copy → folder အသစ် "NX-dest" (⋮ → New folder) → Paste here: note.txt ကူးပြီး (ပြင်ဆင်ချိန် မပျက်)။
  - Rename: အမည်ပဲ ရွေးထား (.txt မပါ) → renamed.txt။
  - Move: NX-dest → NX-test။
  - folder ၂ ခု ရွေး → Delete → "Delete 2 items? This can't be undone." → ဖျက်ပြီး။ Back နဲ့ ရွေးထားတာ ဖျက်။
- ပြင်ခဲ့တာ (1.0.3): ရွေးထားတဲ့ စက်ဝိုင်းထဲ ✓ မမြင်ရ (tint က အကုန် တစ်ရောင်တည်း ဖြစ်) → primary စက်ဝိုင်း + on-primary ✓။
- **တွေ့တဲ့ system ပြဿနာ**: NX Quickstep ရဲ့ NX navigation bar window က gesture mode မှာ 48 dp မြင့်ပြီး app တွေ မြင်တဲ့ inset က 24 dp ပဲ (`NavBar.kt` `addWindow`)။
  ကြားက 24 dp (y 1087–1127 px) ကို nav bar window က ယူထားလို့ app တွေရဲ့ အောက်ခြေ ခလုတ်တွေ (Files action bar ရဲ့ စာတန်း, Clock tab bar) ကို ထိရင် မရပါ။ App အားလုံးကို ထိခိုက်ပါတယ်။
  - **ပြင်ပြီး (NX Quickstep 0.13.7)**: `NavBar.limitTouch` (hidden `OnComputeInternalInsetsListener`, `TOUCHABLE_INSETS_REGION`) နဲ့ window ကို 48 dp ထားပြီး
    ထိလို့ရတာကို အောက်ခြေ inset (24 dp, y 1127–1168) ပဲ ထားပါတယ်။ SystemUI ရဲ့ bar လိုပါ။ `mandatorySystemGestures` က 48 dp အတိုင်း။
  - စစ်ပြီး: `dumpsys window` touchable region (0,1127,540,1168)၊ Files ရဲ့ "Rename" စာတန်း (y 1090) နဲ့ Clock tab စာတန်း (y 1095) ထိလို့ ရ၊
    bottom ကနေ swipe up က nav bar ဆီ ရောက် (adb motion event နှေးလို့ Recents ပွင့်)။ လက်နဲ့ အမြန် swipe → Home ကို ဖုန်းပိုင်ရှင် စမ်းရန်။
  - 3-button mode မှာ window = inset ဖြစ်လို့ မပြောင်းပါ။

### NX Home 0.19.1 — keyboard ပွင့်ရင် icon ရွေ့တဲ့ bug (2026-11-26)
- ဖြစ်ခဲ့ပုံ: Calendar စမ်းတုန်း Home ရောက်နေမှန်း မသိဘဲ tap/စာရိုက်တာ Home ရဲ့ app ရှာတဲ့ အကွက်ထဲ ဝင်ပြီး keyboard ပွင့်တော့
  NX Home က viewport တိုသွားတာကို "icon မဆံ့" လို့ ထင်ပြီး ပထမ screen က icon ၈ ခု (နေရာလွတ် ၁ ခု ပါ) ကို ဒုတိယ screen ကို ရွှေ့ခဲ့ပါတယ် (`_reflowOverflow`)။
- ပြင်ပြီး: keyboard ပွင့်နေချိန် (`MediaQuery.viewInsetsOf(context).bottom > 0`) မှာ `_fitRows` မတိုင်း၊ reflow မလုပ်။ `fvm flutter analyze` ပြဿနာမရှိ၊ test ၆၄ ခု အောင်။
  `tool/sign_release.sh` နဲ့ sign → `outputs/NX-Home-0.19.1.apk` ဖုန်းမှာ ထည့်ပြီး။
- ပြန်ထား: Home → Back up home layout (Download/nx-home-layout.json) → ပထမ screen ကို 04:34 screenshot အတိုင်း
  (Calculator, Telephone, နေရာလွတ်, NX Gallery / Compass, Calendar, Clock, Mi Remote) ပြန်စီ၊ ဒုတိယ screen က အဲဒီ icon တွေရဲ့ နေရာကို လွတ်အောင် ထား →
  Restore home layout နဲ့ ပြန်ထည့်။ မူလ backup ဖိုင် (Download/nx-home-layout.json) ကို ချန်ထားပါတယ်။

### A4 Calendar — NX Calendar 1.0.2 (`nx_calendar`, `outputs/NX-Calendar.apk`) ✅
- လ grid (ရက်သတ္တပတ် စတဲ့နေ့ locale အလိုက်, event အစက်, ဒီနေ့ / ရွေးထားတဲ့နေ့), ဘေးဆွဲ/မြှား/Today နဲ့ လပြောင်း, ရွေးထားတဲ့နေ့ရဲ့ event စာရင်း။
- Editor: ခေါင်းစဉ်, တစ်နေကုန်, စ/ဆုံး ရက်နဲ့ အချိန် (စ ပြောင်းရင် ကြာချိန် ထိန်း), ထပ်ခါ (နေ့/အပတ်/လ/နှစ်), reminder, နေရာ, မှတ်စု, calendar, ဖျက်။
- Account မရှိလို့ local "NX" calendar ကို အလိုလို ဆောက်ပါတယ် (ACCOUNT_TYPE_LOCAL)။ ထပ်ခါ event က DURATION နဲ့ သိမ်း (provider စည်းကမ်း)။
- Reminder: `ReminderReceiver` (EVENT_REMINDER → CalendarAlerts) — stock Calendar ရှိနေသရွေ့ stock ကပဲ notify (နှစ်ခါ မဖြစ်အောင်)။
- Intent: INSERT / EDIT / VIEW event (အခြား app တွေက event ထည့်တာ)။
- 1.0.4: ရက်စွဲဖွင့်တဲ့ link (`VIEW content://com.android.calendar/time/<ms>`) ကို CalendarActivity က လက်ခံပြီး အဲဒီနေ့ကို ရွေးပေး (stock AllInOneActivity ပိတ်ပြီးနောက် handler မရှိတော့လို့)။ `DatesTest` ၅ စု အောင်။
- Unit test (`DatesTest`) ၄ စု အောင်။ ဖုန်းမှာ: ခွင့် (ဖုန်းပိုင်ရှင် ပေးပြီး), event ထည့် (အပတ်တိုင်း → နောက်အပတ်မှာလည်း အစက်), ပြင်, ဖျက် ("Every repeat of it will be removed.")။
- ပြင်ခဲ့တာ: event အသစ်မှာ "Edit event" ပေါ်တာ (`id` က view builder ထဲမှာ View.getId() ဖြစ်နေ → `eventId`)၊ အချိန်ခလုတ် ကျိုးတာ (ဒီနှစ်ဆို နှစ် မပြ)၊ "November 2026" ခေါင်းစဉ် ပြတ်တာ (autosize)။

### A5 Contacts — NX Contacts 1.0 (`nx_contacts`) — build + unit test ✅, ဖုန်းမှာ မစစ်ရသေး
- အကြိုက်ဆုံး + A–Z စာရင်း (မြန်မာ အမည်တွေ ပထမ စာလုံးအောက်), ရှာ, avatar (ဓာတ်ပုံ / အက္ခရာ, pack အရောင်)။
- အသေးစိတ်: ခေါ်/စာပို့/အီးမေးလ် (ခေါ်ရင် dialer မှာ နံပါတ်ပဲ ဖြည့်, အလိုလို မခေါ်), နံပါတ်တွေ, အကြိုက်ဆုံး, ပြင်, ဖျက်။
- Editor: အမည်, နံပါတ်/အီးမေးလ် အများ (အမျိုးအစား chip နှိပ်ပြောင်း)။ Device contact အဖြစ် သိမ်း။
- Intent: PICK (contact / ဖုန်းနံပါတ်), INSERT, INSERT_OR_EDIT, EDIT, VIEW, QUICK_CONTACT — stock Contacts ပိတ်လည်း Dialer/Messaging အလုပ်လုပ်အောင်။
- Unit test (`NamesTest`) ၄ စု။ ဖုန်းမှာ install ပြီး၊ ဖွင့်ရင် contacts ခွင့် မေးမှာမို့ ဖုန်းပိုင်ရှင် မနိုးခင် မဖွင့်ခဲ့ပါ။

### A6 Messages — NX Messages 1.0 (`nx_messages`) — build + unit test ✅, ဖုန်းမှာ မစစ်ရသေး
- စကားဝိုင်း စာရင်း (မဖတ်ရသေးတာ bold + အစက်), bubble, စာရေး/ပို့, contact ရွေးပြီး စာအသစ်, ခေါ်ခလုတ်။
- SMS role လိုအပ်ချက်: SENDTO activity, SMS_DELIVER / WAP_PUSH_DELIVER receiver, RESPOND_VIA_MESSAGE service။
- Default ဖြစ်ရင်: ဝင်စာ inbox ထဲ သိမ်း + notification, ပို့စာ outbox → sent/failed။ Default မဟုတ်ရင် system က မှတ်။
- **MMS (ပုံပါစာ/group) မပံ့ပိုးသေး** → stock Messaging ကို default ဆက်ထားရပါမယ်။
- ဖုန်းမှာ install ပြီး, SMS ခွင့် / default ပြောင်းတာ ဖုန်းပိုင်ရှင် လုပ်ရမှာမို့ မဖွင့်ခဲ့ပါ။ စာ မပို့ခဲ့ပါ။

### A7 Phone — NX Phone 1.0 (`nx_phone`) — build + unit test ✅, ဖုန်းမှာ မစစ်ရသေး
- Keypad (အက္ခရာ, 0 ဖိရင် +, ဖုန်းနံပါတ် format, contact အမည်), Recents (ဝင်/ထွက်/လွတ် icon, ကြာချိန်), Contacts → NX Contacts။
- DIAL / tel: (အခြား app) → keypad မှာ နံပါတ်ပဲ ဖြည့် (call ခလုတ် မနှိပ်မချင်း မခေါ်)။
- Default ဖုန်း app ဖြစ်ရင်: `CallService` (InCallService) — ဖုန်းဝင် full-screen (ကိုင်/မကိုင်), ပြောနေချိန် (အသံပိတ်, ခလုတ်/DTMF, speaker, hold, ချ)။
- ဖုန်းမှာ install ပြီး, ခွင့်/default ပြောင်းတာ ဖုန်းပိုင်ရှင် လုပ်ရမှာမို့ မဖွင့်ခဲ့ပါ။ ဖုန်း မခေါ်ခဲ့ပါ။

### Super ထဲ ထည့်ခြင်း (2026-11-26)
- App ၇ ခုလုံး `/system/app` ထဲ, stock Clock / Calendar / Contacts / Files (launcher) ပိတ် (`work/nx-system/README.md`)။
- Home ပထမ screen: Calculator / Calendar / Clock နေရာကို NX app တွေနဲ့ အစားထိုး (layout backup/restore)။ အရင် layout ကို `Download/nx-home-layout.json` မှာ ချန်ထား။
- Stock Calculator (`com.android.calculator2`) က data app ဖြစ်လို့ (system မဟုတ်) မပိတ်နိုင်ပါ — drawer ထဲမှာ ကျန်ပါမယ်။
- 2026-11-26 11:57 မှာ flash လုပ်ပြီး boot စစ်ပြီး (README)။ Super ထဲမှာ NX Calendar 1.0.3 ပါပြီး 1.0.4 ကို data update အဖြစ် ထည့်ထား။ နောက် super build မှာ 1.0.4 ပါလာမယ်။

### Flash ပြီးနောက် ပြင်ခဲ့တာ (2026-11-26, data update အဖြစ် ထည့်ပြီး; super ထဲမှာ မပါသေး)
Version: Calculator 1.1.4, Clock 1.1.3, Files 1.0.4, Calendar 1.0.5, Contacts 1.0.1, Messages 1.0.1, Phone 1.0.1။
Unit test အားလုံး အောင် (၄/၅/၄/၅/၄/၂/၃)။

- **App ၇ ခုလုံး: အောက်ခြေ ကွက်ဖြူ** — nav bar အောက်မှာ Android ရဲ့ contrast scrim (အဖြူ 90 %) ဖုံးနေလို့ page အရောင် မရောက်။
  Theme မှာ `enforceNavigationBarContrast` / `enforceStatusBarContrast` = false နဲ့ `NxKit.edgeToEdge` မှာ decor ဆောက်ပြီးမှ
  flag ပိတ် (decor ဆောက်ချိန် theme ကို ပြန်ဖတ်လို့ အရင် ပိတ်ထားတာ ပျက်)။ ဖုန်းမှာ Messages နှစ် screen နဲ့ Phone မှာ စစ်ပြီး။
- **App ၇ ခုလုံး: font** — theme မှာ `android:fontFamily` = sans-serif။ စာရိုက်ကွက် ၆ ခု (Clock ၂, Files ၂, Messages ၂) နဲ့
  dialog တွေက pack font (serif) နဲ့ ပေါ်နေတာ ပြင်။ Messages စာရိုက်ကွက်မှာ စစ်ပြီး။
- **Messages: ရက်စွဲ ပြတ်တာ** — မဖတ်ရသေးတဲ့ thread မှာ "Wed" က "W" ဖြစ်နေ (vertical LinearLayout ရဲ့ default MATCH_PARENT
  ကလေးက wrap_content column ထဲမှာ အကျယ် မတွက်ခံရ)။ WRAP_CONTENT ပေး။ စစ်ပြီး။
- **Phone: Recents ဗလာ** — call log provider က sort order ထဲက `LIMIT` ကို လက်မခံလို့ query ကျပြီး "No calls yet"။
  `limit` query parameter သုံး။ စစ်ပြီး (call log ပေါ်)။
- **Phone → Contacts tab ဘာမှ မဖြစ်** — `MAIN + APP_CONTACTS` က result -91 (intent not resolved): `startActivity` က
  DEFAULT category လို။ Calculator / Files / Calendar / Messages / Contacts ရဲ့ main filter မှာ DEFAULT ထည့်။ စစ်ပြီး
  (NX Contacts ပွင့်, Back နဲ့ Phone ပြန်ရောက်)။
- **Notification ခွင့်** — Calendar (reminder), Messages (default ဖြစ်ချိန် စာဝင်), Phone (default ဖြစ်ချိန် ဖုန်းဝင်)
  က POST_NOTIFICATIONS မတောင်းထား။ `NxKit.askNotificationsOnce` (တစ်ခါပဲ မေး; ခွင့် dialog တစ်ခုပြီးမှ)။
- **Calendar 1.0.4/1.0.5: ရက်စွဲ link** — `VIEW content://com.android.calendar/time/<ms>` ကို CalendarActivity လက်ခံ။
- ဖုန်းမှာ Contacts (ထည့်/ပြင်/favourite/ရှာ/ဖျက်, test contact ဖျက်ပြီး) စစ်ပြီး။ Messages / Phone ကို ကြည့်ရုံပဲ —
  စာ မပို့, ဖုန်း မခေါ်။ Default SMS / Phone app က stock အတိုင်း။
- Calendar ရက်စွဲ link: 25 Dec 2026 link နဲ့ ဖွင့်ရင် December 2026 / 25 ကို ရွေးပြီး ပွင့် (စစ်ပြီး)။ Notification ခွင့် dialog
  ပေါ်ပြီး ဖုန်းပိုင်ရှင် Allow နှိပ်။
- **ကျန်တဲ့ NX app တွေမှာ ကွက်ဖြူ** (theme မှာ `enforceNavigationBarContrast` / `enforceStatusBarContrast` = false):
  NX Themes 2.14 (`outputs/NX-Themes-2.14.apk`, light + night theme), NX Quickstep 0.13.8 (Recents theme နဲ့ hub screen ၆ ခုအတွက်
  `NxPageTheme` အသစ်), NX Gallery 1.1.1, NX Browser 1.0.1။ NX Home က Flutter မှာ `systemNavigationBarContrastEnforced: false`
  ထားပြီးသား။ ဖုန်းမှာ အောက်ခြေ pixel (y 1150) ကို ထည့်ခင် / ထည့်ပြီး စစ်: ထည့်ခင် screen ၈ ခုလုံး `(254,253,254)` လောက်
  (page အပေါ် အဖြူ 90 %), ထည့်ပြီး ၈ ခုလုံး (NX Themes, hub ၄ ခု, Gallery, Browser, Recents) page အရောင်အတိုင်း။
- 2026-11-26 12:36 မှာ အပေါ်က app ၁၁ ခုလုံး ပါတဲ့ super အသစ်ကို flash လုပ်ပြီး boot / version / intent စစ်ပြီး (README, "2026-11-26 b")။

### တင်းကြပ်စစ်ဆေးမှု (2026-11-26 နေ့လည်)
စစ်ပုံ: Android Lint (app ၇ ခု), en/my string နှိုင်းယှဉ် (အမည်, format argument), code ထဲက English စာ ရှာ,
ဖုန်းမှာ screen ၂၀ ကို light/dark × English/မြန်မာ (per-app locale `cmd locale set-app-locales`, `cmd uimode night`) နဲ့
ဓာတ်ပုံ (contact sheet) — စစ်ပြီး setting ပြန်ထား (night no, locale default)။
Version: Calculator 1.1.5, Clock 1.1.4, Files 1.0.5, Calendar 1.0.6, Contacts 1.0.2, Messages 1.0.2, Phone 1.0.2။

တွေ့ပြီး ပြင်ခဲ့တာ:
- **Keyboard က အောက်ခြေကို ဖုံး** (app အားလုံး): edge-to-edge မှာ adjustResize က window မချုံ့တော့ — `NxKit.padForBars` က IME inset
  ကိုပါ အောက်ခြေ padding ပေး။ Messages စာရိုက်ကွက်/ပို့ခလုတ် keyboard အပေါ် ရောက်ပြီ (စစ်ပြီး)။
- **Calendar ဂဏန်း မညီ** (မြန်မာ): java.time formatter က ASCII "26"/"2026", grid က "၂၆" — `withDecimalStyle(DecimalStyle.of(loc))`။
- **Calendar အချိန်ခလုတ် ပြတ်** (မြန်မာ): "၁၄:၀၀" → "၁၄:" — chip တစ်ကြောင်း, ရက်စွဲ chip က ကျန်နေရာ ယူ (ellipsize)။
- **Calendar reminder label**: အခြား app ရဲ့ ၂ ရက် reminder ကို "2880 min before" → "2 days before" (plurals)။
- **Contacts / Calendar edit ခေါင်းစဉ်** မြန်မာမှာ ၂ ကြောင်း → တစ်ကြောင်း autosize။
- **Clock Timer** မြန်မာမှာ "၀၀h ၀၀m ၀၀s" ("ooh oom oos" ပုံ) → string resource, မြန်မာ "၀၀:၀၀:၀၀"။
- **Messages**: စာထဲက link / ဖုန်း / email နှိပ်လို့ရ (Linkify); စကားပြောခန်း ဖွင့်ရင် အဲဒီ notification ပျောက်။
- ညက စမ်းခဲ့တဲ့ Clock test alarm ၃ ခု ("Quick alarm 4:56") ဖျက်။
Lint ကျန်တာ (ပြင်ရန် မလို): Phone `MissingPermission` (can() + runCatching ရှိ), Clock exact alarm (USE_EXACT_ALARM ရှိ),
Messages protected-broadcast receiver (BROADCAST_SMS / BROADCAST_WAP_PUSH permission ရှိ)။

### MMS နဲ့ stock app အစားထိုးခြင်း (2026-11-26 နေ့လည်, ဖုန်းပိုင်ရှင် ရွေးချယ်ချက်: MMS ထည့်ပြီးမှ Phone + Messages နှစ်ခုလုံး)
- **NX Messages 1.1 (MMS)**: `Pdu.kt` (OMA MMS / WSP PDU ဖတ်/ရေး — notification-ind, retrieve-conf, send-req, send-conf,
  notifyresp-ind; Android မလို, `PduTest` ၆ စု), `Mms.kt` (WAP push → provider ထဲ "ပုံပါတဲ့ စာ" သိမ်း → `downloadMultimediaMessage`
  → retrieve-conf ကို content://mms + part + addr သိမ်း → notification + notifyresp; ပို့ရင် ပုံကို carrier အရွယ်အစား ကန့်သတ်ချက်
  အထိ JPEG ချုံ့ → SMIL + ပုံ + စာ m-send-req → outbox → `sendMultimediaMessage` → sent/failed), `MmsFiles` (PDU ဖိုင် provider,
  uri grant), receivers ၃ ခု (push / downloaded / sent, goAsync)။ UI: ပုံ ပူးတွဲခလုတ်, ပုံ preview + ဖယ်, share (SEND image/*),
  bubble ထဲ ပုံ (thumbnail, နှိပ်ရင် full screen), "ဒေါင်းလုဒ်လုပ်နေတယ်… / နှိပ်ပြီး ဒေါင်းလုဒ်" , thread စာရင်းမှာ "ပုံပါတဲ့ စာ"။
  Group MMS ကို ပို့သူရဲ့ thread ထဲ ထည့် (ကိုယ့်နံပါတ် မသိလို့)။ ဖုန်းထဲမှာ MMS မရှိသေးလို့ တကယ့် ပို့/လက်ခံ မစမ်းရသေး
  (NX Messages default ဖြစ်ပြီး mobile data ဖွင့်ထားမှ)။
- **NX Phone 1.1**: ဖုန်းပြောနေစဉ် proximity wake lock (earpiece ဖြစ်ရင် နားကပ်ချိန် screen ပိတ်, ပါးနဲ့ ခလုတ် မထိ),
  notification ခွင့် မရှိရင် ဖုန်းဝင် screen ကို တိုက်ရိုက် ဖွင့်။
- **Stock Calculator** (`com.android.calculator2`, adb data app) uninstall (ဖုန်းပိုင်ရှင် ခွင့်ပြု)။
- **Super ပြင်ဆင်ပြီး (မ build ရသေး)**: NXIdentity 1.6 — `config_defaultDialer` = dev.nx1.phone, `config_defaultSms` = dev.nx1.messages
  (ဖုန်းအသစ် / factory reset မှာ default; ရှိပြီးသား ရွေးချယ်မှု မပြောင်း)။ Component override — stock Dialer `main.impl.MainActivity`,
  Messaging `ConversationListActivity` launcher ပိတ်။
- **Home**: layout backup (`Download/nx-home-layout-before-nx-phone.json`) → ပထမ screen နဲ့ dock ရဲ့ stock Phone/Messaging ကို
  NX Phone/NX Messages နဲ့ အစားထိုး, screen 2 က ထပ်နေတာနဲ့ stock Messaging folder ဖယ် → restore (`nx-home-layout-nx-phone.json`)။
- ကျန်: ဖုန်းပိုင်ရှင်က NX Messages / NX Phone ကို default လုပ် (system dialog), MMS တကယ်စမ်း, ဖုန်းဝင်ချိန် NX Phone screen စမ်း,
  ပြီးမှ super build + flash။
- 2026-11-26 13:32 super c flash (README "2026-11-26 c"): stock Phone/Messaging launcher ပိတ်, NX ကို default (ဖုန်းအသစ်), MMS/ဖုန်းခေါ် စမ်းမှု ကျော် (ဖုန်းပိုင်ရှင်)။ Role တွေ stock အတိုင်း — ဖုန်းပိုင်ရှင် "Default လုပ်မယ်" နှိပ်ရန်။ NX Phone 1.1.1: call log intent → Recents။

### ဖုန်းမှာ ကိုယ်တိုင်စမ်း (2026-11-26 14:00–, ဖုန်းပိုင်ရှင် ခွင့်ပြု: default ပြောင်း, အတု MMS, ဝင်လာတာပဲ)
- **အခြေအနေ**: ATOM SIM (41406) ထိုင်းမှာ roaming (520-05), mobile data ဖွင့်; APN "Telenor INTERNET" (default,ia,supl) တစ်ခုပဲ —
  **MMS APN / MMSC မရှိ** (ဘယ် app နဲ့မဆို MMS တကယ် မရနိုင်; APN တန်ဖိုး ခန့်မှန်းမထည့်)။
- **Default**: `cmd role add-role-holder` နဲ့ SMS = NX Messages, DIALER = NX Phone။ Role ကနေ SMS/MMS/WAP push/notification
  ခွင့်တွေ အလိုလို ရ။ "Default လုပ်မယ်" card နှစ်ခုလုံး ပျောက်။
- **အတု MMS** (debug build သီးသန့် `MmsTestReceiver`, `app/src/debug`; release ထဲ မပါ): notification-ind → `Mms.onPush` → သိမ်း +
  notification + `downloadMultimediaMessage` (MmsService ချိတ်, APN မရှိလို့ ရလဒ် မပြန်) → "ပုံပါတဲ့ စာ · ဒေါင်းလုဒ်လုပ်နေတယ်…" →
  retrieve-conf (ဆွဲထားတဲ့ ပုံ + မြန်မာစာ) → `Mms.onDownloaded` → ပုံ + စာ bubble, notification, ပုံနှိပ် full screen, thread စာရင်း
  "ပုံပါတဲ့ စာ"။ Share (SEND image) နဲ့ photo picker ကနေ ပုံ preview / ဖယ် (မပို့)။ ပြီးရင် test thread, test ပုံ ဖျက်။
- **တွေ့ပြီး ပြင် (NX Messages 1.1.1)**: (1) MmsService က ရလဒ် မပြန်ရင် "ဒေါင်းလုဒ်လုပ်နေတယ်…" မှာ အမြဲ ပိတ်မိ → ၁၀ မိနစ် ကျော်ရင်
  "နှိပ်ပြီး ဒေါင်းလုဒ်" (retry စမ်းပြီး)။ (2) download ပြီး notification row ဖျက်တာကို screen က မမြင် (mms-sms ကိုပဲ အသိပေး) →
  observer ထည့်။ (3) thread စာရင်းမှာ စာမပါတဲ့ MMS ဗလာ → "ပုံပါတဲ့ စာ"။ (4) ဖတ်မရတဲ့ share ပုံ → ဗလာ preview အစား
  "ပုံကို ဖတ်လို့ မရပါ" + ဖယ်။ (5) READ_CELL_BROADCASTS (SMS default app ကို ပေးတဲ့ အရေးပေါ်သတိပေး ခွင့်) ကြေညာ။
- **ဘေးကင်းရေး fix (NXIdentity 1.7, super လို)**: `config_defaultDialer` = NX Phone ဆိုရင် Telecom ရဲ့ "system dialer" က
  `dev.nx1.phone/com.android.incallui.InCallServiceImpl` (မရှိတဲ့ component) ဖြစ် → အရေးပေါ်ဖုန်း / default dialer ပျက်ရင် သုံးတဲ့
  အရန် in-call screen မရှိ။ Dialer config ကို stock အတိုင်း ပြန်ထား (SMS ပဲ NX)။ RRO က static မို့ data update မရ — နောက် flash မှာ။
- **ဖုန်းဝင် တကယ် (14:21)**: screen မပေါ်ဘဲ missed ဖြစ် — Telecom log: default dialer = system dialer (NXIdentity 1.6 ကြောင့်
  နှစ်ခုလုံး dev.nx1.phone) ဆိုရင် Telecom က default dialer ကို မချိတ်ဘဲ system component
  `dev.nx1.phone/com.android.incallui.InCallServiceImpl` ကိုပဲ ချိတ် — မရှိလို့ UI လုံးဝ မရှိ။
- **NX Phone 1.1.2 / 1.1.3**: (1) အဲဒီ class အမည်နဲ့ service (`com.android.incallui.InCallServiceImpl` extends CallService, UI
  metadata မပါ — 1.7 မှာ Telecom က INVALID အဖြစ် လျစ်လျူရှု) → reflash မလိုဘဲ ဖုန်းဝင် UI ပြန်ရ။ (2) **crash fix**: `onCallAdded`
  ထဲက `calls += call` က InCallService.getCalls() (read-only) ကို ညွှန်နေလို့ ဖုန်းဝင်တိုင်း crash (1.0 ကတည်းက) → Telecom ရဲ့
  getCalls() ကိုပဲ သုံး။
- **အတု ဖုန်းဝင် test** (debug build `TestConnectionService` + `TestCallReceiver`, `app/src/debug`; release ထဲ မပါ, test PhoneAccount
  ကို `telecom set-phone-account-enabled` နဲ့ ဖွင့်): ဖုန်းဝင် screen ✅, ကိုင် ✅ (timer), Mute ✅, Speaker ✅ (proximity လွှတ်/ပြန်ယူ),
  Hold/Unhold ✅ ("On hold"), DTMF ✅, ချ ✅ (screen ပိတ်, proximity လွှတ်, notification ရှင်း), Decline ✅, notification ထဲက
  ANSWER / DECLINE ✅ (unlock ဖြစ်နေရင် heads-up — Android ပုံမှန်), ခေါ်သူချ → missed + Telecom notification → နှိပ်ရင် NX Recents ✅,
  screen ပိတ်/lock ချိန် ဖုန်းဝင် → screen ပွင့်ပြီး lock ပေါ်မှာ NX screen ✅။ Crash မရှိ။ ပြီးရင် test account ဖြုတ်, fake call log
  ၆ ခု ဖျက်, release 1.1.3 ပြန်ထည့်။ ဖုန်းက lock screen မှာ ကျန် (unlock မလုပ်)။
- မစမ်းရသေး: ဝင်လာတဲ့ SMS တကယ် (စောင့်နေ), MMS တကယ် (APN မရှိ), ဖုန်းခေါ်ထွက် (roaming, ဖုန်းပိုင်ရှင် မခေါ်ခိုင်း),
  NXIdentity 1.7 (stock system dialer + NX default) လမ်းကြောင်း — flash ပြီးမှ။
- 2026-11-28 17:01 super d flash (README "Super d"): NX Home 0.19.3 (Google 37 + third-party 41 app icons, pack ၁၀ ခု), NX Phone 1.1.3, NX Messages 1.1.1, NXIdentity 1.7။ Telecom: default = NX Phone, system dialer = stock (အရန်)။ Google icon: Erosensi pack မှာ Google / Play Store / YouTube သူ့ icon နဲ့ (ဖုန်းမှာ စစ်ပြီး)။
- 2026-11-28 18:50 NX Home 0.19.4 (`outputs/NX-Home-0.19.4-release-arm64.apk`; 18:59 super e နဲ့ flash ပြီး၊ README "Super e"): All apps animation ချောမွေ့အောင်။ Impeller ဖွင့်၊ drawer က လက်ချောင်းနဲ့ လိုက်ပြီး spring နဲ့ ငြိမ်၊ Home ကို snapshot ပုံတစ်ပုံနဲ့ ဆွဲ (drawer ဖုံးထားချိန် snapshot သိမ်း)၊ icon တွေ bitmap cache၊ keyboard ပေါ်ရင် Home အရွယ် မပြောင်း။ တိုင်းတာ (`nx_home/tool/drawer_bench.sh`): ရွေ့နေစဉ် vsync လွတ်တာ 69/8 motion → 1–5/6 motion၊ raster thread CPU 1944 → 630 ms။ စမ်းပြီး မသုံးတာ: SurfaceView mode, DisableMergedPlatformUIThread (3.41 မှာ crash)။ အသေးစိတ် `nx_home/README.md` "Drawer motion and rendering"။

# Theme pack ကို APK update မလိုဘဲ ထည့်နိုင်အောင် (analysis, 2026-11-25)

## ပြဿနာ

အခု theme pack တစ်ခု ထည့်တိုင်း code ထဲမှာ နေရာ အများကြီး ပြင်ရပါတယ်။ Bagan ဆိုရင် ဖိုင် ၂၉ ခုမှာ ပါပါတယ်။
Luffy နဲ့ Cypher ကို ထည့်တုန်းကလည်း အောက်က နေရာတွေကို ပြင်ခဲ့ရပါတယ်:

| နေရာ | Pack တစ်ခုအတွက် ပြင်ရတာ | ပြန် build ရတာ |
|---|---|---|
| NX Themes | `ThemeStore` (spec, wallpaper id)၊ `IconPacks` (id, label, preview drawable)၊ `SoundPacks.ALL`၊ `LockClocks.forPack`၊ `StoreArt` banner၊ `WallpaperActivity`၊ `EditorActivity`၊ `PackDetailActivity`၊ string ၂ ခု၊ manifest၊ live wallpaper class (`<Pack>LiveWallpaper.kt`)၊ webp ၃ ခု၊ preview icon ၄ ခု | NX Themes APK |
| NX Home | `nx_<pack>_icons.dart` (icon painter)၊ `nx_icons.dart`၊ clock widget (`nx_paper_note_clock.dart`, `nx_home_widgets.dart`) | NX Home APK |
| System icon | `<pack>.py` + `build_icon_overlays.py` → RRO ၂၅ ခု | Super |
| Sound / haptic | `make_pack_sounds.py`၊ `make_pack_haptics.py` → `/product/media/audio` | Super |
| Store banner | `make_banners.py` | NX Themes APK |

ဒါကြောင့် pack တိုင်းမှာ **NX Themes APK + NX Home APK + super flash** လိုပါတယ်။

## ရည်မှန်းချက်

Pack ကို **data ဖိုင်တစ်ခု (`.nxtheme`)** အဖြစ် ထည့်လို့ ရရမယ်။ ဥပမာ Files ကနေ ဖွင့်တာ၊ share လုပ်တာ ဒါမှမဟုတ် store ကနေ download လုပ်တာ။
Code နဲ့ OS ကို **တစ်ကြိမ်ပဲ** update လုပ်ပြီး နောက်ပိုင်း pack အသစ်တွေက ဖိုင်သက်သက်ပဲ ဖြစ်ရမယ်။

## ဖုန်းမှာ စစ်ထားတဲ့ အချက်များ (NX1, Android 17 CP3A)

| မေးခွန်း | အဖြေ | သက်သေ |
|---|---|---|
| System app icon ကို runtime မှာ ပြောင်းလို့ ရလား | **ရနိုင်ပါတယ် (prototype လိုသေး)** | `FabricatedOverlay.setResourceValue(name, ParcelFileDescriptor, config)` ရှိလို့ PNG drawable ကို runtime overlay (FRRO) အဖြစ် ထည့်လို့ ရပါတယ်။ `setTargetOverlayable` လည်း ရှိပါတယ်။ NX Themes မှာ `CHANGE_OVERLAY_PACKAGES` ရှိပါတယ်။ Shell ကနေ FRRO ဖန်တီးတာကို ပိတ်ထားလို့ app ကနေ စမ်းရပါမယ် |
| Ringtone / notification / alarm | **ရပါတယ်** | MediaStore (`Ringtones/`) ထဲ ထည့်ပြီး `setActualDefaultRingtoneUri` နဲ့ သတ်မှတ်ရင် system က `/data/system_de/…/ringtones` cache ထဲ ကူးပါတယ် (`system_server` → `ringtone_file` ခွင့်ရှိ) |
| Lock / charging / low battery sound | **ဖိုင်ကို data ကနေ မရပါ** | SystemUI (`SoundPool.load(path)`) နဲ့ system_server (`"file://" + path`) က path နဲ့ပဲ ဖွင့်ပါတယ်။ NX Themes ရဲ့ data (`platform_app_36`) နဲ့ shared storage (`media_rw_data_file`) ဖိုင်တွေကို ဖွင့်ခွင့် မရှိပါ |
| Ringtone haptic (`vibration_uri`) | **ဖိုင်ကို data ကနေ မရပါ** | Telecom (system_server) က file path နဲ့ ဖတ်လို့ အပေါ်ကနဲ့ အတူတူ ဖြစ်ပါတယ် |
| Wallpaper၊ banner၊ အရောင်၊ lock clock၊ font ရွေးချယ်မှု | **ရပါတယ်** | WallpaperManager က bitmap ကို လက်ခံပါတယ်။ Clock က Settings JSON ပဲ ဖြစ်ပါတယ်။ Font က image ထဲက overlay ၅ ခုထဲက ရွေးတာပါ |
| Live wallpaper | **တစ်ကြိမ် code လိုပါတယ်** | အခု pack တစ်ခုစီမှာ class တစ်ခုစီ ရှိပါတယ်။ JSON နဲ့ ထိန်းလို့ရတဲ့ engine တစ်ခုတည်း ပြောင်းရပါမယ် |
| NX Home icon နဲ့ clock | **တစ်ကြိမ် code လိုပါတယ်** | Dart painter တွေကို compile ထားတာမို့ PNG/SVG ကို ContentProvider ကနေ ဖတ်တဲ့ ပုံစံ ပြောင်းရပါမယ် |

## အဖြေ: "Style library + data pack"

System က path နဲ့ပဲ ဖတ်တဲ့ အရာတွေ (UI sound, haptic, font) ကို **image ထဲမှာ style library** အဖြစ် ထားပါမယ်။ Pack ကနေ style id နဲ့ ရွေးပါမယ်
(font overlay ၅ ခုကို အခု သုံးနေတဲ့ ပုံစံအတိုင်း)။ ကျန်တာ အားလုံးကို pack ဖိုင်ထဲက data နဲ့ လုပ်ပါမယ်။

```
luffy.nxtheme  (zip)
├── manifest.json        id, version, name {en, my}, seed, style, dark, font style, clock style,
│                        sound style (UI + haptic library id), live wallpaper config, author, minNx
├── banner.webp          1080×675 (N6)
├── wallpaper/home.webp, lock.webp      (+ live.json: layers, parallax, particles)
├── icons/<app>.png      system app ၂၅ ခု + NX Home kind ၂၈ ခု (432×432 adaptive foreground/full)
├── icons/preview/*.png  store preview ၄ ခု
└── sounds/ring.ogg, notify.ogg, alarm.ogg
```

| အပိုင်း | Pack ကနေ | Image ထဲက library |
|---|---|---|
| အရောင်၊ style၊ dark | manifest | — |
| Wallpaper (static) | `wallpaper/*.webp` | — |
| Live wallpaper | `live.json` (layer + effect) | Generic engine တစ်ခု (NX Themes) |
| Banner | `banner.webp` | — |
| System app icon | `icons/*.png` → FRRO (pack တစ်ခုစီ၊ app တစ်ခုစီ) | ပါပြီးသား icon RRO တွေ ဆက်ရှိနေမယ် (fallback) |
| NX Home icon | `icons/*.png` → NX Themes provider | NX Home ရဲ့ icon loader |
| Ringtone၊ notification၊ alarm | `sounds/*.ogg` → MediaStore | — |
| Lock၊ charging၊ battery sound | `soundStyle` id | `/product/media/audio/ui/nx/<style>/` (kalimba, bell, flute, marimba, …) |
| Ringtone haptic | `hapticStyle` id | `/product/media/audio/vibrations/nx/<style>.ahv` |
| Font | `font` id | Font overlay ၅ ခု |
| Lock clock | `clock` + seed | DIGITAL_CLOCK_FLEX (SystemUI) |

ပါပြီးသား pack တွေ (Naruto, Bagan, …) ကိုလည်း generator တွေကနေ `.nxtheme` ထုတ်ပြီး ဒီ format နဲ့ပဲ ထည့်ပါမယ်။
ဒါဆို built-in pack နဲ့ download pack က code လမ်းကြောင်း တစ်ခုတည်း ဖြစ်ပါမယ်။

## E1 ရလဒ် (FRRO icon, 2026-11-25)

NX Themes ထဲမှာ `FabricatedIcons.kt` (FRRO helper) နဲ့ `FrroLabReceiver` (adb ကပဲ ခေါ်လို့ရတဲ့ lab, `DUMP` permission) ကို ရေးပြီး
Calculator ရဲ့ `mipmap/ic_app_calculator` ကို Mow Mow calculator PNG နဲ့ စမ်းခဲ့ပါတယ်။

| PNG ရဲ့ နေရာ | ရလဒ် | အကြောင်း |
|---|---|---|
| NX Themes data (`cache/`) | ❌ | `avc: denied { read } scontext=u:r:idmap tcontext=app_data_file` |
| PackageInstaller session ဖိုင် (`openRead`) | ❌ | ဖိုင်က `apk_tmp_file` ဖြစ်လို့ ဖတ်ခွင့်ရှိပေမဲ့ fd ကို system_server က ဖွင့်ထားလို့ `denied { use } … tcontext=system_server tclass=fd` |
| **APK asset** (`assets.openFd`) | ✅ | App ကိုယ်တိုင် ဖွင့်တဲ့ fd ဖြစ်ပြီး `apk_data_file` ကို idmap ဖတ်ခွင့်ရှိပါတယ် |

- Overlay ကို `dev.nx1.themes:nxpack_lab_com_android_calculator2` အဖြစ် ဖန်တီးပြီး ဖွင့်ထားပါတယ်။ Resource က
  `frro://data/resource-cache/…frro?offset=16&size=22987` ကို resolve ဖြစ်ပါတယ် (PNG ကို system က ကိုယ့် store ထဲ ကူးထားတာပါ)။
- ပါပြီးသား NX icon RRO ကို ဖွင့်ထားလျက်နဲ့ **FRRO က ဦးစားပေးခံရပါတယ်**။
- Settings ရဲ့ app info မှာ icon ပြောင်းသွားတာ မြင်ရပါတယ်။
- တွေ့ခဲ့တဲ့ ပြဿနာတွေ:
  - Builder လမ်းကြောင်းမှာ `setOwningPackage` ကို ကိုယ်တိုင် ခေါ်ရပါတယ်။ မခေါ်ရင် "UID … does not own packageName" ဖြစ်ပါတယ်။
  - PNG တစ်ပုံတည်း ဆိုရင် legacy icon အဖြစ် အဝိုင်းထဲမှာ သေးနေပါတယ်။ Target app ရဲ့ adaptive icon layer (foreground/background resource)
    တွေကို override လုပ်ရပါမယ်။ App တစ်ခုချင်းရဲ့ layer နာမည်တွေကို APK ကနေ ထုတ်ယူရပါမယ်။
- **Reboot ပြီးလည်း ကျန်ပါတယ်။** Overlay က enabled ဖြစ်နေဆဲပြီး `frro://…` ကို resolve ဖြစ်ဆဲပါ။
- **ဖယ်ဖို့ ID ကို တိုက်ရိုက် တည်ဆောက်ရပါမယ်။** `getOverlayInfosForTarget` က package visibility နဲ့ စစ်ထုတ်ပါတယ်။ NX Themes က
  `dev.nx1.home` ကိုပဲ မြင်ရလို့ Calculator ရဲ့ overlay ကို ရှာမတွေ့ပါ ("removed none")။ `OverlayIdentifier(packageName, overlayName)`
  (hidden constructor) နဲ့ တိုက်ရိုက် ဖယ်ပြီး အလုပ်ဖြစ်ပါတယ်။ Lab overlay ကို ဖုန်းကနေ ဖယ်ပြီးပါပြီ။
  Pack တစ်ခုက ဘယ် FRRO တွေ ဖန်တီးထားလဲကို NX Themes က ကိုယ်တိုင် မှတ်ထားရပါမယ်။ ဒါမှမဟုတ် `<queries>` ထည့်ရပါမယ်။

**အဓိပ္ပာယ်:** System app icon တွေအတွက် PNG က **APK ထဲမှာ** ရှိရပါမယ်။ ဒါပေမဲ့ NX Themes APK ဖြစ်ဖို့ မလိုပါ။
Pack ကို **resource-only APK** (code မပါ၊ `hasCode=false`) အဖြစ် ထုတ်ပြီး install လုပ်ရင် NX Themes က
`createPackageContext(pack).assets.openFd(…)` နဲ့ ကိုယ်တိုင် ဖွင့်ပြီး FRRO ဖန်တီးနိုင်ပါတယ်။
ဒါဆို theme အသစ်တိုင်းအတွက် NX Themes update၊ NX Home update၊ super flash မလိုတော့ပါ။ Pack APK တစ်ခုပဲ install လုပ်ရပါမယ်
(Samsung/Xiaomi theme package ပုံစံမျိုးပါ)။ Zip (`.nxtheme`) pack တွေမှာတော့ system icon မှလွဲပြီး ကျန်တာ အားလုံး ရပါမယ်။

## E2 ရလဒ် (data ကနေ ringtone, 2026-11-25)

`ImportedSounds.kt` က pack ogg ကို MediaStore (`Ringtones/NX/<pack>/NXD_<pack>_ringtone.ogg`, `IS_PENDING` နဲ့ ရေးပြီးမှ ဖွင့်) ထဲ
ထည့်ပြီး `setActualDefaultRingtoneUri` နဲ့ သတ်မှတ်ပါတယ်။ Lab action `SOUND_IMPORT` / `SOUND_SET` / `SOUND_REMOVE` နဲ့ စမ်းခဲ့ပါတယ်
(Cypher ring ကို `assets/e2_lab/ring.ogg` အဖြစ်)။

- ✅ **Storage permission မလိုပါ။** Owner က `dev.nx1.themes` ဖြစ်ပြီး `is_ringtone=1`, duration 8100 ms ဖြစ်ပါတယ်။
- ✅ **System ringtone cache ထဲ ကူးပါတယ်။** `content read --uri content://settings/system/ringtone_cache` ရဲ့ md5 က import
  လုပ်ထားတဲ့ ဖိုင်နဲ့ တူပါတယ် (`8c58aae7…`)။ Telecom က အဲဒီ cache ကနေ ဖွင့်လို့ ဖုန်းခေါ်ရင် ဒီအသံ မြည်ပါမယ်။
- Title ကို MediaStore က ogg tag ကနေ ယူပါတယ် ("Nuclear Cypher Decrypt")။ Pack ogg ထဲမှာ `TITLE` tag ထည့်ထားရပါမယ်။
- **ပြန်ထားတဲ့အခါ `settings put` နဲ့ မရပါ။** Cache က မပြောင်းလို့ `RingtoneManager` ကနေ ပြန်သတ်မှတ်ရပါမယ်။ Erosensi ကို ပြန်ထားပြီး
  cache က `NXP_erosensi_ring.ogg` နဲ့ ပြန်တူသွားပါပြီ (`983d79e2…`)။ Lab ဖိုင်နဲ့ folder ကို ဖျက်ပြီးပါပြီ။
- Notification နဲ့ alarm ကလည်း လမ်းကြောင်းအတူတူ ဖြစ်လို့ (`IS_NOTIFICATION` / `IS_ALARM`) သီးသန့် မစမ်းရသေးပါ။
- **Haptic (`vibration_uri`) ကို မစမ်းရသေးပါ။** `config_ringtoneVibrationSettingsSupported` ပါတဲ့ NXIdentity 1.5 ကို flash ပြီးမှ
  စမ်းလို့ ရပါမယ်။ Haptic ဖိုင်က image ထဲက library (`/product/media/audio/vibrations/nx/<style>.ahv`) ကပဲ လာပါမယ်။

**အဓိပ္ပာယ်:** `.nxtheme` pack ရဲ့ `sounds/ring.ogg`, `notify.ogg`, `alarm.ogg` ကို super မလိုဘဲ ထည့်လို့ ရပါပြီ။

## `.nxtheme` v1 + importer (2026-11-25)

**Format v1** (`DataPacks.kt` မှာ မှတ်ထားပါတယ်၊ `make_nxtheme.py` နဲ့ ထုတ်ပါတယ်):

```
<id>.nxtheme (zip, webp/ogg ကို STORED)
├── manifest.json   {"format":"nxtheme","v":1,"id","version","author","name":{"en","my"},"seed","style","dark",
│                    "iconPack","font","clock","uiSounds","haptics"}   ← နောက်ဆုံး ၅ ခုက image ထဲက library id
├── banner.webp            (မဖြစ်မနေ, N6)
├── wallpaper/home.webp    (မဖြစ်မနေ)
├── wallpaper/lock.webp    (မဖြစ်မနေ)
└── sounds/ring.ogg, notify.ogg, alarm.ogg   (မပါလည်း ရ)
```

- **System icon ကို v1 zip ထဲ မထည့်ပါ။** E1 အရ FRRO အတွက် PNG က APK ထဲမှာ ရှိရလို့ `iconPack` နဲ့ library ထဲက pack ကို ရွေးပါတယ်။
  Pack APK လမ်းကြောင်းကို နောက်အဆင့်မှာ ထည့်ပါမယ်။
- သိမ်းတဲ့နေရာ: device-protected `files/packs/<id>/`။ Store ထဲမှာ theme id က `pack-<id>` ဖြစ်လို့ built-in နဲ့ မတိုက်ပါ။
  Id တူတာကို ထပ်ထည့်ရင် version အသစ်အဖြစ် အစားထိုးပါတယ်။
- Import လုပ်ချိန်မှာ ringtone တွေကို MediaStore ထဲပဲ ထည့်ပါတယ်။ **Apply မလုပ်မချင်း ဖုန်းရဲ့ setting ကို မပြောင်းပါ။**
- Lock wallpaper ရဲ့ အလင်းကို import ချိန်မှာ တိုင်းပြီး (`_lockDark`) lock clock အရောင်အတွက် သုံးပါတယ်။
- ထည့်တဲ့ လမ်း ၃ ခု: Store → Mine → "Theme pack ဖိုင် ထည့်ရန်" (SAF)၊ Files/share ကနေ ဖွင့်တာ (`PackImportActivity`)၊
  adb (`content write --uri content://dev.nx1.themes.packs/import < x.nxtheme`, `DUMP` လို)။
- Pack detail မှာ "Pack ကို ဖယ်ရန်" ပါပါတယ်။ ဖိုင်တွေနဲ့ MediaStore အသံတွေကို ဖျက်ပါတယ်။

**ဖုန်းမှာ စမ်းခဲ့တာ** (`sea_lab.nxtheme`: Luffy art + Luffy အသံ, seed `#2E6FA8`, 418 KB)

| စမ်းတာ | ရလဒ် |
|---|---|
| adb ကနေ import | ✅ `pack-sea_lab`၊ အသံ ၃ ခု `Ringtones/ Notifications/ Alarms/NX/pack-sea_lab/` ထဲ ရောက် |
| Store home | ✅ Carousel dot ၉ → ၁၀ (Sea Lab ပါလာ) |
| Manifest မပါ | ✅ ငြင်း ("no manifest.json") |
| Banner မပါ | ✅ ငြင်း ("banner.webp is missing") |
| `../../shared_prefs/evil.xml` entry | ✅ ငြင်း (Android `ZipInputStream` က "Invalid zip entry path") |
| Id `../evil` | ✅ ငြင်း |
| Ogg မဟုတ်တဲ့ ring.ogg | ✅ ငြင်း |
| Zip မဟုတ်တဲ့ ဖိုင် | ✅ ငြင်း (message က "no manifest.json" ဖြစ်နေလို့ ပိုရှင်းအောင် ပြင်နိုင်) |
| Detail page | ✅ Pack ဖိုင်ထဲက Home/Lock ပုံ၊ chip ၆ ခု၊ "Remove pack" |
| Apply: အရောင်၊ font၊ lock clock | ✅ `FF2E6FA8`၊ `font.soft`၊ ROUND |
| Apply: wallpaper | ✅ Home နဲ့ Lock ကို pack ဖိုင်ကနေ (`SET_STATIC` id 81/82) |
| Apply: ringtone၊ notification၊ alarm | ✅ MediaStore item ၃ ခု၊ ringtone cache md5 က pack ဖိုင်နဲ့ တူ |
| Apply: NX Home icon | ✅ Luffy icon ပေါ် |
| Apply: system app icon၊ UI sound၊ haptic | ➖ Luffy library က flash ထားတဲ့ image ထဲ မပါသေးလို့ မူလအတိုင်း ကျန် (error မတက်) |
| "In use" badge၊ Mine tab | ✅ "Icons Luffy · Font Soft · Sounds Sea Lab" |
| Restore | ✅ အရောင်၊ font၊ clock၊ wallpaper၊ ringtone ၃ ခု (cache md5 ပါ) erosensi ကို အတိအကျ ပြန်ရ |
| Sound panel play | ✅ `Notifications/NX/pack-sea_lab/…ogg` ကနေ MediaPlayer မြည် (opus) |
| Remove (detail → confirm) | ✅ Pack ဖိုင်၊ MediaStore အသံ ၃ ခု ပျက်၊ Store ကို ပြန်ရောက်၊ ringtone ကို မထိ |
| Remove ပြီး folder အလွတ် | ⚠️→✅ `Ringtones/NX/pack-…` folder အလွတ်တွေ ကျန်လို့ `ImportedSounds.remove` မှာ ဖျက်အောင် ပြင်ပြီး ပြန်စမ်းပြီ |
| Files app (Downloads) ကနေ ဖွင့်တာ | ✅ `dusk_lab.nxtheme` (Bagan art) ကို နှိပ်ရင် `PackImportActivity` → import → Dusk Lab page ပွင့် |
| adb ကနေ ဖယ်တာ | ✅ `content delete --uri content://dev.nx1.themes.packs/<id>` |

- Files က `.nxtheme` ကို `application/octet-stream` အဖြစ် ပို့ပါတယ်။ ဒါကြောင့် intent filter မှာ octet-stream ပါရပါတယ်။
  ဘေးထွက်ဆိုးကျိုးက **အမျိုးအစား မသိတဲ့ ဖိုင်တိုင်း** ကို နှိပ်ရင် NX Themes ပွင့်ပြီး "ထည့်လို့ မရပါ" ပြမှာပါ
  (ဖုန်းမှာ octet-stream ကို ဖွင့်တဲ့ app က NX Themes တစ်ခုတည်း ရှိလို့)။ နောက်မှ DocumentsUI မှာ `.nxtheme` → `application/x-nxtheme`
  mime map ထည့်ရင် octet-stream ကို ဖယ်လို့ ရပါမယ်။
- Sounds panel မှာ "Notification" က panel ကျဉ်းလို့ ၂ ကြောင်း ခွဲနေပါတယ် (built-in pack မှာလည်း အတူတူ)။

- Apply ပြီးရင် ရလဒ် စာကြောင်း မပေါ်ပါ။ Monet ပြောင်းလို့ activity ပြန်စတာကြောင့်ပါ (built-in pack မှာလည်း အတူတူ ဖြစ်ပါတယ်)။
- Pack တစ်ခုက library id ရွေးတဲ့အခါ image ထဲမှာ ရှိပြီးသား id (nx … bagan) ကိုပဲ ရွေးသင့်ပါတယ်။ Luffy/Cypher library တွေက
  နောက် flash မှ ပါပါမယ်။

## NX Home icon ကို pack ထဲကနေ (format v1.1, NX Themes 2.9 + NX Home 0.19.0, 2026-11-25)

Plan အဆင့် 4 ပါ။ NX Home ကို **တစ်ကြိမ်ပဲ** update လုပ်ရပြီး နောက်ပိုင်း pack အသစ်တွေရဲ့ Home icon အတွက် NX Home update မလိုတော့ပါ။

- Pack ထဲမှာ `icons/<kind>.png` (square PNG, ≤1024 px, ≤512 KB) ထည့်လို့ ရပါတယ်။ Kind ၂၁ မျိုး: NX Home ရဲ့ `NxIconKind`
  (phone … themes, generic) နဲ့ overlay kind (keyboard, wallpaper, live_wallpaper, sim)။ မပါတဲ့ kind ကို `iconPack` library က ဆွဲပါတယ်။
- Apply လုပ်တဲ့အခါ system icon က `iconPack` library ကနေ၊ NX Home icon က pack ရဲ့ PNG ကနေ လာပါတယ်။ Library pack တစ်ခုကို
  (Icons tab, built-in theme) apply လုပ်ရင် pack PNG တွေ ဖယ်သွားပါတယ်။ Restore snapshot ထဲမှာလည်း `homeIcons` ပါပါတယ်။
- `content://dev.nx1.themes.state` row မှာ `homeIcons` (pack id) နဲ့ `homeIconsStamp` (import အချိန်) ထပ်ပါပါတယ်။
  NX Home က `content://dev.nx1.themes.state/icon/<kind>` (read only, kind whitelist) ကနေ PNG ကို ဖတ်ပါတယ်။ Stamp ပြောင်းမှ ပြန်ဖတ်ပါတယ်။
- Store ရဲ့ thumbnail, detail preview, icons panel တွေမှာ pack PNG ကို ပြပါတယ်။ Mine tab မှာ "Icons <pack>" ပြပါတယ်။
- `make_nxtheme.py --icons-dir DIR` ဒါမှမဟုတ် `--tint-nx-icons` (NX icon family ကို seed အရောင်နဲ့ ပြန်ဆွဲပြီး squircle mask နဲ့ ထောင့်ဖောက်)။

**ဖုန်းမှာ စမ်းခဲ့တာ** (Sea Lab, icon ၂၀ ခု, 852 KB)

| စမ်းတာ | ရလဒ် |
|---|---|
| NX Home 0.19.0 install | ✅ `tool/sign_release.sh` (key rotation) နဲ့ (debug key တစ်ခုတည်းနဲ့ဆိုရင် signature မတူလို့ ငြင်းပါတယ်) |
| Store preview | ✅ Thumbnail နဲ့ detail dock မှာ pack PNG |
| Apply | ✅ Home, dock, folder icon တွေ pack PNG ဖြစ်ပြီး `homeIcons=pack-sea_lab` |
| ထောင့်အဖြူ | ⚠️→✅ Quick Look က အဖြူနောက်ခံနဲ့ ထုတ်လို့ squircle alpha mask ထည့်ပြီး ပြင် |
| Pack ကို ပြန် import (update) | ✅ NX Home က icon အသစ်ကို ချက်ချင်း ပြန်ဖတ် (stamp) |
| Update ပြီး ringtone | ⚠️→✅ Item အသစ်ဖြစ်လို့ setting က ဖျက်ပြီးသား item ကို ညွှန်နေတာ တွေ့ၿပီး `ImportedSounds.import` မှာ default ကို item အသစ်ဆီ လွှဲအောင် ပြင် (69 → 72) |
| Restore | ✅ erosensi painted icon၊ ringtone ၃ ခု၊ cache ပြန်ရ၊ `homeIcons=NULL` |
| Flutter | ✅ analyze ပြဿနာ မရှိ၊ test 64 ခု pass (pack icon test အသစ် ပါ) |

## Live wallpaper engine (format v1.2, NX Themes 2.10, 2026-11-25)

Plan အဆင့် 5 ပါ။ Built-in pack တွေမှာ live wallpaper class တစ်ခုစီ ရှိပေမဲ့ data pack တွေအတွက် **engine တစ်ခုတည်း**
(`PackLiveWallpaper`) ကို `wallpaper/live.json` နဲ့ ထိန်းပါတယ်။ Code မပါဘဲ live wallpaper ပါတဲ့ pack ထည့်လို့ ရပါပြီ။

- `live.json`: `{"effects":[{type, shape, count, area[l,t,r,b], color, alpha, size, period}, …]}`
  - type: `twinkle` (နေရာမှာ မှိတ်တုတ်)၊ `drift` (ဘယ်→ညာ ဖြတ်)၊ `fall` / `rise` (ယိမ်းပြီး ကျ/တက်)၊ `rain`
  - shape: `star`, `dot`, `petal`, `bird`
  - Effect ၈ ခု၊ particle ၁၂၀ အထိ။ မသိတဲ့ type ကို ကျော်လို့ pack အသစ်ကို version ဟောင်းကလည်း ဆွဲနိုင်ပါတယ်။
- Apply: lock က `lock.webp` (static)၊ home က `PackLiveWallpaper` (`SET_WALLPAPER_COMPONENT` ရှိရင်)၊ မရှိရင် `home.webp`။
  Engine က ပြတိုင်း `livePack` နဲ့ stamp ကို စစ်ပြီး pack ပြောင်းရင် ပြန်ဖတ်ပါတယ်။
- `make_nxtheme.py --live live.json` ဒါမှမဟုတ် `--live-preset sea|sakura|night|rain`။

| စမ်းတာ | ရလဒ် |
|---|---|
| Sea Lab (`--live-preset sea`) apply | ✅ Home `mBindSource=SET_LIVE` `PackLiveWallpaper`၊ Lock `SET_STATIC` |
| လှုပ်ရှားမှု | ✅ ၁.၅ စက္ကန့်ခြား screenshot ၂ ပုံ ကွာ (YMAX 117)၊ ပင်လယ်ပေါ် ကြယ်အလင်း နေရာပြောင်း |
| Restore | ✅ Home/Lock နှစ်ခုလုံး static erosensi ပြန်ဖြစ်၊ icon၊ ringtone၊ cache ပြန်ရ |
| Crash | ✅ မရှိ |

**System icon (FRRO) ဆက်လေ့လာချက်:** Target app တော်တော်များများရဲ့ launcher icon က adaptive layer မပါတဲ့ PNG ပါ
(Calculator, Clock, Dialer: `mipmap-*/…png`; Settings ကပဲ XML)။ FRRO က resource တစ်ခုကို PNG ဖိုင်နဲ့ပဲ အစားထိုးနိုင်လို့ system က
legacy icon အဖြစ် အဝိုင်းထဲ သေးသေးလေး ထည့်ပါတယ်။ ဒါကြောင့် system icon ကို အပြည့် ဖြစ်အောင်လုပ်ဖို့ library RRO (image ထဲ) ဒါမှမဟုတ်
pack APK (RRO ပုံစံ) လမ်းပဲ ကျန်ပါတယ်။ Data pack တွေက `iconPack` library ကို ဆက်သုံးပါမယ်။

## လုံခြုံရေး

- Pack ထဲမှာ **code မပါရပါ**။ Manifest၊ ပုံနဲ့ ogg ပဲ ပါရပါမယ်။ Zip ကို ဖြည်တဲ့အခါ path traversal ကို ပိတ်ပြီး အရွယ်အစား ကန့်သတ်ပါမယ်။ ပုံ decode လုပ်လို့ မရရင် ငြင်းပါမယ်။
- FRRO တွေက NX Themes ပိုင်ပါတယ်။ Pack ဖျက်ရင် FRRO တွေကိုပါ ဖျက်ပါမယ်။
- Store ကနေ download လုပ်တာကို နောက်မှ ထည့်ရင် pack ကို signature နဲ့ စစ်ပါမယ်။

## အဆင့်လိုက် အစီအစဉ်

1. **E1 prototype (FRRO icon):** NX Themes ကနေ FRRO တစ်ခု ဖန်တီးပြီး Calculator ရဲ့ `mipmap/ic_launcher` ကို PNG နဲ့ အစားထိုးမယ်။
   - Launcher၊ Settings နဲ့ Recents မှာ ပေါ်လား စစ်မယ်။
   - Reboot ပြီးရင် ကျန်လား စစ်မယ်။
   - ပါပြီးသား icon RRO နဲ့ ဘယ်ဟာက ဦးစားပေးလဲ စစ်မယ်။
   - ဒါက အဓိက အန္တရာယ်ပါ။ မရရင် system icon တွေက image ထဲမှာပဲ ဆက်ရှိနေမယ်။
2. **E2 (sound):** NX Themes ကနေ ogg ကို MediaStore ထဲ ထည့်ပြီး default ringtone သတ်မှတ်မယ်။ Library ထဲက `vibration_uri` နဲ့ ဖုန်းခေါ်ပြီး စမ်းမယ်။
3. **Pack format v1 + importer:** `.nxtheme` ကို ဖတ်ပြီး ThemeStore ထဲ ထည့်မယ်။ Store မှာ built-in pack တွေနဲ့ အတူ ပြမယ်။ Import နဲ့ uninstall လုပ်လို့ ရမယ်။
4. **NX Home:** Icon နဲ့ clock ကို NX Themes provider ကနေ ဖတ်မယ် (တစ်ကြိမ် update)။
5. **Generic live wallpaper engine** (`live.json`)။
6. **Style library ကို image ထဲ ထည့်မယ်:** UI sound နဲ့ haptic style ၈ ခုလောက်။ ပါပြီးသား pack အသံတွေကို style id တွေအဖြစ် ပြောင်းပေးမယ်။
7. Built-in pack တွေကို `.nxtheme` အဖြစ် ပြောင်းပြီး hard-coded code တွေကို ဖယ်မယ်။

အဆင့် 1–4 ပြီးရင် ပုံ၊ icon၊ sound၊ အရောင်ပါတဲ့ pack အသစ်ကို **APK update မလိုဘဲ** ထည့်လို့ ရပါမယ်။
Live wallpaper ပါရင် 5 ပြီးမှ ရပါမယ်။ UI sound နဲ့ haptic ကိုတော့ library ထဲကပဲ ရွေးလို့ ရပါမယ်။

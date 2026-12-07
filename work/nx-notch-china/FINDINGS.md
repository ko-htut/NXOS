# NX1 China ROM ၏ notch / camera-cutout feature များ

2026-11-28 · read-only research · flash၊ reboot၊ settings ပြောင်းခြင်း၊ commit မလုပ်ထားပါ။

## အကျဉ်းချုပ်

China ROM (CN20260602) မှာ notch ကို အသုံးချတဲ့ **OEM feature တစ်ခုပဲ** ရှိပါတယ်။
- အဲဒါက **「灵动岛」 Dynamic Island** ဖြစ်ပြီး `com.wtwd.dynamicIsland` ဆိုတဲ့ code ပါ။
- ODM (Wtwd/"hx") က MtkSystemUI ထဲ ထည့်ထားတာပါ။
- notch အောက်ကနေ အနက်ရောင် pill တစ်ခု ကြီးလာပြီး charging၊ incoming call၊ now-playing music ကို ပြပါတယ်။

ကျန်တာတွေက AOSP အခြေခံ ဒါမှမဟုတ် app တစ်ခုချင်းအတွက် hack တွေပါ။
- cutout path နဲ့ 60dp status bar (framework-res)
- AOSP `DisplayCutoutEmulation*` overlay များ
- status bar padding tweak (`ro.hx_status_bar_m19`)
- QQ Music / landscape padding hack များ

**vendor / odm ဘက်မှာ notch feature လုံးဝ မရှိပါ။**
- Dynamic Island သုံးတဲ့ အပိုင်းအားလုံး NX OS ပေါ်မှာ အလုပ်မလုပ်တော့ပါ။ ၎င်းတို့မှာ China `system`၊ `system_ext` (MtkSystemUI၊ MtkSettings၊ MtkSettingsProvider) နဲ့ `system` (MtkTelecom၊ build.prop) ပါပါတယ်။
- cutout geometry ကိုတော့ NX ရဲ့ `NX1Cutout` RRO က တစ်ထပ်တည်း ပြန်ထည့်ထားပြီးပါပြီ။

| # | Feature | ဘယ်မှာရှိလဲ | NX OS မှာ ယနေ့ | NX က ပြန်သုံး/ပြန်လုပ်နိုင်လား |
|---|---|---|---|---|
| 1 | Dynamic Island (charging / call / music pill) | `system_ext` MtkSystemUI + MtkSettings + MtkSettingsProvider, `system` MtkTelecom + build.prop | **မရှိတော့** | code ကူးမသုံးသင့်ပါ။ design ကို NX ပိုင် component အဖြစ် ပြန်ရေးလို့ ရပါတယ် (အကြံပြုပါတယ်) |
| 2 | Cutout path + 60dp status bar | `system` framework-res.apk | **ရှိ** (NX1Cutout RRO, live မှာ တူညီကြောင်း အတည်ပြုပြီး) | ပြီးသား |
| 3 | Status bar notch padding (`m19`) | `system_ext` MtkSystemUI + `system` build.prop | မရှိ | မလိုပါ (NXStatusBar မှာ ကိုယ်ပိုင် padding ရှိ) |
| 4 | AOSP cutout emulation overlays | China `product/overlay` | GSI မှာလည်း ပါပြီး **disabled** | ဘာမှ မလုပ်ရ |
| 5 | QQ Music top padding, landscape notification padding | `system` framework.jar, MtkSystemUI | မရှိ | မလိုပါ |
| — | Rounded corners, camera protection ring, hide-notch setting, face-unlock notch animation | — | China မှာကိုယ်တိုင် မရှိ/ပိတ်ထား | — |

## စစ်ခဲ့သည့် source

- **China partition image များ**
  - `work/nx-camera/cn20260602-rebuild/CN_20260325_to_20260602/` ထဲက image တွေပါ။ ဒါတွေက official OTA chain ရဲ့ CN20260602 target ဖြစ်ပြီး `target_hash_verified: true` ပါ။
  - `system.img` 41ba2f0c…၊ `system_ext.img` e2ed471c…၊ `product.img` 5f931967…၊ `vendor.img` 0d4049e7… ကို သုံးခဲ့ပါတယ်။
  - scratchpad ထဲကို `fsck.erofs --extract` / `dump.erofs --cat` နဲ့ ဖြည်ပြီး `aapt2` နဲ့ `dexdump` နဲ့ ဖတ်ခဲ့ပါတယ်။ repo ထဲ image မကူးထားပါ။
- **APK hash များ**: MtkSystemUI 7359fb23…၊ MtkSettings 2a32f1a2…၊ MtkSettingsProvider d74807c4…
- **အရင် research**: `work/nx1-cutout/` (China framework-res cutout value၊ vendor/product overlay extract)
- **ဖုန်း (Wi-Fi adb)**
  - `cmd overlay list`၊ `dumpsys window displays`၊ `settings get`၊ `getprop`၊ `/vendor`၊ `/odm`၊ mount table ကို ဖတ်ရုံသာ ဖတ်ခဲ့ပါတယ်။
  - build: NX OS 1.2 (CP3A.260905.010)၊ density 270

---

## 1. Dynamic Island 「灵动岛」 (`com.wtwd.dynamicIsland`)

### ဘယ်မှာရှိလဲ

| အပိုင်း | Partition / package | Path |
|---|---|---|
| UI + logic | `system_ext` · `com.android.systemui` (MtkSystemUI, versionName 15) | `/system_ext/priv-app/MtkSystemUI/MtkSystemUI.apk`, classes2.dex ထဲက `com/wtwd/dynamicIsland/*` |
| Settings toggle | `system_ext` · MtkSettings | `res/xml/intelligent_assistant_settings.xml`, `DynamicIslandSwitchController` |
| First-boot default | `system_ext` · MtkSettingsProvider | `DatabaseHelper.loadSecureSettings` |
| Caller number ပေးတဲ့ hook | `system` · MtkTelecom | `com.android.server.telecom.Call.setCallerInfo` |
| Feature gate | `system` · `/system/build.prop` | `ro.hx_add_dynamic_island=1` |

### ဘာလုပ်လဲ

- **Idle အချိန်** မှာ ဘာမှ မဆွဲပါ (physical notch ကိုယ်တိုင်ပဲ "island" ဖြစ်ပါတယ်)။ event ရောက်လာမှ notch အလယ်က အသေးလေးကနေ အနက်ရောင် pill ကြီးလာပြီး ပြီးရင် ပြန်ကျုံ့သွားပါတယ်။
- **Charging**
  - `ACTION_POWER_CONNECTED` ရောက်ရင် "正在充电/Charging" စာ၊ battery % နဲ့ custom `IslandBatteryView` (ကိုယ်တိုင်ဆွဲတဲ့ battery icon) ကို ပြပါတယ်။
  - ချဲ့ပြီး **3 s** နေရင် ပြန်ကျုံ့ပါတယ်။
  - `BATTERY_LOW` ကိုလည်း register လုပ်ထားပါတယ်။
- **Incoming call**
  - `CALL_STATE_RINGING` ဖြစ်ရင် caller (`textCallerName`) နဲ့ wave GIF ကို ပြပါတယ်။
  - pill ကို နှိပ်ရင် `TelecomManager.showInCallScreen()` က in-call screen ကို ဖွင့်ပါတယ်။
  - `OFFHOOK` ဖြစ်ရင် call duration timer ကို ပြပြီး 1 s တစ်ခါ `%d:%02d` format နဲ့ update လုပ်ပါတယ်။
  - `IDLE` ဖြစ်ရင် ပိတ်ပါတယ်။
- **Now playing (code ထဲမှာ `RingSceneView` လို့ ခေါ်ပါတယ်)**
  - `MediaSessionManager` active session တွေကို စောင့်ကြည့်ပြီး title/artist ကို ပြပါတယ်။ title မရှိရင် "未知歌曲" (Unknown song) လို့ ပြပါတယ်။
  - wave GIF ပါပြီး နှိပ်ရင် media app ကို ဖွင့်ပါတယ်။
  - video/browser app 16 ခုကို ပြမှာ မဟုတ်ပါ: bilibili, youku, iqiyi, qqlive, YouTube, Chrome, Firefox, UC, Douyin, Kuaishou, XHS, Zhihu, Taobao စသည်။
  - `AUDIO_BECOMING_NOISY` ကို ကိုင်တွယ်ပါတယ်။
- **Landscape** မှာ `DisplayListener` နဲ့ ဖျောက်ထားပြီး portrait ပြန်ဖြစ်ရင် ပြန်ပြပါတယ်။
- **Toggle**
  - Settings → 智能辅助 (Intelligent assistant) → 「灵动岛开关」 ("dynamic island switch") ပါ။
  - value ကို `Settings.System key_dynamic_island_switch` (default 1) မှာ သိမ်းပါတယ်။ 0 ဖြစ်ရင် `hideContent()` ကို ခေါ်ပါတယ်။

### Evidence (dex / resource)

- **Class များ**
  - `DynamicIslandService` က `AccessibilityService` subclass ပါ။ SystemUI manifest ထဲမှာ `BIND_ACCESSIBILITY_SERVICE` နဲ့ ကြေညာထားပါတယ်။
  - `DynamicIslandManager`၊ `ChargingView`၊ `IncomingCallView`၊ `RingSceneView`၊ `MediaPlaybackMonitor`၊ `IslandBatteryView` တို့ ပါပါတယ်။
  - `NotificationService` (abstract၊ manifest ထဲ မရှိ၊ အသုံးမပြု) လည်း ပါပါတယ်။
- **Window** (`DynamicIslandService.onServiceConnected`)
  - `WindowManager.LayoutParams(MATCH_PARENT, WRAP_CONTENT, type=2024 TYPE_NAVIGATION_BAR_PANEL, flags=0x328, TRANSLUCENT)` ကို သုံးပါတယ်။
  - flags 0x328 = NOT_FOCUSABLE | NOT_TOUCH_MODAL | LAYOUT_IN_SCREEN | LAYOUT_NO_LIMITS ပါ။
  - `gravity=TOP|CENTER_HORIZONTAL (49)`၊ `x=0`၊ **`y=21` px** ပါ။ notch ရဲ့ အပေါ်အစွန်း y=20 နဲ့ ကိုက်ပါတယ်။
- **Geometry** (`res/layout/charging_view_layout.xml`, `ring_scene_layout.xml`)
  - frame 523×67 px ထဲမှာ pill **439×68 px** ရှိပါတယ်။
  - background `dynamic_island_black_bg` က `android:color/black` ဖြစ်ပြီး corner 100dp (pill အပြည့်) ပါ။
  - စာ 14–18 px၊ icon 42×34 px ပါ။
  - notch ကိုယ်တိုင်က 220×38 px (rect 160,20–380,58) ဖြစ်လို့ ချဲ့ထားတဲ့ pill က notch ထက် နှစ်ဆလောက် ကျယ်ပြီး y≈89 အထိ ကျပါတယ်။
- **Animation**: `scaleX`/`scaleY` ObjectAnimator ကို expand နဲ့ collapse နှစ်ခုလုံးမှာ **800 ms** နဲ့ သုံးပါတယ်။ အလယ်က `centerCircle` (1dp) ကနေ ကြီးလာပါတယ်။
- **Asset များ**
  - `res/drawable/dynamic_wave.gif` (AnimatedImageDrawable)၊ `ic_charging`၊ `ic_call`၊ `ic_call_answer`၊ `ic_ring_volume(_off)` ပါပါတယ်။
  - `res/raw/dynamic_island.json` (Lottie 150×26, 130 frames @30fps) လည်း ပါပေမယ့် 1dp×1dp view ထဲမှာ ထည့်ထားလို့ မမြင်ရပါ။
- **First boot** (MtkSettingsProvider)
  - `ro.hx_add_dynamic_island` ဖြစ်ရင် `accessibility_enabled=1` နဲ့ `enabled_accessibility_services=com.android.systemui/com.wtwd.dynamicIsland.DynamicIslandService` ကို ရေးပါတယ်။
  - ဒါကြောင့် user မဖွင့်ရဘဲ အလိုလို အလုပ်လုပ်ပါတယ်။
- **Caller data**
  - MtkTelecom `Call.setCallerInfo` က `Settings.Secure dynamic_incoming_phone` ထဲ **ဖုန်းနံပါတ်** ကို ရေးပြီး SystemUI က ပြန်ဖတ်ပါတယ်။
  - ဖုန်းနံပါတ်ကို global setting ထဲ သိမ်းတာဖြစ်လို့ privacy အရ မကောင်းတဲ့ design ပါ။ NX မှာ မကူးသင့်ပါ။

### NX OS ပေါ်မှာ ယနေ့

**အလုပ်မလုပ်ပါ။**
- `system_ext_a` partition က China နဲ့ byte-identical ဖြစ်ပြီး dm device (`/dev/block/mapper/system_ext_a`) အဖြစ် ရှိပါတယ်။ ဒါပေမယ့် **mount မလုပ်ထားပါ**။ `/system_ext` က `/system/system_ext` (GSI) ကို ညွှန်တဲ့ symlink ပါ။
- ဒါကြောင့် MtkSystemUI၊ MtkSettings၊ MtkSettingsProvider ကို package manager က မမြင်ပါ။
- live `com.android.systemui` က NX ရဲ့ AOSP 17 SystemUI (versionName 17) ဖြစ်ပြီး `/data/app` update နဲ့ `/system/system_ext/priv-app/SystemUI` ပေါ်မှာ အလုပ်လုပ်ပါတယ်။
- `ro.hx_add_dynamic_island` prop က China `system_a` နဲ့အတူ ပါသွားပါပြီ။
- ဖုန်းပေါ်မှာ `getprop` ဗလာ၊ `key_dynamic_island_switch` = null၊ `dynamic_incoming_phone` = null၊ `accessibility_enabled` = 0 ဖြစ်ပါတယ်။

### ပြန်သုံး / ပြန်လုပ်နိုင်လား

- **Code ကူးသုံးလို့ မရပါ (မသင့်ပါ)**
  - ဒါက Android 15 MTK SystemUI ထဲ ထည့်ထားတဲ့ OEM proprietary code ပါ။
  - `com.android.systemui` package နဲ့ platform signature အပေါ် မှီခိုပါတယ်။ type 2024 window အတွက် `INTERNAL_SYSTEM_WINDOW` လိုပြီး Telecom patch လည်း လိုပါတယ်။
  - AOSP 17 GSI ပေါ်မှာ ဒီအတိုင်း မလည်ပါ။
- **Design ကို ပြန်ရေးလို့ ရပါတယ်** (အကြံပြုချက် ၁ ကိုကြည့်ပါ)။
  - geometry၊ timing နဲ့ event list အကုန်လုံးကို အပေါ်မှာ ရေးထားပါတယ်။
  - NX1 cutout က live မှာ China နဲ့ တူတဲ့အတွက် pill ကို `DisplayCutout.getBoundingRectTop()` ကနေ တွက်ယူရုံပါပဲ။

---

## 2. Cutout path နဲ့ status bar height (framework-res)

- **ဘယ်မှာ**: China `system` → `/system/framework/framework-res.apk` (base resource ထဲမှာပါ၊ vendor/product overlay ထဲမှာ မဟုတ်ပါ)
- **Value များ** (`work/nx1-cutout/cutout-findings-and-rro-gate.json`)
  - `config_mainBuiltInDisplayCutout = "M 0,20 L -110,20 L -110,58 L 110,58 L 110,20 Z"`
  - RectApproximation က အဲဒီ path ကိုပဲ ညွှန်ပါတယ်။
  - `fill/maskMainBuiltInDisplayCutout = false`
  - `status_bar_height_portrait/default = 60dp`
- **Rounded corners**: `rounded_corner_radius(_top/_bottom) = 0dp`၊ waterfall 0 ပါ။ ဒါကြောင့် China မှာ screen corner rounding မရှိပါ။
- **NX ယနေ့**: **ရှိပါတယ်**။
  - `dev.nx1.overlay.framework.cutout` ([x] enabled၊ `outputs/nx-global-status/NX1-Cutout-0.1.0.apk`) က path တူတူနဲ့ 60dp portrait ကို ပေးပါတယ်။
  - live `dumpsys window displays` မှာ `cutoutSpec={M 0,20 L -110,20 L -110,58 L 110,58 L 110,20 Z}`၊ `boundingRect Rect(160, 20 - 380, 58)`၊ `insets top 58`၊ `RoundedCorners radius=0` လို့ ပြပါတယ်။
  - China နဲ့ အတိအကျ တူပါတယ်။
- **ပြန်လုပ်ရန်**: မလိုပါ (ပြီးသား)။

## 3. Status bar notch padding — `ro.hx_status_bar_m19`

- **ဘယ်မှာ**
  - prop က China `system/build.prop` မှာ ရှိပါတယ်။
  - code က MtkSystemUI ထဲက `PhoneStatusBarView.updateLayoutForCutout`၊ `KeyguardStatusBarView`၊ `CollapsedStatusBarFragment`၊ `BatteryMeterView` တို့မှာ ရှိပါတယ်။
- **ဘာလုပ်လဲ**
  - status bar ရဲ့ ဘယ်ဘက် padding ကို 20 px အစား **12 px** ထားပါတယ်။
  - ညာဘက် padding ကို content inset − 15 px ထားပါတယ်။
  - icon တွေကို screen အစွန်းဘက် တိုးပေးပြီး notch ဘေးမှာ နေရာပိုရအောင် လုပ်တဲ့ hard-coded px tweak ပါ။
  - SystemUI resource များ: `status_bar_padding_start 8dp`၊ `padding_top 14dp`၊ `config_enableDisplayCutoutProtection=false`
- **NX ယနေ့**: မရှိပါ။
- **ပြန်လုပ်ရန်**: မလိုပါ။ NXStatusBar RRO မှာ ကိုယ်ပိုင် `nx_edge_padding 12dp`၊ `nx_edge_padding_end (port) 6dp`၊ `nx_content_padding_top (port) 8dp` ရှိပြီးသားပါ။

## 4. AOSP DisplayCutoutEmulation overlays

- **ဘယ်မှာ**: China `product/overlay/DisplayCutoutEmulation{Corner,Double,Hole,Tall,Waterfall}` ပါ။ AOSP stock ဖြစ်ပြီး Developer options → "Display cutout" ကနေ စမ်းဖို့ပါ။
- **NX ယနေ့**: GSI မှာလည်း `com.android.internal.display.cutout.emulation.*` ၅ ခု ပါပြီး အားလုံး **[ ] disabled** ဖြစ်ပါတယ်။
- **ပြန်လုပ်ရန်**: မလိုပါ။ NX1Cutout နဲ့ resource တူတူကို overlay လုပ်တဲ့အတွက် ပိတ်ထားတာ ကောင်းပါတယ်။

## 5. App-specific notch hacks (China only)

- **`ro.hx_qq_music_paddingtop`** (framework.jar `ViewRootImpl.setView` / `hideTargetImageView`): `com.tencent.qqmusic` ရဲ့ `content` view ကို top padding 12 px ထည့်ပေးပါတယ်။
- **`ro.hx_landscape_side_padding`** (MtkSystemUI `NotificationStackScrollLayout.onMeasure`): landscape မှာ notification side padding ကို **160 px** အသေထားပါတယ်။
- **NX ယနေ့**: မရှိပါ။
- **ပြန်လုပ်ရန်**: မလိုပါ။ app တစ်ခုချင်းအတွက် hack တွေဖြစ်ပြီး NX မှာ AOSP inset handling ရှိပါတယ်။

## China မှာကိုယ်တိုင် မရှိတဲ့ feature များ (စစ်ပြီး)

- **Camera-in-use protection ring**: `config_enableDisplayCutoutProtection=false` ဖြစ်ပြီး `config_frontBuiltInDisplayCutoutProtection`၊ `config_protectedCameraId` တို့လည်း ဗလာ ဖြစ်ပါတယ်။
- **Face-unlock notch animation**: FaceIdService မှာ cutout resource/code မရှိပါ။ ပုံမှန် androidx `DisplayCutout` reference တွေပဲ ရှိပါတယ်။
- **"Hide notch" setting**: Settings ထဲမှာ AOSP developer option ရဲ့ "display cutout, notch" search keyword ပဲ ရှိပါတယ်။
- **Launcher3 (MtkLauncher3QuickStepNew)**: AOSP `max_width_and_height_of_small_display_cutout` ပဲ ရှိပါတယ်။
- **vendor/odm**
  - vendor overlay တွေက wifi၊ brightness၊ power နဲ့ telephony value တွေပဲ ပါပါတယ်။ `SystemUIResOverlay`၊ `MtkSettingsResOverlay`၊ `SettingsProviderResOverlay` တို့ရဲ့ `resources.arsc` က 40 bytes (ဗလာ) ပါ။
  - `vendor/etc/displayconfig` မှာ cutout မပါပါ။
  - ဖုန်းပေါ်က `/odm/app`၊ `/odm/priv-app`၊ `/odm/overlay` အကုန် ဗလာပါ။
  - `ro.sf.lcd_density=270` (vendor) ပါ။

---

## အကြံပြုချက်များ

1. **"NX Island" ကို NX ပိုင် component အဖြစ် ပြန်ရေးပါ။** တန်ဖိုးအရှိဆုံးက ဒါပါ။
   - 2026-11-28: prototype ကို `nx_quickstep` 0.14.0 (`NxIsland.kt`) ထဲမှာ စရေးပြီးပါပြီ။ `../nx-island/README.md` ကို ကြည့်ပါ။
   - China design ကို ယူပါ:
     - idle မှာ ဘာမှ မဆွဲပါ။
     - event ရောက်ရင် notch အလယ်ကနေ black pill ကြီးလာပါတယ်။
     - 800 ms scale animation၊ charging 3 s၊ call timer၊ now-playing (video app ချန်)၊ landscape မှာ ဖျောက်၊ toggle တစ်ခု။
   - pill နေရာကို px hard-code မလုပ်ဘဲ live `DisplayCutout` (NX1Cutout) ကနေ တွက်ပါ။
   - ပထမဆုံး Kotlin system app (ဥပမာ `nx_quickstep`) ထဲမှာ `AccessibilityService` + `TYPE_ACCESSIBILITY_OVERLAY` နဲ့ prototype လုပ်တာ အလွယ်ဆုံးပါ။ ဒါက China ရဲ့ pattern နဲ့ တူပြီး NXSetup က first boot မှာ ဖွင့်ပေးနိုင်ပါတယ်။
   - SystemUI dex patch (`work/nx-systemui-integration/dex-tooling`) နဲ့ ထည့်တာက ပိုချောပေမယ့် ပိုခက်ပါတယ်။
2. **Caller data ကို `Settings.Secure` ထဲ ဖုန်းနံပါတ် မရေးပါနဲ့။**
   - China ရဲ့ `dynamic_incoming_phone` design ကို မကူးပါနဲ့။
   - `TelephonyCallback` / dialer ရဲ့ CallStyle notification (NotificationListener) ကနေ ယူပါ။
   - media အတွက် `MediaSessionManager.getActiveSessions(listener)` ကို သုံးပါ။
3. **NX1Cutout ကို ဒီအတိုင်း ထားပါ။**
   - China geometry နဲ့ live မှာ တူညီကြောင်း အတည်ပြုပြီးပါပြီ။
   - rounded-corner RRO မလိုပါ (China မှာလည်း 0 ပါ)။
4. **AOSP cutout emulation overlay ၅ ခုကို disabled အတိုင်း ထားပါ။**
5. **`m19` padding၊ QQ Music padding၊ landscape 160 px hack တို့ကို port မလုပ်ပါနဲ့။** NXStatusBar padding ရှိပြီးသားပါ။
6. **(မှတ်ချက်) `system_ext_a` (~700 MB) ကို NX OS က mount မလုပ်ပါ။**
   - China ရဲ့ Dynamic Island code ဟာ super ထဲမှာ အလကား နေရာယူထားတာပါ။
   - `product_a` လိုပဲ ဖြုတ်လို့ ရနိုင်ပေမယ့် vendor/init ဘက်က မှီခိုမှု မရှိကြောင်း အရင်စစ်ဖို့ လိုပါတယ်။ ဒီ task မှာ မစစ်ရသေးပါ။

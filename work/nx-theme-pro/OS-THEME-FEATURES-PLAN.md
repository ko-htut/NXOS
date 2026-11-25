# NX OS: theme ကို system တစ်ခုလုံး ရောက်အောင် လုပ်မယ့် feature ၅ ခု (ပြင်ဆင်မှု)

2026-11-25 မှာ NX1 (NX OS 1.2, CP3A SystemUI, NX SystemUI 0.3.2) ကို စစ်ပြီး ရေးထားတာပါ။
ဒီ SystemUI ကို source ကနေ ပြန် build လို့ မရပါ။ ရှိပြီးသား APK ကို **RRO** နဲ့ ပြင်တာ ဒါမှမဟုတ်
**dex retarget** (method ခေါ်တာကို `dev.nx1.status.*` bridge ဆီ လွှဲတာ) နဲ့ပဲ ပြင်လို့ ရပါတယ်
(`work/nx-systemui-integration/dex-tooling`)။

## အကျဉ်း

| # | Feature | ဖြစ်နိုင်ခြေ | နည်းလမ်း | အရွယ် |
|---|---|---|---|---|
| 5 | Status bar glyph (roaming R, vibrate, silent) | **သေချာ** | `nx-statusbar` RRO ထဲမှာ drawable ထည့်ရုံ | Small |
| 2a | Charging animation (pack အရောင်) | **သေချာ** | RRO နဲ့ `bool/flag_charging_ripple` = true | Small |
| 1a | Lock screen clock (pack အလိုက် ပုံစံ/အရောင်) | **ဖြစ်နိုင်** (ဖုန်းမှာ အရင် စမ်းရန်) | ပါပြီးသား `DIGITAL_CLOCK_FLEX` + `Settings.Secure` JSON | Small–Medium |
| 4 | Haptic pattern | **မသေချာ** | Ringtone URI ရဲ့ `vibration_uri` parameter (Telecom က သုံးမသုံး စမ်းရန်) | Medium |
| 1b | Lock clock အပြည့် (Mandalay/Bagan ကိုယ်ပိုင် ပုံ) | ဖြစ်နိုင် (ခက်) | Clock plugin APK + plugin allowlist RRO | Large |
| 2b | Pack ပုံစံ charging animation (ခြေရာ၊ နေထွက်) | ဖြစ်နိုင် (ခက်) | `RippleViewProviderImpl` ကို dex retarget | Large |
| 3 | Boot animation per pack | **ဒီ build မှာ မဖြစ်နိုင်** | အောက်မှာ ရှင်းထားပါတယ် | — |

## တွေ့ရှိချက်များ

### 5. Status bar glyph
SystemUI ထဲမှာ `drawable/stat_sys_roaming`, `stat_sys_roaming_updated`, `stat_sys_ringer_vibrate`,
`stat_sys_ringer_silent`, `ic_mobile_vibrate` ရှိပါတယ်။ NX glyph တွေကို `work/nx-systemui/overlays/nx-statusbar`
(glyphs.py) ပုံစံအတိုင်း ဆွဲပြီး RRO 0.3.1 အဖြစ် ထည့်ရုံပါပဲ။

### 2. Charging animation
- `WiredChargingRippleController` က `Flags.CHARGING_RIPPLE` (ResourceBooleanFlag → `bool/flag_charging_ripple`, အခု **false**)
  နဲ့ `persist.debug.suppress-charging-ripple` ကို စစ်ပါတယ်။ RRO နဲ့ true လုပ်ရင် ပွင့်ပါမယ်။
- အရောင်ကို `Utils.getColorAttr(android.R.attr.colorAccent)` ကနေ ယူလို့ Monet accent (pack seed) အတိုင်း **အလိုလို လိုက်ပြောင်း**ပါမယ်။
- စမ်းနည်း: `adb shell cmd statusbar charging-ripple`
- 2b (ခြေရာ/နေထွက် ပုံစံ): `RippleViewProviderImpl` က ပြန်ပေးတဲ့ view ကို NX bridge view နဲ့ အစားထိုးရပါမယ်
  (QS colour 0.3.1 မှာ သုံးခဲ့တဲ့ retarget နည်းအတိုင်း)။

### 1. Lock screen clock
- `ClockRegistry` က `ClockProviderPlugin` listener ကို flag မစစ်ဘဲ အမြဲ register လုပ်ပါတယ်။
- ပါပြီးသား clock: `DEFAULT`, `DIGITAL_CLOCK_FLEX`။
- ရွေးချယ်မှုက `Settings.Secure lock_screen_custom_clock_face` (အခု `null`) JSON ဖြစ်ပြီး key တွေက
  `clockId`, `seedColor`, `axes` (`[{"key":"wght","value":…}]`), `metadata` ဖြစ်ပါတယ်။ Flex clock မှာ `ROND`, `slnt` စတဲ့ font axis ရှိပါတယ်။
  NX Themes မှာ `WRITE_SECURE_SETTINGS` ရှိလို့ pack apply လုပ်တဲ့အခါ ရေးလို့ ရပါတယ်။
- **1a အတွက် ပထမဆုံး လုပ်ရမှာ:** ဖုန်းမှာ JSON ကို shell ကနေ ထည့်ပြီး lock screen ကို ကြည့်ရန်
  (ဥပမာ `{"clockId":"DIGITAL_CLOCK_FLEX","seedColor":<pack seed>,"axes":[{"key":"ROND","value":100}]}`)။
- 1b: Plugin allowlist က `array/config_pluginAllowlist = ["com.android.systemui"]` ဖြစ်ပြီး `PluginsModule` က resource ကနေ ဖတ်လို့
  RRO နဲ့ `dev.nx1.clocks` ကို ထည့်လို့ ရပါတယ်။ Plugin APK က ဒီ build ရဲ့ `com.android.systemui.plugins.keyguard.ui.clocks.*`
  interface (ClockProvider, ClockController, ClockFaceController …) တွေကို အတိအကျ implement လုပ်ရမှာမို့ SystemUI dex ကနေ stub ထုတ်ပြီး compile ရပါမယ်။

### 4. Haptic pattern
- Framework မှာ `RingtoneManager` ရဲ့ `vibration_uri` parameter၊ `android.media.audio.ringtone_vibration_utils_api` flag၊
  `default_ringtone_vibration_effect` ရှိပါတယ်။ Ringtone URI မှာ vibration XML ကို တွဲပေးလို့ ရနိုင်ပါတယ်။
- Telecom က ဒီ parameter ကို သုံးမသုံး၊ flag ဖွင့်ထားလား ဆိုတာကို root မပါဘဲ မစစ်နိုင်ပါ။ ဖုန်းဝင်ပြီး စမ်းရပါမယ်။
- လက်ရှိ `vibrate_when_ringing=0` ဖြစ်ပါတယ်။
- မအောင်မြင်ရင် ဒီ feature ကို ချန်ထားပါမယ်။

### 3. Boot animation per pack (မဖြစ်နိုင်ရတဲ့ အကြောင်း)
- Bootanimation ဖိုင်လမ်းကြောင်းက read-only partition တွေထဲမှာ ပုံသေ ဖြစ်ပါတယ် (`/product/media`, `/system/media`)။
  `ro.product.bootanim.file` ကလည်း `ro.` prop ဖြစ်လို့ runtime မှာ မပြောင်းနိုင်ပါ။
- Dynamic colour (`persist.bootanim.color1-4`) ကို SELinux က `system_server`, `surfaceflinger`, `bootanim`, `odrefresh` ကိုပဲ
  ရေးခွင့်ပေးပါတယ်။ ဒီ build ရဲ့ `services.jar` မှာ ဒီ prop ကို ရေးတဲ့ code မရှိပါ။ NX Themes (platform_app) က ရေးလို့ မရပါ။
- ဖြစ်နိုင်တာက `services.jar` ကို patch လုပ်တာ ဒါမှမဟုတ် sepolicy ကို ပြင်တာပဲ ရှိပါတယ်။ System_server crash ဖြစ်ရင်
  boot loop ဖြစ်နိုင်လို့ အန္တရာယ်များပါတယ်။
- **အစားထိုး:** NX boot animation (`outputs/nx-cute-startup`) ကို ဆက်သုံးပါမယ်။ ဒါမှမဟုတ် ဖုန်းဖွင့်ပြီး ပထမဆုံး unlock လုပ်တဲ့အခါ
  pack ပုံစံ welcome animation ကို NX Home မှာ ပြပါမယ် (app အဆင့်၊ အန္တရာယ် မရှိ)။

## အခြေအနေ (2026-11-25)

- **အဆင့် A ပြီးပြီ:** NX Status Bar 0.3.1 (vibrate၊ silent၊ roaming glyph + `flag_charging_ripple`)။ Flash ပြီး roaming "R" ကို ဖုန်းမှာ မြင်ရပြီ။
  Charging ripple နဲ့ vibrate icon ကို မမြင်ရသေးပါ။
- **အဆင့် B (NX Themes 2.6):** `LockClocks.kt`။ Pack တိုင်းမှာ clock ပုံစံ (round၊ chubby၊ dash၊ light၊ elegant၊ royal၊ calm) ပါပြီး
  pack စာမျက်နှာမှာ "Lock clock" chip နဲ့ restore ပါပါတယ်။ Setting ရေးတာနဲ့ lock screen နာရီ ချက်ချင်း ပြောင်းတာကို ဖုန်းမှာ စစ်ပြီးပါပြီ။
  နာရီအရောင်ကို lock wallpaper မှောင်ရင် seed ကို အဖြူနဲ့ 50% ရောပြီး လင်းအောင် လုပ်ပါတယ်။
  **သိထားရန်:** Notification ရှိချိန်မှာ ပြတဲ့ small clock မှာ `wght` နဲ့ အရောင်ပဲ သက်ရောက်ပါတယ်။ `wdth` နဲ့ `slnt` မပေါ်ပါ။
  Large clock မှာ ပေါ်မပေါ် မစစ်ရသေးပါ။

- **အဆင့် C (haptic):** လမ်းကြောင်း အစအဆုံး ရှိပါတယ်။
  Telecom `Ringer.hasExplicitVibration()` → default ringtone URI ရဲ့ `vibration_uri` → `Ringtone` က XML ကို parse လုပ်ပြီး ထပ်ခါထပ်ခါ ကစားတယ်။
  `enable_ringtone_haptics_customization` က ဒီ build မှာ `true` ပုံသေ ဖြစ်ပြီး `config_ringtoneVibrationSettingsSupported` ကို NXIdentity 1.5 က true လုပ်ပါတယ်
  (static overlay မို့ flash လိုပါတယ်)။ Pattern တွေက `make_pack_haptics.py` (pack ၉ ခု၊ အဖွင့်အပိတ် အချိန်ပဲ ပါပါတယ်၊ vibrator မှာ amplitude မရှိလို့ပါ)။
  `SoundPacks.apply()` က ဖိုင်ရှိပြီး framework ခွင့်ပြုမှပဲ parameter ကို ထည့်ပါတယ်။
  XML ကို `cmd vibrator_manager xml` နဲ့ ဖုန်းမှာ စမ်းပြီးပါပြီ။ ဖုန်းဝင်တဲ့အချိန် စမ်းတာက flash ပြီးမှ ကျန်ပါတယ်။
  **Flash ပြီး (2026-11-25 22:45, super: NX Themes 2.10, NX Home 0.19.0, NXIdentity 1.5, Luffy/Cypher library):**
  `config_ringtoneVibrationSettingsSupported` = `true`၊ `/product/media/audio/vibrations/nx/` မှာ pattern ၁၀ ခု ရှိပါတယ်။
  Erosensi ကို Sounds တစ်ခုတည်း apply ပြန်လုပ်တော့ ringtone က
  `content://media/internal/audio/media/231?vibration_uri=file%3A%2F%2F%2Fproduct%2F…%2Ferosensi.ahv` ဖြစ်လာပြီး ringtone cache မပြောင်းပါ။
  **✅ ဖုန်းဝင်ချိန် (22:48:18) စမ်းပြီးပါပြီ:** Telecom က `START_RINGER` ပြီးနောက် `SKIP_VIBRATION (using custom haptics)` ကို မှတ်ပါတယ်။
  Vibrator မှာ `usage=RINGTONE` (Telecom) နဲ့ `Step{450ms on} Step{1200ms off} Step{200ms off}`, `repeat=0` ကို ကစားပါတယ်။
  ဒါက erosensi pattern (450, 1200) ကို Ringtone က ထပ်ခါထပ်ခါ ကစားတာ ဖြစ်ပါတယ် (နောက်ဆုံး 200ms က Ringtone ထည့်တဲ့ ကြားကာလပါ)။
  Charging ripple (charger ပြန်တပ်ရမယ်) နဲ့ vibrate icon
  (`cmd media_session volume --stream 2 --set 0` က vibrate mode ကို မပြောင်းလို့) ကိုလည်း မမြင်ရသေးပါ။

## အဆင့်လိုက် အစီအစဉ်

1. **အဆင့် A (Small, သေချာ):** 5 (status bar glyph) နဲ့ 2a (charging ripple RRO) ကို တစ်ခါတည်း လုပ်ပြီး super ထဲ ထည့်မယ်။
   `cmd statusbar charging-ripple` နဲ့ စမ်းမယ်။
2. **အဆင့် B:** 1a lock clock ကို ဖုန်းမှာ JSON နဲ့ အရင် စမ်းမယ်။ အလုပ်ဖြစ်ရင် pack တိုင်းမှာ clock (seed, axes) သတ်မှတ်ပြီး NX Themes က apply/restore လုပ်ပေးမယ်။
3. **အဆင့် C (စမ်းသပ်):** 4 haptic ကို ringtone URI `vibration_uri` နဲ့ စမ်းမယ်။
4. **အဆင့် D (Large):** 1b clock plugin နဲ့ 2b pack ပုံစံ charging animation။
5. 3 boot animation: အစားထိုး welcome animation ကို လုပ်မလား ဆုံးဖြတ်ရန်။

မစခင်: Pack sound နဲ့ Theme Store ပြင်ဆင်ချက်တွေ (NX Themes 2.5) ကို commit/flash မလုပ်ရသေးပါ။
အဆင့် A ရဲ့ RRO တွေကို အဲဒီ super ထဲမှာ တစ်ခါတည်း ထည့်ပြီး flash တစ်ခါတည်း လုပ်ရင် ပိုကောင်းပါတယ်။

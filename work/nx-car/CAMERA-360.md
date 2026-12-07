# NX Car — BYD Atto 3 ကင်မရာ ၄ လုံး custom 360° render

ရက်စွဲ: 2026-11-26 · Reference: [OverDrive](https://github.com/yash-srivastava/Overdrive-release) (MIT, Java) ကို read-only ဖတ်ထားတာ (scratchpad clone, ဘာမှ မ run ရသေး)

## ၁. OverDrive ကနေ သိရတာ (Atto 3 DiLink 3.0, Android 10)

| အချက် | တန်ဖိုး | OverDrive file |
|---|---|---|
| Camera API | BYD hidden class `android.hardware.AVMCamera` (reflection): `open(id)` → `addPreviewSurface(Surface)` / SurfaceTexture → `startPreview()` | `camera/PanoramicCameraGpu.java` |
| Camera ID ရှာနည်း | `android.hardware.BmmCameraInfo.getCameraId("pano_h")` (fallback `pano_l`, APA: `apa`/`byd_apa` previewIndex 1) | `camera/AvmCameraHelper.java` |
| Atto 3 ID | **camera 0 = `pano_h`** ("field verified")။ **camera 1 ကို မဖွင့်ရ** — invalid ဖြစ်ပြီး vendor `bmmcameraserver` ကို crash စေတယ် | `camera/CameraProfiles.java` (`PROFILE_ATTO_3`) |
| Frame ပုံစံ | **5120×960 strip တစ်ခု = 1280×960 slice ၄ ခု** ဘေးချင်းကပ် | `CameraProfiles` |
| Slice → ကင်မရာ | slice1 (x 0–1280) = **REAR**, slice2 = **LEFT**, slice3 = **RIGHT**, slice4 = **FRONT** | `camera/PanoramicSlice.java` |
| FOV (ခန့်မှန်း, HAL dewarp ပြီး) | front/rear ~115°, left/right ~95° (vertical) — datasheet ခန့်မှန်းချက်၊ calibrate မလုပ်ရသေး | `CameraProfiles.FOV_DEG_DEFAULT` |
| GPU path | SurfaceTexture → `GL_TEXTURE_EXTERNAL_OES` → shader | `PanoramicCameraGpu` |
| Permission | App ကနေ head unit ရဲ့ **Wireless ADB** ကို ကိုယ်တိုင်ချိတ်ပြီး `app_process` daemon ကို **shell uid 2000** နဲ့ run → camera ရ | Readme, `ui/daemon/SentryDaemonController.kt` |
| Gear | `BYDAutoGearboxDevice.getGearboxAutoModeType()` ကို 200 ms တစ်ခါ poll (P=1, **R=2**, N=3, D=4) | `monitor/GearMonitor.java` |
| ကန့်သတ်ချက် | AVMCamera ကို တစ်ချိန်မှာ client တစ်ခုပဲ (DiLink 4 မှာ concurrency စစ်ပြီးမှ ခွင့်) | `camera/Di4CameraSafetyPolicy.java`, Yoldaş docs |

## ၂. NX 360° render pipeline (ဒီဇိုင်း)

```
AVMCamera(0, pano_h) ─▶ SurfaceTexture (OES 5120×960)
        │
        ▼  GLES 3 fragment shader (output pixel တစ်ခုချင်းစီ)
 ┌─────────────────────────────────────────────────────┐
 │ 1. output pixel → မြေပြင်ပေါ်က (X, Y) မီတာ (ကားအလယ် = 0,0)  │
 │ 2. ဘယ် ကင်မရာ(တွေ) မြင်လဲ → slice ရွေး                      │
 │ 3. ground → slice pixel  (calibration: homography H_i      │
 │    သို့ fisheye model K_i,D_i + pose R_i,t_i)              │
 │ 4. seam နေရာမှာ ကင်မရာ ၂ ခုကို angle weight နဲ့ blend          │
 │ 5. ကားအလယ်မှာ NX style Atto 3 (4455×1875 mm) ပုံ ဆွဲ        │
 └─────────────────────────────────────────────────────┘
        ▼
 NX view များ: Top-down (bird's-eye) · 3D orbit (bowl projection) · ကင်မရာတစ်လုံးချင်း · split
```

- **Calibration (ကားတစ်စီးတစ်ခါ):** ကားပတ်လည် မြေပြင်ပေါ်မှာ ပုံနှိပ် marker (ArUco/checkerboard) ၄ ခု သို့ ကော်တိပ်စတုရန်း ထား → NX calibration screen က auto detect (သို့) user က ထောင့် ၄ ခု tap → camera တစ်လုံးချင်း homography/pose တွက် → သိမ်း။
- **ဘယ်မှာ render လဲ:** **head unit ပေါ်မှာ (NX Car Receiver) local render** — video ကို ဖုန်းဆီ ပို့ပြီး ပြန်ယူရင် latency များလို့။ ဖုန်းက ပို့တဲ့ NX UI ထဲမှာ camera နေရာ (rect) ကို ချန်ထားပြီး receiver က အဲဒီ rect ထဲ composite လုပ်။
- **ရွေးစရာ:** BYD ရဲ့ `apa`/`byd_apa` (preview index 1) stream က OEM stitched top-view ဖြစ်နိုင် → ဖြစ်ရင် OEM calibration ကို သုံးပြီး NX frame/overlay ပဲ ဆွဲလို့ရ (စစ်ရမယ်)။

## ၃. 🔴 Safety rules (မဖြစ်မနေ)
1. **Gear R** ရောက်တာနဲ့ NX က camera ကို ချက်ချင်း release (≤200 ms) → BYD ရဲ့ မူလ reverse/AVM view ပေါ်ရမယ်။ NX က ဖုံးတာ/ကြန့်ကြာစေတာ လုံးဝမလုပ်ရ (UN R158)။
2. Custom 360 ကို **P gear / အရှိန် < 10 km/h** မှာပဲ ပြ။ D နဲ့ အမြန်မောင်းနေတုန်း မပြ (ယာဉ်မောင်း အာရုံ)။
3. camera 1 ကို ဘယ်တော့မှ မဖွင့် (Atto 3 bmmcameraserver crash)။
4. Camera ဖွင့်လို့ မရ/frame ရပ်သွားရင် (OverDrive `FrozenFeedDetector`) ချက်ချင်း ပိတ်ပြီး BYD view ကို ပြန်ပေး။

## ၄. 🟠 Security
- Wireless ADB ကို head unit ပေါ်မှာ ဖွင့်ထားရတာ → ကားရဲ့ Wi-Fi/hotspot ထဲက တခြား device တွေ ချိတ်နိုင်တဲ့ အန္တရာယ်။ ADB key pairing ကို NX app တစ်ခုတည်း၊ localhost ပဲ သုံး၊ မလိုတဲ့အချိန် ပိတ်။
- uid 2000 daemon က အခွင့်အရေး များ → NX daemon က camera + gear ပဲ လုပ်၊ network port မဖွင့်။

## ၅. ကားပေါ်မှာ စမ်းရမယ့် အဆင့် (ကား + user လို)
| # | စမ်းမှု | ရလဒ် |
|---|---|---|
| K1 | DiLink version, screen res, Wireless ADB/unknown sources ရ/မရ | Go/No-go |
| K2 | `BmmCameraInfo` tag → ID စာရင်း log (OverDrive လိုပဲ) | pano_h = 0 အတည်ပြု |
| K3 | **raw 5120×960 frame တစ်ပုံ** သိမ်း (P gear) | fisheye လား dewarp ပြီးလား သိ → calibration model ရွေး |
| K4 | `apa` stream က stitched top-view လား | OEM stitch သုံး/မသုံး |
| K5 | Gear R ထိုးရင် release → BYD view ပေါ်ချိန် တိုင်း | ≤ 2 s safety |
| K6 | Calibration marker နဲ့ top-down prototype | seam/latency |

## ၆. NX Drive View (Tesla-style, user request 2026-11-26)
- ပစ်မှတ်: Tesla ရဲ့ third-person "chase" camera view ပုံစံ + NX overlay (PRND, km/h, battery, nav card, media card, bottom dock + climate)။
- Atto 3 ကန့်သတ်ချက်: ကင်မရာ ၄ လုံး bumper/mirror အမြင့် fisheye (parking အတွက်)၊ 1280×960/slice, DiLink 3.0 GPU → Tesla ရဲ့ neural 3D reconstruction အတိအကျ မရ။
- နည်းပညာ: **3D bowl projection** (မြေပြင် + ကွေးတဲ့နံရံ) + နောက်ကနေ virtual camera + NX Atto 3 3D model။ နောက်အဆင့်: on-device detection (ကား/လူ highlight)။
- Data: gear/speed/battery ကို BYDAuto devices (OverDrive `GearMonitor`, `BydDataCollector` ပုံစံ)။
- စစ်ရမယ်: **K7** — ကားမောင်းနေတုန်း (D, >15 km/h) AVM HAL က stream ဆက်ပေးလား၊ BYD က အရှိန်နဲ့ ပိတ်လား။ **K8** — bowl render GPU fps (≥30) DiLink 3.0 ပေါ်မှာ။
- Safety: ကားမောင်းတုန်း ပြမယ်ဆိုရင် animation မထား၊ စာနည်း၊ BYD ADAS/warning ကို မဖုံး။ R gear rule (§3) မပြောင်း။

## License
OverDrive = MIT → code ကို ယူသုံးရင် copyright + license notice ထည့်ရမယ်။ Yoldaş / BYDMate = "Other" license → code မယူ၊ အကြံဉာဏ်သာ။

## ၇. OSM + camera → တိုင်းတာထားတဲ့ အဆောက်အအုံ အမြင့် (synthetic test, 2026-11-26)
User request: "ခန့်မှန်းမဆွဲနဲ့". Map layer က `height` တိုင်းထားတာပဲ 3D ထောင်ပြီး ကျန်တာ outline ပဲ ပြပါတယ်။ အမြင့်ကို ကားကင်မရာနဲ့ ကိုယ်တိုင် တိုင်းမယ့်နည်း:
- Sim: [bowl-renderer/height-sim.html](bowl-renderer/height-sim.html) ကို browser JS နဲ့ ရေးထားပါတယ် (Mac မှာ numpy/node မရှိလို့)။ Server `:8765` ကနေ ဖွင့်ပါ။
- World: လမ်းဖြောင့်တစ်လမ်း၊ အမြင့် သိထားတဲ့ အဆောက်အအုံ 14 လုံး (6–45 m၊ ပြတင်းပေါက်ပါ)၊ နောက်မှာ ပိုမြင့်တဲ့ အတန်း (50–65 m)၊ နေ့ဘက် ကောင်းကင်။ Front/rear fisheye ကင်မရာကို Atto 3 calibration နဲ့ ထားပြီး 170 m မောင်းပါတယ်။
- Pose error: GPS bias σ 3 m (drive တစ်ခုလုံး တူ) + odometry 1 % + heading bias 0.3°။
- Method:
  1. Footprint ကို OSM ကနေ ယူပါတယ်။
  2. View တွေကြား အရောင်ကိုက်ညီမှု (trimmed spread) သုံးပြီး ပြတင်းပေါက် band (3.9–5.1 m) ပေါ်မှာ depth sweep လုပ်ပါတယ်။ Drive တစ်ခုလုံးအတွက် lateral bias ကို median တစ်ခုတည်း ယူပြီး အဆောက်အအုံ တစ်လုံးချင်း ±0.6 m ပြန်ညှိပါတယ်။
  3. Confidence gate (spread < 0.06) မကျော်ရင် ငြင်းပါတယ်။
  4. View တွေ မကိုက်တော့တဲ့ (ဒါမှမဟုတ် ကောင်းကင်ဖြစ်သွားတဲ့) အနိမ့်ဆုံး z ကို ခေါင်မိုးလို့ ယူပါတယ်။ ကင်မရာ မြင်နိုင်တဲ့ အမြင့်ဆုံးအထိ ကိုက်နေသေးရင် "lower bound" လို့ပဲ မှတ်ပါတယ်။
- **Result (drive 5 ခု × 14 = 70):** measured 64 ခု — median 0.00 m၊ 90th percentile 0.20 m၊ **worst 0.40 m**၊ 1 m ထက် လွဲတာ **0** · 45 m အဆောက်အအုံကို "≥ 36 m" (lower bound) လို့ မှန်မှန်ကန်ကန် ပြပါတယ် ×5 · confidence နိမ့်လို့ ငြင်းတာ 1 · lower bound က အမှန်ထက် ကျော်သွားတာ 0 · 17.8 s။
- Bug ပြင်ခဲ့တာ ၂ ခု:
  - အရောင်တူ နံရံ (texture မရှိ) ပေါ်မှာ depth ကို မဆုံးဖြတ်နိုင်ပါဘူး → window band ကို ပြောင်းသုံးပါတယ်။
  - ဘေးက အဆောက်အအုံက ကွယ်နေတဲ့ view တွေ outlier ဖြစ်နေပါတယ် → trimmed spread ကို သုံးပါတယ်။
- **Synthetic မှာ မရှိတဲ့ အန္တရာယ်တွေ (ကားထဲမှာ စမ်းရမယ်):**
  - မှန်နံရံ အလင်းပြန်ပြီး view အလိုက် ပြောင်းတာ
  - ဆိုင်းဘုတ်၊ ဝရန်တာ၊ awning၊ သစ်ပင်
  - BTS/expressway ကွယ်တာ
  - အလင်းရောင် ပြောင်းတာ
  - ကောင်းကင် ခွဲခြားတာ (အခု synthetic color rule ပဲ သုံးထားတာ၊ အစစ်မှာ segmentation model လိုမယ်)
  - OSM footprint အမှား (±1 m)
  - ညဘက် (နေ့ဘက်မှာပဲ တိုင်းမယ်)
- Privacy (Thailand PDPA): ပုံကို မသိမ်းဘဲ OSM way ID → အမြင့်ကိုပဲ သိမ်းမယ်။

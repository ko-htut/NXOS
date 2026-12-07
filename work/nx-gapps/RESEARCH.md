# NX1: Google Play ကို ခလုတ်တစ်ချက်နဲ့ ထည့်မယ့် လမ်းကြောင်း — Research

ရက်စွဲ: 2026-11-26 · Base: AOSP 17 QPR1 GSI `CP3A.260905.010` (aosp_arm64)

## ဆုံးဖြတ်ချက် (user)
- NX OS ထဲမှာ GApps **ကြိုမထည့်ပါ** (license)။
- User လိုချင်ရင် **ဖုန်းထဲကနေ ခလုတ်တစ်ချက်** နှိပ်ပြီး ကိုယ်တိုင်ထည့်နိုင်ရမယ်။ PC မလိုရပါ။

## ၁. ဖုန်း/GSI ရဲ့ အခြေအနေ (local မှာ စစ်ထားပြီး)

| အချက် | တန်ဖိုး | ရင်းမြစ် |
|---|---|---|
| Build type | `user`, `ro.debuggable=0`, `ro.secure=1` → root မရှိ၊ `adb remount`/overlayfs မရ | GSI `/system/build.prop` |
| Virtual A/B | `ro.virtual_ab.enabled=true` + compression + userspace snapshots | device dumps |
| A/B | `ro.build.ab_update=true`, boot HAL `android.hardware.boot-service.mtk` | device dumps |
| OTA trust key | `/system/etc/security/otacerts.zip` = **AOSP testkey** (private key က AOSP source ထဲမှာ public ဖြစ်နေပြီးသား) | GSI |
| `update-payload-key.pub.pem` | မရှိ | GSI |
| Device ပေါ်က tools | `update_engine`, `snapuserd`, `mkfs.erofs`, `mke2fs`, `e2fsdroid`, `lpdump`, `secilc` ရှိ | GSI `/system/bin` |
| SELinux | `system_app` → `update_engine_stable_service` find ✅ / `update_engine_service` ❌ (system_server, gmscore_app သာ) | `plat_sepolicy.cil` |
| `/product` | GSI မှာ `/product → /system/product` symlink | GSI root |
| fstab | `product /product ... slotselect,avb,logical,first_stage_mount` | `fstab.mt6768` |
| AVB | vbmeta ကို `--disable-verity --disable-verification` နဲ့ flash ထားပြီး | nx-bootanim-gsi/README |
| Super နေရာလွတ် | 9 GiB ထဲမှာ ~3.5 GiB | China super LP metadata |

## ၂. AOSP update_engine (source ကို ဖတ်ပြီး)
- Payload key: `update_certificates_path_` (otacerts.zip) ကို အရင်ကြည့်တယ်၊ မရှိရင် `public_key_path_` ကို ကြည့်တယ်၊ **နှစ်ခုလုံးမရှိရင် verification ကျော်တယ်** ("Not verifying signed delta payload -- missing public key")။ NX1 မှာ otacerts.zip (testkey) ရှိလို့ → payload ကို **testkey နဲ့ sign** ရမယ် (ဒါမှမဟုတ် NX ကိုယ်ပိုင် key နဲ့ otacerts ကို အစားထိုး)။
- `IUpdateEngineStable.applyPayloadFd(pfd, offset, size, headers)` → `ApplyPayload` ကို တိုက်ရိုက် forward လုပ်တယ်၊ stable service ထဲမှာ partition ကန့်သတ်ချက် **မတွေ့ရ**။ (service_delegate ထဲမှာ ကန့်သတ်ချက်ရှိ/မရှိ **ဖုန်းပေါ်မှာ စမ်းရမယ်**)
- Partial update + VAB: payload ထဲမပါတဲ့ dynamic partition တွေကို metadata ကူးပြီး target slot အဖြစ် rename လုပ်တယ် (`untouched_dynamic_partitions`)။ → `product` တစ်ခုတည်းကို update လုပ်လို့ရ။

## ၃. နည်းလမ်းများ နှိုင်းယှဉ်

| | A. **VAB on-device OTA** ⭐ | B. Staged APEX | C. Root init service (remount rw) | D. GMS ကို user app အဖြစ် |
|---|---|---|---|---|
| PC မလို | ✅ | ✅ | ✅ | ✅ |
| Boot မတက်ရင် rollback | ✅ slot ပြန်ပြောင်း | ✅ apexd rollback | ❌ brick ဖြစ်နိုင် | — |
| Privileged GMS | ✅ | ⚠️ APEX ထဲက priv-app + permissions/shared lib စမ်းရ | ✅ | ❌ |
| Security | testkey (ရှိပြီးသား အခြေအနေ) | APEX key ဖုန်းပေါ်မှာ ထားရ | root backdoor ဖန်တီးသလို | ✅ |
| အလုပ်ပမာဏ | ကြီး | ကြီး | အလယ် | သေး |
| NX OS OTA update အတွက်ပါ သုံးလို့ရ | ✅ | ❌ | ❌ | ❌ |
| အကဲဖြတ် | **အကြံပြု** | အရန် | မသုံးသင့် | Play Store ကောင်းကောင်း မလုပ်နိုင် |

(DSU = ယာယီ boot သာ၊ custom recovery = MTK + FBE decrypt port ကြီးလို့ ဖယ်ထားတယ်)

## ၄. A. ရဲ့ ဒီဇိုင်း

```
NX Settings → Google Play → [ထည့်မယ်]
 1. MindTheGapps 17.0.0-arm64 (latest) ကို GitHub API ကနေ download (user ရဲ့ ဖုန်းကနေ တိုက်ရိုက်)
 2. APK တိုင်းရဲ့ signing cert ကို Google cert SHA-256 (pinned) နဲ့ တိုက်စစ်
 3. product.img ဆောက် = /system/product (NX content) ကူး + GApps ထည့်
       mkfs.erofs --file-contexts (SELinux label) ဖုန်းပေါ်မှာ
 4. payload.bin ဆောက် (partial):
       product            → REPLACE ops (data)
       slotted physical partitions (boot, vendor_boot, dtbo, vbmeta*, lk, ...) → SOURCE_COPY (A → B)
       ကျန် dynamic partitions → untouched (metadata ကူး)
    → testkey နဲ့ sign (metadata + payload signatures)
 5. IUpdateEngineStable.applyPayloadFd → slot B ထဲ snapshot အနေနဲ့ ရေး
 6. "Restart" → slot B boot → အောင်ရင် markBootSuccessful + snapshot merge
                          → မအောင်ရင် bootloader က slot A ကို ပြန်သုံး (မူလ NX OS)
 7. ပထမ boot: pm grant (default permissions) + GSF ID register လမ်းညွှန်
```

**ဖြုတ်ချင်ရင်:** GApps မပါတဲ့ product.img (သို့) product မပါ payload နဲ့ အလားတူ OTA လုပ်။

**NX OS ကိုယ်တိုင် update လုပ်ရင်:** အဲဒီ updater ကပဲ (GApps ထည့်ထားရင်) cache ထားတဲ့ zip နဲ့ product ကို ပြန်ဆောက်ပေး။

## ၅. ဖုန်းပေါ်မှာ အရင်စမ်းရမယ့် အချက်များ (Go / No-go)

| # | စမ်းရမယ့်အရာ | မအောင်ရင် |
|---|---|---|
| T1 | **Slot B boot တက်လား** — `_b` physical partitions (lk_b, boot_b, vbmeta_b, tee, md1img…) မှာ ဘာရှိလဲ (`lpdump`, `/dev/block/by-name/` စာရင်း)၊ bootloader က slot ပြောင်းရင် Orange-state patch, disabled verity ကျန်လား | payload ထဲမှာ physical partition အားလုံးကို SOURCE_COPY ထည့်၊ ဒါမှမဟုတ် install တုန်းက _b ကို တစ်ခါတည်း ကူးထား |
| T2 | NX Installer (platform, `system_app`) က `android.os.UpdateEngineStable` ကို bind/applyPayloadFd လုပ်လို့ရလား | NX ကိုယ်ပိုင် sepolicy rule (`system_app update_engine_service find`) ကို system image ထဲ ထည့် (init က on-device secilc compile) |
| T3 | testkey sign ထားတဲ့ **ပစ္စည်းမပါ အသေး payload** (product ဗလာ) apply လုပ်လို့ရလား | key / signature format ပြင် |
| T4 | product partition ကို mount လိုက်ရင် `/system/product` ကို ဖုံးသွားတာ (China product တုန်းက ဖြစ်ခဲ့သလို) — copy ထည့်ထားရင် NX Home/RRO တွေ ပုံမှန်လား | NX content ကို base build ကတည်းက product partition ထဲ ရွှေ့ |
| T5 | MindTheGapps ကို product ထဲ ထည့်ပြီး boot တက်လား၊ privapp-permissions လုံလောက်လား | missing permissions ဖြည့် |
| T6 | Uncertified device registration (google.com/android/uncertified) 2026 မှာ အလုပ်လုပ်သေးလား | Setup wizard အဆင့် ပြင်/ရှင်းပြ |
| T7 | **Android Auto** (Google Play mode): Play Store က app install → USB ကြိုး (AOA accessory mode) နဲ့ ကားချိတ် → wireless AA (5 GHz Wi-Fi Direct + BT) → permission/uncertified ပြဿနာ ရှိ/မရှိ။ microG mode ပေါ်မှာလည်း တစ်ခါစမ်း | kernel/vendor AOA စစ်၊ Wi-Fi chip spec စစ်၊ NX Setup မှာ "Android Auto = Google Play mode လို" လို့ ပြ |
| T8 | **NX app တွေ Android Auto ထဲ ပေါ်လား** (Car App Library / MediaBrowserService / messaging notifications) — DHU (Desktop Head Unit) နဲ့ Mac ပေါ်မှာ စမ်း | NX custom Android Auto အလုပ်အတွက် |

> CarPlay = iPhone သီးသန့်၊ Android မှာ မရ (စာရင်းထဲ မထည့်)။

## ၆. ကန့်သတ်ချက်
- Bootloader unlock → Play Integrity **Basic** သာ → ဘဏ် app တချို့၊ Google Wallet မရ။
- MindTheGapps ကို Google license မပေးထား (gray area)၊ NX က ဖြန့်တာ မဟုတ်ဘဲ user ဖုန်းက GitHub ကနေ တိုက်ရိုက် ယူတာ — LineageOS နည်းအတိုင်း။ Install မလုပ်ခင် notice ပြပြီး user ကို လက်ခံခိုင်း။
- testkey က public ဖြစ်လို့ update_engine ကို သုံးခွင့်ရှိတဲ့ system process တိုင်း OTA ရေးနိုင် — GSI မှာ အခုလည်း ဒီအခြေအနေ ရှိပြီးသား။ နောင်မှာ NX ကိုယ်ပိုင် OTA key ပြောင်းဖို့ စဉ်းစား။

## Sources
- AOSP update_engine (main): payload_consumer/delta_performer.cc, payload_consumer/certificate_parser_android.cc, aosp/hardware_android.cc, aosp/binder_service_stable_android.cc, stable/android/os/IUpdateEngineStable.aidl, aosp/dynamic_partition_control_android.cc — https://android.googlesource.com/platform/system/update_engine/+/refs/heads/main/
- https://source.android.com/docs/core/ota/ab/ab_implement
- https://github.com/chenxiaolong/Custota (custom A/B OTA updater app — reference implementation)
- https://github.com/MindTheGapps/17.0.0-arm64/releases
- https://wiki.lineageos.org/gapps/

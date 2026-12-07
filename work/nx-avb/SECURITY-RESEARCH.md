# NX1 Bootloader ပြန်ပိတ်ခြင်း — Security Research

ရက်စွဲ: 2026-11-26 · ဖုန်းကို မထိဘဲ ကျွန်တော်တို့ လက်ထဲရှိတဲ့ firmware တွေကို စစ်ထားတာပါ (CN20260602 vbmeta*, stock June LK, NX LK, AOSP 17 GSI)။ နောက်ဆက်တွဲ: [../nx-gapps/RESEARCH.md](../nx-gapps/RESEARCH.md)

## ၁. အဓိက တွေ့ရှိချက်များ

### F1 🔴 BLUEFOX ရဲ့ verified boot root key = AOSP **public testkey**
| Image | Key (AVB pubkey SHA-1) | ဘာ key လဲ |
|---|---|---|
| CN20260602 `vbmeta.img` (root) | `cdbb77177f731920bbe0a0f94f84d9038ae0617d` | **AOSP `external/avb/test/data/testkey_rsa2048`** ✔ ဒီ key ရဲ့ digest ကို ကိုယ်တိုင် တွက်ပြီး တိုက်စစ်ထားတယ် |
| chain: boot / vbmeta_system / vbmeta_vendor | `9d808b09…` / `fa41159a…` / `9577bc6c…` | root ကနေ chain လုပ်ထားလို့ root က public ဖြစ်နေရင် အဓိပ္ပာယ်မရှိ |
| GSI `vbmeta.img` | `2597c218…` = AOSP testkey_rsa4096 | Google GSI ရဲ့ test vbmeta |

- LK (stock June နဲ့ NX patch နှစ်ခုလုံး) ထဲမှာ ဒီ testkey ရဲ့ **RSA-2048 modulus (256 bytes) ကို file offset `0xfd480` မှာ** ထည့်ထားတယ် (တစ်နေရာတည်းမှာ တွေ့)။ Exponent ကို code ထဲမှာ hardcode လုပ်ထားပုံရတယ် (65537)။
- **အဓိပ္ပာယ်:** BLUEFOX stock ROM ကို bootloader **ပိတ်ထား** ရင်တောင် ဘယ်သူမဆို ပြင်ထားတဲ့ OS ကို testkey နဲ့ sign လုပ်ပြီး "green" အဖြစ် boot တက်စေနိုင်တယ်။ ဆိုလိုတာက stock မှာ verified boot ကာကွယ်မှု **လက်တွေ့ မရှိဘူး**။ (ဆက်စပ်: JKU "AVBTestKeyInTheWild" research, CVE-2025-48613)
- **NX အတွက် အကျိုး:** NX ကိုယ်ပိုင် key ကို LK ထဲမှာ အစားထိုးလိုက်ရင် **stock ROM ထက်တောင် ပိုလုံခြုံ** သွားမယ်။

### F2 🔴 SBC / SLA / DAA = false (Secure boot fuse မဖွင့်ထား)
- BROM က signature မပါတဲ့ DA ကိုလည်း လက်ခံတယ် → ဖုန်းကို လက်ထဲရထားတဲ့သူက USB (mtkclient) နဲ့ **flash အားလုံးကို ဖတ်/ရေး** နိုင်တယ် (LK, seccfg, TEE, boot…)။ Bootloader ပိတ်ထားလည်း ဒီအတိုင်းပဲ။
- SBC ကို eFuse နဲ့ ဖွင့်တာက **ပြန်ပြင်လို့မရ (one-time)**။ အဲဒါအတွက် preloader ကို OEM key နဲ့ sign လုပ်ထားဖို့လည်း လိုတယ်။ → **ဒီနည်းကို မလုပ်သင့်ပါ (brick ဖြစ်နိုင်ခြေ မြင့်)။**
- အားသာချက်ဘက်က: bootloader ပိတ်ပြီးနောက် ဖုန်း boot မတက်တော့ရင်လည်း mtkclient နဲ့ ပြန်ကယ်လို့ရတယ်။

### F3 🟠 TEE = Trustonic (`libteeservice_client.trustonic.so`)
- Ledger Donjon (2026) က MediaTek + Trustonic TEE ပေါ်က secure-boot ချို့ယွင်းချက်ကို ထုတ်ပြန်ထားတယ် (CMF Phone 1 ပေါ်မှာ စမ်းပြ)။ USB ကနေ ~45 စက္ကန့်အတွင်း FBE key တွေကို ထုတ်ယူပြီး PIN ကို offline brute-force လုပ်နိုင်တယ်။ MediaTek က OEM တွေဆီ fix ပေးပြီးပြီ (CVE နံပါတ်ကို official ထုတ်ပြန်ချက်နဲ့ မတိုက်စစ်ရသေး)။
- NX1 (MT6768) မှာ ဒီ bug ပါ/မပါ၊ CN20260602 TEE မှာ patch ပါ/မပါ **မသိရသေးဘူး**။ SBC=false ဖြစ်လို့ တိုက်ခိုက်သူက TEE ကို ကိုယ်တိုင် အစားထိုးလို့လည်း ရနိုင်တယ်။
- **အဓိပ္ပာယ်:** ဖုန်းခိုးခံရရင် data ကို ကာကွယ်ပေးနိုင်တာ **ရှည်ရှည် password (စာလုံး+နံပါတ်)** တစ်ခုပဲ ရှိတယ်။ 4–6 လုံး PIN ကို offline နဲ့ စက္ကန့်ပိုင်းအတွင်း ဖြေနိုင်တယ်။

### F4 LK ရဲ့ စွမ်းရည်
- AVB 2.0 (libavb), `verifiedbootstate=green/orange` သာ (Yellow နဲ့ `avb_custom_key` မပါ)
- Rollback index ကို **RPMB** ထဲမှာ သိမ်းတယ် ("Image rollback index is less than the stored rollback index")
- Root of trust ကို SMC နဲ့ TEE ဆီ ပို့တယ် ("root of trust smc call") → KeyMint attestation မှာ lock state နဲ့ boot key ပါလာမယ်
- Stock vbmeta အားလုံးရဲ့ rollback_index = 0

## ၂. Threat model — Bootloader ပိတ်ရင် ဘာကာကွယ်ပေးလဲ

| တိုက်ခိုက်သူ | အခု (unlocked) | NX key + lock | မှတ်ချက် |
|---|---|---|---|
| **Remote / malware** (root ရပြီး system ထဲ အမြဲနေဖို့ ကြိုးစား) | ❌ ကာကွယ်မှုမရှိ | ✅ ပြန် boot တက်ရင် dm-verity က ပြင်ထားတာကို ဖမ်းမိ | **အဓိက အကျိုးကျေးဇူး** |
| ဖုန်းရသွားတဲ့ သာမန်သူခိုး (fastboot နဲ့ flash) | ❌ fastboot flash ရ | ✅ fastboot ပိတ်၊ unlock လုပ်ရင် data wipe | FRP + OEM unlocking toggle |
| Downgrade attack (bug ရှိတဲ့ version ဟောင်းကို ပြန်ထည့်) | ❌ | ✅ RPMB rollback index | NX release တိုင်း index တိုးရ |
| ကျွမ်းကျင်တဲ့ physical attacker (BROM/mtkclient, TEE exploit) | ❌ | ❌ | Hardware ကန့်သတ်ချက် → **ရှည်တဲ့ password** နဲ့ပဲ ကာကွယ်နိုင် |
| Evil maid (ခဏယူပြီး implant ထည့်) | ❌ | ⚠️ fastboot ကနေ မရ၊ BROM ကနေ ရ | Auditor app လို hardware attestation နဲ့ စစ်လို့ရ |
| ဘဏ် app / Play Integrity | ❌ | ❌ | Google certified build မဟုတ်လို့ (GrapheneOS လည်း ဒီအတိုင်း) |

## ၃. NX Security Roadmap (အစဉ်လိုက်)

| # | အလုပ် | အန္တရာယ် | မှတ်ချက် |
|---|---|---|---|
| **S0** | **အခုချက်ချင်း:** ရှည်တဲ့ password (≥10 လုံး၊ စာလုံး+နံပါတ်) သုံး၊ မသုံးတဲ့အချိန် USB/Wireless debugging ပိတ်။ NX Setup ထဲမှာ ရှည်တဲ့ password ကို အကြံပြုတဲ့ screen ထည့် | မရှိ | Physical attack အတွက် တစ်ခုတည်းသော ကာကွယ်မှု |
| S1 | NX AVB key (RSA-2048, LK format ကိုက်အောင်) ကို offline မှာ ထုတ်၊ `~/.nx1-keys/` မှာ သိမ်း (git ထဲ မထည့်)။ `vbmeta`, `vbmeta_system`, `vbmeta_vendor`, `boot` chain ကို NX key နဲ့ sign။ system ကို `avbtool add_hashtree_footer` နဲ့ dm-verity ဖွင့်။ **Unlocked အခြေအနေမှာ အရင်စမ်း** (`verifiedbootstate`, dm-verity active ဖြစ်လား) | အလယ် | vbmeta flags=0 ဖြစ်ရမယ် |
| S2 | LK `0xfd480` က modulus ကို NX key နဲ့ အစားထိုး။ **အရင်ဆုံး disassemble လုပ်ပြီး** key ကို တခြားနေရာမှာ သုံးတာ (`pubk` @0xa5af8, TEE RoT hash) ရှိ/မရှိ စစ် | အလယ် | LK signature မစစ်လို့ (F2) patch လုပ်လို့ရ |
| S3 | **VAB OTA updater** — bootloader ပိတ်ပြီးရင် fastboot flash မရတော့လို့ update တွေကို ဒါနဲ့ပဲ လုပ်ရမယ် | — | GApps research နဲ့ အတူတူ ([../nx-gapps/RESEARCH.md](../nx-gapps/RESEARCH.md)) |
| S4 | Rollback index ကို NX release တိုင်း တိုး | နိမ့် | Downgrade ကာကွယ် |
| S5 | Dev ဖုန်းမှာ: mtkclient နဲ့ full backup ယူ → mtkclient `da seccfg unlock` ပြန်ကယ်တဲ့နည်း အလုပ်လုပ်လား အရင်စမ်း → `fastboot flashing lock` (data wipe) → green ဖြစ်လား၊ OTA ရလား | အလယ် (ပြန်ကယ်လို့ရ) | |
| S6 | Hardware attestation (KeyMint) မှာ NX key နဲ့ locked ပေါ်လား စစ် (Auditor-style) | နိမ့် | |

## ၄. ⚠️ GApps (user ကိုယ်တိုင်ထည့်) နဲ့ Bootloader lock ပဋိပက္ခ

ဖုန်းပေါ်မှာ ဆောက်တဲ့ `product.img` ကို NX key နဲ့ sign လို့ မရဘူး (private key ကို ဖုန်းထဲ ထည့်လို့မရ)။

| ရွေးစရာ | Security | License | မှတ်ချက် |
|---|---|---|---|
| (က) `product` ကို AVB မစစ် (vendor_boot fstab က `avb` flag ဖြုတ်) | ⚠️ product ထဲက priv-app က malware အမြဲနေနိုင်တဲ့ နေရာ ဖြစ်သွား | ✅ | system/vendor/boot ကိုတော့ ဆက်ကာကွယ် |
| (ခ) NX က GApps build ကို sign ပြီး ဖြန့် | ✅ | ❌ | |
| (ဂ) **microG ကို NX ထဲ ကြိုထည့်ပြီး NX key နဲ့ sign** | ✅ | ✅ (Apache 2.0) | ပိတ်ထားတဲ့ bootloader နဲ့ အကိုက်ညီဆုံး၊ app compatibility လျော့ |
| (ဃ) User ရွေးခိုင်း: "Security mode (microG, locked)" / "Google Play mode (GApps, product မစစ်)" | ကိုယ်ရွေးတဲ့အတိုင်း | ✅ | ကျွန်တော့် အကြံပြုချက် |

## Sources
- AOSP AVB test keys: https://android.googlesource.com/platform/external/avb/+/refs/heads/main/test/data/
- AVBTestKeyInTheWild (JKU): https://research.jku.at/en/publications/avbtestkeyinthewild-bypassing-android-verified-boot-using-a-firmw/
- NCC Group, On (almost) signing Android builds: https://www.nccgroup.com/research/on-almost-signing-android-builds/
- CVE-2025-48613: https://www.sentinelone.com/vulnerability-database/cve-2025-48613/
- AOSP Verified Boot device state: https://source.android.com/docs/security/features/verifiedboot/device-state
- Ledger Donjon MediaTek/Trustonic coverage: https://www.theblock.co/post/393154/ledger-researchers-expose-android-flaw-enabling-theft , https://gbhackers.com/898-new-critical-mediatek-vulnerability/
- MediaTek secure boot / eFuse: https://mediatek.gitlab.io/aiot/doc/aiot-dev-guide/sw/yocto/secure-boot.html
- mtkclient: https://wiki.postmarketos.org/wiki/Mtkclient
- GrapheneOS forum, verified boot purpose: https://discuss.grapheneos.org/d/15389-non-stock-android-verified-boot-key

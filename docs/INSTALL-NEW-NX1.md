# NX OS ကို NX1 ဖုန်းနောက်တစ်လုံးမှာ ထည့်နည်း (အဆင့်ဆင့်)

> **English summary.** This guide installs NX OS 1.2 (release `nxos-1.2g`: no Google apps, no microG) on a
> BLUEFOX NX1 that runs the stock China OS. It needs a Mac, a USB-C data cable, this repository and its private
> GitHub release. One tool does every step: [`tools/nxkit/nxkit.py`](../tools/nxkit/README.md). The explanations
> below are in Burmese; the commands are the same for everyone.

ဒီ guide က stock China OS သုံးနေတဲ့ BLUEFOX NX1 ဖုန်းတစ်လုံးကို **NX OS 1.2** (release `nxos-1.2g`၊ Google app မပါ၊
microG မပါ) ပြောင်းထည့်ပေးပါတယ်။ လိုတာက Mac တစ်လုံး၊ USB-C data cable တစ်ကြိုး၊ ဒီ repository နဲ့ သူ့ရဲ့ private
GitHub release ပါ။ အဆင့်တိုင်းကို `tools/nxkit/nxkit.py` တစ်ခုတည်းက လုပ်ပေးပါတယ်။

အတိုချုပ် (အသေးစိတ်က အောက်က အခန်းတွေမှာ):

```bash
python3 tools/nxkit/nxkit.py doctor              # Mac မှာ ဘာလိုသေးလဲ စစ်
python3 tools/nxkit/nxkit.py fetch               # release ဖိုင်တွေ + Google GSI ကို ဒေါင်း
python3 tools/nxkit/nxkit.py build               # NX OS super ကို build
python3 tools/nxkit/nxkit.py flash --new-phone   # ဖုန်းထဲ ထည့် (ဖုန်း data အကုန်ပျက်)
```

## မာတိကာ

0. မစခင် သိထားရမယ့်အချက်
1. လိုအပ်တာများ
2. Mac ပြင်ဆင်ခြင်း
3. ဖိုင်များ ဒေါင်းခြင်း (`fetch`)
4. Build လုပ်ခြင်း (`build`)
5. ဖုန်းကို China OS CN20260602 အထိ update လုပ်ခြင်း
6. Developer options ဖွင့်ပြီး ဖုန်းကို စစ်ခြင်း
7. Bootloader unlock
8. Flash လုပ်ခြင်း (`flash --new-phone`)
9. ပထမဆုံး boot နဲ့ NX Setup
10. စစ်ဆေးခြင်း
11. နောက်ပိုင်း NX OS update (data မပျက်)
12. China OS ကို ပြန်သွားခြင်း
13. ပြဿနာ ဖြေရှင်းနည်း
14. Git နဲ့ release ထဲမှာ ဘာတွေပါလဲ
15. App တွေကို source ကနေ ကိုယ်တိုင် build (မလုပ်လည်းရ)
16. Maintainer: release အသစ် ထုတ်နည်း

---

## 0. မစခင် သိထားရမယ့်အချက်

> ⚠️ **ဖုန်းထဲက data အားလုံး ပျက်ပါမယ်။** Bootloader unlock လုပ်တုန်း တစ်ကြိမ်၊ NX OS ထည့်တုန်း (`fastboot -w`)
> တစ်ကြိမ် ဖျက်ပါတယ်။ ဓာတ်ပုံ၊ contact၊ message တွေကို အရင် backup လုပ်ပါ။

- ဒီနည်းကို **ပိုင်ရှင်ရဲ့ NX1 တစ်လုံးတည်းမှာပဲ** စမ်းပြီးပါပြီ။ ဖုန်းနောက်တစ်လုံးမှာ မစမ်းရသေးပါ။ ဒါကြောင့်
  `flash` က ဘာမှမရေးခင် ဖုန်းကို အရင်စစ်ပါတယ်။ Product name၊ bootloader version၊ slot၊ partition အရွယ်အစား
  တစ်ခုခု မကိုက်ရင် ရပ်ပါတယ်။ ရပ်သွားရင် `--force` နဲ့ အတင်း မကျော်ပါနဲ့။ အခန်း 13 ကို ကြည့်ပါ။
- Release က **private** ပါ။ Firmware kit ထဲမှာ BLUEFOX ရဲ့ China OS image တွေ ပါလို့ အပြင်ကို မမျှဝေရပါ။
  Repository ကိုလည်း public မလုပ်ပါနဲ့။
- NX OS မှာ verified boot ပိတ်ထားပါတယ်။ ဖုန်းဖွင့်တိုင်း "Orange State" သတိပေးစာ ၅ စက္ကန့် ပေါ်ပြီးမှ ဆက်တက်ပါမယ်။
  ပုံမှန်ပါ။
- Google Play နဲ့ Google app တွေ မပါပါ။ Root လည်း မပါပါ (`user` build)။
- မကြိုက်ရင် China OS ကို ပြန်ပြောင်းလို့ ရပါတယ် (အခန်း 12)။

## 1. လိုအပ်တာများ

| | လိုအပ်ချက် |
|---|---|
| ဖုန်း | BLUEFOX NX1 (fastboot `product`: `yk313_k69v1_64`)၊ stock China OS၊ battery 50% အထက် |
| ကွန်ပျူတာ | macOS။ Apple Silicon Mac မှာ စမ်းပြီးပါပြီ။ Intel Mac နဲ့ Linux ကို script တွေက ထောက်ပံ့ပေမယ့် မစမ်းရသေးပါ |
| Disk | လွတ်နေတဲ့ နေရာ 25 GiB |
| Cable | Data ကူးလို့ရတဲ့ USB-C cable (အားသွင်းသက်သက် cable မရ)။ Mac ကို တိုက်ရိုက်ဆက်ပါ၊ USB hub မသုံးပါနဲ့ |
| GitHub | Private repository `ko-htut/NXOS` ကို ဖတ်ခွင့်ရှိတဲ့ account။ ပိုင်ရှင်က collaborator အဖြစ် ဖိတ်ပေးရပါမယ် |
| Internet | ~2.6 GB ဒေါင်းရပါမယ် (release 1.5 GB + Google GSI 1.1 GB) |
| အချိန် | တစ်နာရီခန့် (download အမြန်နှုန်းပေါ် မူတည်ပါတယ်) |

## 2. Mac ပြင်ဆင်ခြင်း

1. **Terminal** ကို ဖွင့်ပါ။ `git` နဲ့ `python3` မရှိသေးရင် Apple ရဲ့ Command Line Tools ကို ထည့်ပါ:

   ```bash
   xcode-select --install
   ```

2. **Homebrew** မရှိရင် <https://brew.sh> က command နဲ့ ထည့်ပါ။ ပြီးရင် လိုတဲ့ tool တွေ:

   ```bash
   brew install e2fsprogs gh
   ```

   ```bash
   brew install --cask android-platform-tools
   ```

   | Tool | ဘာအတွက်လဲ |
   |---|---|
   | `e2fsprogs` | System image ကို ပြင်တဲ့ `debugfs`, `e2fsck`, `resize2fs` |
   | `gh` | Private release ကို ဒေါင်းဖို့ GitHub CLI |
   | `android-platform-tools` | `adb` နဲ့ `fastboot` |

   Android Studio ရှိပြီးသားဆိုရင် သူ့ SDK ထဲက `adb`/`fastboot` ကိုလည်း `nxkit` က အလိုလို ရှာတွေ့ပါတယ်။

3. GitHub ကို login ဝင်ပါ (browser ပွင့်လာရင် ညွှန်ကြားချက်အတိုင်း လုပ်ပါ):

   ```bash
   gh auth login
   ```

4. Repository ကို clone လုပ်ပါ:

   ```bash
   gh repo clone ko-htut/NXOS
   ```

   ```bash
   cd NXOS
   ```

   ```bash
   git switch nx1/initial-import
   ```

   `nxkit` က `main` branch ထဲ မရောက်သေးခင်မှာပဲ `git switch` အဆင့် လိုပါတယ်။ `main` မှာ `tools/nxkit/` folder
   ရှိပြီးသားဆိုရင် ဒီအဆင့်ကို ကျော်ပါ။

5. စစ်ပါ:

   ```bash
   python3 tools/nxkit/nxkit.py doctor
   ```

   ပထမဆုံးအကြိမ်မှာ tool တွေက `[ok]`၊ ဖိုင်တွေက `[--]` (မဒေါင်းရသေးလို့) ဖြစ်ရပါမယ်:

   ```text
     [ok] Python 3.9.6 (3.9 or newer)
     [ok] e2fsprogs: /opt/homebrew/opt/e2fsprogs/sbin
     [ok] fastboot: /opt/homebrew/bin/fastboot
     [ok] adb: /opt/homebrew/bin/adb
     [ok] GitHub CLI signed in (to download the private release)
     [ok] free disk space here: 120.0 GiB (25 GiB or more)

     [--] NX build inputs: 0/381
     [--] CN20260602 firmware kit in work/nx-camera/cn20260602-update/final-images
     [--] AOSP GSI system.img in work/dsu-android17/system.img
     [--] NX super built and identical to the release

   Next: Run: nxkit.py fetch
   ```

   Tool တစ်ခုခု `[--]` ဖြစ်နေရင် `Next:` မှာ ပြတဲ့အတိုင်း ပြင်ပြီး `doctor` ကို ထပ် run ပါ။

## 3. ဖိုင်များ ဒေါင်းခြင်း (`fetch`)

```bash
python3 tools/nxkit/nxkit.py fetch
```

ဒေါင်းမယ့် ဖိုင်တွေ:

| ဖိုင် | အရွယ် | ဘယ်ကလဲ | ဘယ်ကို ရောက်လဲ |
|---|---|---|---|
| `nx-inputs-nxos-1.2g.zip`: NX app နဲ့ overlay APK တွေ၊ boot animation၊ sound pack (ဖိုင် 381 ခု) | 78 MiB | private release | သူ့နေရာအသီးသီး (`outputs/…`, `work/*/out/…`) |
| `nx1-cn20260602-kit.tar.xz.part00`: CN20260602 super နဲ့ slot-a image ၇ ခု | 1.4 GB | private release | `work/nx-camera/cn20260602-update/final-images/` |
| AOSP GSI `aosp_arm64-exp-CP3A.260905.010-…zip` | 1.1 GB | Google (`dl.google.com`) | `work/dsu-android17/system.img` |

- ဒေါင်းထားတာတွေကို `~/.cache/nxkit/nxos-1.2g/` မှာ သိမ်းပါတယ်။ `fetch` ကို ထပ် run ရင် ပြန်မဒေါင်းပါ။
- ဖိုင်တိုင်းကို `tools/nxkit/release.json` ထဲက SHA-256 နဲ့ တိုက်စစ်ပါတယ်။ တစ်ခုမှ မကိုက်ရင် ရပ်ပါတယ်။
- Kit ထဲက `super.img` က 9 GiB ပါ။ အများစုက အလွတ်မို့ disk ပေါ်မှာ ~2.4 GB ပဲ နေရာယူပါတယ်။
- `gh` နဲ့ ဒေါင်းမရရင် browser နဲ့ release page
  (<https://github.com/ko-htut/NXOS/releases/tag/nxos-1.2g>) ကနေ ဖိုင် ၂ ခုကို folder တစ်ခုထဲ ဒေါင်းပြီး:

  ```bash
  python3 tools/nxkit/nxkit.py fetch --from-dir ~/Downloads
  ```

## 4. Build လုပ်ခြင်း (`build`)

```bash
python3 tools/nxkit/nxkit.py build
```

- AOSP GSI ထဲကို NX app တွေ ထည့်ပြီး `system-nx.img` ကို လုပ်ပါတယ်။ ပြီးရင် CN20260602 super ထဲ ထည့်ပြီး
  `work/nx-system/out-nxkit/super-nx-prefix.sparse.img` (4.3 GiB) ကို ထုတ်ပါတယ်။ Build Mac (M5 Max) မှာ စက္ကန့်
  ၂၀ ခန့်ပဲ ကြာပါတယ်။
- ပြီးရင် `validate_super.py` က သီးခြား ထပ်စစ်ပါတယ်: China partition တွေ byte တစ်ခုမှ မပြောင်းဘူး၊
  `system_a` က NX image ဖြစ်တယ်။
- နောက်ဆုံးမှာ release build နဲ့ နှိုင်းယှဉ်ပါတယ်။ ဒီလို ပေါ်ရင် အကောင်းဆုံးပါ:

  ```text
  expanded super SHA-256: 78bb09495ab6c03c82547c49c43559076f39b5932165609537f8570dbcc3d150
  IDENTICAL to the release build: this is exactly the image the release was made from.
  ```

- Build အတွက် ဖုန်း မလိုပါ။ ဖုန်းကို မပြင်ခင် ကြိုလုပ်ထားလို့ ရပါတယ်။
- Hash မတူရင် အခန်း 13 "build hash differs" ကို ကြည့်ပါ။

## 5. ဖုန်းကို China OS CN20260602 အထိ update လုပ်ခြင်း

NX OS က CN20260602 China OS ရဲ့ kernel၊ vendor နဲ့ bootloader ပေါ်မှာ run ပါတယ်။ ဖုန်းက ဒီ version အတိအကျ
ဖြစ်ရပါမယ်။

1. ဖုန်းရဲ့ Settings → About phone မှာ version (build number) ကို ကြည့်ပါ။ `T69_S39_BLUEFOX_NX1_20260602`
   ဖြစ်ရပါမယ်။ (adb နဲ့ စစ်နည်းက အခန်း 6 မှာ)
2. အဟောင်းဖြစ်နေရင် China OS ရဲ့ system update (OTA) နဲ့ 20260602 ရောက်တဲ့အထိ update လုပ်ပါ။
3. 20260602 ထက် အသစ် ဖြစ်နေရင် (နောက်ထပ် OTA ထွက်လာခဲ့ရင်) ရပ်ပါ။ ဒီ kit က 20260602 အတွက်ပဲ ဖြစ်ပြီး
   `flash` ကလည်း bootloader version မကိုက်ရင် ရပ်ပါတယ်။

## 6. Developer options ဖွင့်ပြီး ဖုန်းကို စစ်ခြင်း

1. Settings → About phone → **Build number** ကို ၇ ချက် ဆက်တိုက် နှိပ်ပါ။ "You are now a developer" ပေါ်ပါမယ်။
2. **Developer options** ထဲမှာ (များသောအားဖြင့် Settings → System အောက်) **OEM unlocking** နဲ့ **USB debugging**
   ကို ဖွင့်ပါ။ China OS ရဲ့ menu နာမည်တွေ အနည်းငယ် ကွာနိုင်ပါတယ်။
3. Mac မှာ Chrome၊ Brave၊ ChatGPT app၊ 3uTools စတာတွေကို ပိတ်ပါ။ သူတို့က USB device ကို ဆွဲထားတတ်ပါတယ်။
4. USB cable နဲ့ Mac ကို ဆက်ပြီး ဖုန်းပေါ်က "Allow USB debugging?" မှာ **Allow** ကို နှိပ်ပါ။
5. Terminal မှာ စစ်ပါ:

   ```bash
   adb devices
   ```

   ```bash
   adb shell getprop ro.build.display.id
   ```

   ```bash
   adb shell getprop ro.boot.slot_suffix
   ```

   | Command | မှန်ရင် ပေါ်ရမယ့်အဖြေ |
   |---|---|
   | `adb devices` | serial နံပါတ် + `device` |
   | `ro.build.display.id` | `T69_S39_BLUEFOX_NX1_20260602` |
   | `ro.boot.slot_suffix` | `_a` |

6. `ro.boot.slot_suffix` က `_b` ဖြစ်နေရင် **ဒီမှာ ရပ်ပါ** (အခန်း 13 "slot b")။ NX OS ကို slot a မှာပဲ စမ်းထားပါတယ်။

## 7. Bootloader unlock

> ⚠️ Unlock လုပ်တာနဲ့ ဖုန်းထဲက data အကုန် ပျက်ပါမယ်။ Backup လုပ်ပြီးမှ ဆက်ပါ။

1. Fastboot (bootloader) mode ကို ဝင်ပါ:

   ```bash
   adb reboot bootloader
   ```

   ```bash
   fastboot devices
   ```

   `fastboot devices` မှာ serial နံပါတ် + `fastboot` ပေါ်ရပါမယ်။

2. Unlock လုပ်ပါ:

   ```bash
   fastboot flashing unlock
   ```

   ဖုန်း screen ပေါ်မှာ အတည်ပြုခိုင်းရင် screen ပေါ်က ညွှန်ကြားချက်အတိုင်း volume ခလုတ်တွေနဲ့ Yes ကို ရွေးပါ။

3. စစ်ပါ:

   ```bash
   fastboot getvar unlocked
   ```

   `unlocked: yes` ပေါ်ရပါမယ်။

4. Unlock ပြီး ဖုန်းက China OS ထဲ ပြန်တက်သွားရင် (data ပျက်သွားလို့ setup screen ပေါ်လာပါမယ်) setup ကို ကျော်ပြီး
   အခန်း 6 ရဲ့ အဆင့် 1–4 ကို ထပ်လုပ်ပါ။ ပြီးရင် `adb reboot bootloader` နဲ့ fastboot mode ကို ပြန်ဝင်ပါ။

> ပိုင်ရှင်ရဲ့ ဖုန်းကို ဘယ်လို unlock လုပ်ခဲ့သလဲဆိုတာ ဒီ repo မှာ မှတ်တမ်း မရှိပါ။ အပေါ်က အဆင့်တွေက Android ရဲ့
> ပုံမှန်နည်းပါ။ `fastboot flashing unlock` က `unknown command` ဆိုရင် `fastboot oem unlock` ကို စမ်းပါ။

## 8. Flash လုပ်ခြင်း (`flash --new-phone`)

မစခင် စစ်ရန်:

- Battery 50% အထက်
- USB cable က Mac ကို တိုက်ရိုက်ဆက်ထားတယ်၊ flash နေတုန်း မထိပါနဲ့
- Chrome၊ Brave၊ ChatGPT app၊ 3uTools ပိတ်ထားတယ်
- ဖုန်းက fastboot mode ထဲမှာ ရှိတယ် (`fastboot devices` မှာ ပေါ်တယ်)
- အခန်း 4 ရဲ့ `build` ပြီးပြီ

1. ဘာ command တွေ ပို့မလဲဆိုတာ အရင်ကြည့်ချင်ရင် (ဖုန်းကို မထိပါ):

   ```bash
   python3 tools/nxkit/nxkit.py flash --new-phone --dry-run
   ```

2. တကယ် flash လုပ်ပါ:

   ```bash
   python3 tools/nxkit/nxkit.py flash --new-phone
   ```

3. `flash` က ဖုန်းကို အရင်စစ်ပြီး ပြပါတယ်:

   ```text
   Phone in fastboot mode:
     product: yk313_k69v1_64
     unlocked: yes
     current-slot: a
     version-bootloader: yk313_k69v1_64-7a8d5229012-20260602155916-20260602161027
     version-baseband: MOLY.LR12A.R3.MP.V355
   ```

   တစ်ခုခု မကိုက်ရင် `STOP:` နဲ့ ရပ်ပြီး ဘာမှ မရေးပါ (အခန်း 13)။

4. `Type ERASE to continue` ပေါ်ရင် `ERASE` (စာလုံးကြီး) ကို ရိုက်ပြီး Enter နှိပ်ပါ။
5. ဒီအစဉ်အတိုင်း ရေးပါတယ်:
   1. CN20260602 slot-a image ၆ ခု: `boot_a`, `vendor_boot_a`, `init_boot_a`, `dtbo_a`, `vbmeta_system_a`,
      `vbmeta_vendor_a`
   2. `vbmeta_a` ကို verified boot ပိတ်ပြီး (`--disable-verity --disable-verification`)
   3. NX super ကို 96 MiB အပိုင်း ၄၆ ပိုင်းခွဲပြီး တစ်ပိုင်းချင်း (`work/nx-system/flash_resumable.py`)
   4. `fastboot -w`: userdata နဲ့ metadata ကို format လုပ်
   5. `fastboot reboot`

   အားလုံး ၁၀ မိနစ်အတွင်း ပြီးပါတယ်။

**USB ပြတ်သွားရင်:**

- `bootloader not answering. Replug the USB cable…` ပေါ်ရင် cable ကို ဖြုတ်ပြီး ပြန်ထိုးပါ။ ဖုန်းက fastboot mode
  ထဲမှာ ဆက်ရှိပြီး ပြတ်သွားတဲ့ အပိုင်းကနေ အလိုလို ဆက်ရေးပါတယ်။
- Command ရပ်သွားရင် **ဖုန်းကို reboot မလုပ်ပါနဲ့**။ အပေါ်က command ကိုပဲ ထပ် run ပါ။ ပြီးသွားတဲ့ အပိုင်းတွေကို
  ကျော်ပြီး ဆက်ရေးပါတယ်။ (ပြီးသွားတဲ့ flash တစ်ခုကိုတော့ ဘယ်တော့မှ ဆက်မရေးပါ။ ဖုန်းနောက်တစ်လုံး ဆက်ထားရင်လည်း
  အစကနေ ပြန်ရေးပါတယ်။)

## 9. ပထမဆုံး boot နဲ့ NX Setup

1. "Orange State" သတိပေးစာ ၅ စက္ကန့် ပေါ်ပါမယ် (bootloader unlock ထားလို့)။ ဘာမှ နှိပ်စရာ မလိုပါ။
2. NX boot animation ပေါ်ပါမယ်။ ပထမဆုံး boot မှာ app တွေကို compile လုပ်ရလို့ ၁–၃ မိနစ် ကြာနိုင်ပါတယ်။
3. **NX Setup** ပေါ်လာပါမယ်: welcome နဲ့ ဘာသာစကား (English / မြန်မာ)၊ Wi-Fi၊ navigation ပုံစံ (gesture သို့
   ခလုတ် ၃ ခု)၊ အရောင် (NX green သို့ wallpaper ကနေ)၊ ပြီးဆုံး။
4. ပြီးရင် **NX Home** ပေါ်ပါမယ်။

## 10. စစ်ဆေးခြင်း

ဖုန်းပေါ်မှာ:

- Settings → About phone မှာ `NX OS 1.2 (CP3A.260905.010)` ပေါ်ရပါမယ်
- ဖုန်းခေါ်ကြည့်၊ SMS ပို့ကြည့်၊ mobile data၊ Wi-Fi၊ camera ကို စမ်းပါ

adb နဲ့ စစ်ချင်ရင် NX OS ထဲမှာ USB debugging ကို ပြန်ဖွင့်ရပါမယ် (Settings → About phone → Build number ၇ ချက်၊
ပြီးရင် Developer options → USB debugging):

```bash
adb shell getprop ro.build.display.id
```

```bash
adb shell getprop ro.boot.slot_suffix
```

```bash
adb shell pm list packages | grep -c -i google
```

```bash
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

| Command | မှန်ရင် ပေါ်ရမယ့်အဖြေ |
|---|---|
| `ro.build.display.id` | `NX OS 1.2 (CP3A.260905.010)` |
| `ro.boot.slot_suffix` | `_a` |
| `pm list packages` ထဲက `google` | `0` (Google package တစ်ခုမှ မရှိ) |
| HOME app | `dev.nx1.home/…` (NX Home) |

USB adb က boot ပြီး ၃၀ စက္ကန့်လောက်မှာ ပြတ်တတ်ပါတယ်။ ပြတ်ရင် Wi-Fi adb (Developer options → Wireless debugging)
ကို သုံးပါ။

## 11. နောက်ပိုင်း NX OS update (data မပျက်)

Release အသစ် ထွက်ရင် (repo ထဲက `tools/nxkit/release.json` ပြောင်းသွားပါမယ်):

```bash
git pull
```

```bash
python3 tools/nxkit/nxkit.py fetch
```

```bash
python3 tools/nxkit/nxkit.py build
```

```bash
adb reboot bootloader
```

```bash
python3 tools/nxkit/nxkit.py flash --update
```

- `--update` က ပြောင်းတဲ့ နေရာ (LP metadata နဲ့ 2320 MiB နောက်က NX system) ကိုပဲ ရေးပါတယ်။ Wipe မလုပ်လို့ app နဲ့
  data တွေ ကျန်ပါတယ်။ `Type FLASH to continue` ပေါ်ရင် `FLASH` ရိုက်ပါ။
- ဖုန်းက NX OS ကို ဒီ guide နဲ့ ထည့်ထားပြီးသား ဖြစ်မှ `--update` ကို သုံးပါ။ China OS ဖုန်းမှာ `--new-phone` ပဲ
  သုံးရပါမယ်။

## 12. China OS ကို ပြန်သွားခြင်း

```bash
adb reboot bootloader
```

```bash
python3 tools/nxkit/nxkit.py flash --restore-china
```

- Kit ထဲက CN20260602 slot-a image တွေ၊ verified boot ဖွင့်ထားတဲ့ `vbmeta_a`၊ China super (ရှေ့ဆုံး 2320 MiB)
  ကို ရေးပြီး wipe လုပ်ပါတယ်။ `ERASE` ရိုက်ရပါမယ်။ ဖုန်းထဲက data အကုန် ပျက်ပါမယ်။
- ဒီ China super က 2026-11 မှာ ပိုင်ရှင်ဖုန်းကို China OS 20260602 ပြန်တက်စေခဲ့တဲ့ image နဲ့ byte တစ်ခုမှ မကွာပါ။
  `nxkit` က kit ထဲက super ကနေ ပြန်လုပ်ပြီး SHA-256 (`430ec833…`) တိုက်စစ်ပြီးမှ ရေးပါတယ်။
- Bootloader က unlock ဖြစ်နေဆဲမို့ "Orange State" စာ ဆက်ပေါ်ပါမယ်။ Bootloader ကို ပြန် lock
  (`fastboot flashing lock`) လုပ်တာကို မစမ်းရသေးပါ။ မလုပ်ပါနဲ့။

## 13. ပြဿနာ ဖြေရှင်းနည်း

### fastboot sees 0 devices (သို့) 2 devices

- ဖုန်းက fastboot mode ထဲ မရောက်သေးရင် `adb reboot bootloader`။
- Data cable ဟုတ်မဟုတ် စစ်ပါ (အားသွင်းသက်သက် cable မှာ `adb devices` ဘာမှ မပေါ်ပါ)။ Mac port ကို တိုက်ရိုက်ဆက်ပါ။
- Chrome၊ Brave၊ ChatGPT app၊ 3uTools ပိတ်ပါ။
- Android device တစ်လုံးပဲ ဆက်ထားပါ။
- Android မတက်တော့လို့ adb မရရင်: NX1 မှာ ခလုတ်နဲ့ fastboot ဝင်နည်းကို ဒီ repo မှာ မစမ်းရသေးပါ။ MediaTek ဖုန်း
  အများစုမှာ ဖုန်းပိတ်ထားချိန် **Power + Volume Up** ကို ဖိထားရင် boot menu ပေါ်ပြီး Fastboot ကို ရွေးလို့ ရပါတယ်။
  NX1 မှာ စမ်းလို့ရခဲ့ရင် ဒီ guide ကို ပြင်ပေးပါ။

### STOP: product is …, not yk313_k69v1_64

ဒီဖုန်းက BLUEFOX NX1 မဟုတ်ပါ (သို့) hardware variant ကွဲပါတယ်။ ရပ်ပါ။ ဆက်မလုပ်ပါနဲ့။

### STOP: the bootloader is locked

အခန်း 7 (bootloader unlock) ကို အရင်လုပ်ပါ။

### STOP: bootloader … is not the CN20260602 one

ဖုန်းရဲ့ China OS က 20260602 မဟုတ်ပါ။ အခန်း 5 အတိုင်း update လုပ်ပါ။

### slot b

China OS က OTA update တစ်ခါ တင်တိုင်း slot a နဲ့ b ကို အလှည့်ကျ ပြောင်းသုံးပါတယ်။ OTA က bootloader (`lk`), `tee`,
modem စတဲ့ firmware အသစ်ကို သူ install လုပ်တဲ့ slot ထဲကိုပဲ ရေးပါတယ်။ NX super ထဲမှာ slot-a partition တွေပဲ
ပါပါတယ်။ ဒါကြောင့် slot b နဲ့ run နေတဲ့ ဖုန်းမှာ NX OS ကို ထည့်ရင် slot a ဘက်က firmware အဟောင်းနဲ့ ရောသွားပါမယ်။
အဲဒီ ပေါင်းစပ်မှုကို မစမ်းရသေးလို့ `flash` က ရပ်ပါတယ်။ ကျော်လို့ မရပါ (`--force` နဲ့လည်း မရ)။

လုပ်ရမှာ: `fastboot getvar all` ရဲ့ output ကို ပိုင်ရှင်ဆီ ပို့ပါ။ Slot b အတွက် super ကို သီးသန့် build လုပ်ပေးရပါမယ်။

### WARNING: modem … differs from the tested …

Modem (baseband) version က စမ်းထားတဲ့ `MOLY.LR12A.R3.MP.V355` နဲ့ မတူပါ။ China OS build ကွဲနေတာ ဖြစ်နိုင်ပါတယ်။
`--force` နဲ့ ဆက်လုပ်လို့ ရပေမယ့် မစမ်းရသေးတဲ့ အခြေအနေပါ။ အရင်ဆုံး အခန်း 5 ကို ပြန်စစ်ပါ။

### STOP: partition … is … bytes, expected …

Partition အရွယ်အစား မတူပါ။ ဒီ kit နဲ့ မကိုက်တဲ့ ဖုန်းပါ။ ရပ်ပါ။

### gh could not download …

```bash
gh auth status
```

Login ဝင်ထားတဲ့ account မှာ `ko-htut/NXOS` ကို ဖတ်ခွင့် ရှိရပါမယ်။ မရရင် browser နဲ့ ဒေါင်းပြီး
`fetch --from-dir <folder>` ကို သုံးပါ (အခန်း 3)။

### … does not match the release / SHA-256 does not match

ဒေါင်းတဲ့ဖိုင် ပျက်နေပါတယ်။ `~/.cache/nxkit/nxos-1.2g/` ထဲက အဲဒီဖိုင်ကို ဖျက်ပြီး `fetch` ကို ထပ် run ပါ။

### build hash differs

`build` က `It differs from the release build` လို့ ပြရင်:

- အကြောင်းရင်း အများဆုံးက e2fsprogs version ကွဲတာပါ။ Release ကို `debugfs 1.47.4` နဲ့ build လုပ်ထားပါတယ်။
  `build` က ဒီ Mac ရဲ့ version ကိုလည်း ပြပါတယ်။
- `validate_super.py` pass ဖြစ်ရင် image က ပုံစံမှန်ပြီး သုံးလို့ရပါတယ်။ Release နဲ့ byte တစ်ခုချင်း မတူတာပဲ ကွာပါတယ်။
  ဒီလိုအခြေအနေမှာ `flash` က `--force` မပါရင် မရေးပါ:

  ```bash
  python3 tools/nxkit/nxkit.py flash --new-phone --force
  ```

- App တစ်ခုခုကို ကိုယ်တိုင် ပြင် build ထားရင်လည်း hash ကွာပါမယ် (အခန်း 15)။

### piece N failed 5 times

Progress ကို သိမ်းထားပါတယ်။ Cable (သို့) USB port ပြောင်းပြီး အရင် command ကိုပဲ ထပ် run ပါ။ ပြတ်တဲ့နေရာကနေ ဆက်ပါမယ်။

### fastboot … failed. Do not reboot

Slot-a image (သို့) `vbmeta_a` ရေးတာ မအောင်မြင်ပါ။ ဖုန်းကို fastboot mode ထဲမှာပဲ ထားပြီး cable ပြန်ထိုး၊ `flash`
command ကို ထပ် run ပါ။

### Boot animation မှာ ၁၀ မိနစ်ထက် ကြာနေရင် (သို့) ခဏခဏ restart ဖြစ်ရင်

1. Power ခလုတ်ကို ၁၀ စက္ကန့်လောက် ဖိထားပြီး ပိတ်ပါ။
2. Fastboot mode ကို ဝင်ပါ (အပေါ်က "fastboot sees 0 devices" ကို ကြည့်ပါ)။
3. `flash --new-phone` ကို ထပ်လုပ်ပါ (သို့) China OS ကို ပြန်သွားပါ (`flash --restore-china`)။

Logo တောင် မပေါ်တော့ရင် (bootloader `lk` မတက်ရင်) preloader/BROM mode နဲ့ `mtkclient` ကို သုံးရပါမယ်။
[`work/nx-lk/README.md`](../work/nx-lk/README.md) ကို ကြည့်ပါ။ ဒီဖုန်းရဲ့ preloader က signature မစစ်လို့ BROM ကနေ
အမြဲ ပြန်ကယ်လို့ ရပါတယ်။

## 14. Git နဲ့ release ထဲမှာ ဘာတွေပါလဲ

| ဘာလဲ | ဘယ်မှာလဲ |
|---|---|
| Script၊ app source၊ doc တွေ၊ `tools/nxkit/` | Git (ဒီ repository) |
| `tools/nxkit/release.json`: release ဖိုင်တိုင်းနဲ့ build ရလဒ်ရဲ့ SHA-256 | Git |
| NX app နဲ့ overlay APK တွေ၊ boot animation၊ sound pack: ဖိုင် 381 ခု (`nx-inputs-nxos-1.2g.zip`) | Private release |
| CN20260602 firmware kit (`nx1-cn20260602-kit.tar.xz.part00`) | Private release |
| AOSP 17 GSI | Google: `nxkit fetch` က ဒေါင်းပြီး SHA-256 စစ်ပါတယ် |
| AOSP public platform key | android.googlesource.com: `nxkit keys` (app ကို ကိုယ်တိုင် build မှ လို) |
| NX Home release key | ပိုင်ရှင်ဆီမှာပဲ။ Git ထဲ၊ release ထဲ မထည့်ပါ |

`fetch` ပြီးရင် ဖိုင်တွေ ရောက်မယ့်နေရာ:

| နေရာ | ပါတာ |
|---|---|
| `outputs/`, `work/*/out/` | Build inputs (APK တွေ၊ sound pack) |
| `work/nx-camera/cn20260602-update/final-images/` | Firmware kit |
| `work/dsu-android17/system.img` | AOSP GSI |
| `work/nx-system/out-nxkit/` | `build` ရလဒ် (git က လျစ်လျူရှုပါတယ်) |
| `~/.cache/nxkit/nxos-1.2g/` | ဒေါင်းထားတဲ့ ဖိုင်တွေ (cache) |

## 15. App တွေကို source ကနေ ကိုယ်တိုင် build (မလုပ်လည်းရ)

NX OS ထည့်ဖို့ ဒီအခန်း မလိုပါ။ Release bundle ထဲက APK တွေကို သုံးပါတယ်။ App ကို ပြင်ချင်တဲ့ developer တွေအတွက်ပါ။
App ကို ပြင် build ရင် super ရဲ့ hash က release နဲ့ ကွာသွားလို့ `flash` မှာ `--force` လိုပါမယ်။ Build machine
ပြင်ဆင်နည်းက [README](../README.md) ရဲ့ "Setting up a build machine" မှာ ရှိပါတယ်။

| Input | Source | Build |
|---|---|---|
| `outputs/NX-*.apk` (Phone, Messages, Contacts, Clock, Calculator, Calendar, Files, Gallery, Browser, Themes, Quickstep, Setup, Installer) | `nx_<name>/` | `./gradlew --offline :app:assembleRelease` ပြီးရင် `./sign.sh` (AOSP platform key: `nxkit.py keys`) |
| NX Home | `nx_home/` (Flutter) | `fvm flutter build apk --release --target-platform android-arm64` ပြီးရင် `tool/sign_release.sh` (ပိုင်ရှင်ရဲ့ key လို) |
| Boot animation | `system_ui/nx_startup/generate.py` | → `outputs/nx-cute-startup/bootanimation.zip` |
| Icon overlay 250 ခု | `work/nx-home-icons/build_icon_overlays.py` | |
| Font overlay 8 ခု | `work/nx-fonts/build_font_overlays.py` | |
| Dialer, Messaging, Contacts overlay | `work/nx-phone/build.sh` | |
| Deskclock, DocumentsUI, Calendar overlay | `work/nx-apps/build.sh` | |
| Identity, Shade, Settings, Recents overlay | `work/nx-{identity,shade,settings,recents}/overlay/build.sh` | |
| Status bar overlay | `work/nx-systemui/overlays/nx-statusbar/build.py` | |
| DocumentsUI-nx | `work/nx-files/patch_documentsui.py` | |
| Sound pack (ringtone၊ notification၊ alarm၊ UI sound၊ vibration) | `work/nx-sounds/make_sounds.py`, `make_pack_sounds.py`, `make_pack_haptics.py` | → `work/nx-sounds/out/` |
| SystemUI 0.3.2, Camera v17, NX1 Cutout 0.2.0 | Prebuilt only | Source/script git ထဲ မရှိပါ။ Release bundle ထဲကပဲ ရပါတယ် |

Build ပြီး ထွက်လာတဲ့ ဖိုင်နာမည်ကို `work/nx-system/build_nx_system.py` ရဲ့ `INPUTS` table နဲ့ ကိုက်အောင် ထားပါ။

## 16. Maintainer: release အသစ် ထုတ်နည်း

Release ထုတ်တာကို build Mac (ပိုင်ရှင်ရဲ့ Mac) ပေါ်မှာပဲ လုပ်ပါတယ်။

1. App တွေ build ပြီး `build_nx_system.py` ရဲ့ `INPUTS` ကို update လုပ်ပါ။
2. Pack လုပ်ပါ (build + inputs bundle + firmware kit + `release.json` + release notes):

   ```bash
   python3 tools/nxkit/nxkit.py pack --tag nxos-1.2h --title "NX OS 1.2 super h (…)"
   ```

3. `tools/nxkit/release.json` ကို commit လုပ်ပြီး push လုပ်ပါ။
4. `pack` ပြီးဆုံးချိန်မှာ ပြတဲ့ `gh release create … --prerelease --target <commit> …` command နဲ့ upload လုပ်ပါ။
   (`<commit>` နေရာမှာ အဆင့် 3 ရဲ့ commit ကို ထည့်ပါ။)

မှတ်ချက်:

- `pack` က လက်ရှိ အချိန်ကို epoch အဖြစ် သုံးပါတယ်။ ဖုန်းရဲ့ PackageManager cache က APK path နဲ့ mtime ကို ယုံလို့
  release တိုင်း epoch အသစ် လိုပါတယ်။ အဲဒီ epoch ကို `release.json` ထဲ မှတ်ထားလို့ ဘယ်သူ build လုပ်လုပ် byte
  တစ်ခုချင်း တူတဲ့ image ထွက်ပါတယ်။
- **GApps ပါတဲ့ build (`out-gapps`) ကို ဘယ်တော့မှ release မလုပ်ပါနဲ့။** GApps ကို ဖြန့်ဝေခွင့် မရှိပါ။
- Firmware kit က release တိုင်း အတူတူပဲ ဖြစ်ပေမယ့် tag တိုင်းမှာ upload ပြန်လုပ်ရပါတယ်။
- Release တစ်ခုကို tag နဲ့ epoch မပြောင်းဘဲ ပြန် pack ရင် (`--epoch` ကို `release.json` ထဲကအတိုင်း ပေးပါ) kit ကို
  ပြန်မထုတ်ပါ။ ပြောင်းသွားတဲ့ ဖိုင်တွေကိုပဲ `gh release upload <tag> <ဖိုင်များ> --clobber` နဲ့ အစားထိုးပြီး
  `gh release edit <tag> --notes-file …/RELEASE-NOTES.md` နဲ့ notes ကို update လုပ်ပါ။

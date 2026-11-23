BLUEFOX NX1 / AOSP FIRMWARE COLLECTION
2026-11-23 | Asia/Bangkok

လက်ရှိ project မှာ သုံးခဲ့တဲ့ firmware နှင့် အရင် recovery workspace တွေမှာ
သိမ်းထားတဲ့ package တွေကို ဒီ folder မှာ စုထားသည်။ Package ဖိုင်တိုင်းက
တခြား workspace မရှိရင်တောင် ဖွင့်နိုင်တဲ့ local file copy ဖြစ်သည်။
manifest.json မှာ build အမျိုးအစား၊ မူရင်း path၊ size နှင့် SHA-256 ပါသည်။

China/CN20250728/
  source/           bluefox_nx1_cn.7z နှင့် publisher checksum/provenance
  tested-restore/   China Android 15 20250728 boot တက်ခဲ့သည့် derived
                    profile၊ OS images ၈ ခု၊ မူရင်းပြန်စစ်ချက်
  Source archive သည် community publisher ၏ checksum နှင့် ကိုက်ညီသည်။
  NX1 ပေါ်မှာ reboot စမ်းခဲ့သည့် profile ကို source ကနေ derive လုပ်ထားသည်။

China/CN20260602/
  official-OTA/     20250728 မှ 20260602 အထိ official incremental ZIP ၆ ခု
                    နှင့် source/target build metadata
  tested-OS-images/ အောင်ခဲ့သည့် prefix-only sparse super နှင့် boot/AVB
                    images ၇ ခု၊ update/camera receipts
  reference-only/   canonical OTA-derived reference ZIP နှင့် alternate
                    sparse super။ Reference ZIP ထဲက full-size raw super
                    ဖြင့် အရင်ကြိုးစားစဉ် နောက်ဆုံး write chunk မအောင်ခဲ့သည်။
  Increment တစ်ဆင့်ချင်း၏ လိုအပ်သော source build ကို official-OTA/ တွင်
  ဖော်ပြထားသည်။ Rebuild intermediates များ project ၏
  work/nx-camera/cn20260602-rebuild/ တွင် ရှိသည်။

GSI/
  Android-15/       Google AOSP ARM64 BP1A.250405.005.C1
  Android-17/       Google AOSP ARM64 CP3A.260905.010
  ZIP နှစ်ခုလုံး၏ published hash ကို စစ်ထားပြီး DSU trial receipts
  ပါဝင်သည်။ system.img, vbmeta.img, build.prop ကို ZIP ထဲတွင် တွေ့နိုင်သည်။

regional-reference/EEA-20260506/
  T69_S39_BLUEFOX_NX1_C1EEA_20260506.zip အပြည့်အစုံနှင့် archive checksums။
  ZIP hash မှန်သော်လည်း ဒီ NX1 တွင် အရင် boot မအောင်ခဲ့ကြောင်း မှတ်တမ်းရှိသည်။

incomplete-research/
  USA-20251029      Archive fragments၊ provisional boot နှင့် configs
  EEA-20251104      Selected metadata/images၊ compressed boot prefix
  QinVN-Global     Incomplete RAR download
  DerpFest-v16.2   Release metadata
  ဒီ branch တွေရဲ့ full firmware archive ကို retained local files ထဲမှာ
  မတွေ့ပါ။ Samples နှင့် partial downloads ကို research အနေနှင့် ထားသည်။

သိမ်းထားသော ဖိုင်များကို ထပ်စစ်ရန် ဤ folder တွင် run ပါ။
  shasum -a 256 -c SHA256SUMS.txt

manifest.json ထဲမှ "recorded SHA-256" သည် အရင်ရေးထားသည့် checksum နှင့်
ကိုက်ညီကြောင်း ဖော်ပြသည်။ "matched local source" သည် ကူးထားသော bytes
မူရင်း local file နှင့် တူကြောင်း ဖော်ပြသည်။

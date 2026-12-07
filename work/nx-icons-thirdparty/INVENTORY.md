# Third-party app inventory (NX icon packs)

41 apps (49 packages) that a Myanmar NX1 owner is likely to install, outside the Google apps (those are handled by
the Google app icon work). Data: `apps.py`; art: `thirdparty.py`. Regenerate this table with
`python3 -I work/nx-icons-thirdparty/apps.py`.

**Sources:**
- The Myanmar packages (KBZ, AYA, CB, uab, Yoma, MytelPay, MPT4U, ATOM, Mytel, U9, Mahar, Psiphon and the
  keyboards) come from Google Play search pages with `gl=MM`, read on 2026-11-28.
- The global apps use their long-standing package ids.

**On the phone:** On 2026-11-28 the NX1 had only one third-party launcher app installed: TrueMoney. Its launcher
activity was read with `cmd package query-activities --brief -a android.intent.action.MAIN -c
android.intent.category.LAUNCHER`. The other apps were not installed, so their launcher activities could not be read.
NX Home keys icons on the package name only, so it does not need the launcher activity.

**Bug found:** today `nxIconForApp` matches substrings, and `com.ofss.fcdb.mobile.android.phone.kbz.launcher`
contains `phone`. So NX Home would draw KBZ Mobile Banking as the Phone app. It could then also be picked wherever
NX Home looks for the phone by kind. The patch checks the third-party map before the substring rules.

**Not confirmed:**
- Mytel: `com.mytel.myid` (MyID, by Telecom International Myanmar) is included. Play lists no app called
  "My Mytel", so it is not confirmed that MyID is Mytel's self-care app.
- OnePay and M-Pitesan: neither showed up on Play's `gl=MM` search pages.

| Kind | App | Category | Package(s) | On the NX1 (2026-11-28) |
|---|---|---|---|---|
| `facebook` | Facebook | social | `com.facebook.katana` | no |
| `facebook_lite` | Facebook Lite | social | `com.facebook.lite` | no |
| `messenger` | Messenger | messaging | `com.facebook.orca`, `com.facebook.mlite` | no |
| `viber` | Viber | messaging | `com.viber.voip` | no |
| `telegram` | Telegram | messaging | `org.telegram.messenger`, `org.telegram.messenger.web` | no |
| `whatsapp` | WhatsApp | messaging | `com.whatsapp` | no |
| `whatsapp_business` | WhatsApp Business | messaging | `com.whatsapp.w4b` | no |
| `instagram` | Instagram | social | `com.instagram.android`, `com.instagram.lite` | no |
| `tiktok` | TikTok | video | `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill` | no |
| `tiktok_lite` | TikTok Lite | video | `com.zhiliaoapp.musically.go` | no |
| `capcut` | CapCut | video | `com.lemon.lvoverseas` | no |
| `wechat` | WeChat | messaging | `com.tencent.mm` | no |
| `line` | LINE | messaging | `jp.naver.line.android` | no |
| `signal` | Signal | messaging | `org.thoughtcrime.securesms` | no |
| `x` | X | social | `com.twitter.android` | no |
| `zoom` | Zoom | messaging | `us.zoom.videomeetings` | no |
| `kbzpay` | KBZPay | money | `com.kbzbank.kpaycustomer` | no |
| `kbz_mbanking` | KBZ Mobile Banking | money | `com.ofss.fcdb.mobile.android.phone.kbz.launcher` | no |
| `wavepay` | WavePay | money | `mm.com.wavemoney.wavepay` | no |
| `ayapay` | AYA PAY Wallet | money | `com.ayaplus.subscriber` | no |
| `aya_mbanking` | AYA Mobile Banking | money | `com.aya.mobilex` | no |
| `cbpay` | CB Pay | money | `com.cbbank.cbmbanking` | no |
| `uabpay` | uabpay | money | `com.uab.uabbankpay` | no |
| `yoma` | Yoma Bank Next | money | `com.yomabank.mobile` | no |
| `mytelpay` | MytelPay | money | `com.mytelpay.eu`, `mm.com.mytelpay.v1.eu`, `mm.com.mytelpay.v2eu` | no |
| `truemoney` | TrueMoney | money | `th.co.truemoney.wallet` | yes: `th.co.truemoney.wallet/.activity.LoadingScreenActivity` |
| `mpt4u` | MPT4U | telecom | `mm.com.mptvas` | no |
| `atom` | ATOM Store | telecom | `mm.com.atom.store` | no |
| `mytel` | Mytel MyID | telecom | `com.mytel.myid` | no |
| `u9` | U9 | telecom | `com.ooredoo.selfcare` | no |
| `netflix` | Netflix | video | `com.netflix.mediaclient` | no |
| `mahar` | Mahar | video | `com.abccontent.mahartv` | no |
| `spotify` | Spotify | music | `com.spotify.music`, `com.spotify.lite` | no |
| `mxplayer` | MX Player | video | `com.mxtech.videoplayer.ad`, `com.mxtech.videoplayer.pro` | no |
| `shopee` | Shopee | shopping | `com.shopee.*` (prefix) | no |
| `lazada` | Lazada | shopping | `com.lazada.android` | no |
| `temu` | Temu | shopping | `com.einnovation.temu` | no |
| `psiphon` | Psiphon | tools | `com.psiphon3`, `com.psiphon3.subscription` | no |
| `warp` | 1.1.1.1 + WARP | tools | `com.cloudflare.onedotonedotonedotone` | no |
| `keyboard_bagan` | Bagan Keyboard | tools | `com.bit.androsmart.kbinapp` | no |
| `keyboard_frozen` | Frozen Keyboard | tools | `ninja.thiha.frozenkeyboard2` | no |

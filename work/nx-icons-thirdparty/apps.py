"""Third-party apps (not Google apps) that NX icon packs draw with their own icon: package -> kind (thirdparty.py).

Package names were read from Google Play search pages (gl=MM) on 2026-11-28, or are the long-standing ids of global
apps. ON_PHONE lists what the NX1 had installed that day (cmd package query-activities ... LAUNCHER).
"""

# (kind, label, category, packages). The first package is the main one; the others are the same app's other builds.
APPS = [
    # messaging and social
    ("facebook", "Facebook", "social", ["com.facebook.katana"]),
    ("facebook_lite", "Facebook Lite", "social", ["com.facebook.lite"]),
    ("messenger", "Messenger", "messaging", ["com.facebook.orca", "com.facebook.mlite"]),
    ("viber", "Viber", "messaging", ["com.viber.voip"]),
    ("telegram", "Telegram", "messaging", ["org.telegram.messenger", "org.telegram.messenger.web"]),
    ("whatsapp", "WhatsApp", "messaging", ["com.whatsapp"]),
    ("whatsapp_business", "WhatsApp Business", "messaging", ["com.whatsapp.w4b"]),
    ("instagram", "Instagram", "social", ["com.instagram.android", "com.instagram.lite"]),
    ("tiktok", "TikTok", "video", ["com.zhiliaoapp.musically", "com.ss.android.ugc.trill"]),
    ("tiktok_lite", "TikTok Lite", "video", ["com.zhiliaoapp.musically.go"]),
    ("capcut", "CapCut", "video", ["com.lemon.lvoverseas"]),
    ("wechat", "WeChat", "messaging", ["com.tencent.mm"]),
    ("line", "LINE", "messaging", ["jp.naver.line.android"]),
    ("signal", "Signal", "messaging", ["org.thoughtcrime.securesms"]),
    ("x", "X", "social", ["com.twitter.android"]),
    ("zoom", "Zoom", "messaging", ["us.zoom.videomeetings"]),
    # money (Myanmar wallets and banks, plus TrueMoney, which is on the phone)
    ("kbzpay", "KBZPay", "money", ["com.kbzbank.kpaycustomer"]),
    ("kbz_mbanking", "KBZ Mobile Banking", "money", ["com.ofss.fcdb.mobile.android.phone.kbz.launcher"]),
    ("wavepay", "WavePay", "money", ["mm.com.wavemoney.wavepay"]),
    ("ayapay", "AYA PAY Wallet", "money", ["com.ayaplus.subscriber"]),
    ("aya_mbanking", "AYA Mobile Banking", "money", ["com.aya.mobilex"]),
    ("cbpay", "CB Pay", "money", ["com.cbbank.cbmbanking"]),
    ("uabpay", "uabpay", "money", ["com.uab.uabbankpay"]),
    ("yoma", "Yoma Bank Next", "money", ["com.yomabank.mobile"]),
    ("mytelpay", "MytelPay", "money", ["com.mytelpay.eu", "mm.com.mytelpay.v1.eu", "mm.com.mytelpay.v2eu"]),
    ("truemoney", "TrueMoney", "money", ["th.co.truemoney.wallet"]),
    # telecom
    ("mpt4u", "MPT4U", "telecom", ["mm.com.mptvas"]),
    ("atom", "ATOM Store", "telecom", ["mm.com.atom.store"]),
    ("mytel", "Mytel MyID", "telecom", ["com.mytel.myid"]),
    ("u9", "U9", "telecom", ["com.ooredoo.selfcare"]),
    # video and music
    ("netflix", "Netflix", "video", ["com.netflix.mediaclient"]),
    ("mahar", "Mahar", "video", ["com.abccontent.mahartv"]),
    ("spotify", "Spotify", "music", ["com.spotify.music", "com.spotify.lite"]),
    ("mxplayer", "MX Player", "video", ["com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro"]),
    # shopping
    ("shopee", "Shopee", "shopping", []),  # one package per country: matched by the com.shopee. prefix
    ("lazada", "Lazada", "shopping", ["com.lazada.android"]),
    ("temu", "Temu", "shopping", ["com.einnovation.temu"]),
    # tools
    ("psiphon", "Psiphon", "tools", ["com.psiphon3", "com.psiphon3.subscription"]),
    ("warp", "1.1.1.1 + WARP", "tools", ["com.cloudflare.onedotonedotonedotone"]),
    ("keyboard_bagan", "Bagan Keyboard", "tools", ["com.bit.androsmart.kbinapp"]),
    ("keyboard_frozen", "Frozen Keyboard", "tools", ["ninja.thiha.frozenkeyboard2"]),
]

# Package prefixes for apps that ship one package per country.
PREFIXES = {"com.shopee.": "shopee"}

# Launcher activities seen on the NX1 (2026-11-28). The other apps were not installed, so theirs were not read.
ON_PHONE = {"th.co.truemoney.wallet": "th.co.truemoney.wallet/.activity.LoadingScreenActivity"}


def package_kinds():
    out = {}
    for kind, _label, _category, packages in APPS:
        for p in packages:
            assert p not in out, p
            out[p] = kind
    return out


def markdown():
    rows = ["| Kind | App | Category | Package(s) | On the NX1 (2026-11-28) |", "|---|---|---|---|---|"]
    for kind, label, category, packages in APPS:
        pk = ", ".join(f"`{p}`" for p in packages) or "`com.shopee.*` (prefix)"
        seen = "; ".join(f"yes: `{ON_PHONE[p]}`" for p in packages if p in ON_PHONE) or "no"
        rows.append(f"| `{kind}` | {label} | {category} | {pk} | {seen} |")
    return "\n".join(rows)


if __name__ == "__main__":
    print(markdown())

"""Builds the NX Theme Pro white paper (one self-contained HTML page) from the real NX sources.

Icons come from work/nx-home-icons/nxicons.py (the port of NX Home's nx_icons.dart), the theme palettes are the
ones in NxThemesActivity, and the wallpapers are the NXIdentity overlay's default home/lock images.

    python3 -I build_whitepaper.py    # -> out/nx-theme-pro.html
"""
import base64
import html
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "nx-home-icons"))
import nxicons  # noqa: E402
from build_icon_overlays import TARGETS  # noqa: E402

OUT = os.path.join(HERE, "out")

ICON_ROWS = [  # kind, English name, Myanmar name, packages
    ("phone", "Phone", "ဖုန်း", "com.android.dialer"),
    ("messaging", "Messaging", "မက်ဆေ့ချ်", "com.android.messaging"),
    ("camera", "Camera", "ကင်မရာ", "com.mediatek.camera"),
    ("browser", "NX Browser", "ဘရောက်ဇာ", "dev.nx1.browser"),
    ("settings", "Settings", "ဆက်တင်", "com.android.settings"),
    ("files", "Files", "ဖိုင်များ", "com.android.documentsui"),
    ("gallery", "NX Gallery", "ဓာတ်ပုံ", "dev.nx1.gallery"),
    ("clock", "Clock", "နာရီ", "com.android.deskclock"),
    ("calendar", "Calendar", "ပြက္ခဒိန်", "com.android.calendar"),
    ("contacts", "Contacts", "အဆက်အသွယ်", "com.android.contacts"),
    ("search", "Search", "ရှာဖွေ", "com.android.quicksearchbox"),
    ("calculator", "Calculator", "ဂဏန်းတွက်စက်", "com.android.calculator2"),
    ("recorder", "Sound Recorder", "အသံဖမ်း", "com.android.soundrecorder"),
    ("compass", "Compass", "သံလိုက်အိမ်မြှောင်", "com.wtwd.compass"),
    ("remote", "Mi Remote", "ရီမုတ်", "com.duokan.phone.remotecontroller"),
    ("mascot", "NX Home", "NX Home", "dev.nx1.home"),
    ("mascot_lavender", "NX Recents", "NX Recents", "dev.nx1.quickstep"),
    ("themes", "NX Themes", "NX အပြင်အဆင်", "dev.nx1.themes"),
    ("keyboard", "Keyboard", "ကီးဘုတ်", "com.android.inputmethod.latin"),
    ("wallpaper", "Wallpapers", "နောက်ခံပုံ", "com.android.wallpaper"),
    ("live_wallpaper", "Live Wallpapers", "Live နောက်ခံပုံ", "com.android.wallpaper.livepicker"),
    ("sim", "SIM Toolkit", "SIM Toolkit", "com.android.stk"),
]

THEMES = [  # id, English, Myanmar, seed, card, ink
    ("nx", "NX green", "NX အစိမ်း", "#216B48", "#DCEFE4", "#216B48"),
    ("mint", "Mint", "ပူစီနံ", "#2F9E7A", "#D8F1E6", "#2F9E7A"),
    ("lavender", "Lavender", "ခရမ်းနု", "#6E5BB8", "#E8E2F7", "#6E5BB8"),
    ("peach", "Peach", "မက်မွန်", "#D9774A", "#FBE3D6", "#D9774A"),
    ("pink", "Pink", "ပန်းနု", "#C9587F", "#F7DEE8", "#C9587F"),
    ("sky", "Sky", "မိုးပြာ", "#3E84C0", "#DDEBF4", "#3E84C0"),
    ("butter", "Butter", "ထောပတ်", "#B88A12", "#F7EDC6", "#B88A12"),
    ("mowmow", "Mow Mow", "Mow Mow", "#C9824C", "#F7ECE3", "#C9824C"),
]

BANNERS = [  # pack id, store name, what the banner art is
    ("naruto", "Naruto", "illustrated"), ("erosensi", "Erosensi", "illustrated"), ("rouge", "Rouge", "illustrated"),
    ("panda", "Panda", "illustrated"), ("mandalay", "mandalay", "illustrated"), ("bagan", "Bagan", "illustrated"),
    ("mowmow", "Mow Mow", "generated"), ("nx", "NX", "generated"),
    ("mint", "Mint", "generated"), ("lavender", "Lavender", "generated"), ("peach", "Peach", "generated"),
    ("pink", "Pink", "generated"), ("sky", "Sky", "generated"), ("butter", "Butter", "generated"),
]
SOUND_PACKS = [  # pack, name, instruments (Myanmar), scale
    ("mowmow", "Mow Mow", "Kalimba၊ ပူဖောင်းပေါက်သံ၊ synth နဲ့ ဖန်တီးထားတဲ့ ကြောင်ကလေး \"mew\" သံ", "G major pentatonic"),
    ("naruto", "Naruto", "ဝါးပုလွေ၊ taiko စည်", "D minor pentatonic"),
    ("erosensi", "Erosensi", "Music box၊ နူးညံ့တဲ့ pad", "F major pentatonic"),
    ("rouge", "Rouge", "Electric piano (tremolo)၊ ဖန်ခွက်သံ", "A minor seventh chords"),
    ("panda", "Panda", "ဝါးပတ္တလား၊ လေတိုက်ခေါင်းလောင်း", "C major pentatonic"),
    ("mandalay", "Mandalay", "စောင်း (harp pluck)၊ စည်းနဲ့ဝါး၊ ပတ်ဝိုင်း စည်", "C D E G A"),
    ("bagan", "Bagan", "ဘုရားခေါင်းလောင်း၊ မောင်း၊ လေတိုက်ခေါင်းလောင်း", "E minor pentatonic"),
]
SOUND_DIR = os.path.join(HERE, "..", "nx-sounds", "out", "packs")
BANNER_DIR = os.path.join(HERE, "..", "..", "nx_themes", "app", "src", "main", "res", "drawable-nodpi")

PASTELS = [("Ink", "#35594D"), ("Mint", "#B9E4CF"), ("Lavender", "#D9D1F1"), ("Peach", "#F6D2B8"),
           ("Pink", "#F1CAD8"), ("Sky", "#C6E1EF"), ("Butter", "#F5E6AD"), ("Cream", "#FFFCF1"),
           ("Paper", "#F3F7F4")]


def icon_svg(kind, cls="ic"):
    s = nxicons.svg(kind)
    s = re.sub(r' width="216" height="216"', f' class="{cls}" role="img" aria-label="{kind}"', s, count=1)
    return s


def data_uri(path, mime):
    with open(path, "rb") as fh:
        return f"data:{mime};base64," + base64.b64encode(fh.read()).decode()


def e(t):
    return html.escape(t)


def heritage_specimens(pack, home_alt, lock_alt):
    walls = "".join(
        f'<figure class="phone"><img src="{data_uri(os.path.join(BANNER_DIR, f"nx_{pack}_{side}.webp"), "image/webp")}" '
        f'alt="{e(alt)}" loading="lazy"><figcaption>{label}</figcaption></figure>'
        for side, label, alt in (("home", "Home", home_alt), ("lock", "Lock", lock_alt))
    )
    icons = "".join(
        f'<figure class="mow-card">{icon_svg(pack + "_" + kind)}<figcaption>{e(label)}</figcaption></figure>'
        for kind, label in (("phone", "Phone"), ("messaging", "Messages"), ("camera", "Camera"),
                            ("browser", "Browser"), ("files", "Files"), ("gallery", "Gallery"),
                            ("clock", "Clock"), ("settings", "Settings"))
    )
    return walls, icons


def build():
    rro_pkgs = {t[0] for t in TARGETS.values() if t[2]}
    icon_cards = []
    for kind, en, my, pkg in ICON_ROWS:
        if pkg in ("dev.nx1.quickstep", "dev.nx1.themes"):
            route = "APK icon"
        elif pkg in rro_pkgs:
            route = "Icon RRO"
        else:
            route = "NX Home only"
        cls = "route warn" if route == "NX Home only" else "route"
        icon_cards.append(
            f'<figure class="icon-card">{icon_svg(kind)}<figcaption><b>{e(en)}</b>'
            f'<span lang="my">{e(my)}</span><code>{e(pkg)}</code><span class="{cls}">{route}</span>'
            f'</figcaption></figure>')

    swatches = "".join(
        f'<li><span class="sw" style="background:{c}"></span><b>{n}</b><code>{c}</code></li>' for n, c in PASTELS)

    theme_cards = "".join(
        f'''<figure class="theme" style="--card:{card};--ink:{ink}">
  <canvas class="hill" width="180" height="390" data-card="{card}" data-ink="{ink}"
    aria-label="{e(en)} NX hills wallpaper"></canvas>
  <figcaption><span class="dots"><i style="background:{ink}"></i><i class="mid"></i><i class="w"></i></span>
  <b>{e(en)}</b><span lang="my">{e(my)}</span><code>seed {seed}</code></figcaption></figure>'''
        for _id, en, my, seed, card, ink in THEMES)

    mow_kinds = ["phone", "messaging", "camera", "settings", "files", "gallery", "clock", "calendar", "contacts",
                 "search", "browser", "calculator", "recorder", "compass", "remote", "themes"]
    mow_cards = "".join(
        f'<figure class="mow-card">{icon_svg("mow_" + k, "ic").replace(chr(35) + "F3F7F4", chr(35) + "FFF3E6")}'
        f'<figcaption>{e(k)}</figcaption></figure>' for k in mow_kinds)
    mow_portrait = icon_svg("mow_mascot", "mow-hero").replace("#F3F7F4", "#FFF3E6")

    banner_uri = {b: data_uri(os.path.join(BANNER_DIR, f"nx_banner_{b}.webp"), "image/webp") for b, _, _ in BANNERS}
    banner_cards = "".join(
        f'<figure class="bn"><div class="bn-frame"><img src="{banner_uri[b]}" alt="{e(name)} store banner" loading="lazy">'
        f'<span class="bn-name">{e(name)}</span></div>'
        f'<figcaption><code>nx_banner_{b}.webp</code><span class="route">{kind}</span></figcaption></figure>'
        for b, name, kind in BANNERS)

    sys.path.insert(0, os.path.join(HERE, "..", "nx-sounds"))
    from make_pack_sounds import TITLES as SOUND_TITLES  # noqa: E402

    def player(group, f, label):
        return (f'<li><span>{e(label)}</span><audio controls preload="none" '
                f'src="{data_uri(os.path.join(SOUND_DIR, group, f), "audio/ogg")}"></audio></li>')

    sound_cards = "".join(
        f'<article class="snd"><h4>{e(name)}</h4><p lang="my">{e(inst)}</p><code>{e(scale)}</code><ul>'
        + player("ringtones", f"NXP_{pid}_ring.ogg", "Ringtone · " + SOUND_TITLES[pid][1])
        + player("notifications", f"NXP_{pid}_notify.ogg", "Notification · " + SOUND_TITLES[pid][2])
        + player("alarms", f"NXP_{pid}_alarm.ogg", "Alarm · " + SOUND_TITLES[pid][3])
        + '</ul></article>'
        for pid, name, inst, scale in SOUND_PACKS)

    home = data_uri(os.path.join(HERE, "assets", "nx_default_wallpaper.jpg"), "image/jpeg")
    lock = data_uri(os.path.join(HERE, "assets", "nx_lock_wallpaper.jpg"), "image/jpeg")
    mandalay_walls, mandalay_icons = heritage_specimens(
        "mandalay", "Mandalay Palace walls and moat in the morning", "Mandalay Palace and its reflection by moonlight"
    )
    bagan_walls, bagan_icons = heritage_specimens(
        "bagan", "Bagan brick foundations and a stepped temple at dawn", "Ananda-inspired temple on the Bagan plain at dusk"
    )

    page = TEMPLATE
    for key, val in {
        "{{ICON_CARDS}}": "\n".join(icon_cards), "{{SWATCHES}}": swatches, "{{THEME_CARDS}}": theme_cards,
        "{{HERO_ICON}}": icon_svg("mascot", "hero-ic"), "{{HOME_WP}}": home, "{{LOCK_WP}}": lock,
        "{{ANATOMY}}": icon_svg("clock", "anatomy-ic"), "{{RRO_COUNT}}": str(len([t for t in TARGETS.values() if t[2]])),
        "{{MOW_CARDS}}": mow_cards, "{{MOW_PORTRAIT}}": mow_portrait,
        "{{BANNER_CARDS}}": banner_cards, "{{SOUND_CARDS}}": sound_cards, "{{BANNER_ANATOMY}}": banner_uri["naruto"],
        "{{BANNER_COUNT}}": str(len(BANNERS)),
        "{{MANDALAY_WALLS}}": mandalay_walls, "{{MANDALAY_ICONS}}": mandalay_icons,
        "{{BAGAN_WALLS}}": bagan_walls, "{{BAGAN_ICONS}}": bagan_icons,
    }.items():
        page = page.replace(key, val)
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, "nx-theme-pro.html")
    with open(path, "w") as fh:
        fh.write(page)
    return path


TEMPLATE = r'''<meta charset="utf-8">
<title>NX Theme Pro</title>
<meta name="claude:viewport-fit-sides" content="cover">
<link rel="preconnect" href="https://fonts.googleapis.com">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Nunito:wght@600;800;900&family=Nunito+Sans:wght@400;600;700&family=Noto+Sans+Myanmar:wght@400;600;700&family=JetBrains+Mono:wght@400;600&display=swap">
<style>
/* Layout: a single reading column on NX paper; specimen sections (icons, wallpapers, themes) break out to a
   wider grid. Colours are the NX OS tokens themselves. */
:root{
  --paper:#F4F6F5; --sheet:#FFFFFF; --ink:#18251E; --muted:#5B6B62; --line:#DCE5DF;
  --accent:#216B48; --accent-soft:#DCEFE4; --warn:#B8621B; --warn-soft:#FBE3D6; --code-bg:#EEF3F0;
  --display:"Nunito","Noto Sans Myanmar",ui-rounded,system-ui,sans-serif;
  --body:"Nunito Sans","Noto Sans Myanmar",system-ui,sans-serif;
  --mono:"JetBrains Mono",ui-monospace,Menlo,monospace;
}
@media (prefers-color-scheme: dark){:root:not([data-theme="light"]){
  --paper:#111A15; --sheet:#18231D; --ink:#E6EEE9; --muted:#9DB0A5; --line:#2A3A31;
  --accent:#8FD3B0; --accent-soft:#1F3A2C; --warn:#F2B183; --warn-soft:#3A2618; --code-bg:#1F2C25; color-scheme:dark}}
:root[data-theme="dark"]{
  --paper:#111A15; --sheet:#18231D; --ink:#E6EEE9; --muted:#9DB0A5; --line:#2A3A31;
  --accent:#8FD3B0; --accent-soft:#1F3A2C; --warn:#F2B183; --warn-soft:#3A2618; --code-bg:#1F2C25; color-scheme:dark}
*{box-sizing:border-box}
body{background:var(--paper);color:var(--ink);font:400 16px/1.75 var(--body);
  padding-left:max(16px,env(safe-area-inset-left,0px));padding-right:max(16px,env(safe-area-inset-right,0px))}
main{max-width:980px;margin:0 auto;padding-block:32px 72px}
.col{max-width:700px}
h1,h2,h3{font-family:var(--display);line-height:1.25;text-wrap:balance;margin:0}
h1{font-size:clamp(40px,7vw,64px);font-weight:900;letter-spacing:-.01em}
h2{font-size:clamp(24px,3.6vw,32px);font-weight:800;margin-top:64px}
h3{font-size:19px;font-weight:800;margin-top:28px}
p,li{max-width:68ch}
p{margin:12px 0}
[lang="my"]{font-family:"Noto Sans Myanmar",var(--body);line-height:1.9}
code{font:500 .86em var(--mono);background:var(--code-bg);padding:1px 6px;border-radius:6px;word-break:break-all}
.eyebrow{font:700 12px var(--body);letter-spacing:.12em;text-transform:uppercase;color:var(--accent)}
.section-no{font:800 13px var(--mono);color:var(--muted);display:block;margin-top:64px}
.section-no + h2{margin-top:4px}

/* hero */
.hero{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:24px;align-items:center;padding-block:24px 8px}
.hero-ic{width:clamp(120px,22vw,200px);height:auto;border-radius:32%;box-shadow:0 18px 40px -22px rgba(33,107,72,.55)}
.lede{font-size:19px;color:var(--muted);margin-top:14px}
.meta{display:flex;flex-wrap:wrap;gap:8px;margin-top:18px}
.chip{font:600 13px var(--body);padding:5px 12px;border-radius:999px;background:var(--accent-soft);color:var(--accent)}
@media (max-width:620px){.hero{grid-template-columns:1fr}.hero-ic{order:-1;width:110px}}

/* abstract */
.abstract{background:var(--sheet);border:1px solid var(--line);border-radius:24px;padding:22px 24px;margin-top:28px}
.abstract h3{margin-top:0}

/* principles */
.rules{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,290px),1fr));gap:12px;margin-top:18px;padding:0;list-style:none}
.rules li{background:var(--sheet);border:1px solid var(--line);border-radius:18px;padding:16px 18px;max-width:none}
.rules b{font-family:var(--mono);color:var(--accent);margin-right:6px}

/* palette */
.swatches{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:10px;list-style:none;padding:0;margin-top:16px}
.swatches li{display:flex;align-items:center;gap:10px;background:var(--sheet);border:1px solid var(--line);border-radius:14px;padding:8px 10px;max-width:none}
.swatches .sw{width:34px;height:34px;border-radius:10px;border:2px solid #35594D;flex:none}
.swatches b{font-size:14px}.swatches code{margin-left:auto;font-size:11px}

/* anatomy */
.anatomy{display:grid;grid-template-columns:minmax(0,260px) minmax(0,1fr);gap:28px;align-items:center;margin-top:18px}
.anatomy-wrap{position:relative;max-width:260px}
.anatomy-ic{width:100%;height:auto;display:block}
.grid-over{position:absolute;inset:22.2%;background-image:linear-gradient(to right,rgba(53,89,77,.16) 1px,transparent 1px),linear-gradient(to bottom,rgba(53,89,77,.16) 1px,transparent 1px);background-size:12.5% 12.5%;border:1.5px dashed rgba(33,107,72,.6);border-radius:4px;pointer-events:none}
.safe{position:absolute;inset:19.4%;border:1.5px dashed var(--warn);border-radius:50%;pointer-events:none}
.legend{display:grid;gap:8px;padding:0;list-style:none;margin:0}
.legend li{display:flex;gap:10px;align-items:baseline}
.legend i{flex:none;width:18px;height:3px;border-radius:2px;transform:translateY(-4px)}
@media (max-width:620px){.anatomy{grid-template-columns:1fr}}

/* icon set */
.icons{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:12px;margin-top:20px}
.icon-card{margin:0;background:var(--sheet);border:1px solid var(--line);border-radius:22px;padding:14px;display:grid;justify-items:center;text-align:center;gap:8px}
.ic{width:88px;height:88px}
.icon-card figcaption{display:grid;gap:2px;font-size:14px;line-height:1.45}
.icon-card code{font-size:10.5px;background:none;padding:0;color:var(--muted)}
.route{justify-self:center;margin-top:4px;font:700 11px var(--body);letter-spacing:.04em;padding:2px 9px;border-radius:999px;background:var(--accent-soft);color:var(--accent)}
.route.warn{background:var(--warn-soft);color:var(--warn)}

/* pipeline */
.pipe{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:10px;margin-top:18px;padding:0;list-style:none}
.pipe li{background:var(--sheet);border:1px solid var(--line);border-radius:16px;padding:14px;position:relative;max-width:none;font-size:14px;line-height:1.55}
.pipe li b{display:block;font-family:var(--display);font-size:15px;margin-bottom:4px}
.pipe li:not(:last-child)::after{content:"→";position:absolute;right:-12px;top:50%;transform:translateY(-50%);color:var(--accent);font-weight:800;z-index:1}
@media (max-width:760px){.pipe{grid-template-columns:1fr}.pipe li:not(:last-child)::after{content:"↓";right:50%;top:auto;bottom:-17px;transform:translateX(50%)}}

/* tables */
.tbl{overflow-x:auto;margin-top:16px;border:1px solid var(--line);border-radius:18px;background:var(--sheet)}
table{border-collapse:collapse;width:100%;min-width:560px;font-size:14.5px;line-height:1.55}
th,td{text-align:left;padding:11px 14px;border-bottom:1px solid var(--line);vertical-align:top}
th{font:700 12px var(--body);letter-spacing:.08em;text-transform:uppercase;color:var(--muted);background:var(--code-bg)}
tr:last-child td{border-bottom:none}
.ok{color:var(--accent);font-weight:700;white-space:nowrap}
.no{color:var(--warn);font-weight:700;white-space:nowrap}

/* wallpapers */
.walls{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,200px),1fr));gap:16px;margin-top:18px;align-items:start}
.phone{margin:0;display:grid;gap:8px;justify-items:center;text-align:center}
.phone img,.phone canvas{width:100%;max-width:220px;aspect-ratio:1080/2336;height:auto;border-radius:26px;border:6px solid #1B2A22;background:#DCEFE4;display:block}
.phone figcaption{font-size:14px;color:var(--muted);max-width:220px}

/* themes */
.themes{display:grid;grid-template-columns:repeat(auto-fill,minmax(128px,1fr));gap:12px;margin-top:18px}
.theme{margin:0;background:var(--card);border-radius:22px;padding:10px;display:grid;gap:8px;color:#18251E}
.theme .hill{width:100%;height:auto;aspect-ratio:180/390;border-radius:14px;display:block}
.theme figcaption{display:grid;gap:1px;font-size:14px;line-height:1.4;padding:2px 4px 4px}
.theme code{background:rgba(255,255,255,.55);font-size:10.5px;justify-self:start;color:#18251E}
.dots{display:flex;gap:5px;margin-bottom:4px}
.dots i{width:16px;height:16px;border-radius:50%;display:block}
.dots .mid{background:color-mix(in srgb,var(--ink) 55%,white)}
.dots .w{background:#fff}
.steps{display:flex;flex-wrap:wrap;gap:8px;margin-top:14px;padding:0;list-style:none}
.steps li{background:var(--sheet);border:1px solid var(--line);border-radius:999px;padding:6px 14px;font-size:14px;max-width:none}

.mow{display:grid;grid-template-columns:minmax(0,220px) minmax(0,1fr);gap:24px;align-items:center;margin-top:18px}
.mow-hero{width:100%;max-width:220px;height:auto}
.mow-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(96px,1fr));gap:10px;margin-top:18px}
.mow-card{margin:0;background:var(--sheet);border:1px solid var(--line);border-radius:18px;padding:8px;display:grid;justify-items:center;gap:4px;font-size:12px;color:var(--muted)}
.mow-card .ic{width:72px;height:72px}
.sheet{list-style:none;padding:0;display:grid;gap:6px}
.sheet li{display:flex;gap:10px;align-items:center;max-width:none}
.sheet i{width:22px;height:22px;border-radius:50%;border:2px solid #5B3A2C;flex:none}
@media (max-width:620px){.mow{grid-template-columns:1fr}}
.callout{border-radius:18px;padding:16px 18px;margin-top:18px;background:var(--warn-soft);color:var(--ink)}
.callout b{color:var(--warn)}
.lessons{display:grid;gap:12px;margin-top:16px;padding:0;list-style:none}
.lessons li{background:var(--sheet);border:1px solid var(--line);border-radius:18px;padding:14px 18px;max-width:none}
.lessons b{font-family:var(--display)}
/* Theme Store banners: the image plus the name the app draws on it (never baked into the image). */
.bn-anatomy{position:relative;margin-top:18px;border-radius:26px;overflow:hidden;aspect-ratio:16/10;max-width:720px;background:var(--line)}
.bn-anatomy img,.bn-frame img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover;display:block}
.bn-anatomy svg{position:absolute;inset:0;width:100%;height:100%}
.bn-legend{display:flex;flex-wrap:wrap;gap:8px 18px;margin-top:10px;font-size:14px;color:var(--muted);padding:0;list-style:none}
.bn-legend li{display:flex;align-items:center;gap:8px;max-width:none}
.bn-legend i{width:18px;height:12px;border-radius:4px;border:2px dashed currentColor;flex:none}
.bn-legend .t{color:#FFD166}.bn-legend .p{color:#7FDBFF}
.banners{display:grid;grid-template-columns:repeat(auto-fill,minmax(280px,1fr));gap:16px;margin-top:18px}
.bn{margin:0}
.bn-frame{position:relative;aspect-ratio:16/10;border-radius:22px;overflow:hidden;background:var(--line)}
.bn-name{position:absolute;left:6%;bottom:12%;color:#fff;font:900 clamp(20px,3vw,26px) var(--display);text-shadow:0 1px 8px rgba(0,0,0,.25)}
.bn figcaption{display:flex;justify-content:space-between;align-items:center;gap:8px;margin-top:8px;font-size:13px;color:var(--muted)}
.bn .route{font-size:12px}
.heritage-palette code{white-space:nowrap}
.snds{display:grid;grid-template-columns:repeat(auto-fill,minmax(300px,1fr));gap:14px;margin-top:18px}
.snd{background:var(--sheet);border:1px solid var(--line);border-radius:20px;padding:16px 18px}
.snd h4{margin:0;font:800 18px var(--display)}
.snd p{margin:4px 0 6px;font-size:14px;color:var(--muted)}
.snd ul{list-style:none;padding:0;margin:12px 0 0;display:grid;gap:8px}
.snd li{display:grid;gap:4px;font-size:13px;color:var(--muted);max-width:none}
.snd audio{width:100%;height:36px}
footer{margin-top:72px;padding-top:20px;border-top:1px solid var(--line);color:var(--muted);font-size:13.5px}
footer code{font-size:12px}
a{color:var(--accent)}
:focus-visible{outline:3px solid var(--accent);outline-offset:3px}
</style>

<main>
  <header class="hero">
    <div>
      <span class="eyebrow">White paper · NX OS 1.2</span>
      <h1>NX Theme Pro</h1>
      <p class="lede" lang="my">NX Icon၊ NX Wallpaper နဲ့ NX Theme ကို system တစ်ခုလုံးမှာ ပုံစံတူ ဖြစ်အောင် ဘယ်လို ဒီဇိုင်းဆွဲထားလဲ၊ ဘယ်လို ပို့ဆောင်ထားလဲ၊ ဘာတွေ ကျန်သေးလဲ ဆိုတာကို စုစည်းထားတဲ့ စာတမ်း</p>
      <div class="meta">
        <span class="chip">NX OS 1.2 (CP3A.260905.010)</span>
        <span class="chip">BLUEFOX NX1 · Android 17</span>
        <span class="chip">2026-11-25</span>
      </div>
    </div>
    {{HERO_ICON}}
  </header>

  <section class="abstract col" lang="my">
    <h3>အကျဉ်းချုပ်</h3>
    <p>NX Theme Pro ဆိုတာ NX OS ရဲ့ ရုပ်ပိုင်းဆိုင်ရာ အပိုင်း သုံးခုကို တစ်ခုတည်းအဖြစ် ပေါင်းထားတဲ့ စံနှုန်းပါ။ အဲဒီ သုံးခုက <b>NX Icon</b> (app icon တွေ)၊ <b>NX Wallpaper</b> (နောက်ခံပုံ) နဲ့ <b>NX Theme</b> (အရောင် palette) ဖြစ်ပါတယ်။ ဒီ ၃ ခုလုံးက ink outline၊ pastel ၆ ရောင်၊ ပြုံးနေတဲ့ မျက်နှာ နဲ့ sparkle ဆိုတဲ့ ဘာသာစကား တစ်ခုတည်းကို သုံးပါတယ်။</p>
    <p>NX OS 1.2 မှာ NX Home မှာ ပြတဲ့ icon တွေကိုပဲ system တစ်ခုလုံး (Recents, Settings, notification, chooser, splash screen) မှာ ပြအောင် လုပ်ထားပါပြီ။ ဒါကို icon RRO {{RRO_COUNT}} ခုနဲ့ လုပ်ထားပါတယ်။ ပြီးတော့ theme ၇ မျိုးလုံးမှာ ကိုက်ညီတဲ့ wallpaper တွေ ရှိပါတယ်။ စာတမ်းရဲ့ နောက်ဆုံးမှာ မပြီးသေးတဲ့ အပိုင်းတွေနဲ့ ဘာကြောင့် မပြီးသေးလဲ ဆိုတာကို ရှင်းထားပါတယ်။</p>
  </section>

  <span class="section-no">01</span>
  <h2 lang="my">ဒီဇိုင်း စံနှုန်းများ</h2>
  <p class="col" lang="my">ဒီ စံနှုန်း ၇ ခုက icon၊ wallpaper၊ theme တစ်ခုခုကို "NX ဖြစ်ပြီ" လို့ သတ်မှတ်ဖို့ စစ်တဲ့ အချက်တွေ ဖြစ်ပါတယ်။</p>
  <ul class="rules" lang="my">
    <li><b>N1</b>App icon: 64-unit canvas ပေါ်မှာ vector နဲ့ ဆွဲရပါမယ်။ Ink outline (2.1, round cap) ပါရပါမယ်။ Pastel နဲ့ cream ပဲ သုံးရပါမယ်။ မျက်နှာ တစ်ခုနဲ့ sparkle (ဒါမှမဟုတ် အသဲ) တစ်ခု ပါရပါမယ်။ App နှစ်ခု ပုံမတူရပါ။</li>
    <li><b>N2</b>System glyph: တစ်ရောင်တည်းဖြစ်ပြီး အစွန်းလုံးရပါမယ်။ 24 dp grid ထဲမှာ ဆွဲရပါမယ်။ အဓိက glyph (Wi-Fi၊ battery၊ NX1) တွေမှာပဲ မျက်နှာ ထည့်ပါမယ်။</li>
    <li><b>N3</b>Icon tile: NX pastel tile ပေါ်မှာ ink glyph ထားရပါမယ်။ Corner က 28 dp ဖြစ်ရပါမယ်။</li>
    <li><b>N4</b>Wallpaper: NX တောင်ကုန်းပုံ ဖြစ်ရပါမယ်။ Home နဲ့ lock screen နှစ်ခုလုံး theme နဲ့ ကိုက်ညီရပါမယ်။</li>
    <li><b>N5</b>Reach: ပြတဲ့ နေရာတိုင်း (launcher၊ Recents၊ notification၊ Settings၊ chooser၊ splash screen) မှာ NX ဖြစ်မှ "ပြီးပြီ" လို့ သတ်မှတ်ပါတယ်။</li>
    <li><b>N6</b>Store banner: theme pack တိုင်းမှာ 16:10 banner (1080 × 675 WebP) <b>မဖြစ်မနေ</b> ရှိရပါမယ်။ Banner မပါတဲ့ pack ကို built-in pack အဖြစ် မထည့်ရပါ (အသေးစိတ်ကို အပိုင်း 06 မှာ ကြည့်ပါ)။</li>
    <li><b>N7</b>Pack sound: ဇာတ်ကောင် pack တိုင်းမှာ ကိုယ်ပိုင် ဖုန်းမြည်သံ၊ အသိပေးသံ၊ နှိုးစက်သံ နဲ့ UI အသံ ၅ ခု ရှိရပါမယ်။ Sample မသုံးဘဲ synth နဲ့ပဲ ဖန်တီးရပါမယ်။ အသံကျယ်မှုကို NX အသံတွေနဲ့ တူအောင် ညှိရပါမယ် (အပိုင်း 07)။</li>
  </ul>

  <span class="section-no">02</span>
  <h2>NX Icon</h2>
  <h3 lang="my">အရောင်များ</h3>
  <p class="col" lang="my">Icon တိုင်းဟာ ဒီ အရောင် ၉ ရောင်ကိုပဲ သုံးပါတယ်။ Paper က adaptive icon ရဲ့ နောက်ခံ အရောင်ပါ။</p>
  <ul class="swatches">{{SWATCHES}}</ul>

  <h3 lang="my">Icon တစ်ခုရဲ့ ဖွဲ့စည်းပုံ</h3>
  <div class="anatomy">
    <div class="anatomy-wrap">{{ANATOMY}}<span class="grid-over"></span><span class="safe"></span></div>
    <ul class="legend" lang="my">
      <li><i style="background:rgba(33,107,72,.7)"></i><span><b>64-unit grid</b>: NX Home ရဲ့ <code>NxIconPainter</code> က ဆွဲတဲ့ canvas ပါ။ Adaptive icon ရဲ့ 108-unit viewport ထဲမှာ အလယ် 60 unit (scale 0.9375, offset 24) ကို နေရာယူပါတယ်။</span></li>
      <li><i style="background:var(--warn)"></i><span><b>Safe zone (r = 33)</b>: mask က ဘယ်ပုံစံ ဖြစ်ဖြစ် sparkle တွေအထိ မဖြတ်မိအောင် ဒီ စက်ဝိုင်းထဲမှာ ထားပါတယ်။</span></li>
      <li><i style="background:#35594D"></i><span><b>Mask</b>: NXIdentity overlay ထဲက <code>config_icon_mask</code> squircle ပုံစံကို သုံးပါတယ်။</span></li>
    </ul>
  </div>

  <h3 lang="my">Icon အစုံ</h3>
  <p class="col" lang="my">ဒီ icon တွေကို NX Home ထဲမှာ အသုံးပြုတဲ့ ပုံဆွဲ code ကနေပဲ ထုတ်ထားပါတယ်။ <span class="route">Icon RRO</span> ဆိုတာ system တစ်ခုလုံးမှာ ပြအောင် RRO နဲ့ လုပ်ထားတာပါ။ <span class="route">APK icon</span> ဆိုတာ app ကိုယ်တိုင်ရဲ့ icon ကို ပြောင်းထားတာပါ။ <span class="route warn">NX Home only</span> ဆိုတာ NX Home ထဲမှာပဲ NX icon ပြတာပါ။</p>
  <div class="icons">{{ICON_CARDS}}</div>

  <h3 lang="my">System တစ်ခုလုံးကို ဘယ်လို ရောက်လဲ</h3>
  <ol class="pipe" lang="my">
    <li><b>nx_icons.dart</b>NX Home ရဲ့ <code>NxIconPainter</code>: icon ကို ဆွဲတဲ့ မူရင်း code</li>
    <li><b>nxicons.py</b>Dart code ကို တစ်ကြောင်းချင်း ပြန်ရေးထားတာပါ။ SVG ထုတ်ပြီး NX Home ရဲ့ icon တွေနဲ့ တူမတူ စစ်ပါတယ်</li>
    <li><b>Adaptive vector</b><code>drawable-anydpi-v26</code> ထဲမှာ Paper နောက်ခံ + foreground vector</li>
    <li><b>Icon RRO</b>App တစ်ခုစီအတွက် RRO တစ်ခု။ App ရဲ့ icon resource (ဥပမာ <code>mipmap/ic_launcher_phone</code>) ကို NX icon ဆီ ညွှန်ပါတယ်</li>
    <li><b>/product/overlay</b>Super ထဲ bake လုပ်ပြီး <code>config.xml</code> က default အနေနဲ့ enable လုပ်ပေးပါတယ်</li>
  </ol>

  <h3 lang="my">လုပ်ရင်း တွေ့ခဲ့တဲ့ Android rule ၃ ခု</h3>
  <ul class="lessons col" lang="my">
    <li><b>Signature:</b> Data app အဖြစ် install လုပ်တဲ့ RRO က target app နဲ့ certificate တူမှ အလုပ်လုပ်ပါတယ်။ Xiaomi၊ MediaTek၊ WaterWorld key နဲ့ sign ထားတဲ့ app တွေအတွက် RRO ကို super ထဲ bake လုပ်ပြီးမှ အလုပ်လုပ်ပါတယ်။</li>
    <li><b>Config match:</b> Target app ရဲ့ <code>mipmap-xhdpi</code> PNG က overlay ရဲ့ density မပါတဲ့ <code>drawable/</code> ထက် screen နဲ့ ပိုကိုက်တယ်လို့ Android က သတ်မှတ်ပြီး target ကိုပဲ ရွေးပါတယ်။ ဒါကြောင့် overlay ကို <code>anydpi</code> ထဲ ထားမှ အမြဲ အနိုင်ရပါတယ်။</li>
    <li><b>Overlayable:</b> App တစ်ခုက <code>&lt;overlayable&gt;</code> ကြေညာထားရင် ကြေညာထားတဲ့ resource တွေကိုပဲ RRO နဲ့ ပြင်ခွင့်ရှိပါတယ်။ Files (DocumentsUI) အတွက်တော့ app ရဲ့ overlayable စာရင်းထဲကို icon ကို ထည့်ပြီး platform key နဲ့ ပြန် sign လုပ်ခဲ့ပါတယ်။</li>
  </ul>

  <h3 lang="my">နေရာအလိုက် အခြေအနေ</h3>
  <div class="tbl"><table lang="my">
    <thead><tr><th>နေရာ</th><th>အခြေအနေ</th><th>မှတ်ချက်</th></tr></thead>
    <tbody>
      <tr><td>NX Home drawer, dock, folder</td><td class="ok">ပြီးပြီ</td><td>App ၁၅ ခုလုံး icon ကိုယ်စီ ရှိပါတယ် (NX Home 0.18.2)</td></tr>
      <tr><td>Settings › All apps, App info</td><td class="ok">ပြီးပြီ</td><td>ဖုန်းမှာ စစ်ပြီးပါပြီ။ Compass ရဲ့ နာမည်ကိုလည်း RRO နဲ့ ပြင်ထားပါတယ်</td></tr>
      <tr><td>Recents card header</td><td class="ok">ပြီးပြီ</td><td>Settings ရဲ့ NX gear icon ကို ဖုန်းမှာ စစ်ပြီးပါပြီ</td></tr>
      <tr><td>Splash screen, chooser</td><td class="ok">ပြီးပြီ</td><td>App ရဲ့ icon resource ကို ဖတ်တာမို့ RRO နဲ့ အတူ ပြောင်းသွားပါတယ်</td></tr>
      <tr><td>Notification</td><td class="no">တစ်စိတ်တစ်ပိုင်း</td><td>Notification အသစ်တွေမှာ NX icon ပြပါမယ်။ အရင်က notification တွေကတော့ cache ထဲက icon အဟောင်းကို ပြပါတယ်</td></tr>
      <tr><td>Files (DocumentsUI)</td><td class="ok">ပြီးပြီ</td><td>DocumentsUI ရဲ့ overlayable စာရင်းထဲကို icon ကို ထည့်ပြီး platform key နဲ့ ပြန် sign လုပ်ထားပါတယ် (<code>work/nx-files</code>)။ Dex ကို မထိပါ။ ဖုန်းမှာ RRO resolve ဖြစ်တာ စစ်ပြီးပါပြီ</td></tr>
      <tr><td>Launcher မဟုတ်တဲ့ system app တွေ</td><td class="ok">ပြီးပြီ</td><td>Keyboard, Wallpapers, Live Wallpapers, SIM Toolkit အတွက် icon အသစ်။ Gallery3D, WebView Shell, Camera2 အတွက် NX mascot icon</td></tr>
      <tr><td>NX overlay package တွေ</td><td class="ok">ပြီးပြီ</td><td>NX Settings, Shade, Recents, Identity, Status bar နဲ့ app colour overlay ၆ ခုမှာ NX mascot icon ထည့်ထားပါတယ်။ Cutout overlay တစ်ခုပဲ ချန်ပါတယ်</td></tr>
    </tbody></table></div>

  <span class="section-no">03</span>
  <h2>NX Wallpaper</h2>
  <p class="col" lang="my">Default wallpaper တွေကို NXIdentity overlay က <code>default_wallpaper</code> နဲ့ <code>default_lock_wallpaper</code> အဖြစ် ထည့်ပေးထားလို့ factory reset လုပ်ရင်လည်း NX wallpaper နဲ့ပဲ စပါတယ်။ Theme တစ်ခုကို ရွေးလိုက်ရင် NX Themes က အဲဒီ theme ရဲ့ အရောင်နဲ့ တောင်ကုန်း wallpaper ကို ဖုန်းထဲမှာတင် ဆွဲပေးပါတယ်။ အောက်က ပုံတွေကို NX Themes ရဲ့ code အတိုင်း browser ထဲမှာ ပြန်ဆွဲထားတာပါ။</p>
  <div class="walls">
    <figure class="phone"><img src="{{HOME_WP}}" alt="NX default home wallpaper: the NX mascot in a soft circle over mint hills"><figcaption lang="my">Home: <code>nx_default_wallpaper</code></figcaption></figure>
    <figure class="phone"><img src="{{LOCK_WP}}" alt="NX lock wallpaper: a larger NX mascot low on the screen over mint hills"><figcaption lang="my">Lock: <code>nx_lock_wallpaper</code> (နာရီအတွက် အပေါ်ပိုင်းကို လွတ်ထားပါတယ်)</figcaption></figure>
    <figure class="phone"><canvas class="hill" width="360" height="779" data-card="#DCEFE4" data-ink="#216B48" aria-label="NX green theme wallpaper"></canvas><figcaption lang="my">Theme wallpaper (NX အစိမ်း): gradient နောက်ခံ + တောင်ကုန်း ၂ ထပ် + sparkle ၄ ခု</figcaption></figure>
  </div>
  <ul class="lessons col" lang="my">
    <li><b>Lock screen လိုက်ပြောင်းခြင်း:</b> NX Themes က home ကို <code>FLAG_SYSTEM</code>၊ lock ကို <code>FLAG_LOCK</code> နဲ့ သီးခြားစီ ဆွဲပေးပါတယ်။ Lock ပုံမှာ နာရီအတွက် တောင်ကုန်းတွေကို နည်းနည်း နိမ့်ထားပါတယ်။</li>
    <li><b>NX wallpaper collection:</b> NX default၊ theme တိုင်း (ကိုယ်ပိုင် theme တွေပါ) ရဲ့ တောင်ကုန်း သို့မဟုတ် mascot ပုံ။ <code>SET_WALLPAPER</code> intent ကို NX Themes က ကိုင်တွယ်ပြီး Gallery3D ရဲ့ wallpaper cropper ကို ဖျောက်ထားပါတယ်။</li>
    <li><b>NX Hills (live):</b> theme အရောင်နဲ့ sparkle တွေ တောက်ပပြီး Home page ရွှေ့တဲ့အခါ parallax ဖြစ်ပါတယ်။ Battery ချွေတာဖို့ ပေါ်လာပြီး ၅ စက္ကန့် ကြာတော့ တစ်စက္ကန့်ကို frame တစ်ခုပဲ ဆွဲပါတယ်။</li>
  </ul>

  <span class="section-no">04</span>
  <h2>NX Theme</h2>
  <p class="col" lang="my">NX Themes (Quickstep ထဲမှာ ပါပါတယ်) က Android ရဲ့ Monet အရောင်စနစ်ကို <code>theme_customization_overlay_packages</code> ကနေ ထိန်းပါတယ်။ NX palette ၇ ခုထဲက တစ်ခုကို ရွေးရင် seed အရောင်ကနေ system palette တစ်ခုလုံးကို ထုတ်ပါတယ်။ "From wallpaper" ကို ရွေးရင်တော့ wallpaper ထဲက အရောင်ကို သုံးပါတယ်။</p>
  <ol class="steps" lang="my">
    <li>၁. Theme ရွေးမယ် (NX palette ၇ ခု + From wallpaper)</li>
    <li>၂. Style: Soft (<code>TONAL_SPOT</code>) / Vivid (<code>VIBRANT</code>)</li>
    <li>၃. Appearance: Light / Dark</li>
    <li>၄. Theme နဲ့ ကိုက်တဲ့ wallpaper</li>
  </ol>
  <div class="themes">{{THEME_CARDS}}</div>

  <h3 lang="my">NX Themes app</h3>
  <p class="col" lang="my">NX OS 1.2 မှာ NX Themes (<code>dev.nx1.themes</code>) ကို သီးခြား app အဖြစ် ထည့်ထားပါတယ်။ Settings ရဲ့ Wallpaper row နဲ့ NX1 hub ကနေလည်း ဖွင့်လို့ရပါတယ်။</p>
  <ul class="lessons col" lang="my">
    <li><b>ကိုယ်ပိုင် theme:</b> NX swatch ၁၆ ရောင်၊ hue/strength/brightness slider သို့မဟုတ် hex code နဲ့ seed အရောင်ကို ရွေးပါ။ Style ၄ မျိုး (နူးညံ့ <code>TONAL_SPOT</code>၊ တောက်ပ <code>VIBRANT</code>၊ ပျော်ရွှင် <code>EXPRESSIVE</code>၊ တည်ငြိမ် <code>SPRITZ</code>)၊ အလင်း/အမှောင် နဲ့ wallpaper ပုံစံ (တောင်ကုန်း၊ mascot၊ live၊ မပြောင်း) ကိုလည်း ရွေးနိုင်ပါတယ်။ ပြောင်းတာတိုင်းကို preview မှာ ချက်ချင်း မြင်ရပါတယ်။</li>
    <li><b>ပြင်ခြင်း/ကူးခြင်း/ဖျက်ခြင်း:</b> Theme card ကို ကြာကြာဖိရင် ပြင်ဆင်နိုင်ပါတယ်။ Built-in theme ဆိုရင် မိတ္တူကူးပြီး ပြင်ပါတယ်။</li>
    <li><b>Theme code:</b> <code>NXTHEME1:{…}</code> အဖြစ် ကူးပြီး တခြားသူကို ပေးနိုင်ပါတယ်။ ရလာတဲ့ code ကို "Theme code မှ ထည့်ရန်" မှာ paste လုပ်ရင် theme အသစ် ဝင်လာပါတယ်။</li>
    <li><b>Permission:</b> Platform key နဲ့ sign ထားပြီး <code>/system/app</code> မှာ preinstall လုပ်ထားလို့ <code>WRITE_SECURE_SETTINGS</code>၊ <code>MODIFY_DAY_NIGHT_MODE</code>၊ <code>SET_WALLPAPER_COMPONENT</code> တို့ကို ရပါတယ်။ Android 15 ကစပြီး data app အဖြစ် install လုပ်ရင် ဒီ permission တွေ မရတော့ပါဘူး။</li>
  </ul>

  <h3 lang="my">Theme ပြောင်းရင် လိုက်ပြောင်းတဲ့ နေရာတွေ</h3>
  <div class="tbl"><table lang="my">
    <thead><tr><th>နေရာ</th><th>ဘယ်လို လိုက်ပြောင်းလဲ</th></tr></thead>
    <tbody>
      <tr><td>Quick Settings tile</td><td>Monet အရောင်တွေကို သုံးပါတယ်။ SystemUI 0.3.1 ရဲ့ <code>NxQsColorBridge</code> က theme ပြောင်းပြီး ၁.၅ စက္ကန့်အတွင်း အရောင်ကို ချက်ချင်း ပြောင်းပေးလို့ shade ကို ပထမဆုံး ဆွဲချတဲ့အခါ အရောင်အဟောင်း မပေါ်တော့ပါ</td></tr>
      <tr><td>Settings home</td><td>NX glyph ၂၄ ခုကို pastel tile ပေါ်မှာ ပြပါတယ် (NXSettings overlay)</td></tr>
      <tr><td>Phone, Messaging, Contacts, Clock, Files, Calendar</td><td>Colour RRO တွေက <code>system_accent1_*</code> ကို ညွှန်ထားလို့ theme နဲ့အတူ လိုက်ပြောင်းပါတယ်</td></tr>
      <tr><td>NX Home, NX Volume, NX Clock dream</td><td>System accent ကို runtime မှာ ဖတ်ပါတယ်</td></tr>
      <tr><td>NX Icon</td><td>ပုံသေ pastel ပါ။ Theme နဲ့ မပြောင်းပါ (icon တွေကို ချက်ချင်း မှတ်မိနိုင်အောင် ရည်ရွယ်ပြီး ဒီလို ထားတာပါ)</td></tr>
    </tbody></table></div>

  <span class="section-no">05</span>
  <h2>Mow Mow</h2>
  <p class="col" lang="my">Mow Mow ဆိုတာ NX OS အတွက် ကိုယ်ပိုင် ဖန်တီးထားတဲ့ ဇာတ်ကောင်ပါ။ ပီချ်လိမ္မော်ရောင် tabby ကြောင်ကလေး တစ်ကောင်ဖြစ်ပါတယ်။ Mow Mow theme ရဲ့ အရောင်၊ wallpaper နဲ့ icon pack အားလုံးကို ဒီဇာတ်ကောင် တစ်ကောင်တည်းကနေ ထုတ်ထားပါတယ်။</p>
  <div class="mow">
    {{MOW_PORTRAIT}}
    <ul class="sheet" lang="my">
      <li><i style="background:#F6C69B"></i>အမွေး ပီချ်ရောင် <code>#F6C69B</code>၊ နဖူးမှာ caramel အစင်း ၃ ကြောင်း <code>#DE9459</code></li>
      <li><i style="background:#FFF6EA"></i>ခရင်မ်ရောင် နှုတ်သီး <code>#FFF6EA</code>၊ "w" ပုံ ပါးစပ်၊ နှုတ်ခမ်းမွေး တစ်ဖက်ကို ၂ ချောင်း</li>
      <li><i style="background:#F3AFBF"></i>ပန်းရောင် နားရွက်အတွင်း၊ ပါးပြင်နဲ့ အသဲပုံ နှာခေါင်း <code>#E8808F</code></li>
      <li><i style="background:#5B3A2C"></i>Outline က NX အစိမ်းအစား cocoa ညိုရောင် <code>#5B3A2C</code></li>
      <li><i style="background:#9FCDE9"></i>မိုးပြာရောင် လည်ပတ်ကြိုးနဲ့ ရွှေရောင် ခေါင်းလောင်း <code>#F2CB5B</code></li>
      <li><i style="background:#C9824C"></i>Theme seed: caramel <code>#C9824C</code></li>
    </ul>
  </div>
  <h3 lang="my">Mow Mow icon pack</h3>
  <p class="col" lang="my">Icon တိုင်းကို <code>mowmow.py</code> က NX icon တွေကနေ အလိုအလျောက် generate လုပ်ပါတယ်။ ပုံစံကို design study မှာ ရွေးခဲ့တဲ့ "ကြောင်ပုံ ပစ္စည်း" (cat-object) ကို သုံးထားပါတယ်။ App ပစ္စည်းတိုင်းက Mow Mow ကလေး ဖြစ်သွားပါတယ်: Mow Mow palette နဲ့ ပြန်ဆွဲထားပြီး NX မျက်နှာနေရာမှာ သူ့မျက်နှာ (မျက်လုံးတောက်တောက်၊ အသဲပုံ နှာခေါင်း၊ "w" ပါးစပ်၊ နှုတ်ခမ်းမွေး) ပါပါတယ်။ ပစ္စည်းရဲ့ အပေါ်မှာ နားရွက် ၂ ဖက်၊ ညာဘက်အောက်ထောင့်ကနေ အမြီး ကွေးကွေးလေး ထွက်နေပါတယ်။ မျက်နှာမပါတဲ့ Phone, Camera, Contacts တို့ကိုတော့ သီးသန့် နေရာမှာ မျက်နှာ ထည့်ပေးထားပါတယ် (ဥပမာ Phone ဆိုရင် handset ကိုယ်ထည်နဲ့ ကြောင်ကလေး ဖြစ်သွားပါတယ်)။ NX Home ရဲ့ painter ကလည်း Python ကနေ generate လုပ်ထားတဲ့ layout table တစ်ခုတည်းကို သုံးလို့ ပုံစံတူ ဆွဲပါတယ်။</p>
  <div class="mow-grid">{{MOW_CARDS}}</div>
  <ul class="lessons col" lang="my">
    <li><b>Pack ပြောင်းစနစ်:</b> NX pack နဲ့ Mow Mow pack အတွက် app တစ်ခုစီကို RRO တစ်ခုစီ (၂၅ × ၂) ထားပြီး overlay category <code>dev.nx1.iconpack</code> ထဲမှာ စုထားပါတယ်။ NX Themes က <code>setEnabledExclusiveInCategory</code> နဲ့ ပြောင်းပါတယ် (preinstall လုပ်ထားတဲ့ NX Themes မှာ <code>CHANGE_OVERLAY_PACKAGES</code> လိုပါတယ်)။</li>
    <li><b>NX Home:</b> <code>content://dev.nx1.themes.state</code> ကနေ pack ကို ဖတ်ပြီး ပြောင်းတာနဲ့ drawer ကို ချက်ချင်း ပြန်ဆွဲပါတယ်။</li>
    <li><b>Mow Mow theme:</b> Mow Mow theme ကို apply လုပ်ရင် caramel အရောင်၊ Mow Mow wallpaper (home နဲ့ lock၊ sparkle အစား ခြေရာလေးတွေ) နဲ့ Mow Mow icon pack တစ်ပြိုင်နက် ပြောင်းပါတယ်။ တခြား NX theme ကို ပြန်ရွေးရင် NX pack ကို ပြန်ပြောင်းပါတယ်။</li>
  </ul>

  <span class="section-no">06</span>
  <h2>Theme Store banner</h2>
  <p class="col" lang="my">Theme Store ရဲ့ ထိပ်ဆုံးမှာ pack တွေကို ပြတဲ့ banner carousel ရှိပါတယ်။ Mine tab ထဲမှာလည်း လက်ရှိ သုံးနေတဲ့ pack ကို သူ့ banner နဲ့ ပြပါတယ်။ Banner က user တစ်ယောက် pack တစ်ခုကို ပထမဆုံး မြင်ရတဲ့ ပုံ ဖြစ်လို့ pack ရဲ့ ဇာတ်ကောင်၊ အရောင် နဲ့ icon တွေကို တစ်ချက်ကြည့်ရုံနဲ့ သိနိုင်ရပါမယ်။</p>
  <div class="callout" lang="my"><b>စည်းမျဉ်း (N6):</b> Theme pack တိုင်းမှာ banner <b>မဖြစ်မနေ</b> ရှိရပါမယ်။ Built-in pack အသစ် ထည့်တိုင်း <code>make_banners.py</code> ထဲက <code>PACKS</code> မှာ ထည့်ပြီး banner ကို generate လုပ်ရပါမယ်။ ပြီးရင် <code>StoreArt.BANNERS</code> ထဲမှာ ချိတ်ပေးရပါမယ်။ User ကိုယ်တိုင် လုပ်တဲ့ pack တွေမှာတော့ banner မရှိနိုင်လို့ app က wallpaper ကို 16:10 အဖြစ် ဖြတ်ပြီး အစားထိုး ပြပါတယ်။ ဒါက fallback သာ ဖြစ်ပါတယ်။ ဇာတ်ကောင်ကို ဖြတ်မိနိုင်လို့ built-in pack အတွက် လက်မခံပါ။</div>

  <h3 lang="my">ဘာကြောင့် banner လိုတာလဲ</h3>
  <ul class="lessons col" lang="my">
    <li><b>ပုံစံ မတူတာ:</b> Wallpaper တွေက ဒေါင်လိုက် (9:19.5) ဖြစ်ပြီး banner ကတော့ အလျားလိုက် (16:10) ဖြစ်ပါတယ်။ ဒေါင်လိုက်ပုံကို အလိုအလျောက် ဖြတ်ရင် ဇာတ်ကောင်ရဲ့ ခေါင်း ဒါမှမဟုတ် မျက်နှာ ပြတ်သွားတတ်ပါတယ်။ Banner မှာတော့ pack တစ်ခုချင်းအတွက် focus (ဇာတ်ကောင်ရှိတဲ့ နေရာ) ကို သတ်မှတ်ပြီး ဖြတ်ပါတယ်။</li>
    <li><b>Pack ကို ပြည့်ပြည့်စုံစုံ ပြတာ:</b> Banner တစ်ခုထဲမှာ ပုံ၊ pack ရဲ့ accent အရောင် scrim နဲ့ pack ရဲ့ icon ၄ ခုကို တစ်ခါတည်း ပြပါတယ်။</li>
    <li><b>Colour pack တွေ:</b> ဇာတ်ကောင်ပုံ မပါတဲ့ pack တွေအတွက် NX တောင်ကုန်းနဲ့ mascot ကို seed အရောင်နဲ့ ပြန်ဆေးပြီး ဆွဲပါတယ်။ Mint၊ Pink၊ Butter စတဲ့ pack တွေကို အရောင်နဲ့ ခွဲခြားသိနိုင်ပါတယ်။</li>
    <li><b>Performance:</b> Banner တစ်ခုက 12–100 KB ပဲ ရှိပါတယ်။ Carousel မှာ ဒေါင်လိုက် wallpaper အပြည့်ကို decode လုပ်ပြီး ဖြတ်စရာ မလိုတော့ပါ။</li>
  </ul>

  <h3 lang="my">Banner spec</h3>
  <div class="tbl"><table lang="my">
    <thead><tr><th>အချက်</th><th>တန်ဖိုး</th></tr></thead>
    <tbody>
      <tr><td>အရွယ်အစား</td><td>1080 × 675 px (16:10)၊ WebP quality 84။ Design canvas က 1600 × 1000 ဖြစ်ပါတယ်</td></tr>
      <tr><td>ဖိုင်နာမည်</td><td><code>nx_themes/app/src/main/res/drawable-nodpi/nx_banner_&lt;pack id&gt;.webp</code></td></tr>
      <tr><td>Art</td><td>ပုံဆွဲထားတဲ့ pack: home wallpaper ကို focus (ဇာတ်ကောင်ရှိတဲ့ y နေရာ) နဲ့ zoom သတ်မှတ်ပြီး ဖြတ်ပါတယ်။ Generated pack: NX တောင်ကုန်း၊ halo နဲ့ ဇာတ်ကောင် (Mow Mow ဒါမှမဟုတ် seed အရောင်နဲ့ ဆေးထားတဲ့ NX mascot) ကို ညာဘက်မှာ ဆွဲပါတယ်</td></tr>
      <tr><td>Scrim</td><td>ဘယ်ဘက်ကနေ pack ရဲ့ ink အရောင် (88% → 58% မှာ 0)၊ အောက်ခြေမှာ အနက် (45% → 100% မှာ 45%)</td></tr>
      <tr><td>Text area</td><td>ဘယ်ဘက် 55% × အောက်ခြေ 45%။ ဒီနေရာမှာ ဇာတ်ကောင် ဒါမှမဟုတ် icon မထားရပါ</td></tr>
      <tr><td>Icon pill</td><td>ညာဘက်အောက်ထောင့်မှာ pack ရဲ့ Phone၊ Messaging၊ Camera၊ Browser icon တွေ (112 px၊ အဖြူ 32% pill)</td></tr>
      <tr><td>စာ</td><td><b>ပုံထဲမှာ စာ မထည့်ရပါ။</b> Pack နာမည် (pack ရဲ့ font နဲ့) နဲ့ ပါဝင်တဲ့ အရာတွေကို app က ဘာသာစကားအလိုက် ဆွဲပါတယ်</td></tr>
      <tr><td>Generator</td><td><code>python3 -I work/nx-theme-pro/make_banners.py [pack …]</code> (SVG → Quick Look → sips → cwebp)</td></tr>
    </tbody></table></div>

  <h3 lang="my">Banner ရဲ့ အစိတ်အပိုင်းများ</h3>
  <div class="bn-anatomy">
    <img src="{{BANNER_ANATOMY}}" alt="Naruto store banner with its text area and icon pill marked">
    <svg viewBox="0 0 1600 1000" preserveAspectRatio="none" aria-hidden="true">
      <rect x="6" y="550" width="874" height="444" rx="18" fill="none" stroke="#FFD166" stroke-width="6" stroke-dasharray="22 14"/>
      <text x="64" y="830" fill="#fff" style="font:900 84px Nunito,sans-serif">Naruto</text>
      <text x="64" y="906" fill="#fff" fill-opacity=".9" style="font:600 38px 'Nunito Sans',sans-serif">Wallpaper · icons · Clean font</text>
      <rect x="1004" y="798" width="558" height="168" rx="50" fill="none" stroke="#7FDBFF" stroke-width="6" stroke-dasharray="22 14"/>
    </svg>
  </div>
  <ul class="bn-legend" lang="my">
    <li class="t"><i></i><span style="color:var(--muted)">Text area: app က pack နာမည်နဲ့ အသေးစိတ်ကို ဆွဲတဲ့ နေရာ</span></li>
    <li class="p"><i></i><span style="color:var(--muted)">Icon pill: pack ရဲ့ icon ၄ ခု</span></li>
  </ul>

  <h3 lang="my">Built-in pack banner များ</h3>
  <p class="col" lang="my">Built-in pack {{BANNER_COUNT}} ခုလုံးမှာ banner ရှိပါပြီ။ ပုံပေါ်က နာမည်ကို ဒီစာမျက်နှာက ဆွဲထားတာပါ (app မှာလိုပဲ)။ ပုံထဲမှာ စာ မပါပါ။</p>
  <div class="banners">{{BANNER_CARDS}}</div>

  <span class="section-no">07</span>
  <h2>Pack sounds</h2>
  <p class="col" lang="my">NX Themes 2.5 ကစပြီး pack တစ်ခုကို apply လုပ်ရင် အသံတွေပါ တစ်ခါတည်း ပြောင်းပါတယ်။ ဖုန်းမြည်သံ၊ အသိပေးသံ၊ နှိုးစက်သံ နဲ့ lock၊ unlock၊ အားသွင်း၊ wireless အားသွင်း၊ battery နည်း အသံ ၅ ခု ပြောင်းပါတယ်။ အသံအားလုံးကို <code>make_pack_sounds.py</code> က synth နဲ့ ဖန်တီးထားတာပါ။ Sample နဲ့ တခြားသူ့ သီချင်း မပါပါ။ Pack တစ်ခုချင်းစီမှာ ကိုယ်ပိုင် တူရိယာ နဲ့ scale ရှိပါတယ်။ Colour pack တွေနဲ့ NX pack ကတော့ မူရင်း NX အသံ (NX Hello၊ NX Pop၊ NX Morning) ကို သုံးပါတယ်။</p>
  <div class="snds">{{SOUND_CARDS}}</div>

  <h3 lang="my">ဘယ်လို ပြောင်းလဲ</h3>
  <div class="tbl"><table lang="my">
    <thead><tr><th>အသံ</th><th>ဖိုင်</th><th>ပြောင်းပုံ</th></tr></thead>
    <tbody>
      <tr><td>ဖုန်းမြည်သံ၊ အသိပေးသံ၊ နှိုးစက်သံ</td><td><code>/product/media/audio/{ringtones,notifications,alarms}/NXP_&lt;pack&gt;_{ring,notify,alarm}.ogg</code></td><td>MediaStore က index လုပ်ထားတဲ့ item ကို <code>RingtoneManager.setActualDefaultRingtoneUri</code> နဲ့ default အဖြစ် သတ်မှတ်ပါတယ် (<code>WRITE_SETTINGS</code>)။ ချက်ချင်း သက်ရောက်ပါတယ်</td></tr>
      <tr><td>အားသွင်း၊ wireless အားသွင်း၊ battery နည်း</td><td><code>/product/media/audio/ui/nx/&lt;pack&gt;/*.ogg</code></td><td><code>Settings.Global</code> path (<code>WRITE_SECURE_SETTINGS</code>)။ အသံ ထွက်တိုင်း ပြန်ဖတ်လို့ ချက်ချင်း သက်ရောက်ပါတယ်</td></tr>
      <tr><td>Lock၊ unlock</td><td><code>/product/media/audio/ui/nx/&lt;pack&gt;/{Lock,Unlock}.ogg</code></td><td><code>Settings.Global</code> path ပါ။ SystemUI က စဖွင့်ချိန်မှာပဲ load လုပ်လို့ ဖုန်းပြန်စမှ ပြောင်းပါမယ်</td></tr>
    </tbody></table></div>
  <ul class="lessons col" lang="my">
    <li><b>Mix and match:</b> Pack စာမျက်နှာမှာ "အသံ" chip ပါပါတယ်။ အသံကိုပဲ ရွေးပြီး apply လုပ်လို့ ရသလို အသံကို ချန်ထားလို့လည်း ရပါတယ်။ Preview pager ရဲ့ နောက်ဆုံး panel မှာ အသံ ၃ ခုကို ဖွင့်နားထောင်လို့ ရပါတယ်။</li>
    <li><b>Restore:</b> Apply မလုပ်ခင် ဖုန်းမြည်သံ URI တွေနဲ့ UI path တွေကို snapshot ထဲ သိမ်းထားလို့ "Restore previous look" က အသံတွေကိုပါ ပြန်ထားပေးပါတယ်။</li>
    <li><b>အသံကျယ်မှု:</b> EBU R128 နဲ့ နှစ်ကြိမ် တိုင်းပြီး ညှိပါတယ်။ ဖုန်းမြည်သံ −13၊ အသိပေးသံ −13.5၊ နှိုးစက်သံ −14၊ UI −17 LUFS ဖြစ်ပြီး peak ကို −1 dBTP အောက်မှာ ထားပါတယ်။ NX Hello (−12.5) နဲ့ NX Pop (−13.7) နဲ့ အသံကျယ်မှု တူပါတယ်။</li>
    <li><b>Image အဟောင်း:</b> Pack ရဲ့ အသံဖိုင်တွေ မပါတဲ့ system image ပေါ်မှာ လက်ရှိ အသံတွေကို မပြောင်းဘဲ ထားပါတယ်။</li>
  </ul>

  <span class="section-no">08</span>
  <h2 lang="my">Super ထဲကို ဘယ်လို ထည့်ထားလဲ</h2>
  <div class="tbl"><table lang="my">
    <thead><tr><th>Component</th><th>နေရာ</th><th>လုပ်ဆောင်ချက်</th></tr></thead>
    <tbody>
      <tr><td>NXIdentity.apk</td><td><code>/product/overlay</code></td><td>Default wallpaper, icon mask, dream, browser, audio glyph — <b>immutable</b></td></tr>
      <tr><td>NX Themes 2.5</td><td><code>/system/app</code></td><td>Theme Store (pack ကို တစ်ချက်နှိပ်ရုံနဲ့ ပြောင်းခြင်း၊ banner carousel၊ pack sound)၊ theme ဖန်တီး/ပြင်ဆင်ခြင်း၊ NX wallpaper၊ live wallpaper</td></tr>
      <tr><td>NXIcons-*.apk ×{{RRO_COUNT}}</td><td><code>/product/overlay</code></td><td>App တစ်ခုစီရဲ့ icon (Compass အတွက် နာမည်ပါ)</td></tr>
      <tr><td>NXSettings, NXShade, NXStatusBar 0.3.0</td><td><code>/product/overlay</code></td><td>Settings glyph တွေ၊ Wallpaper row ကို NX Themes ဆီ ညွှန်ခြင်း၊ QS ထောင့်ကွေး၊ Wi-Fi/volume/QS tile/footer glyph တွေ</td></tr>
      <tr><td>NX Home 0.18.3</td><td><code>/product/app</code></td><td>Launcher ထဲက NX icon တွေ</td></tr>
      <tr><td>NX Quickstep 0.13.3</td><td><code>/system/app</code></td><td>NX Recents, volume panel, NX1 hub (Themes row က NX Themes app ကို ဖွင့်ပါတယ်)</td></tr>
      <tr><td>SystemUI 0.3.2</td><td><code>/system_ext/priv-app</code></td><td>QS အရောင် bridge, flashlight fix</td></tr>
    </tbody></table></div>
  <div class="callout" lang="my"><b>သင်ခန်းစာ:</b> <code>config.xml</code> ထဲမှာ immutable overlay တွေကို mutable overlay အားလုံးရဲ့ အရှေ့မှာ ထားရပါမယ်။ ဒီ rule ကို ချိုးဖောက်ခဲ့လို့ zygote crash ဖြစ်ပြီး boot loop ဖြစ်ခဲ့ပါတယ်။ အခု build script မှာ ဒီ rule ကို စစ်ပေးတဲ့ <code>check_overlay_order</code> ပါပါတယ်။</div>

  <span class="section-no">09</span>
  <h2 lang="my">နောက်ထပ် လုပ်စရာများ (ပြန်လည်စစ်ဆေးမှု)</h2>
  <div class="tbl"><table lang="my">
    <thead><tr><th>အပိုင်း</th><th>အခြေအနေ</th><th>မှတ်ချက်</th></tr></thead>
    <tbody>
      <tr><td>QS tile glyph (Bluetooth, Data, Cast, Modes, Airplane, Rotate, Flashlight, Battery saver …)</td><td class="ok">ပြီးပြီ</td><td>Tile glyph ၂၇ ခု + footer/cast/edit/wallet glyph ၈ ခု (<code>qs_glyphs.py</code>)။ Tile glyph တွေကို animated-vector အဖြစ်ပဲ ထားထားပါတယ်။ Super ထဲ ထည့်ထားပြီး ဖုန်းမှာ resource resolve ဖြစ်တာ စစ်ပြီးပါပြီ။ ဖုန်းမှာ ဘယ်လို ပေါ်လဲ (မျက်လုံးနဲ့) မစစ်ရသေးပါ</td></tr>
      <tr><td>Status bar signal / R / vibrate</td><td class="no">တစ်စိတ်တစ်ပိုင်း</td><td>Signal bar တွေက အစွန်းလုံးပြီးသားမို့ N2 နဲ့ ကိုက်ပါတယ်။ Roaming "R" နဲ့ vibrate icon ကတော့ stock အတိုင်းပါ</td></tr>
      <tr><td>Notification small icon</td><td class="no">မလုပ်ရသေး</td><td>App တစ်ခုချင်းစီက ပို့တဲ့ icon တွေမို့ RRO တစ်ခုတည်းနဲ့ မပြောင်းနိုင်ပါ</td></tr>
      <tr><td>Lock screen wallpaper လိုက်ပြောင်းခြင်း</td><td class="ok">ပြီးပြီ</td><td>NX Themes က home နဲ့ lock ကို သီးခြားစီ ဆွဲပါတယ်</td></tr>
      <tr><td>NX wallpaper collection</td><td class="ok">ပြီးပြီ</td><td>NX Themes ထဲမှာ ပါပြီး <code>SET_WALLPAPER</code> ကို ကိုင်တွယ်ပါတယ်</td></tr>
      <tr><td>NX live wallpaper</td><td class="ok">ပြီးပြီ</td><td>NX Hills (live)</td></tr>
      <tr><td>Wallpapers, Live Wallpaper Picker icon</td><td class="ok">ပြီးပြီ</td><td>Icon RRO နဲ့ ပြောင်းထားပါတယ်</td></tr>
      <tr><td>Gallery3D wallpaper</td><td class="ok">ပြီးပြီ</td><td>Super ထဲက component override နဲ့ ဖျောက်ထားပါတယ်</td></tr>
      <tr><td>Files icon</td><td class="ok">ပြီးပြီ</td><td>DocumentsUI ကို overlayable patch လုပ်ပြီး Files RRO နဲ့ ပြောင်းထားပါတယ်</td></tr>
      <tr><td>Theme Store banner</td><td class="ok">ပြီးပြီ</td><td>Built-in pack {{BANNER_COUNT}} ခုလုံးမှာ banner ရှိပါတယ်။ NX Themes 2.1 ရဲ့ carousel နဲ့ Mine tab ကို ဖုန်းမှာ စစ်ပြီးပါပြီ။ mandalay နဲ့ Bagan ကိုလည်း banner gallery ထဲ ထည့်ထားပါတယ်</td></tr>
      <tr><td>Pack sounds</td><td class="no">flash ပြီးမှ စစ်ရန်</td><td>Pack ၇ ခုရဲ့ အသံ ၅၆ ခုကို super ထဲ ထည့်ပြီးပါပြီ။ ဖုန်းမှာ ဖုန်းမြည်သံ၊ အသိပေးသံ၊ နှိုးစက်သံ ပြောင်းတာ၊ ဖွင့်နားထောင်တာနဲ့ အသံ chip တစ်ခုတည်း apply လုပ်တာကို စစ်ပြီးပါပြီ (စမ်းသပ်ဖို့ shared storage ထဲ ကူးထားတဲ့ ဖိုင်တွေနဲ့)။ UI အသံ ၅ ခုကိုတော့ flash ပြီးမှ စစ်ရပါမယ်</td></tr>
      <tr><td>Identity</td><td class="ok">ပြီးပြီ</td><td>Settings ထဲက NX1 row မှာ "NX OS 1.2" လို့ ပြပါပြီ</td></tr>
    </tbody></table></div>

  <section id="mandalay">
    <span class="section-no">10</span>
    <h2>mandalay</h2>
    <p class="col" lang="my">မန္တလေးနန်းမြို့ရိုး၊ ကျုံးနဲ့ အဆင့်ဆင့် ပြာသာဒ်အမိုးတွေကို Home အတွက် မနက်ခင်း၊ Lock အတွက် လရောင်နဲ့ ရေးဆွဲထားပါတယ်။ Clock ရဲ့ ကြေးဝါရောင်ထောင့်အဆင်က သစ်ပန်းပုလက်ရာကို ယူထားပြီး Files icon မှာ ပုရပိုက်ရဲ့ အလွှာတွေကို သုံးထားပါတယ်။ <a href="https://www.cambridge.org/core/journals/bulletin-of-the-school-of-oriental-and-african-studies/article/abs/reconstruction-of-mandalay-palace-an-interim-report-on-aspects-of-design/28615271E5A165CF4181154481D95343">နန်းတော်ဗိသုကာ သုတေသန</a> · <a href="https://www.metmuseum.org/art/collection/search/744940">The Met ရှိ ကုန်းဘောင်ခေတ် ပုရပိုက်</a></p>
    <p class="col heritage-palette" lang="my">Soft palette အတွက် အုတ်နီ <code>#8B332B</code>၊ ပန်းချီနဲ့ icon တွေအတွက် ကြေးဝါ <code>#D5AB62</code>၊ ကျုံးစိမ်းပြာ <code>#234147</code> နဲ့ ဆင်စွယ် <code>#F6EDD9</code> ကို သုံးထားပါတယ်။</p>
    <div class="walls">{{MANDALAY_WALLS}}</div>
    <div class="mow-grid">{{MANDALAY_ICONS}}</div>
    <p class="col" lang="my">NX Themes 2.2 မှာ 1080 × 675 Theme Store banner နဲ့ 841 × 1870 static wallpaper နှစ်ပုံ ပါပါတယ်။ NX Home 0.18.10 မှာ app နဲ့ fallback icon ၂၈ မျိုး၊ Theme ID အလိုက် ပြောင်းတဲ့ Clock widget ပါပါတယ်။ <code>MANDALAY-THEME-CONCEPT.txt</code> မှာ မူရင်း preview နဲ့ သမိုင်းကိုးကားချက်တွေ စုထားပါတယ်။</p>
    <h3 lang="my">NX1 စစ်ဆေးချက် · 2026-11-25</h3>
    <div class="tbl"><table lang="my">
      <thead><tr><th>အပိုင်း</th><th>စစ်ဆေးရလဒ်</th></tr></thead>
      <tbody>
        <tr><td>Theme နဲ့ Home</td><td>NX1 Android 17 မှာ <code>mandalay</code> theme နဲ့ icon pack active ဖြစ်ပါတယ်။ Home မှာ ကြေးဝါအနားသတ် Clock နဲ့ icon အသစ်တွေ ပေါ်တာ စစ်ပြီးပါပြီ။ System palette <code>#8B332B</code> သက်ရောက်ပါတယ်။</td></tr>
        <tr><td>Home နဲ့ Lock wallpaper</td><td>Android WallpaperManager က static Home ID 54 နဲ့ static Lock ID 55 ကို သီးခြား မှတ်တမ်းတင်ပါတယ်။</td></tr>
        <tr><td>System app icons</td><td>Mandalay icon overlay (RRO) ၂၅ ခုကို local system image ထဲ ထည့်ပြီး စစ်ထားပါတယ်။ စမ်းသပ်ထားတဲ့ NX1 build မှာ မှတ်ပုံတင်ထားတဲ့ Mandalay RRO အရေအတွက် 0/25 ဖြစ်ပါတယ်။ Mandalay icon ပုံစံကို NX Home မှာ တွေ့ရပါတယ်။</td></tr>
        <tr><td>NX Home tests</td><td><code>fvm flutter test --no-pub</code> စမ်းသပ်ချက် ၆၀ အောင်ပါတယ်။</td></tr>
      </tbody>
    </table></div>
  </section>

  <section id="bagan">
    <span class="section-no">11</span>
    <h2>Bagan</h2>
    <p class="col" lang="my">Home wallpaper မှာ ပုဂံမြို့ဟောင်း နန်းတော်တူးဖော်ရာက အုတ်အခြေခံပုံစံနဲ့ ဓမ္မရံကြီးကို မှီငြမ်းထားတဲ့ မနက်ခင်းရှုခင်း ပါပါတယ်။ Lock wallpaper မှာ အာနန္ဒာကို မှီငြမ်းထားတဲ့ ဆည်းဆာရှုခင်းကို သုံးထားပါတယ်။ Clock နဲ့ Files icon ရဲ့ အနားသတ်တွေက ပုဂံအုတ်စီပုံကို ယူထားပါတယ်။ <a href="https://whc.unesco.org/document/166328">ပုဂံ ရှေးဟောင်းသုတေသန တင်သွင်းစာတမ်း</a></p>
    <p class="col heritage-palette" lang="my">Soft palette အတွက် အုတ်နီ <code>#A64C34</code>၊ နောက်ခံပန်းချီနဲ့ icon တွေအတွက် သဲရွှေ <code>#D7AD63</code>၊ မိုးပြာရင့် <code>#26343C</code> နဲ့ ဆင်စွယ် <code>#F5E8D0</code> ကို သုံးထားပါတယ်။</p>
    <div class="walls">{{BAGAN_WALLS}}</div>
    <div class="mow-grid">{{BAGAN_ICONS}}</div>
    <p class="col" lang="my">NX Themes 2.4 မှာ 1080 × 675 Store banner၊ မနက်ခင်းအလင်းနဲ့ မြူ ဖြည်းဖြည်းရွေ့တဲ့ Home Live Wallpaper၊ 841 × 1870 static Lock wallpaper ပါပါတယ်။ NX Home 0.18.11 မှာ app နဲ့ fallback icon ၂၈ မျိုး၊ အုတ်စီအနားသတ် Clock widget ပါပါတယ်။ ဒီဇိုင်းနဲ့ ကိုးကားချက်တွေကို <code>BAGAN-THEME-CONCEPT.txt</code> မှာ စုထားပါတယ်။</p>
    <h3 lang="my">NX1 စစ်ဆေးချက် · 2026-11-25</h3>
    <div class="tbl"><table lang="my">
      <thead><tr><th>အပိုင်း</th><th>စစ်ဆေးရလဒ်</th></tr></thead>
      <tbody>
        <tr><td>Home Live Wallpaper</td><td>NX1 Android 17 မှာ <code>BaganLiveWallpaper</code> က Home ကို သီးသန့်ပြပေးနေပါတယ်။ Android က Home ID 59 ကို <code>SET_LIVE</code> အဖြစ် မှတ်တမ်းတင်ပါတယ်။</td></tr>
        <tr><td>Lock wallpaper</td><td>အာနန္ဒာဆည်းဆာပုံကို Lock သီးသန့် <code>SET_STATIC</code> ID 58 အဖြစ် မှတ်တမ်းတင်ပါတယ်။</td></tr>
        <tr><td>Clock၊ palette နဲ့ icon</td><td>NX Home မှာ Bagan Clock နဲ့ icon အသစ်တွေ ပေါ်ပါတယ်။ Android theme seed <code>#A64C34</code> သက်ရောက်ပါတယ်။ FVM စမ်းသပ်ချက် ၆၁ ခု အောင်ပါတယ်။</td></tr>
        <tr><td>System app icons</td><td>Bagan system icon overlay ၂၅ ခုကို local firmware image ထဲ ထည့်ပြီး စစ်ထားပါတယ်။ လက်ရှိ NX1 firmware မှာ Bagan RRO မှတ်ပုံတင်မှု 0/25 ဖြစ်ပါတယ်။</td></tr>
      </tbody>
    </table></div>
  </section>

  <footer>
    <p>Sources: <code>nx_home/lib/nx_icons.dart</code>, <code>work/nx-home-icons/nxicons.py</code>, <code>work/nx-home-icons/build_icon_overlays.py</code>, <code>nx_quickstep/…/NxThemesActivity.kt</code>, <code>work/nx-identity/overlay</code>, <code>work/nx-system/build_nx_system.py</code>, <code>work/nx-home-icons/NX-ICON-COVERAGE.md</code>, <code>work/nx-theme-pro/make_banners.py</code>, <code>work/nx-sounds/make_pack_sounds.py</code>, <code>nx_themes/…/SoundPacks.kt</code>, <code>nx_themes/…/StoreArt.kt</code>. Generated by <code>work/nx-theme-pro/build_whitepaper.py</code>.</p>
  </footer>
</main>

<script>
// The NX Themes wallpaper generator (NxThemesActivity.nxWallpaper), redrawn for each palette.
(function(){
  function rgb(h){h=h.replace('#','');return[parseInt(h.slice(0,2),16),parseInt(h.slice(2,4),16),parseInt(h.slice(4,6),16)]}
  function blend(a,b,t){return'rgb('+a.map(function(v,i){return Math.round(v+(b[i]-v)*t)}).join(',')+')'}
  document.querySelectorAll('canvas.hill').forEach(function(cv){
    var g=cv.getContext('2d'),w=cv.width,h=cv.height,base=rgb(cv.dataset.card),ink=rgb(cv.dataset.ink),white=[255,255,255];
    var grad=g.createLinearGradient(0,0,0,h);grad.addColorStop(0,blend(base,white,.55));grad.addColorStop(1,blend(base,base,0));
    g.fillStyle=grad;g.fillRect(0,0,w,h);
    function hill(top,lift,col){g.fillStyle=col;g.beginPath();g.moveTo(0,h*top);
      g.bezierCurveTo(w*.3,h*(top-lift),w*.65,h*(top+lift),w,h*(top-lift*.4));g.lineTo(w,h);g.lineTo(0,h);g.closePath();g.fill()}
    hill(.78,.05,blend(base,ink,.18));hill(.86,.04,blend(base,ink,.32));
    g.fillStyle=blend(white,ink,.25);
    [[.18,.22],[.82,.30],[.70,.12],[.30,.48]].forEach(function(p,i){
      var x=w*p[0],y=h*p[1],r=w*(i%2===0?.012:.008);g.beginPath();g.moveTo(x,y-r*2);g.quadraticCurveTo(x,y,x+r*2,y);
      g.quadraticCurveTo(x,y,x,y+r*2);g.quadraticCurveTo(x,y,x-r*2,y);g.quadraticCurveTo(x,y,x,y-r*2);g.closePath();g.fill()});
  });
})();
</script>
'''

if __name__ == "__main__":
    print(build())

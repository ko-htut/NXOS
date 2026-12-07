"""Builds a .nxtheme theme pack (format v1, read by NX Themes' DataPacks.kt).

A pack is a zip of data only:
    manifest.json, banner.webp, wallpaper/home.webp, wallpaper/lock.webp, [sounds/ring.ogg, notify.ogg, alarm.ogg]

System icons, UI sounds, haptics and fonts come from the image's libraries by id (iconPack, uiSounds, haptics, font).

Export a built-in pack's art and sounds under a new id (also how built-ins will become data packs later):
    python3 -I make_nxtheme.py --from luffy --id sea_lab --name "Sea Lab" --name-my "ပင်လယ် Lab" --seed "#2E6FA8"
Or give the files yourself:
    python3 -I make_nxtheme.py --id sakura --name Sakura --seed "#C95A7A" --banner b.webp --home h.webp --lock l.webp \
        [--ring r.ogg --notify n.ogg --alarm a.ogg] [--icons nx --ui-sounds mowmow --font soft --clock round]
        [--icons-dir DIR (<kind>.png) | --tint-nx-icons] [--live live.json | --live-preset sea|sakura|night|rain]
        [--tags anime,dark] [--description "…" --description-my "…"]   (NX Themes 2.15: store search and pack page)

Install on the phone (adb):  adb shell content write --uri content://dev.nx1.themes.packs/import < out/nxtheme/<id>.nxtheme
Or open the file from Files / the Theme Store's "Add a theme pack file".
"""
import argparse
import json
import re
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
RES = ROOT / "nx_themes/app/src/main/res/drawable-nodpi"
SOUNDS = ROOT / "work/nx-sounds/out/packs"
OUT = HERE / "out" / "nxtheme"

# Library ids NX Themes knows (IconPacks / SoundPacks, FontStyles, LockClocks).
PACKS = ["nx", "mowmow", "naruto", "erosensi", "rouge", "panda", "mandalay", "bagan", "luffy", "cypher"]
FONTS = ["default", "soft", "classic", "script", "clean"]
CLOCKS = ["round", "chubby", "dash", "light", "elegant", "royal", "calm", "tech"]
STYLES = ["TONAL_SPOT", "VIBRANT", "EXPRESSIVE", "SPRITZ"]


ICON_KINDS = ["phone", "messaging", "camera", "settings", "files", "gallery", "clock", "calendar", "contacts", "search",
              "browser", "calculator", "recorder", "compass", "remote", "themes", "generic", "keyboard", "wallpaper",
              "live_wallpaper", "sim"]  # DataPacks.ICON_KINDS


def _mix(a, b, t):
    a, b = [int(a[i:i + 2], 16) for i in (1, 3, 5)], [int(b[i:i + 2], 16) for i in (1, 3, 5)]
    return "#" + "".join(f"{round(x + (y - x) * t):02X}" for x, y in zip(a, b))


def tinted_nx_icons(seed, work):
    """The NX icon family (nxicons.py SVGs) recoloured to the pack seed, rendered to 432 px PNGs with Quick Look."""
    import shutil
    import subprocess
    work = Path(work)
    shutil.rmtree(work, ignore_errors=True)
    (work / "svg").mkdir(parents=True)
    subprocess.run([sys.executable, "-I", str(ROOT / "work/nx-home-icons/nxicons.py"), "--svg", str(work / "svg")],
                   check=True, capture_output=True)
    swap = {"#35594D": _mix(seed, "#000000", .45), "#B9E4CF": _mix(seed, "#FFFFFF", .62),
            "#F3F7F4": _mix(seed, "#FFFFFF", .9), "#85BEA6": _mix(seed, "#FFFFFF", .35),
            "#80B6A4": _mix(seed, "#FFFFFF", .35), "#79ADAF": _mix(seed, "#FFFFFF", .3)}
    # Quick Look renders on opaque white; cut the corners away with the NX squircle as an alpha mask.
    squircle = "M54,0 C9,0 0,9 0,54 C0,99 9,108 54,108 C99,108 108,99 108,54 C108,9 99,0 54,0 Z"
    mask = work / "svg" / "mask.svg"
    mask.write_text('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="432" height="432">'
                    f'<rect width="108" height="108" fill="#000"/><path fill="#FFF" d="{squircle}"/></svg>')
    subprocess.run(["qlmanage", "-t", "-s", "432", "-o", str(work), str(mask)], check=True, capture_output=True)
    out = {}
    for kind in ICON_KINDS:
        if kind == "generic":
            continue  # nxicons.py draws generic per variant; the pack leaves it to its library
        svg = work / "svg" / f"{kind}.svg"
        if not svg.exists():
            continue
        text = svg.read_text().replace('width="216" height="216"', 'width="432" height="432"')
        for old, new in swap.items():
            text = text.replace(old, new)
        svg.write_text(text)
        subprocess.run(["qlmanage", "-t", "-s", "432", "-o", str(work), str(svg)], check=True, capture_output=True)
        png = work / f"{kind}.png"
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(work / f"{kind}.svg.png"), "-i", str(work / "mask.svg.png"),
                        "-filter_complex", "[0]format=rgba[c];[1]format=gray[m];[c][m]alphamerge", str(png)], check=True)
        out[f"icons/{kind}.png"] = png
    return out


# live.json presets (PackLiveWallpaper.kt documents the format).
LIVE_PRESETS = {
    "sea": [{"type": "twinkle", "shape": "star", "count": 11, "area": [0, .63, 1, .82], "color": "#FFFFFF", "size": .009, "period": 2.6},
            {"type": "drift", "shape": "bird", "count": 2, "area": [0, .40, 1, .50], "color": "#3B4A5A", "size": .03, "period": 34}],
    "sakura": [{"type": "fall", "shape": "petal", "count": 16, "area": [0, 0, 1, 1], "color": "#F4B6C8", "size": .011, "period": 11}],
    "night": [{"type": "twinkle", "shape": "star", "count": 18, "area": [0, 0, 1, .45], "color": "#FFF6D8", "size": .007, "period": 3.2},
              {"type": "rise", "shape": "dot", "count": 10, "area": [0, .55, 1, 1], "color": "#FFE9A0", "alpha": .8, "size": .005, "period": 8}],
    "rain": [{"type": "rain", "count": 46, "area": [0, 0, 1, 1], "color": "#C8D8EA", "alpha": .7, "size": .035, "period": 1.1}],
}


def from_builtin(pack):
    files = {"banner.webp": RES / f"nx_banner_{pack}.webp",
             "wallpaper/home.webp": RES / f"nx_{pack}_home.webp",
             "wallpaper/lock.webp": RES / f"nx_{pack}_lock.webp"}
    for name, kind in (("ring", "ringtones"), ("notify", "notifications"), ("alarm", "alarms")):
        f = SOUNDS / kind / f"NXP_{pack}_{name}.ogg"
        if f.exists():
            files[f"sounds/{name}.ogg"] = f
    return files


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--id", required=True)
    ap.add_argument("--name", required=True)
    ap.add_argument("--name-my")
    ap.add_argument("--seed", required=True)
    ap.add_argument("--style", default="TONAL_SPOT", choices=STYLES)
    ap.add_argument("--dark", choices=["true", "false"])
    ap.add_argument("--from", dest="source", choices=PACKS, help="take art and sounds from this built-in pack")
    ap.add_argument("--banner"); ap.add_argument("--home"); ap.add_argument("--lock")
    ap.add_argument("--ring"); ap.add_argument("--notify"); ap.add_argument("--alarm")
    ap.add_argument("--icons", choices=PACKS + ["keep"], help="library pack for system icons (and NX Home kinds the pack lacks)")
    ap.add_argument("--icons-dir", help="NX Home icons: <kind>.png files (square PNG, <= 1024 px)")
    ap.add_argument("--tint-nx-icons", action="store_true", help="NX Home icons: the NX family recoloured to --seed")
    ap.add_argument("--ui-sounds", choices=PACKS + ["keep"])
    ap.add_argument("--haptics", choices=PACKS + ["keep"])
    ap.add_argument("--font", default="keep", choices=FONTS + ["keep"])
    ap.add_argument("--clock", default="round", choices=CLOCKS + ["keep"])
    ap.add_argument("--live", help="wallpaper/live.json to include")
    ap.add_argument("--live-preset", choices=sorted(LIVE_PRESETS), help="a ready-made live.json")
    ap.add_argument("--version", type=int, default=1)
    ap.add_argument("--author", default="NX")
    # NX Themes 2.15: store categories and search (anime, myanmar, cute, dark, elegant, colour, or your own words).
    ap.add_argument("--tags", default="", help="comma-separated tags, e.g. anime,dark (at most 8)")
    ap.add_argument("--description", help="one or two sentences for the pack page (English)")
    ap.add_argument("--description-my", help="the same in Burmese")
    a = ap.parse_args()

    if not re.fullmatch(r"[a-z0-9_]{2,24}", a.id):
        ap.error("--id: 2-24 of a-z, 0-9, _")
    tags = [t.strip().lower() for t in a.tags.split(",") if t.strip()]
    bad = [t for t in tags if not re.fullmatch(r"[a-z0-9_-]{1,24}", t)]
    if bad or len(tags) > 8:
        ap.error("--tags: at most 8 tags of a-z, 0-9, _ and -")
    if not re.fullmatch(r"#[0-9A-Fa-f]{6}", a.seed):
        ap.error("--seed: #RRGGBB")

    files = from_builtin(a.source) if a.source else {}
    for key, name in (("banner", "banner.webp"), ("home", "wallpaper/home.webp"), ("lock", "wallpaper/lock.webp"),
                      ("ring", "sounds/ring.ogg"), ("notify", "sounds/notify.ogg"), ("alarm", "sounds/alarm.ogg")):
        if getattr(a, key):
            files[name] = Path(getattr(a, key))
    if a.tint_nx_icons:
        files.update(tinted_nx_icons(a.seed, OUT / f".icons-{a.id}"))
    if a.icons_dir:
        for kind in ICON_KINDS:
            f = Path(a.icons_dir) / f"{kind}.png"
            if f.exists():
                files[f"icons/{kind}.png"] = f
    for name in ("banner.webp", "wallpaper/home.webp", "wallpaper/lock.webp"):
        if name not in files or not files[name].exists():
            ap.error(f"{name} is required (give --{name.split('/')[-1].split('.')[0]} or --from)")

    library = a.source or "keep"
    manifest = {
        "format": "nxtheme", "v": 1, "id": a.id, "version": a.version, "author": a.author,
        "name": {"en": a.name, **({"my": a.name_my} if a.name_my else {})},
        "seed": a.seed.upper(), "style": a.style, "dark": None if a.dark is None else a.dark == "true",
        "iconPack": a.icons or library, "font": a.font, "clock": a.clock,
        "uiSounds": a.ui_sounds or library, "haptics": a.haptics or a.ui_sounds or library,
    }
    # Optional fields (NX Themes 2.15); older NX Themes ignore them.
    if tags:
        manifest["tags"] = tags
    if a.description or a.description_my:
        manifest["description"] = {**({"en": a.description} if a.description else {}),
                                   **({"my": a.description_my} if a.description_my else {})}
    OUT.mkdir(parents=True, exist_ok=True)
    out = OUT / f"{a.id}.nxtheme"
    with zipfile.ZipFile(out, "w") as z:
        z.writestr("manifest.json", json.dumps(manifest, ensure_ascii=False, indent=1))
        if a.live_preset:
            z.writestr("wallpaper/live.json", json.dumps({"effects": LIVE_PRESETS[a.live_preset]}, indent=1))
        elif a.live:
            json.loads(Path(a.live).read_text())  # fail early on bad JSON
            z.write(a.live, "wallpaper/live.json")
        for name, src in sorted(files.items()):
            # webp and ogg are already compressed.
            z.write(src, name, compress_type=zipfile.ZIP_STORED)
    print(f"{out}  {out.stat().st_size // 1024} KB  {sorted(files)}")


if __name__ == "__main__":
    main()

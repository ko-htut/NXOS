"""Builds a .nxtheme theme pack (format v1, read by NX Themes' DataPacks.kt).

A pack is a zip of data only:
    manifest.json, banner.webp, wallpaper/home.webp, wallpaper/lock.webp, [sounds/ring.ogg, notify.ogg, alarm.ogg]

System icons, UI sounds, haptics and fonts come from the image's libraries by id (iconPack, uiSounds, haptics, font).

Export a built-in pack's art and sounds under a new id (also how built-ins will become data packs later):
    python3 -I make_nxtheme.py --from luffy --id sea_lab --name "Sea Lab" --name-my "ပင်လယ် Lab" --seed "#2E6FA8"
Or give the files yourself:
    python3 -I make_nxtheme.py --id sakura --name Sakura --seed "#C95A7A" --banner b.webp --home h.webp --lock l.webp \
        [--ring r.ogg --notify n.ogg --alarm a.ogg] [--icons nx --ui-sounds mowmow --font soft --clock round]

Install on the phone (adb):  adb shell content write --uri content://dev.nx1.themes.packs/import < out/nxtheme/<id>.nxtheme
Or open the file from Files / the Theme Store's "Add a theme pack file".
"""
import argparse
import json
import re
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
    ap.add_argument("--icons", choices=PACKS + ["keep"])
    ap.add_argument("--ui-sounds", choices=PACKS + ["keep"])
    ap.add_argument("--haptics", choices=PACKS + ["keep"])
    ap.add_argument("--font", default="keep", choices=FONTS + ["keep"])
    ap.add_argument("--clock", default="round", choices=CLOCKS + ["keep"])
    ap.add_argument("--version", type=int, default=1)
    ap.add_argument("--author", default="NX")
    a = ap.parse_args()

    if not re.fullmatch(r"[a-z0-9_]{2,24}", a.id):
        ap.error("--id: 2-24 of a-z, 0-9, _")
    if not re.fullmatch(r"#[0-9A-Fa-f]{6}", a.seed):
        ap.error("--seed: #RRGGBB")

    files = from_builtin(a.source) if a.source else {}
    for key, name in (("banner", "banner.webp"), ("home", "wallpaper/home.webp"), ("lock", "wallpaper/lock.webp"),
                      ("ring", "sounds/ring.ogg"), ("notify", "sounds/notify.ogg"), ("alarm", "sounds/alarm.ogg")):
        if getattr(a, key):
            files[name] = Path(getattr(a, key))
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
    OUT.mkdir(parents=True, exist_ok=True)
    out = OUT / f"{a.id}.nxtheme"
    with zipfile.ZipFile(out, "w") as z:
        z.writestr("manifest.json", json.dumps(manifest, ensure_ascii=False, indent=1))
        for name, src in sorted(files.items()):
            # webp and ogg are already compressed.
            z.write(src, name, compress_type=zipfile.ZIP_STORED)
    print(f"{out}  {out.stat().st_size // 1024} KB  {sorted(files)}")


if __name__ == "__main__":
    main()

"""NX Theme Store banners: one 16:10 banner per built-in theme pack.

Banner spec (also in the white paper, "Theme Store banner"):
  * 1080 x 675 px WebP (16:10), shipped as nx_themes res/drawable-nodpi/nx_banner_<pack id>.webp
  * art fills the frame; for illustrated packs the pack's home wallpaper is cropped around its subject
    (FOCUS below), for generated packs NX hills and the pack's character are drawn for the landscape frame
  * a left-to-right scrim in the pack's accent keeps the text area readable: the left 55% x bottom 45% is the
    TEXT AREA, where the store draws the pack name (in the pack font) and its contents, localised
  * the pack's four icons sit on a frosted pill in the bottom-right corner (outside the text area)
  * no baked text: names are drawn by the app so they follow the language and the pack font

Rendering: SVG -> PNG with macOS Quick Look (qlmanage), cropped with sips, encoded with cwebp.

    python3 -I make_banners.py      # -> nx_themes/app/src/main/res/drawable-nodpi/nx_banner_*.webp + out/banners/*.png
"""
import colorsys
import os
import re
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "work", "nx-home-icons"))
import nxicons  # noqa: E402

RES = os.path.join(ROOT, "nx_themes", "app", "src", "main", "res", "drawable-nodpi")
OUT = os.path.join(HERE, "out", "banners")
W, H = 1600, 1000          # design canvas (16:10); exported at 1080 x 675
FINAL = (1080, 675)

# pack id: (seed, illustrated art name or None, focus y (0..1 of the art), zoom, icon kind prefix, character)
PACKS = {
    "naruto": ("#D9692B", "naruto", .70, 1.0, "naruto_", None),
    "erosensi": ("#66518F", "erosensi", .58, 1.05, "erosensi_", None),
    "rouge": ("#8B315A", "rouge", .64, 1.0, "rouge_", None),
    "panda": ("#346D59", "panda", .62, 1.1, "panda_", None),
    "mandalay": ("#8B332B", "mandalay", .52, 1.0, "mandalay_", None),
    "bagan": ("#A64C34", "bagan", .56, 1.0, "bagan_", None),
    "luffy": ("#C8362C", "luffy", .71, 1.0, "luffy_", None),
    "cypher": ("#1FA866", "cypher", .66, 1.0, "cypher_", None),
    "mowmow": ("#C9824C", None, 0, 1, "mow_", "mow_mascot"),
    "nx": ("#216B48", None, 0, 1, "", "mascot"),
    "mint": ("#2F9E7A", None, 0, 1, "", "mascot"),
    "lavender": ("#6E5BB8", None, 0, 1, "", "mascot"),
    "peach": ("#D9774A", None, 0, 1, "", "mascot"),
    "pink": ("#C9587F", None, 0, 1, "", "mascot"),
    "sky": ("#3E84C0", None, 0, 1, "", "mascot"),
    "butter": ("#B88A12", None, 0, 1, "", "mascot"),
}
ICONS = ["phone", "messaging", "camera", "browser"]
# Packs whose icons are drawn for a dark adaptive-icon paper (build_icon_overlays.py PACKS).
DARK_ICON_PAPER = {"cypher": "#0B1410"}


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def hexc(c):
    return "#%02X%02X%02X" % tuple(max(0, min(255, int(v))) for v in c)


def blend(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def card_ink(seed):
    s = rgb(seed)
    card = blend(s, (255, 255, 255), .84)
    lum = (0.2126 * s[0] + 0.7152 * s[1] + 0.0722 * s[2]) / 255
    ink = blend(s, (0, 0, 0), .45) if lum > .72 else s
    return card, ink


def icon(kind, x, y, size):
    s = nxicons.svg(kind)
    s = re.sub(r'<svg ([^>]*?) width="216" height="216"', rf'<svg \1 x="{x}" y="{y}" width="{size}" height="{size}"', s, count=1)
    return s


# Character size on the banner: the icon glyph fills only part of its 108-unit box, so size the box to the halo.
CHAR_SIZE = {"mascot": 900, "mow_mascot": 760}
# The NX mascot's own mint palette, re-tinted to the seed on colour packs so each banner reads as its pack.
MASCOT_MINT = {"#B9E4CF": .62, "#85BEA6": .30}
MASCOT_LINE = "#35594D"


def tint_mascot(svg, seed):
    s = rgb(seed)
    for mint, t in MASCOT_MINT.items():
        svg = svg.replace(mint, hexc(blend(s, (255, 255, 255), t)))
    return svg.replace(MASCOT_LINE, hexc(blend(s, (0, 0, 0), .55)))


def generated_art(pack, card, ink, character, seed):
    sky_top = hexc(blend(card, (255, 255, 255), .3))
    back = hexc(blend(card, ink, .2))
    front = hexc(blend(card, ink, .36))
    spark = hexc(blend((255, 255, 255), ink, .3))
    sparks = "".join(
        f'<path fill="{spark}" d="M{x},{y - r * 2} Q{x},{y} {x + r * 2},{y} Q{x},{y} {x},{y + r * 2} Q{x},{y} {x - r * 2},{y} Q{x},{y} {x},{y - r * 2} Z"/>'
        for x, y, r in ((180, 160, 16), (560, 110, 10), (1490, 150, 14), (900, 90, 9), (300, 380, 8)))
    halo = hexc(blend(card, ink, .1))
    size = CHAR_SIZE[character]
    char = icon(character, 1180 - size // 2, 440 - size // 2, size)
    # The character icon carries its own paper squircle; drop it so the character stands on the art.
    char = re.sub(r'<path fill="#F3F7F4" d="M54,0[^"]*"/>', "", char)
    if character == "mascot" and pack != "nx":
        char = tint_mascot(char, seed)
    return (f'<defs><linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{sky_top}"/>'
            f'<stop offset="1" stop-color="{hexc(card)}"/></linearGradient></defs>'
            f'<rect width="{W}" height="{H}" fill="url(#sky)"/>{sparks}'
            f'<ellipse cx="1180" cy="440" rx="330" ry="300" fill="{halo}"/>'
            f'<path fill="{back}" d="M0,720 C480,640 1040,800 1600,690 L1600,1000 L0,1000 Z"/>'
            f'<path fill="{front}" d="M0,830 C520,770 1000,900 1600,800 L1600,1000 L0,1000 Z"/>'
            f'{char}')


def illustrated_art(name, focus, zoom, work):
    png = os.path.join(work, f"{name}.png")
    subprocess.run(["sips", "-s", "format", "png", os.path.join(RES, f"nx_{name}_home.webp"), "--out", png],
                   check=True, stdout=subprocess.DEVNULL)
    out = subprocess.run(["sips", "-g", "pixelWidth", "-g", "pixelHeight", png], capture_output=True, text=True).stdout
    aw = int(re.search(r"pixelWidth: (\d+)", out).group(1))
    ah = int(re.search(r"pixelHeight: (\d+)", out).group(1))
    scale = W / aw * zoom
    dw, dh = aw * scale, ah * scale
    x = (W - dw) / 2
    y = min(0, max(H - dh, H / 2 - dh * focus))
    return f'<image href="{name}.png" x="{x:.1f}" y="{y:.1f}" width="{dw:.1f}" height="{dh:.1f}" preserveAspectRatio="none"/>'


def banner_svg(pack, work):
    seed, art, focus, zoom, prefix, character = PACKS[pack]
    card, ink = card_ink(seed)
    body = illustrated_art(art, focus, zoom, work) if art else generated_art(pack, card, ink, character, seed)
    inkc = hexc(ink)
    scrim = (f'<defs><linearGradient id="l" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="{inkc}" stop-opacity=".88"/>'
             f'<stop offset=".58" stop-color="{inkc}" stop-opacity="0"/></linearGradient>'
             f'<linearGradient id="b" x1="0" y1="0" x2="0" y2="1"><stop offset=".45" stop-color="#000" stop-opacity="0"/>'
             f'<stop offset="1" stop-color="#000" stop-opacity=".45"/></linearGradient></defs>'
             f'<rect width="{W}" height="{H}" fill="url(#l)"/><rect width="{W}" height="{H}" fill="url(#b)"/>')
    size, gap = 112, 18
    pill_w = 4 * size + 5 * gap
    px, py = W - pill_w - 48, H - size - 2 * gap - 44
    icons = (f'<rect x="{px}" y="{py}" width="{pill_w}" height="{size + 2 * gap}" rx="44" fill="#FFFFFF" fill-opacity=".32"/>'
             + "".join(icon(prefix + k, px + gap + i * (size + gap), py + gap, size) for i, k in enumerate(ICONS)))
    if pack in DARK_ICON_PAPER:
        icons = icons.replace('fill="#F3F7F4"', f'fill="{DARK_ICON_PAPER[pack]}"')
    # Quick Look renders a square thumbnail and sips crops around the centre, so centre the banner on a square canvas.
    return (f'<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="{W}" height="{W}" '
            f'viewBox="0 0 {W} {W}"><svg x="0" y="{(W - H) // 2}" width="{W}" height="{H}" viewBox="0 0 {W} {H}">{body}{scrim}{icons}</svg></svg>')


def render(pack):
    work = tempfile.mkdtemp()
    try:
        svg = os.path.join(work, f"{pack}.svg")
        with open(svg, "w") as fh:
            fh.write(banner_svg(pack, work))
        subprocess.run(["qlmanage", "-t", "-s", str(W), "-o", work, svg], check=True,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        png = svg + ".png"
        # Quick Look renders a W x W square; keep the centred W x H band (sips crops around the centre).
        subprocess.run(["sips", "--resampleWidth", str(W), png], check=True, stdout=subprocess.DEVNULL)
        subprocess.run(["sips", "-c", str(H), str(W), png], check=True, stdout=subprocess.DEVNULL)
        subprocess.run(["sips", "-z", str(FINAL[1]), str(FINAL[0]), png], check=True, stdout=subprocess.DEVNULL)
        os.makedirs(OUT, exist_ok=True)
        shutil.copy(png, os.path.join(OUT, f"{pack}.png"))
        webp = os.path.join(RES, f"nx_banner_{pack}.webp")
        subprocess.run(["cwebp", "-quiet", "-q", "84", png, "-o", webp], check=True)
        return webp
    finally:
        shutil.rmtree(work)


if __name__ == "__main__":
    for p in (sys.argv[1:] or PACKS):
        print(render(p))

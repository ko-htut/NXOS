"""Nuclear Cypher wallpapers: "Core access" (Home) and "Cipher wheel" (Lock), 841 x 1870 WebP.

Drawn as SVG and rendered with Quick Look, like make_luffy_art.py. Painted art can replace it later:

    python3 -I make_cypher_art.py                          # draw both -> nx_cypher_{home,lock}.webp + out/cypher/*.png
    python3 -I make_cypher_art.py --from home.png lock.png # encode painted 841 x 1870 images instead
"""
from html import escape
import math
import os
import random
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from make_luffy_art import RES, W, H, f, render  # noqa: E402

OUT = os.path.join(HERE, "out", "cypher")
VOID = "#070B09"
PANEL = "#0F2A1E"
PHOSPHOR = "#39FF88"
ACID = "#B6FF3B"
AMBER = "#FFB000"
DIM = "#1F7A4A"
GLYPHS = "0123456789ABCDEF<>/\\{}[]#$%&*+=?:;"

# Trefoil centres as fractions of the canvas; CypherLiveWallpaper pulses its glow at the Home one.
HOME_CORE = (.5, .66)
LOCK_CORE = (.5, .74)


def defs():
    return ('<defs>'
            '<filter id="glow" x="-50%" y="-50%" width="200%" height="200%">'
            '<feGaussianBlur stdDeviation="9" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="b"/>'
            '<feMergeNode in="SourceGraphic"/></feMerge></filter>'
            '<filter id="soft" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="3"/></filter>'
            '<radialGradient id="vignette" cx=".5" cy=".55" r=".75">'
            '<stop offset=".55" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".75"/>'
            '</radialGradient>'
            '<radialGradient id="core" cx=".5" cy=".5" r=".5">'
            f'<stop offset="0" stop-color="{PHOSPHOR}" stop-opacity=".35"/><stop offset="1" stop-color="{PHOSPHOR}" stop-opacity="0"/>'
            '</radialGradient>'
            '<pattern id="scan" width="4" height="4" patternUnits="userSpaceOnUse">'
            '<rect width="4" height="1.4" fill="#000" fill-opacity=".35"/></pattern>'
            '</defs>')


def grid(step=48, opacity=.07):
    lines = "".join(f'M{x},0 L{x},{H} ' for x in range(0, W + 1, step)) + \
        "".join(f'M0,{y} L{W},{y} ' for y in range(0, H + 1, step))
    return f'<path d="{lines}" stroke="{PHOSPHOR}" stroke-opacity="{opacity}" stroke-width="1"/>'


def code_rain(rng, columns, top, bottom, size=22, base=.22):
    out = []
    for x in columns:
        head = rng.uniform(top, bottom)
        length = rng.randint(6, 18)
        for k in range(length):
            y = head - k * size * 1.15
            if y < top - 10:
                break
            op = base * (1 - k / length)
            color = ACID if k == 0 else PHOSPHOR
            if k == 0:
                op = min(.9, base * 3)
            out.append(f'<text x="{f(x)}" y="{f(y)}" fill="{color}" fill-opacity="{op:.2f}">{escape(rng.choice(GLYPHS))}</text>')
    return (f'<g font-family="Menlo, Monaco, monospace" font-size="{size}" font-weight="bold">'
            + "".join(out) + "</g>")


def trefoil(cx, cy, r, color=PHOSPHOR, hub=None):
    """Radiation trefoil: a hub and three 60-degree blades (one down, two up)."""
    r0, r1, r2 = r * .2, r * .3, r
    parts = [f'<circle cx="{f(cx)}" cy="{f(cy)}" r="{f(r0)}" fill="{hub or color}"/>']
    for centre in (90, 210, 330):
        a0, a1 = math.radians(centre - 30), math.radians(centre + 30)
        p = lambda rr, a: (cx + rr * math.cos(a), cy + rr * math.sin(a))  # noqa: E731
        (x0, y0), (x1, y1), (x2, y2), (x3, y3) = p(r1, a0), p(r2, a0), p(r2, a1), p(r1, a1)
        parts.append(f'<path fill="{color}" d="M{f(x0)},{f(y0)} L{f(x1)},{f(y1)} A{f(r2)},{f(r2)} 0 0 1 {f(x2)},{f(y2)} '
                     f'L{f(x3)},{f(y3)} A{f(r1)},{f(r1)} 0 0 0 {f(x0)},{f(y0)} Z"/>')
    return "".join(parts)


def hexagon(cx, cy, r, **attrs):
    pts = " ".join(f"{f(cx + r * math.cos(math.radians(60 * i + 30)))},{f(cy + r * math.sin(math.radians(60 * i + 30)))}"
                   for i in range(6))
    a = " ".join(f'{k.replace("_", "-")}="{v}"' for k, v in attrs.items())
    return f'<polygon points="{pts}" {a}/>'


def ticks(cx, cy, r, n, length, color, width=2, opacity=.6, every=0, long=0):
    d = []
    for i in range(n):
        a = 2 * math.pi * i / n
        ln = long if every and i % every == 0 else length
        d.append(f"M{f(cx + r * math.cos(a))},{f(cy + r * math.sin(a))} "
                 f"L{f(cx + (r + ln) * math.cos(a))},{f(cy + (r + ln) * math.sin(a))}")
    return f'<path d="{" ".join(d)}" stroke="{color}" stroke-opacity="{opacity}" stroke-width="{width}"/>'


def ring_text(cx, cy, r, letters, size, color, opacity, offset=0):
    out = []
    for i, ch in enumerate(letters):
        a = 2 * math.pi * i / len(letters) + offset
        x, y = cx + r * math.cos(a), cy + r * math.sin(a)
        out.append(f'<text x="{f(x)}" y="{f(y)}" transform="rotate({f(math.degrees(a) + 90)} {f(x)} {f(y)})" '
                   f'text-anchor="middle" dominant-baseline="central">{ch}</text>')
    return (f'<g font-family="Menlo, Monaco, monospace" font-size="{size}" font-weight="bold" fill="{color}" '
            f'fill-opacity="{opacity}">' + "".join(out) + "</g>")


def brackets(x, y, w, h, s, color, width=4):
    d = (f"M{x},{y + s} L{x},{y} L{x + s},{y} M{x + w - s},{y} L{x + w},{y} L{x + w},{y + s} "
         f"M{x + w},{y + h - s} L{x + w},{y + h} L{x + w - s},{y + h} M{x + s},{y + h} L{x},{y + h} L{x},{y + h - s}")
    return f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{width}" stroke-linecap="square"/>'


def finish():
    return (f'<rect width="{W}" height="{H}" fill="url(#vignette)"/>'
            f'<rect width="{W}" height="{H}" fill="url(#scan)"/>')


def home_svg():
    rng = random.Random(7)
    cx, cy = W * HOME_CORE[0], H * HOME_CORE[1]
    out = [defs(), f'<rect width="{W}" height="{H}" fill="{VOID}"/>', grid()]
    cols = [24 + i * 38 for i in range(22)]
    out.append(code_rain(rng, cols, 0, H * .55, base=.10))
    out.append(code_rain(rng, cols[::2], H * .55, H, base=.16))
    out.append(f'<circle cx="{f(cx)}" cy="{f(cy)}" r="420" fill="url(#core)"/>')
    out.append(hexagon(cx, cy, 300, fill=PANEL, fill_opacity=".55", stroke=PHOSPHOR, stroke_width="3", stroke_opacity=".55"))
    out.append(hexagon(cx, cy, 322, fill="none", stroke=DIM, stroke_width="2", stroke_dasharray="14 10"))
    out.append(ticks(cx, cy, 240, 72, 10, PHOSPHOR, opacity=.45, every=6, long=22))
    out.append(ring_text(cx, cy, 214, "NXCYPHER7A3F0E9D2B5C8A1F64DE0B", 18, PHOSPHOR, .55))
    out.append(f'<g filter="url(#glow)">{trefoil(cx, cy, 170)}</g>')
    out.append(trefoil(cx, cy, 170, color=ACID, hub=ACID))
    out.append(f'<circle cx="{f(cx)}" cy="{f(cy)}" r="{f(170 * .12)}" fill="{VOID}"/>')
    out.append(brackets(70, int(cy - 400), W - 140, 800, 46, PHOSPHOR))
    # terminal prompt strip under the frame
    y = cy + 450
    out.append(f'<rect x="70" y="{f(y - 30)}" width="{W - 140}" height="48" rx="6" fill="{PANEL}" fill-opacity=".8" '
               f'stroke="{DIM}" stroke-width="2"/>')
    out.append(f'<text x="92" y="{f(y + 3)}" font-family="Menlo, Monaco, monospace" font-size="22" font-weight="bold" '
               f'fill="{PHOSPHOR}">&gt; decrypt --core 0xA7 ......... OK</text>')
    out.append(f'<rect x="{W - 112}" y="{f(y - 15)}" width="14" height="24" fill="{PHOSPHOR}"/>')
    # amber status pips on the frame
    for i in range(4):
        out.append(f'<rect x="{110 + i * 24}" y="{f(cy - 380)}" width="14" height="6" fill="{AMBER if i < 3 else DIM}"/>')
    out.append(finish())
    return "".join(out)


def lock_svg():
    rng = random.Random(23)
    cx, cy = W * LOCK_CORE[0], H * LOCK_CORE[1]
    out = [defs(), f'<rect width="{W}" height="{H}" fill="{VOID}"/>', grid(64, .05)]
    edge = [20, 58, 96, W - 96, W - 58, W - 20]
    out.append(code_rain(rng, edge, H * .1, H, base=.14))
    out.append(f'<circle cx="{f(cx)}" cy="{f(cy)}" r="460" fill="url(#core)"/>')
    out.append(f'<circle cx="{f(cx)}" cy="{f(cy)}" r="340" fill="none" stroke="{PHOSPHOR}" stroke-opacity=".5" stroke-width="3"/>')
    out.append(ring_text(cx, cy, 305, "ABCDEFGHIJKLMNOPQRSTUVWXYZ", 30, PHOSPHOR, .8))
    out.append(f'<circle cx="{f(cx)}" cy="{f(cy)}" r="270" fill="{PANEL}" fill-opacity=".6" stroke="{DIM}" stroke-width="2"/>')
    out.append(ring_text(cx, cy, 238, "XYZABCDEFGHIJKLMNOPQRSTUVW", 26, ACID, .65, offset=math.pi / 26))
    out.append(ticks(cx, cy, 345, 120, 8, PHOSPHOR, opacity=.4, every=10, long=18))
    for i in range(6):
        a = math.radians(-90 + i * 60)
        out.append(f'<rect x="{f(cx + 372 * math.cos(a) - 7)}" y="{f(cy + 372 * math.sin(a) - 7)}" width="14" height="14" '
                   f'transform="rotate(45 {f(cx + 372 * math.cos(a))} {f(cy + 372 * math.sin(a))})" fill="{AMBER}" fill-opacity=".85"/>')
    out.append(f'<g filter="url(#glow)">{trefoil(cx, cy, 120)}</g>')
    out.append(trefoil(cx, cy, 120, color=ACID, hub=ACID))
    out.append(f'<circle cx="{f(cx)}" cy="{f(cy)}" r="{f(120 * .12)}" fill="{VOID}"/>')
    out.append(f'<path d="M{f(cx)},{f(cy - 360)} L{f(cx - 14)},{f(cy - 390)} L{f(cx + 14)},{f(cy - 390)} Z" fill="{AMBER}"/>')
    out.append(finish())
    return "".join(out)


def encode(name, png):
    os.makedirs(OUT, exist_ok=True)
    shutil.copy(png, os.path.join(OUT, f"{name}.png"))
    webp = os.path.join(RES, f"nx_cypher_{name}.webp")
    subprocess.run(["cwebp", "-quiet", "-q", "90", png, "-o", webp], check=True)
    return webp


if __name__ == "__main__":
    if len(sys.argv) == 4 and sys.argv[1] == "--from":
        for name, src in (("home", sys.argv[2]), ("lock", sys.argv[3])):
            print(encode(name, os.path.abspath(src)))
        sys.exit()
    work = tempfile.mkdtemp()
    try:
        for name, body in (("home", home_svg()), ("lock", lock_svg())):
            print(encode(name, render(name, body, work)))
    finally:
        shutil.rmtree(work)

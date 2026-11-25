"""Luffy pack wallpapers: "Straw hat at sea" (Home) and "Night watch" (Lock), 841 x 1870 WebP.

Drawn here as SVG and rendered with macOS Quick Look (qlmanage), like make_banners.py, so the pack has art
without an image generator. Painted art can replace it later (see LUFFY-THEME-CONCEPT.txt):

    python3 -I make_luffy_art.py                          # draw both -> nx_luffy_{home,lock}.webp + out/luffy/*.png
    python3 -I make_luffy_art.py --from home.png lock.png # encode painted 841 x 1870 images instead
"""
import math
import os
import random
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RES = os.path.join(ROOT, "nx_themes", "app", "src", "main", "res", "drawable-nodpi")
OUT = os.path.join(HERE, "out", "luffy")
W, H = 841, 1870

RED = "#C8362C"
BAND = "#B3261E"
STRAW = "#E9B949"
STRAW_DARK = "#C38F2C"
STRAW_LIGHT = "#F6D77E"
OCEAN = "#1F6FA3"
DEEP = "#14263F"
CREAM = "#FFF3DA"
INK = "#2A2320"


def f(v):
    return f"{v:.1f}".rstrip("0").rstrip(".")


# ------------------------------------------------------------------ shared motifs

def cloud(x, y, s, body="#FFFFFF", shade="#D6EEF8"):
    puffs = ((-1.0, .15, .55), (-.45, -.25, .75), (.25, -.4, .85), (.9, -.1, .65), (1.35, .2, .45), (.2, .2, .7))
    shade_part = "".join(f'<circle cx="{f(x + dx * 100 * s)}" cy="{f(y + dy * 100 * s + 14 * s)}" r="{f(r * 100 * s)}"/>'
                         for dx, dy, r in puffs)
    body_part = "".join(f'<circle cx="{f(x + dx * 100 * s)}" cy="{f(y + dy * 100 * s)}" r="{f(r * 100 * s)}"/>'
                        for dx, dy, r in puffs)
    base = f'<rect x="{f(x - 110 * s)}" y="{f(y + 10 * s)}" width="{f(250 * s)}" height="{f(60 * s)}" rx="{f(30 * s)}"/>'
    return f'<g fill="{shade}">{shade_part}{base}</g><g fill="{body}">{body_part}</g>'


def gull(x, y, s, color="#3B4A5A"):
    return (f'<path fill="none" stroke="{color}" stroke-width="{f(3.2 * s)}" stroke-linecap="round" '
            f'd="M{f(x - 22 * s)},{f(y)} Q{f(x - 11 * s)},{f(y - 12 * s)} {f(x)},{f(y)} '
            f'Q{f(x + 11 * s)},{f(y - 12 * s)} {f(x + 22 * s)},{f(y)}"/>')


def jolly_roger(x, y, s, cloth="#151515", bone="#F4EFE6"):
    """A small black flag with a white skull wearing a straw hat (top-left corner at x, y)."""
    w, h = 46 * s, 32 * s
    cx, cy = x + w * .5, y + h * .56
    return (f'<path fill="{cloth}" d="M{f(x)},{f(y)} Q{f(x + w * .5)},{f(y + 4 * s)} {f(x + w)},{f(y)} '
            f'L{f(x + w)},{f(y + h)} Q{f(x + w * .5)},{f(y + h - 4 * s)} {f(x)},{f(y + h)} Z"/>'
            f'<path stroke="{bone}" stroke-width="{f(3 * s)}" stroke-linecap="round" '
            f'd="M{f(cx - 12 * s)},{f(cy - 4 * s)} L{f(cx + 12 * s)},{f(cy + 10 * s)} '
            f'M{f(cx + 12 * s)},{f(cy - 4 * s)} L{f(cx - 12 * s)},{f(cy + 10 * s)}"/>'
            f'<circle cx="{f(cx)}" cy="{f(cy)}" r="{f(7.5 * s)}" fill="{bone}"/>'
            f'<circle cx="{f(cx - 2.8 * s)}" cy="{f(cy)}" r="{f(1.8 * s)}" fill="{cloth}"/>'
            f'<circle cx="{f(cx + 2.8 * s)}" cy="{f(cy)}" r="{f(1.8 * s)}" fill="{cloth}"/>'
            f'<ellipse cx="{f(cx)}" cy="{f(cy - 6 * s)}" rx="{f(11 * s)}" ry="{f(2.4 * s)}" fill="{STRAW}"/>'
            f'<path fill="{STRAW}" d="M{f(cx - 6 * s)},{f(cy - 6 * s)} Q{f(cx)},{f(cy - 15 * s)} {f(cx + 6 * s)},{f(cy - 6 * s)} Z"/>'
            f'<rect x="{f(cx - 6 * s)}" y="{f(cy - 8.4 * s)}" width="{f(12 * s)}" height="{f(2 * s)}" fill="{BAND}"/>')


def ship(x, y, s, hull="#7A4A2A", hull_dark="#5A3420", sail="#FFFDF6", sail_shade="#E3DCCB", night=False):
    """A small three-masted ship; (x, y) is the waterline centre."""
    if night:
        hull = hull_dark = sail = sail_shade = "#0B1526"
    out = [f'<path fill="{hull}" d="M{f(x - 95 * s)},{f(y - 34 * s)} L{f(x + 105 * s)},{f(y - 34 * s)} '
           f'Q{f(x + 92 * s)},{f(y)} {f(x + 62 * s)},{f(y + 4 * s)} L{f(x - 70 * s)},{f(y + 4 * s)} '
           f'Q{f(x - 92 * s)},{f(y - 6 * s)} {f(x - 95 * s)},{f(y - 34 * s)} Z"/>',
           f'<rect x="{f(x - 90 * s)}" y="{f(y - 40 * s)}" width="{f(192 * s)}" height="{f(7 * s)}" rx="{f(3 * s)}" fill="{hull_dark}"/>',
           # bowsprit
           f'<path stroke="{hull_dark}" stroke-width="{f(4 * s)}" stroke-linecap="round" '
           f'd="M{f(x + 100 * s)},{f(y - 36 * s)} L{f(x + 150 * s)},{f(y - 62 * s)}"/>']
    if not night:
        out.append(f'<path stroke="{hull_dark}" stroke-width="{f(2 * s)}" fill="none" '
                   f'd="M{f(x - 80 * s)},{f(y - 18 * s)} L{f(x + 92 * s)},{f(y - 18 * s)}"/>')
    for mx, top, width in ((-48, -170, 58), (8, -215, 70), (64, -160, 52)):
        px = x + mx * s
        out.append(f'<rect x="{f(px - 2.5 * s)}" y="{f(y + top * s)}" width="{f(5 * s)}" height="{f(-top * s - 36 * s)}" fill="{hull_dark}"/>')
        for i, (t0, t1) in enumerate(((.12, .48), (.52, .86))):
            y0, y1 = y + top * s + (-top - 36) * s * t0, y + top * s + (-top - 36) * s * t1
            hw = width * s * (.42 + .12 * i)
            out.append(f'<path fill="{sail}" d="M{f(px - hw)},{f(y0)} L{f(px + hw)},{f(y0)} '
                       f'Q{f(px + hw + 9 * s)},{f((y0 + y1) / 2)} {f(px + hw)},{f(y1)} L{f(px - hw)},{f(y1)} '
                       f'Q{f(px - hw + 9 * s)},{f((y0 + y1) / 2)} {f(px - hw)},{f(y0)} Z"/>')
            if not night:
                out.append(f'<path fill="{sail_shade}" d="M{f(px - hw)},{f(y1 - 6 * s)} L{f(px + hw)},{f(y1 - 6 * s)} '
                           f'L{f(px + hw)},{f(y1)} L{f(px - hw)},{f(y1)} Z"/>')
    out.append(jolly_roger(x + 10.5 * s, y - 252 * s, s * .95,
                           cloth="#0B1526" if not night else "#05080F", bone="#F4EFE6" if not night else "#C9D2E0"))
    out.append(f'<rect x="{f(x + 8 * s)}" y="{f(y - 256 * s)}" width="{f(3 * s)}" height="{f(44 * s)}" fill="{hull_dark}"/>')
    return "".join(out)


def straw_hat(cx, cy, s, rng, silhouette=False):
    """The straw hat seen from the front-side: brim ellipse, dome crown, red band. (cx, cy) is the brim centre."""
    rx, ry = 250 * s, 70 * s
    crown_w, crown_h = 140 * s, 150 * s
    if silhouette:
        body, dark, band = "#0A1220", "#0A1220", "#5E1914"
    else:
        body, dark, band = STRAW, STRAW_DARK, BAND
    out = [f'<ellipse cx="{f(cx)}" cy="{f(cy + 10 * s)}" rx="{f(rx * 1.02)}" ry="{f(ry * 1.05)}" fill="#000" fill-opacity=".22"/>',
           f'<ellipse cx="{f(cx)}" cy="{f(cy)}" rx="{f(rx)}" ry="{f(ry)}" fill="{dark}"/>',
           f'<ellipse cx="{f(cx)}" cy="{f(cy - 6 * s)}" rx="{f(rx * .97)}" ry="{f(ry * .86)}" fill="{body}"/>']
    if not silhouette:
        # concentric weave on the brim
        for k in range(1, 7):
            t = .38 + k * .095
            out.append(f'<ellipse cx="{f(cx)}" cy="{f(cy - 6 * s)}" rx="{f(rx * .97 * t)}" ry="{f(ry * .86 * t)}" '
                       f'fill="none" stroke="{dark}" stroke-opacity=".45" stroke-width="{f(2.2 * s)}"/>')
        # loose straw ends at the rim
        for _ in range(26):
            a = rng.uniform(0, math.pi * 2)
            ex, ey = cx + math.cos(a) * rx * .99, cy - 6 * s + math.sin(a) * ry * .88
            ox, oy = math.cos(a) * rng.uniform(6, 16) * s, math.sin(a) * rng.uniform(2, 6) * s
            out.append(f'<path stroke="{STRAW_DARK}" stroke-width="{f(2 * s)}" stroke-linecap="round" '
                       f'd="M{f(ex)},{f(ey)} L{f(ex + ox)},{f(ey + oy)}"/>')
    top = cy - 6 * s - crown_h
    crown = (f'M{f(cx - crown_w)},{f(cy - 14 * s)} C{f(cx - crown_w)},{f(top + 20 * s)} {f(cx - crown_w * .6)},{f(top)} {f(cx)},{f(top)} '
             f'C{f(cx + crown_w * .6)},{f(top)} {f(cx + crown_w)},{f(top + 20 * s)} {f(cx + crown_w)},{f(cy - 14 * s)} '
             f'Q{f(cx)},{f(cy + 12 * s)} {f(cx - crown_w)},{f(cy - 14 * s)} Z')
    out.append(f'<path fill="{body}" d="{crown}"/>')
    if not silhouette:
        out.append(f'<path fill="{STRAW_LIGHT}" fill-opacity=".7" d="M{f(cx - crown_w * .55)},{f(top + 70 * s)} '
                   f'C{f(cx - crown_w * .5)},{f(top + 22 * s)} {f(cx - crown_w * .15)},{f(top + 10 * s)} {f(cx + crown_w * .1)},{f(top + 12 * s)} '
                   f'C{f(cx - crown_w * .2)},{f(top + 30 * s)} {f(cx - crown_w * .4)},{f(top + 50 * s)} {f(cx - crown_w * .55)},{f(top + 70 * s)} Z"/>')
        for k in range(1, 5):
            yy = top + crown_h * k / 5.2
            out.append(f'<path fill="none" stroke="{dark}" stroke-opacity=".4" stroke-width="{f(2 * s)}" '
                       f'd="M{f(cx - crown_w * .98)},{f(yy + 22 * s)} Q{f(cx)},{f(yy + 44 * s)} {f(cx + crown_w * .98)},{f(yy + 22 * s)}"/>')
    # red band
    by = cy - 52 * s
    out.append(f'<path fill="{band}" d="M{f(cx - crown_w * 1.0)},{f(by)} Q{f(cx)},{f(by + 34 * s)} {f(cx + crown_w * 1.0)},{f(by)} '
               f'L{f(cx + crown_w)},{f(by + 34 * s)} Q{f(cx)},{f(by + 66 * s)} {f(cx - crown_w)},{f(by + 34 * s)} Z"/>')
    if silhouette:
        out.append(f'<path fill="none" stroke="#3E5A80" stroke-opacity=".8" stroke-width="{f(3 * s)}" '
                   f'd="M{f(cx - rx * .96)},{f(cy - 12 * s)} Q{f(cx - rx * .7)},{f(cy - ry * .9)} {f(cx - crown_w * 1.05)},{f(cy - ry * .82)} '
                   f'M{f(cx + crown_w * 1.05)},{f(cy - ry * .82)} Q{f(cx + rx * .7)},{f(cy - ry * .9)} {f(cx + rx * .96)},{f(cy - 12 * s)}"/>')
        out.append(f'<path fill="none" stroke="#E0544A" stroke-opacity=".7" stroke-width="{f(3 * s)}" '
                   f'd="M{f(cx - crown_w)},{f(by)} Q{f(cx)},{f(by + 34 * s)} {f(cx + crown_w)},{f(by)}"/>')
    else:
        out.append(f'<path fill="none" stroke="#E25A4E" stroke-width="{f(3 * s)}" stroke-opacity=".7" '
                   f'd="M{f(cx - crown_w * .9)},{f(by + 8 * s)} Q{f(cx)},{f(by + 40 * s)} {f(cx + crown_w * .9)},{f(by + 8 * s)}"/>')
    return "".join(out)


# ------------------------------------------------------------------ Home: straw hat at sea

def home_svg():
    rng = random.Random(14)
    horizon = 1150
    out = ['<defs>'
           '<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1">'
           '<stop offset="0" stop-color="#4FB2E4"/><stop offset=".55" stop-color="#8FD2F0"/>'
           '<stop offset="1" stop-color="#D7F1FA"/></linearGradient>'
           '<linearGradient id="sea" x1="0" y1="0" x2="0" y2="1">'
           '<stop offset="0" stop-color="#2F8BC4"/><stop offset=".5" stop-color="#1F6FA3"/>'
           '<stop offset="1" stop-color="#174F7C"/></linearGradient>'
           '<radialGradient id="sun" cx=".82" cy=".2" r=".5">'
           '<stop offset="0" stop-color="#FFFBE6" stop-opacity=".9"/><stop offset=".25" stop-color="#FFF4C4" stop-opacity=".35"/>'
           '<stop offset="1" stop-color="#FFF4C4" stop-opacity="0"/></radialGradient>'
           '<linearGradient id="wood" x1="0" y1="0" x2="0" y2="1">'
           '<stop offset="0" stop-color="#9A6338"/><stop offset="1" stop-color="#6E4122"/></linearGradient>'
           '<linearGradient id="deck" x1="0" y1="0" x2="0" y2="1">'
           '<stop offset="0" stop-color="#5E3A20"/><stop offset="1" stop-color="#3A2414"/></linearGradient>'
           '</defs>',
           f'<rect width="{W}" height="{horizon}" fill="url(#sky)"/>',
           f'<rect width="{W}" height="{horizon}" fill="url(#sun)"/>']
    # clouds (kept below the quiet top 30%)
    out.append(cloud(170, 690, 1.05))
    out.append(cloud(640, 820, .85))
    out.append(cloud(80, 1010, .7, shade="#CFE9F5"))
    out.append(cloud(560, 1060, 1.15, shade="#CDE8F4"))
    out.append(cloud(860, 600, .6))
    # sea
    out.append(f'<rect y="{horizon}" width="{W}" height="{H - horizon}" fill="url(#sea)"/>')
    out.append(f'<rect y="{horizon - 2}" width="{W}" height="5" fill="#BFE6F7" fill-opacity=".8"/>')
    for i in range(70):
        y = horizon + 12 + (i / 70) ** 1.6 * 420
        x = rng.uniform(-20, W)
        ln = 10 + (y - horizon) * .12 * rng.uniform(.5, 1.3)
        op = .25 + .45 * rng.random()
        out.append(f'<path stroke="#E8F7FF" stroke-opacity="{op:.2f}" stroke-width="{f(1.5 + (y - horizon) / 160)}" '
                   f'stroke-linecap="round" d="M{f(x)},{f(y)} L{f(x + ln)},{f(y)}"/>')
    # ship on the horizon
    out.append(ship(590, horizon + 22, .62))
    out.append(f'<path fill="none" stroke="#E8F7FF" stroke-opacity=".7" stroke-width="2" '
               f'd="M520,{horizon + 26} Q590,{horizon + 34} 680,{horizon + 26}"/>')
    # gulls
    for x, y, s in ((210, 880, 1.0), (275, 850, .75), (690, 1000, .6), (120, 1090, .55)):
        out.append(gull(x, y, s))
    # railing
    rail_top = 1560
    for i in range(7):
        x = 30 + i * 132
        out.append(f'<rect x="{x}" y="{rail_top + 40}" width="34" height="200" rx="8" fill="url(#wood)"/>')
        out.append(f'<rect x="{x + 4}" y="{rail_top + 40}" width="7" height="200" fill="#B27A4A" fill-opacity=".6"/>')
    out.append(f'<rect y="{rail_top + 230}" width="{W}" height="{H - rail_top - 230}" fill="url(#deck)"/>')
    for k in range(4):
        out.append(f'<rect y="{rail_top + 250 + k * 22}" width="{W}" height="2" fill="#2A190D" fill-opacity=".6"/>')
    out.append(f'<rect x="-10" y="{rail_top}" width="{W + 20}" height="56" rx="14" fill="url(#wood)"/>')
    out.append(f'<rect x="-10" y="{rail_top}" width="{W + 20}" height="12" rx="6" fill="#C08A55"/>')
    for k in range(9):
        x = rng.uniform(0, W)
        out.append(f'<path stroke="#5A3420" stroke-opacity=".5" stroke-width="2" fill="none" '
                   f'd="M{f(x)},{rail_top + 26 + rng.uniform(-6, 12):.0f} q40,-4 90,2"/>')
    # the hat on the railing
    out.append(straw_hat(420, rail_top + 10, 1.0, rng))
    # sun glints on the water behind
    for x, y, r in ((150, 1290, 9), (700, 1250, 7), (330, 1400, 6), (610, 1460, 8)):
        out.append(f'<path fill="#FFFFFF" fill-opacity=".85" d="M{x},{y - r * 2} Q{x},{y} {x + r * 2},{y} Q{x},{y} {x},{y + r * 2} '
                   f'Q{x},{y} {x - r * 2},{y} Q{x},{y} {x},{y - r * 2} Z"/>')
    return "".join(out)


# ------------------------------------------------------------------ Lock: night watch

def lock_svg():
    rng = random.Random(41)
    horizon = 1290
    out = ['<defs>'
           '<linearGradient id="night" x1="0" y1="0" x2="0" y2="1">'
           '<stop offset="0" stop-color="#08111F"/><stop offset=".6" stop-color="#14263F"/>'
           '<stop offset="1" stop-color="#2B4566"/></linearGradient>'
           '<linearGradient id="nsea" x1="0" y1="0" x2="0" y2="1">'
           '<stop offset="0" stop-color="#1A3352"/><stop offset="1" stop-color="#0A1527"/></linearGradient>'
           '<radialGradient id="glow" cx=".5" cy=".5" r=".5">'
           '<stop offset="0" stop-color="#FFE6A6" stop-opacity=".55"/><stop offset="1" stop-color="#FFE6A6" stop-opacity="0"/>'
           '</radialGradient>'
           '<radialGradient id="lantern" cx=".5" cy=".5" r=".5">'
           '<stop offset="0" stop-color="#FFB45A" stop-opacity=".9"/><stop offset="1" stop-color="#FFB45A" stop-opacity="0"/>'
           '</radialGradient>'
           '</defs>',
           f'<rect width="{W}" height="{horizon}" fill="url(#night)"/>']
    for _ in range(150):
        x, y = rng.uniform(0, W), rng.uniform(20, horizon - 120) ** 1.0
        r = rng.choice((.8, 1, 1.2, 1.5, 2.1))
        out.append(f'<circle cx="{f(x)}" cy="{f(y)}" r="{r}" fill="#EAF1FF" fill-opacity="{rng.uniform(.35, .95):.2f}"/>')
    for x, y, r in ((140, 520, 5), (690, 400, 6), (520, 760, 4)):
        out.append(f'<path fill="#FFFFFF" d="M{x},{y - r * 2} Q{x},{y} {x + r * 2},{y} Q{x},{y} {x},{y + r * 2} '
                   f'Q{x},{y} {x - r * 2},{y} Q{x},{y} {x},{y - r * 2} Z"/>')
    mx, my = 600, horizon - 40
    out.append(f'<circle cx="{mx}" cy="{my}" r="260" fill="url(#glow)"/>')
    out.append(f'<circle cx="{mx}" cy="{my}" r="78" fill="#F7DC92"/>')
    out.append(f'<circle cx="{mx - 22}" cy="{my - 18}" r="12" fill="#E9C676" fill-opacity=".7"/>')
    out.append(f'<circle cx="{mx + 26}" cy="{my + 14}" r="8" fill="#E9C676" fill-opacity=".7"/>')
    out.append(f'<rect y="{horizon}" width="{W}" height="{H - horizon}" fill="url(#nsea)"/>')
    # moon road
    for i in range(36):
        y = horizon + 8 + i * 13
        w = 30 + i * 5 + rng.uniform(-10, 10)
        out.append(f'<rect x="{f(mx - w / 2 + rng.uniform(-14, 14))}" y="{y}" width="{f(w)}" height="3" rx="1.5" '
                   f'fill="#F7DC92" fill-opacity="{max(.08, .7 - i * .018):.2f}"/>')
    for i in range(40):
        y = horizon + 20 + (i / 40) ** 1.5 * 360
        x = rng.uniform(-20, W)
        out.append(f'<path stroke="#7FA6D3" stroke-opacity=".28" stroke-width="2" stroke-linecap="round" '
                   f'd="M{f(x)},{f(y)} q14,-5 28,0"/>')
    # ship silhouette and lantern
    out.append(ship(270, horizon + 20, .8, night=True))
    out.append(f'<circle cx="{270 - 62}" cy="{horizon - 36}" r="38" fill="url(#lantern)"/>')
    out.append(f'<circle cx="{270 - 62}" cy="{horizon - 36}" r="4.5" fill="#FFD9A0"/>')
    for i in range(5):
        out.append(f'<rect x="{270 - 70 + (i % 2) * 4}" y="{horizon + 30 + i * 9}" width="{14 - i * 2}" height="2.5" rx="1.2" '
                   f'fill="#FFB45A" fill-opacity="{.55 - i * .09:.2f}"/>')
    # hat silhouette at the bottom
    out.append(straw_hat(W / 2, H - 140, .92, rng, silhouette=True))
    return "".join(out)


# ------------------------------------------------------------------ rendering

def render(name, body, work):
    side = H
    svg = os.path.join(work, f"{name}.svg")
    with open(svg, "w") as fh:
        fh.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{side}" height="{side}" viewBox="0 0 {side} {side}">'
                 f'<rect width="{side}" height="{side}" fill="#000"/>'
                 f'<svg x="{(side - W) // 2}" y="0" width="{W}" height="{H}" viewBox="0 0 {W} {H}">{body}</svg></svg>')
    subprocess.run(["qlmanage", "-t", "-s", str(side), "-o", work, svg], check=True,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    png = svg + ".png"
    subprocess.run(["sips", "-c", str(H), str(W), png], check=True, stdout=subprocess.DEVNULL)
    return png


def encode(name, png):
    os.makedirs(OUT, exist_ok=True)
    shutil.copy(png, os.path.join(OUT, f"{name}.png"))
    webp = os.path.join(RES, f"nx_luffy_{name}.webp")
    subprocess.run(["cwebp", "-quiet", "-q", "88", png, "-o", webp], check=True)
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

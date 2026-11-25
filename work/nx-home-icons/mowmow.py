"""Mow Mow: an original NX character, a round peach tabby kitten, and the icon pack generated from it.

Character sheet (64-unit canvas, same stroke language as the NX icons):
  * fur peach #F6C69B, cream muzzle #FFF6EA, three caramel forehead stripes #DE9459
  * pink inner ears, cheeks and heart nose #F3AFBF / #E8808F
  * warm cocoa outline #5B3A2C (instead of the NX green ink)
  * a sky-blue collar #9FCDE9 with a gold bell #F2CB5B
  * a "w" mouth and three whiskers each side

Icon pack: every NX icon is redrawn in the Mow Mow palette, without its own face or sparkle, scaled into the lower
part of the tile; Mow Mow peeks over its top edge and holds it with two paws. So each app keeps its NX shape and
the whole pack reads as one character. The NX mascot kinds (NX Home, NX Recents) become Mow Mow's full portrait.

    import mowmow; mowmow.draw("calculator")  ->  drawing ops for nxicons' writers (kind "mow_calculator")
"""
import math
import re

import nxicons as nx
from nxicons import P, Canvas, circle, oval

COCOA = "#FF5B3A2C"
FUR = "#FFF6C69B"
FUR_LIGHT = "#FFFBE0C3"
CREAM = "#FFFFF6EA"
STRIPE = "#FFDE9459"
PINK = "#FFF3AFBF"
NOSE = "#FFE8808F"
COLLAR = "#FF9FCDE9"
BELL = "#FFF2CB5B"
LILAC = "#FFE3D3F2"
SKY = "#FFCFE6F4"
HONEY = "#FFF9E3A4"
SAGE = "#FFD5E8C9"
PAPER = "#FFFFF3E6"

# NX colour -> Mow Mow colour for the app objects.
PALETTE = {
    nx.INK: COCOA, nx.MINT: FUR, nx.LAVENDER: LILAC, nx.PEACH: FUR_LIGHT, nx.PINK: PINK, nx.SKY: SKY,
    nx.BUTTER: HONEY, nx.CREAM: CREAM, nx.WHITE: "#FFFFFFFF",
    "#FF80B6A4": STRIPE, "#FF85BEA6": STRIPE, "#FFABD0DE": "#FFB7D7EA", "#FF79ADAF": "#FFC7A27E",
    "#FFCAD6CC": "#FFE6CDB5",
}


class MowCanvas(Canvas):
    """Draws an NX kind in the Mow Mow palette, without the NX face, sparkles or hearts (Mow Mow is the face)."""

    def __init__(self, quiet=True):
        super().__init__()
        self.quiet = quiet

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        if not self.quiet:
            super().face(x, y, gap)

    def spark(self, x, y, color, radius=4):
        if not self.quiet:
            super().spark(x, y, color, radius)

    def heart(self, x, y, s, color):
        if not self.quiet:
            super().heart(x, y, s, color)


# -- Mow Mow herself ---------------------------------------------------------------------------------------------

def ears(c):
    c.path(P().M(13, 27).L(15.5, 8.5).Q(16.5, 5, 20, 7).L(30, 15).Z(), FUR, outline=True)
    c.path(P().M(51, 27).L(48.5, 8.5).Q(47.5, 5, 44, 7).L(34, 15).Z(), FUR, outline=True)
    c.fill(P().M(17, 22).L(18.3, 11.5).L(25, 16.5).Z(), PINK)
    c.fill(P().M(47, 22).L(45.7, 11.5).L(39, 16.5).Z(), PINK)


def head(c, collar=True):
    ears(c)
    if collar:
        c.path(P().M(15, 50).Q(32, 62, 49, 50).L(49, 54).Q(32, 66, 15, 54).Z(), COLLAR)
        c.circle(32, 59, 3.4, BELL)
        c.line(30.2, 59.6, 33.8, 59.6, COCOA, 1.2)
    c.path(oval(8, 15, 48, 40), FUR)
    for x, y0, y1 in ((32, 17.5, 23.5), (26, 18.5, 22.5), (38, 18.5, 22.5)):
        c.line(x, y0, x, y1, STRIPE, 2.4)
    c.fill(oval(23, 37, 18, 12), CREAM)
    for x in (23.5, 40.5):
        c.fill(circle(x, 34, 2.5), COCOA)
        c.fill(circle(x + .9, 33.1, .85), "#FFFFFFFF")
    c.fill(circle(17.5, 40.5, 2.8), PINK)
    c.fill(circle(46.5, 40.5, 2.8), PINK)
    c.fill(P().M(32, 41.6).C(29.6, 40, 29.9, 38.2, 31.2, 38.4).Q(32, 38.6, 32, 39.4).Q(32, 38.6, 32.8, 38.4)
           .C(34.1, 38.2, 34.4, 40, 32, 41.6).Z(), NOSE)
    c.stroke(P().M(28, 43).Q(30, 45.6, 32, 43).Q(34, 45.6, 36, 43), COCOA, 1.6)
    for y0, y1 in ((39, 37), (42, 42.5)):
        c.stroke(P().M(13, y0).L(5, y1), COCOA, 1.3)
        c.stroke(P().M(51, y0).L(59, y1), COCOA, 1.3)


def paw_print(c, x, y, s, color):
    c.fill(oval(x - 2.6 * s, y - 1.2 * s, 5.2 * s, 4.4 * s), color)
    for dx, dy in ((-2.6, -3.2), (-.9, -4.4), (.9, -4.4), (2.6, -3.2)):
        c.fill(circle(x + dx * s, y + dy * s, .95 * s), color)


def portrait(c):
    """Mow Mow's full portrait (NX Home / NX Recents and the Mow Mow wallpaper)."""
    head(c)
    paw_print(c, 56, 12, 1.0, NOSE)


# -- the pack ----------------------------------------------------------------------------------------------------

def _arc_points(x1, y1, rx, ry, large, sweep, x2, y2, n=12):
    """Points along an SVG arc (no rotation), via the endpoint-to-centre conversion of the SVG spec."""
    if rx == 0 or ry == 0 or (x1 == x2 and y1 == y2):
        return [(x2, y2)]
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    lam = (dx / rx) ** 2 + (dy / ry) ** 2
    if lam > 1:
        rx, ry = rx * math.sqrt(lam), ry * math.sqrt(lam)
    num = rx * rx * ry * ry - rx * rx * dy * dy - ry * ry * dx * dx
    den = rx * rx * dy * dy + ry * ry * dx * dx
    k = math.sqrt(max(0.0, num / den)) * (-1 if large == sweep else 1)
    cxp, cyp = k * rx * dy / ry, -k * ry * dx / rx
    cx, cy = cxp + (x1 + x2) / 2, cyp + (y1 + y2) / 2
    t1 = math.atan2((dy - cyp) / ry, (dx - cxp) / rx)
    t2 = math.atan2((-dy - cyp) / ry, (-dx - cxp) / rx)
    dt = t2 - t1
    if sweep and dt < 0:
        dt += 2 * math.pi
    elif not sweep and dt > 0:
        dt -= 2 * math.pi
    return [(cx + rx * math.cos(t1 + dt * i / n), cy + ry * math.sin(t1 + dt * i / n)) for i in range(n + 1)]


def bbox(ops):
    """Bounds of drawn paths (anchors, control points and sampled arcs), to fit an object into the tile."""
    xs, ys = [], []
    for op in ops:
        if op[0] not in ("fill", "stroke"):
            continue
        x = y = 0.0
        for cmd, args in re.findall(r"([MLQCAZmlqcaz])([^MLQCAZmlqcaz]*)", op[1]):
            n = [float(v) for v in re.findall(r"-?\d*\.?\d+(?:e-?\d+)?", args)]
            pts = []
            if cmd in "MLQC":
                pts = list(zip(n[0::2], n[1::2]))
            elif cmd in "Aa":
                for i in range(0, len(n), 7):
                    ex, ey = n[i + 5], n[i + 6]
                    if cmd == "a":
                        ex, ey = x + ex, y + ey
                    arc = _arc_points(x, y, n[i], n[i + 1], int(n[i + 3]), int(n[i + 4]), ex, ey)
                    pts += arc
                    x, y = ex, ey
            for px, py in pts:
                xs.append(px); ys.append(py)
            if pts and cmd in "MLQC":
                x, y = pts[-1]
    return min(xs), min(ys), max(xs), max(ys)


TOP = 25.0           # where the object's top edge sits (Mow Mow's chin hides behind it)
MAX_W, MAX_H = 46.0, 36.0


def draw(kind):
    c = MowCanvas(quiet=False)
    if kind.startswith("mascot"):
        portrait(c)
        return c.out
    probe = MowCanvas()
    nx.KINDS[kind](probe)
    x0, y0, x1, y1 = bbox(probe.out)
    s = min(MAX_W / (x1 - x0), MAX_H / (y1 - y0), .8)
    tx = 32 - s * (x0 + x1) / 2
    ty = TOP - s * y0
    # Mow Mow peeks from behind: head scaled so her eyes sit just above the object.
    c.save_transform(32 - .56 * 32, 16 - .56 * 34, .56)
    head(c, collar=False)
    c.restore()
    c.save_transform(tx, ty, s)
    c.out.extend(probe.out)
    c.restore()
    # Two paws holding the top edge.
    for px in (24.5, 39.5):
        c.fill(oval(px - 4, TOP - 3, 8, 6), FUR)
        c.stroke(oval(px - 4, TOP - 3, 8, 6), COCOA, 1.4)
        c.line(px - 1.2, TOP - 1.2, px - 1.2, TOP + 1.4, COCOA, 1)
        c.line(px + 1.2, TOP - 1.2, px + 1.2, TOP + 1.4, COCOA, 1)
    paw_print(c, 56.5, 11, .9, NOSE)
    return c.out


def object_layout(kind):
    """(tx, ty, scale) that fits an NX kind under Mow Mow's paws (shared with NX Home's painter)."""
    probe = MowCanvas()
    nx.KINDS[kind](probe)
    x0, y0, x1, y1 = bbox(probe.out)
    s = min(MAX_W / (x1 - x0), MAX_H / (y1 - y0), .8)
    return 32 - s * (x0 + x1) / 2, TOP - s * y0, s


def write_dart(path):
    """nx_home/lib/nx_mowmow_layout.dart: the per-kind layout table, generated so Dart and Python agree."""
    names = {"mascot": "generic"}
    dart_kinds = ["phone", "messaging", "camera", "settings", "files", "gallery", "clock", "calendar", "contacts",
                  "search", "browser", "calculator", "recorder", "compass", "remote", "themes", "mascot"]
    rows = []
    for k in dart_kinds:
        tx, ty, s = object_layout(k)
        rows.append(f"  NxIconKind.{names.get(k, k)}: (tx: {tx:.4f}, ty: {ty:.4f}, s: {s:.4f}),")
    with open(path, "w") as fh:
        fh.write("// Generated by work/nx-home-icons/mowmow.py (write_dart). Do not edit.\n"
                 "import 'nx_icons.dart';\n\n"
                 "/// Where each NX object sits under Mow Mow's paws: translate, then scale (64-unit canvas).\n"
                 "const mowMowLayout = <NxIconKind, ({double tx, double ty, double s})>{\n"
                 + "\n".join(rows) + "\n};\n")

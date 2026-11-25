"""Mow Mow: an original NX character, a round peach tabby kitten, and the icon pack generated from it.

Character sheet (64-unit canvas, same stroke language as the NX icons):
  * fur peach #F6C69B, cream muzzle #FFF6EA, three caramel forehead stripes #DE9459
  * pink inner ears, cheeks and heart nose #F3AFBF / #E8808F
  * warm cocoa outline #5B3A2C (instead of the NX green ink)
  * a sky-blue collar #9FCDE9 with a gold bell #F2CB5B
  * a "w" mouth and three whiskers each side

Icon pack ("cat-object", chosen in the 2026-11-25 design study): every NX object becomes a little Mow Mow. It is
redrawn in her palette, its NX face becomes her face (bright eyes, heart nose, "w" mouth, whiskers), two ears rise
behind its top edge and her tail curls out behind its lower right corner. Objects without an NX face get one at a
chosen spot. The NX mascot kinds (NX Home, NX Recents) become Mow Mow's full portrait.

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


# Objects with no NX face of their own get one here (object coordinates: x, y, gap).
EXTRA_FACE = {"phone": (48.5, 46.5, 2.4), "camera": (29.5, 13.8, 2.2), "contacts": (33, 25, 3.0)}
# Ear anchors that differ from "centred on the face, on the object's top edge": (x, top, spread, ear scale).
EAR_ANCHOR = {"phone": (50, 36, 6.0, .85), "contacts": (31, 7, 9, 1.0), "camera": (29.5, 10, 6.5, .8),
              "search": (27, 5, 9, 1.0)}
# Kinds whose NX face is drawn without _face (contacts) or that should not get a second face.
NO_NX_FACE = {"contacts"}


class CatFaceCanvas(MowCanvas):
    """The object in Mow Mow's palette; its NX face becomes her face."""

    def __init__(self):
        super().__init__(quiet=True)
        self.faces = []

    def face(self, x, y, gap=4.2):
        self.faces.append((x, y, gap))
        cat_face(self, x, y, gap)


def cat_face(c, x, y, g):
    for ex in (x - g, x + g):
        Canvas.fill(c, circle(ex, y, 1.75), COCOA)
        Canvas.fill(c, circle(ex + .6, y - .6, .6), "#FFFFFFFF")
    Canvas.fill(c, circle(x - g - 3.6, y + 3.2, 2.1), PINK)
    Canvas.fill(c, circle(x + g + 3.6, y + 3.2, 2.1), PINK)
    Canvas.fill(c, P().M(x - 1.1, y + 1.4).L(x + 1.1, y + 1.4).L(x, y + 2.5).Z(), NOSE)
    Canvas.stroke(c, P().M(x - 2.3, y + 3).Q(x - 1.15, y + 4.6, x, y + 3).Q(x + 1.15, y + 4.6, x + 2.3, y + 3),
                  COCOA, 1.3)
    for dy, ey in ((2.2, 1.6), (3.6, 4.2)):
        Canvas.stroke(c, P().M(x - g - 5.4, y + dy).L(x - g - 9.4, y + ey), COCOA, 1)
        Canvas.stroke(c, P().M(x + g + 5.4, y + dy).L(x + g + 9.4, y + ey), COCOA, 1)


def tail(c, bx, by):
    """A furry tail behind the object's lower right corner (an outlined tube)."""
    d = P().M(bx - 8, by - 5).C(bx + 4, by - 2, bx + 6, by - 14, bx - 1, by - 18)
    c.stroke(d, COCOA, 5.8)
    c.stroke(d, FUR, 3.6)


def ear(c, cx, top, side, k):
    tip = cx + side * 1.8 * k
    c.path(P().M(cx - 6 * k, top + 2 * k).L(tip - 1.6 * k, top - 8.5 * k).Q(tip, top - 11 * k, tip + 1.6 * k, top - 8.5 * k)
           .L(cx + 6 * k, top + 2 * k).Z(), FUR)
    c.fill(P().M(cx - 3 * k, top + .5 * k).L(tip, top - 5.8 * k).L(cx + 3 * k, top + .5 * k).Z(), PINK)


def layout(kind):
    """Where the object, ears, tail and any extra face go (tile coordinates, except the extra face)."""
    probe = CatFaceCanvas()
    nx.KINDS[kind](probe)
    x0, y0, x1, y1 = bbox(probe.out)
    s = min(.84, 46 / (y1 - y0), 50 / (x1 - x0))
    tx, ty = 32 - s * (x0 + x1) / 2, 13 - s * y0
    extra = EXTRA_FACE.get(kind) if (kind in NO_NX_FACE or not probe.faces) else None
    if kind in EAR_ANCHOR:
        ax, atop, spread, k = EAR_ANCHOR[kind]
        ears_ = [(tx + s * (ax + side * spread), ty + s * atop + 3, side, k * max(s, .7)) for side in (-1, 1)]
    else:
        fx, _fy, gap = probe.faces[0] if probe.faces else ((x0 + x1) / 2, 0, 5)
        spread = max(9.0, s * (gap + 6))
        ears_ = [(tx + s * fx + side * spread, ty + s * y0 + 3, side, 1.0) for side in (-1, 1)]
    return {"tx": tx, "ty": ty, "s": s, "ears": ears_, "tail": (tx + s * x1, ty + s * y1), "face": extra}


def draw(kind):
    c = MowCanvas(quiet=False)
    if kind.startswith("mascot"):
        portrait(c)
        return c.out
    lay = layout(kind)
    tail(c, *lay["tail"])
    for cx, top, side, k in lay["ears"]:
        ear(c, cx, top, side, k)
    probe = CatFaceCanvas()
    nx.KINDS[kind](probe)
    if lay["face"]:
        cat_face(probe, *lay["face"])
    c.save_transform(lay["tx"], lay["ty"], lay["s"])
    c.out.extend(probe.out)
    c.restore()
    return c.out


def write_dart(path):
    """nx_home/lib/nx_mowmow_layout.dart: the per-kind layout, generated so Dart and Python draw the same pack."""
    names = {"mascot": "generic"}
    dart_kinds = ["phone", "messaging", "camera", "settings", "files", "gallery", "clock", "calendar", "contacts",
                  "search", "browser", "calculator", "recorder", "compass", "remote", "themes", "mascot"]
    rows = []
    for k in dart_kinds:
        lay = layout(k)
        ears_ = ", ".join(f"(x: {x:.3f}, top: {t:.3f}, side: {sd}, k: {kk:.3f})" for x, t, sd, kk in lay["ears"])
        face = "null" if not lay["face"] else "(x: %.3f, y: %.3f, gap: %.3f)" % lay["face"]
        rows.append(f"  NxIconKind.{names.get(k, k)}: MowMowLayout(tx: {lay['tx']:.4f}, ty: {lay['ty']:.4f}, "
                    f"s: {lay['s']:.4f}, ears: [{ears_}], tailX: {lay['tail'][0]:.3f}, tailY: {lay['tail'][1]:.3f}, "
                    f"face: {face}),")
    with open(path, "w") as fh:
        fh.write("// Generated by work/nx-home-icons/mowmow.py (write_dart). Do not edit.\n"
                 "import 'nx_icons.dart';\n\n"
                 "/// Mow Mow cat-object layout: the object's transform (64-unit canvas), its ears and tail, and a face\n"
                 "/// for objects that have no NX face of their own (object coordinates).\n"
                 "class MowMowLayout {\n"
                 "  const MowMowLayout({required this.tx, required this.ty, required this.s, required this.ears,\n"
                 "      required this.tailX, required this.tailY, this.face});\n"
                 "  final double tx, ty, s, tailX, tailY;\n"
                 "  final List<({double x, double top, int side, double k})> ears;\n"
                 "  final ({double x, double y, double gap})? face;\n"
                 "}\n\n"
                 "const mowMowLayout = <NxIconKind, MowMowLayout>{\n" + "\n".join(rows) + "\n};\n")

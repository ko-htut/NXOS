"""NX app icons as Android adaptive icons (VectorDrawable), drawn exactly like NX Home's NxIconPainter.

This is a line-for-line port of nx_home/lib/nx_icons.dart (64-unit canvas, ink outline, NX pastels, face,
sparkle). Keep both in step: `python3 -I nxicons.py --svg DIR` writes SVG twins for a visual parity check
against NX Home's own rendering.

Each icon becomes:
  * nx_icon_<kind>_fg.xml   foreground vector, 108x108 viewport; the 64-unit art is scaled into the
                            centre 60 units so every mark sits inside the adaptive-icon safe circle (r=33);
  * nx_icon_<kind>.xml      <adaptive-icon> with the NX paper background and that foreground.
"""
import math
import os
import sys

INK = "#FF35594D"
MINT = "#FFB9E4CF"
LAVENDER = "#FFD9D1F1"
PEACH = "#FFF6D2B8"
PINK = "#FFF1CAD8"
SKY = "#FFC6E1EF"
BUTTER = "#FFF5E6AD"
CREAM = "#FFFFFCF1"
WHITE = "#FFFFFFFF"
PAPER = "#FFF3F7F4"  # adaptive-icon background: the NX surface tone

ART = 60.0  # the 64-unit art occupies the centre 60 of 108 units
OFFSET = (108 - ART) / 2
SCALE = ART / 64


def f(v):
    s = f"{v:.3f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


class P:
    """Path builder with the same verbs as dart:ui Path."""

    def __init__(self):
        self.d = []

    def M(self, x, y):
        self.d.append(f"M{f(x)},{f(y)}"); return self

    def L(self, x, y):
        self.d.append(f"L{f(x)},{f(y)}"); return self

    def Q(self, x1, y1, x, y):
        self.d.append(f"Q{f(x1)},{f(y1)} {f(x)},{f(y)}"); return self

    def C(self, x1, y1, x2, y2, x, y):
        self.d.append(f"C{f(x1)},{f(y1)} {f(x2)},{f(y2)} {f(x)},{f(y)}"); return self

    def A(self, rx, ry, large, sweep, x, y):
        self.d.append(f"A{f(rx)},{f(ry)} 0 {large} {sweep} {f(x)},{f(y)}"); return self

    def Z(self):
        self.d.append("Z"); return self

    def __str__(self):
        return " ".join(self.d)


def rrect(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    return (P().M(x + r, y).L(x + w - r, y).A(r, r, 0, 1, x + w, y + r).L(x + w, y + h - r)
            .A(r, r, 0, 1, x + w - r, y + h).L(x + r, y + h).A(r, r, 0, 1, x, y + h - r)
            .L(x, y + r).A(r, r, 0, 1, x + r, y).Z())


def oval(x, y, w, h):
    rx, ry, cx = w / 2, h / 2, x + w / 2
    return P().M(cx, y).A(rx, ry, 0, 1, cx, y + h).A(rx, ry, 0, 1, cx, y).Z()


def circle(cx, cy, r):
    return oval(cx - r, cy - r, 2 * r, 2 * r)


class Canvas:
    def __init__(self):
        self.out = []
        self.depth = 0

    # -- drawing ---------------------------------------------------------------------------------------
    def fill(self, d, color):
        self.out.append(("fill", str(d), color, None))

    def stroke(self, d, color=INK, width=2.1):
        self.out.append(("stroke", str(d), color, width))

    def save_rotate(self, cx, cy, radians):
        self.out.append(("group", cx, cy, math.degrees(radians)))

    def restore(self):
        self.out.append(("end",))

    def save_transform(self, tx, ty, scale):
        self.out.append(("xform", tx, ty, scale))

    # -- NxIconPainter helpers -------------------------------------------------------------------------
    def path(self, d, color, outline=True):
        self.fill(d, color)
        if outline:
            self.stroke(d)

    def round(self, x, y, w, h, r, color, outline=True):
        self.path(rrect(x, y, w, h, r), color, outline)

    def circle(self, cx, cy, r, color, outline=True):
        self.path(circle(cx, cy, r), color, outline)

    def face(self, x, y, gap=4.2):
        self.fill(circle(x - gap, y, 1.45), INK)
        self.fill(circle(x + gap, y, 1.45), INK)
        self.fill(circle(x - gap - 3.4, y + 3, 2), PINK)
        self.fill(circle(x + gap + 3.4, y + 3, 2), PINK)
        self.stroke(P().M(x - 2.4, y + 3).Q(x, y + 5.6, x + 2.4, y + 3), INK, 1.6)

    def spark(self, x, y, color, radius=4):
        r = radius
        self.fill(P().M(x, y - r).Q(x + 1, y - 1, x + r, y).Q(x + 1, y + 1, x, y + r)
                  .Q(x - 1, y + 1, x - r, y).Q(x - 1, y - 1, x, y - r).Z(), color)

    def heart(self, x, y, s, color):
        def pt(px, py):
            return x + px * s, y + py * s
        self.fill(P().M(*pt(0, 5)).C(*pt(-10, -1), *pt(-5, -8), *pt(0, -3))
                  .C(*pt(5, -8), *pt(10, -1), *pt(0, 5)).Z(), color)

    def line(self, x1, y1, x2, y2, color=INK, width=2.1):
        self.stroke(P().M(x1, y1).L(x2, y2), color, width)


# -- the icons (same order and numbers as nx_icons.dart) ---------------------------------------------------

def phone(c):
    c.path(P().M(18, 8).C(14, 5, 8, 9, 9, 16).C(11, 35, 29, 53, 47, 55).C(54, 56, 59, 50, 54, 45).L(46, 38)
           .Q(42, 35, 39, 38).L(35, 42).Q(23, 37, 18, 25).L(22, 21).Q(25, 18, 22, 14).Z(), MINT)
    c.stroke(P().M(13, 14).Q(12, 22, 19, 31), CREAM, 2.5)
    c.heart(46, 16, 1.05, PINK)
    c.spark(56, 29, BUTTER, radius=3)


def messaging(c):
    c.path(P().M(17, 10).L(47, 10).Q(57, 10, 57, 20).L(57, 39).Q(57, 49, 47, 49).L(28, 49).L(16, 57).L(17, 48)
           .Q(7, 47, 7, 38).L(7, 20).Q(7, 10, 17, 10).Z(), PINK)
    c.stroke(P().M(16, 18).L(39, 18), CREAM, 2.8)
    c.face(32, 32, gap=6)
    c.heart(50, 8, .55, PEACH)


def camera(c):
    c.round(7, 18, 50, 35, 10, LAVENDER)
    c.path(P().M(19, 18).L(22, 10).L(37, 10).L(42, 18).Z(), LAVENDER)
    c.round(44, 13, 8, 5, 2, PINK, outline=False)
    c.circle(31, 35, 13, CREAM)
    c.circle(31, 35, 8, SKY, outline=False)
    c.circle(31, 35, 4.3, INK, outline=False)
    c.circle(28, 32, 2, WHITE, outline=False)
    c.circle(48, 26, 2.2, BUTTER, outline=False)
    c.stroke(P().M(26, 49).Q(31, 53, 36, 49), INK, 1.7)
    c.spark(56, 9, PEACH, radius=3.4)


def settings(c):
    pts = []
    for i in range(32):
        radius = 26.0 if i % 4 in (0, 3) else 21.5
        a = i * math.pi / 16 - math.pi / 2
        pts.append((32 + math.cos(a) * radius, 32 + math.sin(a) * radius))
    mid = lambda a, b: ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
    p = P().M(*mid(pts[-1], pts[0]))
    for i in range(32):
        n = mid(pts[i], pts[(i + 1) % 32])
        p.Q(pts[i][0], pts[i][1], *n)
    c.path(p.Z(), MINT)
    c.circle(32, 32, 13, CREAM)
    c.face(32, 31, gap=4.5)
    c.spark(54, 11, BUTTER, radius=3.5)


def files(c):
    c.path(P().M(7, 22).L(7, 15).Q(7, 10, 13, 10).L(25, 10).L(31, 17).L(51, 17).Q(57, 17, 57, 23).L(57, 48)
           .Q(57, 54, 51, 54).L(13, 54).Q(7, 54, 7, 48).Z(), PEACH)
    c.round(15, 18, 33, 25, 3, CREAM, outline=False)
    c.stroke(P().M(22, 25).L(40, 25).M(22, 31).L(35, 31), "#FFCAD6CC", 2)
    c.path(P().M(5, 28).Q(5, 24, 10, 24).L(54, 24).Q(59, 24, 58, 29).L(55, 48).Q(54, 54, 48, 54).L(15, 54)
           .Q(9, 54, 8, 49).Z(), BUTTER)
    c.face(32, 38, gap=5)


def gallery(c):
    c.save_rotate(32, 33, -.06)
    c.round(8, 9, 48, 47, 8, CREAM)
    c.round(13, 14, 38, 29, 4, SKY, outline=False)
    c.circle(41, 22, 5.2, BUTTER, outline=False)
    c.path(P().M(13, 40).L(25, 25).Q(27, 23, 29, 26).L(39, 40).Z(), MINT, outline=False)
    c.path(P().M(28, 42).L(40, 31).Q(42, 29, 45, 32).L(51, 40).L(51, 43).L(13, 43).Z(), "#FF80B6A4",
           outline=False)
    c.face(32, 49, gap=4.5)
    c.restore()
    c.spark(56, 8, PINK, radius=3.6)


def clock(c):
    c.round(17, 51, 8, 8, 3, PEACH)
    c.round(40, 51, 8, 8, 3, PEACH)
    c.circle(32, 31, 24, PEACH)
    c.circle(32, 31, 18.5, CREAM)
    for i in range(4):
        a = i * math.pi / 2
        c.line(32 + math.sin(a) * 14.6, 31 - math.cos(a) * 14.6, 32 + math.sin(a) * 16, 31 - math.cos(a) * 16,
               INK, 1.6)
    c.stroke(P().M(32, 18).L(32, 31).L(40, 27), INK, 2.5)
    c.circle(32, 31, 2.2, MINT, outline=False)
    c.face(32, 40, gap=5)
    c.spark(56, 10, LAVENDER, radius=3.5)


def calendar(c):
    c.round(10, 12, 44, 44, 8, CREAM)
    c.path(P().M(10, 26).L(10, 20).Q(10, 12, 18, 12).L(46, 12).Q(54, 12, 54, 20).L(54, 26).Z(), PINK)
    c.line(10, 26, 54, 26)
    for x in (22.0, 42.0):
        c.round(x - 2.3, 6, 4.6, 14, 2.3, LAVENDER)
    for x in (22.0, 32.0, 42.0):
        c.round(x - 2, 32, 4, 4, 1, MINT, outline=False)
    c.face(32, 45, gap=5)
    c.spark(57, 37, BUTTER, radius=3.5)


def contacts(c):
    c.round(10, 7, 42, 51, 9, SKY)
    c.round(48, 16, 8, 9, 3, PINK)
    c.round(48, 31, 8, 9, 3, BUTTER)
    c.round(14, 7, 5, 51, 2, "#FFABD0DE", outline=False)
    c.circle(33, 25, 9, CREAM)
    c.fill(circle(30, 25, 1.15), INK)
    c.fill(circle(36, 25, 1.15), INK)
    c.stroke(P().M(31, 28).Q(33, 30, 35, 28), INK, 1.5)
    c.path(P().M(21, 47).L(21, 44).C(21, 32, 45, 32, 45, 44).L(45, 47).Z(), MINT)
    c.heart(35, 43, .55, PINK)


def search(c):
    c.save_rotate(32, 32, -.12)
    c.path(P().M(39, 40).L(46, 36).L(58, 49).Q(61, 53, 56, 57).Q(53, 60, 50, 56).Z(), PEACH)
    c.circle(27, 26, 21, LAVENDER)
    c.circle(27, 26, 15, CREAM)
    c.stroke(P().M(18, 20).Q(21, 15, 28, 16), WHITE, 2.7)
    c.face(27, 27, gap=4.5)
    c.restore()
    c.spark(54, 9, BUTTER, radius=4)


def browser(c):
    c.circle(31, 32, 24, SKY)
    c.stroke(oval(20, 8, 22, 48), "#FF79ADAF", 1.6)
    c.stroke(P().M(9, 23).Q(31, 30, 53, 23).M(9, 40).Q(31, 33, 53, 40), "#FF79ADAF", 1.6)
    c.round(20, 28, 22, 18, 8, CREAM, outline=False)
    c.face(31, 34, gap=4)
    c.spark(55, 10, BUTTER, radius=5)
    c.spark(8, 51, PINK, radius=3)


def calculator(c):
    c.round(13, 6, 38, 52, 10, BUTTER)
    c.round(18, 11, 28, 16, 5, CREAM)
    c.face(32, 18, gap=4.2)
    keys = [MINT, LAVENDER, PINK, SKY, MINT, PEACH]
    for i, k in enumerate(keys):
        c.round(18.5 + (i % 3) * 10, 31.5 + (i // 3) * 11, 7, 7, 2.4, k)
    c.spark(57, 9, MINT, radius=3.4)


def recorder(c):
    c.stroke(P().M(14, 26).C(14, 49, 50, 49, 50, 26))
    c.line(32, 44, 32, 53)
    c.round(21, 52, 22, 6, 3, MINT)
    c.round(21, 5, 22, 35, 11, PINK)
    for y in (11.0, 15.0):
        c.line(28, y, 36, y, INK, 1.4)
    c.face(32, 25, gap=3.6)
    c.spark(56, 12, SKY, radius=3.4)
    c.heart(9, 12, 0.45, PEACH)


def compass(c):
    c.circle(32, 32, 25, SKY)
    c.circle(32, 32, 19, CREAM)
    for x, y in ((13.0, 32.0), (51.0, 32.0)):
        c.circle(x, y, 1.6, INK, outline=False)
    c.path(P().M(32, 14).L(37, 25).L(27, 25).Z(), PINK)
    c.path(P().M(32, 50).L(36, 41).L(28, 41).Z(), LAVENDER)
    c.face(32, 31, gap=4.6)
    c.spark(57, 8, BUTTER, radius=3.4)


def arc(cx, cy, r, start, sweep):
    x1, y1 = cx + r * math.cos(start), cy + r * math.sin(start)
    x2, y2 = cx + r * math.cos(start + sweep), cy + r * math.sin(start + sweep)
    return P().M(x1, y1).A(r, r, 1 if abs(sweep) > math.pi else 0, 1 if sweep > 0 else 0, x2, y2)


def remote(c):
    for r in (5.0, 9.5):
        c.stroke(arc(42, 13, r, -math.pi * 0.42, math.pi * 0.36), INK, 1.8)
    c.round(18, 9, 26, 50, 12, LAVENDER)
    c.round(27.5, 13, 7, 3.6, 1.8, INK, outline=False)
    c.face(31, 25, gap=3.8)
    c.circle(31, 40, 7, CREAM)
    c.circle(31, 40, 2.4, MINT, outline=False)
    c.circle(25.5, 52, 2.3, PINK, outline=False)
    c.circle(36.5, 52, 2.3, SKY, outline=False)
    c.spark(9, 14, PEACH, radius=3.2)


def themes(c):
    c.path(P().M(32, 8).C(47, 8, 58, 18, 58, 31).C(58, 40, 51, 44, 45, 42).C(40, 40.5, 37, 44, 39, 48)
           .C(41, 53, 37, 57, 30, 57).C(16, 57, 6, 46, 6, 32).C(6, 18, 17, 8, 32, 8).Z(), BUTTER)
    c.circle(20, 23, 4.2, PINK)
    c.circle(33, 17, 4.2, MINT)
    c.circle(46, 23, 4.2, LAVENDER)
    c.circle(14.5, 36, 3.8, SKY)
    c.face(28, 41, gap=4)
    c.spark(58, 8, PEACH, radius=3.4)


# System-only kinds: apps with no launcher entry (Settings, chooser, splash), so NX Home never draws them.

def keyboard(c):
    c.round(6, 14, 52, 38, 10, SKY)
    for i, k in enumerate([MINT, LAVENDER, PINK, BUTTER]):
        c.round(12 + i * 9.5, 20, 7, 7, 2.4, k)
    c.face(32, 35, gap=4.4)
    c.round(19, 43, 26, 5, 2.5, CREAM)
    c.spark(57, 9, PEACH, radius=3.4)


def _phone_frame(c, sky):
    c.round(17, 5, 30, 54, 9, CREAM)
    c.round(21, 9, 22, 46, 6, sky, outline=False)
    c.path(P().M(21, 43).Q(27, 37, 32, 41).Q(37, 45, 43, 39).L(43, 49).Q(43, 55, 37, 55).L(27, 55)
           .Q(21, 55, 21, 49).Z(), MINT, outline=False)


def wallpaper(c):
    _phone_frame(c, SKY)
    c.circle(37, 16, 3.2, BUTTER, outline=False)
    c.face(32, 28, gap=3.6)
    c.spark(55, 10, PINK, radius=3.4)
    c.heart(9, 14, .45, PEACH)


def live_wallpaper(c):
    _phone_frame(c, LAVENDER)
    c.spark(36, 16, BUTTER, radius=3.4)
    c.spark(26, 20, CREAM, radius=2.2)
    c.face(32, 30, gap=3.6)
    for r in (4.5, 8.5):
        c.stroke(arc(49, 30, r, -math.pi * .3, math.pi * .6), INK, 1.8)
    c.spark(10, 12, MINT, radius=3)


def sim(c):
    c.path(P().M(18, 6).L(40, 6).L(50, 16).L(50, 54).Q(50, 58, 46, 58).L(18, 58).Q(14, 58, 14, 54).L(14, 10)
           .Q(14, 6, 18, 6).Z(), BUTTER)
    c.face(32, 19, gap=4)
    c.round(21, 30, 22, 18, 4, LAVENDER)
    c.line(21, 39, 43, 39, INK, 1.4)
    c.line(32, 30, 32, 48, INK, 1.4)
    c.spark(57, 10, MINT, radius=3.2)


GENERIC_COLORS = [MINT, LAVENDER, PEACH, PINK, SKY, BUTTER]


def generic(variant):
    def draw(c):
        c.round(10, 14, 44, 42, 13, GENERIC_COLORS[variant % 6])
        c.path(P().M(31, 17).C(22, 18, 21, 8, 22, 6).C(33, 6, 36, 13, 31, 17).Z(), MINT)
        c.path(P().M(33, 16).C(33, 7, 43, 7, 47, 9).C(46, 18, 37, 21, 33, 16).Z(), "#FF85BEA6")
        c.face(32, 34, gap=6)
        c.spark(55, 9, BUTTER, radius=3.4)
    return draw


KINDS = {
    "phone": phone, "messaging": messaging, "camera": camera, "settings": settings, "files": files,
    "gallery": gallery, "clock": clock, "calendar": calendar, "contacts": contacts, "search": search,
    "browser": browser, "calculator": calculator, "recorder": recorder, "compass": compass, "remote": remote, "themes": themes,
    "keyboard": keyboard, "wallpaper": wallpaper, "live_wallpaper": live_wallpaper, "sim": sim,
    "mascot": generic(0), "mascot_lavender": generic(1),
}


def draw(kind):
    if kind.startswith("mow_"):
        import mowmow
        return mowmow.draw(kind[4:])
    if kind.startswith("naruto_"):
        import naruto
        return naruto.draw(kind.removeprefix("naruto_"))
    if kind.startswith("erosensi_"):
        import erosensi
        return erosensi.draw(kind.removeprefix("erosensi_"))
    if kind.startswith("rouge_"):
        import rouge
        return rouge.draw(kind.removeprefix("rouge_"))
    if kind.startswith("panda_"):
        import panda
        return panda.draw(kind.removeprefix("panda_"))
    if kind.startswith("mandalay_"):
        import mandalay
        return mandalay.draw(kind.removeprefix("mandalay_"))
    if kind.startswith("bagan_"):
        import bagan
        return bagan.draw(kind.removeprefix("bagan_"))
    if kind.startswith("luffy_"):
        import luffy
        return luffy.draw(kind.removeprefix("luffy_"))
    if kind.startswith("cypher_"):
        import cypher
        return cypher.draw(kind.removeprefix("cypher_"))
    c = Canvas()
    KINDS[kind](c)
    return c.out


def vector_xml(kind):
    body, indent = [], "        "
    for op in draw(kind):
        if op[0] == "fill":
            body.append(f'{indent}<path android:fillColor="{op[2]}" android:pathData="{op[1]}" />')
        elif op[0] == "stroke":
            body.append(f'{indent}<path android:fillColor="#00000000" android:strokeColor="{op[2]}" '
                        f'android:strokeWidth="{f(op[3])}" android:strokeLineCap="round" '
                        f'android:strokeLineJoin="round" android:pathData="{op[1]}" />')
        elif op[0] == "group":
            body.append(f'{indent}<group android:pivotX="{f(op[1])}" android:pivotY="{f(op[2])}" '
                        f'android:rotation="{f(op[3])}">')
            indent += "    "
        elif op[0] == "xform":
            body.append(f'{indent}<group android:translateX="{f(op[1])}" android:translateY="{f(op[2])}" '
                        f'android:scaleX="{f(op[3])}" android:scaleY="{f(op[3])}">')
            indent += "    "
        elif op[0] == "end":
            indent = indent[:-4]
            body.append(f"{indent}</group>")
    return ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
            f"<!-- Generated by work/nx-home-icons/nxicons.py from nx_home/lib/nx_icons.dart ({kind}). -->\n"
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
            f'    <group android:translateX="{f(OFFSET)}" android:translateY="{f(OFFSET)}" '
            f'android:scaleX="{f(SCALE)}" android:scaleY="{f(SCALE)}">\n'
            + "\n".join(body) + "\n    </group>\n</vector>\n")


def adaptive_xml(kind, bg="@color/nx_icon_paper"):
    return ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            f'    <background android:drawable="{bg}" />\n'
            f'    <foreground android:drawable="@drawable/nx_icon_{kind}_fg" />\n'
            "</adaptive-icon>\n")


def svg(kind):
    def col(c):
        return "none" if c == "#00000000" else "#" + c[3:], int(c[1:3], 16) / 255
    out, depth = [], 0
    for op in draw(kind):
        if op[0] == "fill":
            hexc, a = col(op[2])
            out.append(f'<path fill="{hexc}" fill-opacity="{a:.3f}" d="{op[1]}"/>')
        elif op[0] == "stroke":
            hexc, a = col(op[2])
            out.append(f'<path fill="none" stroke="{hexc}" stroke-width="{op[3]}" stroke-linecap="round" '
                       f'stroke-linejoin="round" d="{op[1]}"/>')
        elif op[0] == "group":
            out.append(f'<g transform="rotate({op[3]} {op[1]} {op[2]})">')
        elif op[0] == "xform":
            out.append(f'<g transform="translate({op[1]} {op[2]}) scale({op[3]})">')
        elif op[0] == "end":
            out.append("</g>")
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="216" height="216">'
            '<path fill="#F3F7F4" d="M54,0 C9,0 0,9 0,54 C0,99 9,108 54,108 C99,108 108,99 108,54 C108,9 99,0 54,0 Z"/>'
            f'<g transform="translate({OFFSET} {OFFSET}) scale({SCALE})">' + "".join(out) + "</g></svg>")


def write_res(res_dir, kinds, folder="drawable", paper=None):
    """folder="drawable-anydpi-v26" for RROs: an overlay value is used only when its configuration is at least as
    good a match as the target's, and a target's mipmap-xhdpi PNG beats a plain drawable/; anydpi beats every
    density."""
    os.makedirs(os.path.join(res_dir, folder), exist_ok=True)
    os.makedirs(os.path.join(res_dir, "values"), exist_ok=True)
    for k in kinds:
        with open(os.path.join(res_dir, folder, f"nx_icon_{k}_fg.xml"), "w") as fh:
            fh.write(vector_xml(k))
        with open(os.path.join(res_dir, folder, f"nx_icon_{k}.xml"), "w") as fh:
            fh.write(adaptive_xml(k))
    with open(os.path.join(res_dir, "values", "nx_icon_colors.xml"), "w") as fh:
        fh.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
                 f'    <color name="nx_icon_paper">{paper or PAPER}</color>\n</resources>\n')


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--svg":
        os.makedirs(sys.argv[2], exist_ok=True)
        for k in KINDS:
            with open(os.path.join(sys.argv[2], f"{k}.svg"), "w") as fh:
                fh.write(svg(k))
        print(f"{len(KINDS)} SVGs in {sys.argv[2]}")
    else:
        sys.exit("usage: nxicons.py --svg DIR   (RRO building lives in build_icon_overlays.py)")

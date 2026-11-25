"""Luffy (straw hat pirate) icon art shared by NX Home and the Android adaptive icons.

    python3 -I work/nx-home-icons/luffy.py
    python3 -I work/nx-home-icons/luffy.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import generate_pack  # noqa: E402


INK = "#FF2A2320"
RED = "#FFC8362C"
BAND = "#FFB3261E"
STRAW = "#FFE9B949"
STRAW_DARK = "#FFC38F2C"
CREAM = "#FFFFF3DA"
SAND = "#FFF2DDB0"
OCEAN = "#FF1F6FA3"
SEA = "#FF5AA9D6"
SKY = "#FF9AD6F0"
DEEP = "#FF14263F"
WOOD = "#FF9A6338"
BONE = "#FFF4EFE6"

PALETTE = {
    nx.INK: INK, nx.MINT: SEA, nx.LAVENDER: SKY, nx.PEACH: STRAW, nx.PINK: RED,
    nx.SKY: SKY, nx.BUTTER: STRAW, nx.CREAM: CREAM,
    "#FF80B6A4": OCEAN, "#FF85BEA6": OCEAN, "#FFABD0DE": OCEAN,
    "#FF79ADAF": OCEAN, "#FFCAD6CC": SAND,
}


def hat(c, x, y, w, band=BAND, body=STRAW, outline=True):
    """A small straw hat: brim centred at (x, y), brim width w."""
    s = w / 20
    brim = P().M(x - 10 * s, y).Q(x - 10 * s, y + 3.2 * s, x, y + 3.2 * s).Q(x + 10 * s, y + 3.2 * s, x + 10 * s, y) \
        .Q(x + 10 * s, y - 2.6 * s, x, y - 2.6 * s).Q(x - 10 * s, y - 2.6 * s, x - 10 * s, y).Z()
    crown = P().M(x - 5.6 * s, y - .6 * s).C(x - 5.8 * s, y - 10.5 * s, x + 5.8 * s, y - 10.5 * s, x + 5.6 * s, y - .6 * s) \
        .Q(x, y + 1.2 * s, x - 5.6 * s, y - .6 * s).Z()
    c.path(brim, body, outline)
    c.path(crown, body, outline)
    c.fill(P().M(x - 5.5 * s, y - 3.2 * s).Q(x, y - 1.6 * s, x + 5.5 * s, y - 3.2 * s)
           .L(x + 5.6 * s, y - .9 * s).Q(x, y + .9 * s, x - 5.6 * s, y - .9 * s).Z(), band)


def cross_x(c, x, y, r, color=RED, width=2.4):
    c.stroke(P().M(x - r, y - r).L(x + r, y + r).M(x + r, y - r).L(x - r, y + r), color, width)


class LuffyCanvas(Canvas):
    """Reuse each NX object's silhouette in straw-hat colours, with a tiny straw hat as the pack seal."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        hat(self, x, y + 2, gap * 3.4, outline=False)

    def spark(self, x, y, color, radius=4):
        r = radius
        self.fill(P().M(x, y - r).Q(x + 1, y - 1, x + r, y).Q(x + 1, y + 1, x, y + r)
                  .Q(x - 1, y + 1, x - r, y).Q(x - 1, y - 1, x, y - r).Z(), color)


def phone(c):
    c.path(P().M(18, 8).C(14, 5, 8, 9, 9, 16).C(11, 35, 29, 53, 47, 55).C(54, 56, 59, 50, 54, 45)
           .L(46, 38).Q(42, 35, 39, 38).L(35, 42).Q(23, 37, 18, 25).L(22, 21)
           .Q(25, 18, 22, 14).Z(), RED)
    c.path(P().M(13, 27).L(19, 28).Q(24, 36, 34, 41).L(29, 47).Q(18, 39, 13, 27).Z(), STRAW)
    c.stroke(P().M(15, 31).Q(20, 39, 30, 44), STRAW_DARK, 1.1)
    c.stroke(P().M(12, 12).Q(14, 9, 17, 11).L(21, 17).M(47, 44).L(52, 48), "#FFE66A5E", 1.8)
    hat(c, 47, 17, 17)


def messaging(c):
    c.path(P().M(17, 10).L(45, 10).Q(55, 10, 55, 20).L(55, 36).Q(55, 46, 45, 46).L(27, 46)
           .L(15, 53).L(16, 46).Q(7, 45, 7, 36).L(7, 20).Q(7, 10, 17, 10).Z(), CREAM)
    for x in (19, 29, 39):
        c.circle(x, 28, 2.4, INK, outline=False)
    hat(c, 48, 47, 20)


def camera(c):
    c.round(7, 19, 50, 34, 8, RED)
    c.path(P().M(7, 28).L(7, 25).Q(7, 19, 15, 19).L(20, 19).L(24, 12).L(39, 12)
           .L(43, 19).L(49, 19).Q(57, 19, 57, 26).L(57, 28).Z(), CREAM)
    c.line(9, 44, 55, 44, STRAW, 4)
    c.circle(31.5, 36.5, 13.5, STRAW)
    c.circle(31.5, 36.5, 10.5, OCEAN)
    c.stroke(P().M(23.5, 39).Q(27.5, 35.5, 31.5, 39).Q(35.5, 42.5, 39.5, 39), SKY, 2)
    c.circle(27.5, 32.5, 2, BONE, outline=False)
    c.circle(48, 24, 1.8, BAND, outline=False)


def files(c):
    # A treasure map folded into a folder: sand paper, a dashed route and a red X.
    c.path(P().M(8, 18).Q(8, 12, 14, 12).L(25, 12).L(30, 17).L(50, 17).Q(56, 17, 56, 23)
           .L(56, 48).Q(56, 54, 50, 54).L(14, 54).Q(8, 54, 8, 48).Z(), WOOD)
    c.path(P().M(12, 23).L(52, 21).L(53, 50).L(11, 51).Z(), SAND)
    c.stroke(P().M(17, 45).Q(22, 34, 30, 40).Q(37, 45, 40, 33), "#FF8A6A3E", 1.6)
    for x, y in ((18.5, 42), (23, 37), (28, 38.6), (33, 42.6), (37.5, 40)):
        c.fill(nx.circle(x, y, .9), INK)
    cross_x(c, 43, 30, 4)
    c.stroke(P().M(32, 21.5).L(33, 50.5), "#FFD9C08C", 1.2)


def clock(c):
    # Ship's wheel dial.
    for i in range(8):
        a = i * math.pi / 4
        x1, y1 = 32 + math.cos(a) * 20, 32 + math.sin(a) * 20
        x2, y2 = 32 + math.cos(a) * 27, 32 + math.sin(a) * 27
        c.stroke(P().M(x1, y1).L(x2, y2), WOOD, 4.6)
        c.circle(x2, y2, 2.6, WOOD)
    c.circle(32, 32, 21, WOOD)
    c.circle(32, 32, 17, CREAM)
    for i in range(12):
        a = i * math.pi / 6
        r0 = 13.2 if i % 3 else 11.8
        c.line(32 + math.sin(a) * r0, 32 - math.cos(a) * r0, 32 + math.sin(a) * 15, 32 - math.cos(a) * 15, INK,
               1.6 if i % 3 == 0 else 1)
    c.stroke(P().M(32, 32).L(32, 21.5).M(32, 32).L(40, 36), INK, 2.4)
    c.circle(32, 32, 2, RED, outline=False)


def settings(c):
    points = []
    for i in range(32):
        angle = i * math.pi / 16 - math.pi / 2
        r = 25.5 if i % 4 in (0, 3) else 20.5
        points.append((32 + math.cos(angle) * r, 32 + math.sin(angle) * r))

    def between(a, b):
        return (a[0] + b[0]) / 2, (a[1] + b[1]) / 2

    path = P().M(*between(points[-1], points[0]))
    for i, point in enumerate(points):
        path.Q(*point, *between(point, points[(i + 1) % len(points)]))
    c.path(path.Z(), STRAW)
    c.circle(32, 32, 13, RED)
    c.circle(32, 32, 6.5, CREAM)


def browser(c):
    # A globe of open sea with a straw hat sitting on top.
    c.circle(32, 35, 21, SEA)
    c.stroke(nx.oval(23, 14, 18, 42), OCEAN, 1.5)
    c.stroke(P().M(12, 28).Q(32, 34, 52, 28).M(12, 42).Q(32, 36, 52, 42), OCEAN, 1.5)
    c.path(P().M(17, 38).Q(21, 31, 27, 34).Q(29, 39, 24, 42).Q(19, 43, 17, 38).Z(), SAND)
    hat(c, 32, 15, 34)


def straw_hat(c):
    c.circle(32, 34, 26, "#FFFDE9C4", outline=False)
    hat(c, 32, 38, 50)
    c.spark(52, 12, RED, radius=4)
    c.spark(11, 18, OCEAN, radius=3)


def wanted(c):
    # Recents: two stacked poster cards with a straw hat on the front one (no lettering).
    c.save_rotate(32, 32, -.2)
    c.round(11, 10, 35, 43, 4, SAND)
    c.restore()
    c.round(22, 12, 33, 45, 4, CREAM)
    c.round(26, 17, 25, 4, 1.5, INK, outline=False)
    c.round(26, 24, 25, 18, 2, SKY, outline=False)
    hat(c, 38.5, 36, 20)
    c.round(26, 46, 25, 3, 1.5, STRAW_DARK, outline=False)
    c.round(30, 51, 17, 2.5, 1.2, STRAW_DARK, outline=False)


def generic(c, variant):
    colors = (CREAM, STRAW, SKY, SAND, SEA, RED)
    c.round(10, 14, 44, 40, 11, colors[variant])
    c.round(14, 18, 36, 31, 8, CREAM, outline=False)
    hat(c, 32, 38, 30)


BESPOKE = {
    "phone": phone, "messaging": messaging, "camera": camera, "files": files, "clock": clock,
    "settings": settings, "browser": browser, "mascot": straw_hat, "mascot_lavender": wanted,
}


def draw(kind):
    c = LuffyCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("luffy", "Luffy", draw, __doc__)

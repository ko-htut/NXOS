"""Naruto icon art shared by NX Home and the Android adaptive icons.

    python3 -I work/nx-home-icons/naruto.py
    python3 -I work/nx-home-icons/naruto.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import KINDS, generate_pack  # noqa: E402


INK = "#FF25293B"
INDIGO = "#FF3D4158"
STEEL = "#FFADA7A3"
PARCHMENT = "#FFFFF0D6"
PAPER = "#FFFFEBD4"
GOLD = "#FFE4BD7C"
EMBER = "#FFF48A34"
CLAY = "#FFB94A38"
CHAKRA = "#FF65BFE7"
DEEP_BLUE = "#FF337CA8"
MIST = "#FFC7E9F7"
OLIVE = "#FF97A16A"
MOSS = "#FF67744E"

PALETTE = {
    nx.INK: INK, nx.MINT: OLIVE, nx.LAVENDER: STEEL, nx.PEACH: EMBER, nx.PINK: CLAY,
    nx.SKY: CHAKRA, nx.BUTTER: GOLD, nx.CREAM: PARCHMENT,
    "#FF80B6A4": MOSS, "#FF85BEA6": MOSS, "#FFABD0DE": DEEP_BLUE,
    "#FF79ADAF": DEEP_BLUE, "#FFCAD6CC": GOLD,
}


def spiral(c, x, y, radius, color=INK):
    def point(px, py):
        return x + radius * px, y + radius * py

    c.stroke(P().M(*point(.96, -.38)).C(*point(.30, -.98), *point(-.64, -.79), *point(-.76, -.19))
             .C(*point(-.90, .46), *point(-.26, .85), *point(.31, .51))
             .C(*point(.75, .23), *point(.46, -.27), *point(.09, -.22))
             .Q(*point(-.21, -.17), *point(-.05, .13)), color, 1.5)


def leaf(c, x, y, size, color=OLIVE):
    c.path(P().M(x - size, y + .65 * size).Q(x - size, y - .55 * size, x + size, y - .85 * size)
           .Q(x + .9 * size, y + .85 * size, x - size, y + .65 * size).Z(), color)
    c.line(x - size, y + .65 * size, x + .45 * size, y - .38 * size, INK, 1.3)


class NarutoCanvas(Canvas):
    """Reuse each NX object's silhouette with the Leaf Village colors and seals."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        # Small spiral seal in the original object’s inset, keeping its functional details visible.
        spiral(self, x, y + 1, gap * .84)

    def spark(self, x, y, color, radius=4):
        self.fill(P().M(x, y - radius).L(x + radius * .62, y).L(x, y + radius)
                  .L(x - radius * .62, y).Z(), color)

    def heart(self, x, y, s, color):
        self.fill(P().M(x - 6 * s, y + 3 * s).Q(x - 6 * s, y - 3 * s, x + 6 * s, y - 4 * s)
                  .Q(x + 5 * s, y + 5 * s, x - 6 * s, y + 3 * s).Z(), color)


def phone(c):
    c.path(P().M(18, 8).C(14, 5, 8, 9, 9, 16).C(11, 35, 29, 53, 47, 55).C(54, 56, 59, 50, 54, 45)
           .L(46, 38).Q(42, 35, 39, 38).L(35, 42).Q(23, 37, 18, 25).L(22, 21)
           .Q(25, 18, 22, 14).Z(), INDIGO)
    c.path(P().M(13, 28).L(20, 29).Q(25, 36, 34, 41).L(28, 47).Q(18, 39, 13, 28).Z(), EMBER)
    c.line(17, 35, 24, 35, INK, 1.1)
    c.line(22, 41, 30, 39, INK, 1.1)
    c.stroke(P().M(12, 12).Q(14, 9, 17, 11).L(21, 17).M(47, 44).L(52, 48), STEEL, 1.8)
    c.stroke(P().M(16, 34).Q(11, 40, 14, 44), CLAY, 2)
    c.path(P().M(12, 43).L(18, 45).L(19, 55).L(8, 53).L(9, 46).Z(), PARCHMENT)
    spiral(c, 13.6, 49.4, 2.9)


def messaging(c):
    c.path(P().M(17, 10).L(45, 10).Q(55, 10, 55, 20).L(55, 36).Q(55, 46, 45, 46).L(27, 46)
           .L(15, 53).L(16, 46).Q(7, 45, 7, 36).L(7, 20).Q(7, 10, 17, 10).Z(), PARCHMENT)
    for x in (19, 29, 39):
        c.circle(x, 28, 2.4, INK, outline=False)
    c.path(P().M(32, 46).Q(32, 41, 38, 41).Q(39, 35, 45, 37).Q(51, 35, 54, 40)
           .Q(61, 40, 60, 46).Q(60, 52, 54, 52).Q(51, 56, 45, 53).Q(33, 55, 32, 46).Z(), CLAY)
    spiral(c, 46, 46, 5, PARCHMENT)


def camera(c):
    c.round(7, 19, 50, 34, 8, INDIGO)
    c.path(P().M(7, 28).L(7, 25).Q(7, 19, 15, 19).L(20, 19).L(24, 12).L(39, 12)
           .L(43, 19).L(49, 19).Q(57, 19, 57, 26).L(57, 28).Z(), PARCHMENT)
    c.line(9, 44, 55, 44, EMBER, 4)
    spiral(c, 32, 19, 3.7)
    c.circle(31.5, 36.5, 13.5, STEEL)
    c.circle(31.5, 36.5, 10.5, DEEP_BLUE)
    c.stroke(nx.arc(31.5, 36.5, 7.8, .18, 4.2), CHAKRA, 2.3)
    c.stroke(P().M(26, 40).C(23, 33, 28, 29, 33, 33).Q(37, 37, 31, 39), MIST, 1.9)
    c.circle(31.7, 36.8, 1.5, MIST, outline=False)
    c.circle(48, 24, 1.6, EMBER, outline=False)


def files(c):
    c.save_rotate(32, 33, -.28)
    c.round(13, 20, 39, 26, 7, PARCHMENT)
    c.round(12, 20, 8, 26, 4, CLAY)
    c.round(45, 20, 8, 26, 4, EMBER)
    c.path(P().M(13, 18).C(9, 18, 7, 23, 7, 33).C(7, 43, 9, 48, 13, 48)
           .C(17, 48, 19, 43, 19, 33).C(19, 23, 17, 18, 13, 18).Z(), MOSS)
    c.path(P().M(52, 18).C(48, 18, 46, 23, 46, 33).C(46, 43, 48, 48, 52, 48)
           .C(56, 48, 58, 43, 58, 33).C(58, 23, 56, 18, 52, 18).Z(), OLIVE)
    spiral(c, 32, 32, 7)
    c.stroke(P().M(34, 45).C(20, 45, 24, 56, 33, 49).C(43, 42, 48, 53, 37, 51)
             .M(34, 47).Q(35, 54, 29, 58).M(35, 47).Q(38, 53, 44, 55), CLAY, 2.6)
    c.restore()


def clock(c):
    c.path(P().M(48, 41).Q(57, 47, 53, 58).L(49, 57).Q(52, 48, 46, 46).Z(), EMBER)
    c.circle(31, 31, 24, EMBER)
    c.circle(31, 31, 20, PARCHMENT)
    spiral(c, 31, 18, 4.7)
    for angle in (math.pi * .5, math.pi, math.pi * 1.5):
        c.line(31 + math.sin(angle) * 15.5, 31 - math.cos(angle) * 15.5,
               31 + math.sin(angle) * 17.6, 31 - math.cos(angle) * 17.6, INK, 1.5)
    c.stroke(P().M(22, 26).L(31, 31).L(42, 24), INK, 2.4)
    c.circle(31, 31, 1.8, CLAY, outline=False)
    c.circle(50, 46, 2.8, CLAY)


def settings(c):
    points = []
    for i in range(32):
        angle = i * math.pi / 16 - math.pi / 2
        r = 25.5 if i % 4 in (0, 3) else 20.5
        points.append((31 + math.cos(angle) * r, 30 + math.sin(angle) * r))

    def between(a, b):
        return (a[0] + b[0]) / 2, (a[1] + b[1]) / 2

    path = P().M(*between(points[-1], points[0]))
    for i, point in enumerate(points):
        path.Q(*point, *between(point, points[(i + 1) % len(points)]))
    c.path(path.Z(), STEEL)
    c.circle(31, 30, 12.3, INDIGO)
    spiral(c, 31, 30, 8, PARCHMENT)
    leaf(c, 48.5, 48.5, 9.5)


def headband(c):
    c.round(6, 19, 52, 25, 9, INDIGO)
    c.round(11, 19, 42, 25, 7, STEEL)
    c.circle(16, 24, 1.4, INK, outline=False)
    c.circle(48, 24, 1.4, INK, outline=False)
    spiral(c, 32, 30, 11, INK)
    c.path(P().M(47, 44).L(58, 52).L(54, 58).L(44, 44).Z(), EMBER)


def recents(c):
    c.save_rotate(32, 32, -.2)
    c.round(11, 10, 35, 43, 7, INDIGO)
    c.restore()
    c.round(22, 14, 33, 43, 7, PARCHMENT)
    c.round(26, 18, 25, 7, 2, EMBER, outline=False)
    spiral(c, 38, 37, 8)


def generic(c, variant):
    colors = (PARCHMENT, GOLD, STEEL, MIST, OLIVE, EMBER)
    c.round(10, 14, 44, 40, 11, colors[variant])
    c.round(14, 18, 36, 31, 8, PARCHMENT, outline=False)
    spiral(c, 32, 34, 13)
    leaf(c, 49, 49, 7, OLIVE)


BESPOKE = {
    "phone": phone, "messaging": messaging, "camera": camera, "files": files,
    "clock": clock, "settings": settings, "mascot": headband, "mascot_lavender": recents,
}


def draw(kind):
    c = NarutoCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("naruto", "Naruto", draw, __doc__)

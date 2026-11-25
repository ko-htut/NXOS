"""Mandalay app icons with glazed teal, terracotta and brass carving details.

    python3 -I work/nx-home-icons/mandalay.py
    python3 -I work/nx-home-icons/mandalay.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import KINDS, generate_pack  # noqa: E402


INK = "#FF234147"
TEAL = "#FF356068"
TERRACOTTA = "#FF8B332B"
CLAY = "#FFB65541"
BRASS = "#FFD5AB62"
GOLD = "#FFEED199"
PAPER = "#FFF6EDD9"
IVORY = "#FFFFF7E8"
JADE = "#FF85A59B"
BLUE = "#FF9AB7BA"
WOOD = "#FF613B34"

PALETTE = {
    nx.INK: INK, nx.MINT: JADE, nx.LAVENDER: BLUE, nx.PEACH: CLAY, nx.PINK: TERRACOTTA,
    nx.SKY: BLUE, nx.BUTTER: GOLD, nx.CREAM: PAPER, nx.WHITE: IVORY,
    "#FF80B6A4": TEAL, "#FF85BEA6": TEAL, "#FFABD0DE": JADE,
    "#FF79ADAF": TEAL, "#FFCAD6CC": BRASS,
}


def curl(c, x, y, size, color=BRASS):
    def point(px, py):
        return x + size * px, y + size * py

    c.stroke(P().M(*point(-1, .45)).C(*point(-.54, -.6), *point(.26, -.72), *point(.7, -.25))
             .C(*point(1.16, .21), *point(.48, .7), *point(.04, .43))
             .Q(*point(-.2, .26), *point(.14, .1)), color, 1.55)


def rosette(c, x, y, radius, color=BRASS):
    petal = P().M(x, y - radius * .2).Q(x - radius * .43, y - radius * .63, x, y - radius)
    petal.Q(x + radius * .43, y - radius * .63, x, y - radius * .2).Z()
    for index in range(6):
        c.save_rotate(x, y, index * math.pi / 3)
        c.fill(petal, color)
        c.restore()
    c.circle(x, y, radius * .24, GOLD, outline=False)


class MandalayCanvas(Canvas):
    """Use the existing recognizable objects with the Mandalay craft palette."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        curl(self, x, y + 1, gap * .96, TEAL)

    def spark(self, x, y, color, radius=4):
        self.path(P().M(x, y - radius).L(x + radius * .6, y).L(x, y + radius)
                  .L(x - radius * .6, y).Z(), BRASS, outline=False)


def handset(c):
    c.path(P().M(18, 7).C(13, 5, 8, 9, 9, 16).C(11, 36, 30, 54, 47, 56)
           .C(54, 57, 58, 51, 54, 46).L(46, 39).Q(42, 35, 38, 39).L(35, 42)
           .Q(23, 36, 18, 25).L(22, 21).Q(25, 18, 22, 14).Z(), TEAL)
    c.stroke(P().M(12, 18).Q(14, 35, 34, 49).Q(39, 52, 46, 53), BRASS, 1.45)
    for x, y, rotation in ((17, 28, .88), (23, 36, .78), (31, 43, .59), (39, 48, .3)):
        c.save_rotate(x, y, rotation)
        curl(c, x, y, 3.2)
        c.restore()
    c.stroke(P().M(12, 12).Q(16, 8, 19, 12).M(41, 41).Q(43, 39, 47, 43), JADE, 1.8)


def messaging(c):
    c.path(P().M(18, 10).L(46, 10).Q(56, 10, 56, 20).L(56, 36).Q(56, 46, 46, 46)
           .L(27, 46).L(17, 54).L(17, 46).Q(8, 46, 8, 36).L(8, 20).Q(8, 10, 18, 10).Z(), TEAL)
    c.round(12, 14, 40, 28, 7, PAPER)
    c.stroke(P().M(14, 18).Q(16, 15.5, 21, 15.5).L(42, 15.5), GOLD, 1.4)
    for x in (23, 32, 41):
        c.circle(x, 28, 2.45, TEAL, outline=False)
    c.line(18, 50, 24, 45, JADE, 1.2)


def camera(c):
    c.round(8, 21, 48, 32, 5.5, TERRACOTTA)
    c.path(P().M(8, 29).L(8, 24).Q(8, 19, 14, 19).L(21, 19).L(25, 13)
           .L(39, 13).L(43, 19).L(50, 19).Q(56, 19, 56, 24).L(56, 29).Z(), TEAL)
    c.round(12, 15, 8, 4, 1.4, BRASS)
    c.round(27, 15, 10, 3.5, 1.25, BRASS, outline=False)
    c.line(10, 29, 54, 29, BRASS, 1.35)
    c.circle(32, 37, 13.1, BRASS)
    c.circle(32, 37, 10, INK, outline=False)
    c.circle(32, 37, 7.1, WOOD, outline=False)
    c.circle(32.8, 37.8, 5, BRASS, outline=False)
    c.circle(30.1, 34.1, 1.85, IVORY, outline=False)
    c.round(44.5, 22.3, 6, 3.5, 1, GOLD, outline=False)
    curl(c, 15, 46, 3.6)
    curl(c, 49, 46, 3.6)


def files(c):
    c.path(P().M(11, 24).L(11, 16).Q(11, 11, 16, 11).L(27, 11)
           .L(32, 17).L(48, 17).Q(53, 17, 53, 22).L(53, 47).L(11, 47).Z(), TERRACOTTA)
    c.round(17, 17, 29, 23, 2, IVORY)
    c.round(21, 21, 29, 21, 2, GOLD)
    c.line(26, 25, 45, 25, PAPER, 1.5)
    c.round(8, 29, 48, 25, 6, CLAY)
    c.stroke(P().M(11, 48).L(11, 37).Q(11, 32, 16, 32).L(48, 32), TERRACOTTA, 1.4)
    curl(c, 47, 46, 6.25)
    c.line(38, 50, 49, 50, BRASS, 1.35)


def clock(c):
    c.circle(32, 32, 24.5, TEAL)
    c.circle(32, 32, 19.7, PAPER)
    c.stroke(nx.arc(32, 32, 22.4, 3.53, 1.26), JADE, 1.55)
    for angle in (0, math.pi * .5, math.pi, math.pi * 1.5):
        sine, cosine = math.sin(angle), math.cos(angle)
        c.circle(32 + sine * 19, 32 - cosine * 19, 1.9, BRASS, outline=False)
    for angle in (math.pi * .25, math.pi * .75, math.pi * 1.25, math.pi * 1.75):
        sine, cosine = math.sin(angle), math.cos(angle)
        c.line(32 + sine * 15, 32 - cosine * 15, 32 + sine * 16.5, 32 - cosine * 16.5, WOOD, 1.3)
    c.stroke(P().M(24, 25).L(32, 32).L(43, 24), INK, 2.2)
    c.circle(32, 32, 2.15, BRASS)


def settings(c):
    points = []
    for i in range(32):
        angle = i * math.pi / 16 - math.pi / 2
        radius = 26 if i % 4 in (0, 3) else 21
        points.append((32 + math.cos(angle) * radius, 32 + math.sin(angle) * radius))

    def midpoint(a, b):
        return (a[0] + b[0]) / 2, (a[1] + b[1]) / 2

    ring = P().M(*midpoint(points[-1], points[0]))
    for i, point in enumerate(points):
        ring.Q(*point, *midpoint(point, points[(i + 1) % len(points)]))
    c.path(ring.Z(), TEAL)
    c.circle(32, 32, 14.2, BRASS)
    c.circle(32, 32, 11, WOOD, outline=False)
    rosette(c, 32, 32, 9)


def browser(c):
    c.circle(32, 32, 23.8, TEAL)
    c.stroke(nx.oval(21, 8, 22, 48), BRASS, 1.8)
    c.stroke(P().M(11, 22).Q(32, 28, 53, 22).M(8, 32).L(56, 32)
             .M(11, 42).Q(32, 36, 53, 42), BRASS, 1.7)
    c.line(32, 8.5, 32, 55.5, BRASS, 1.55)
    c.stroke(nx.arc(32, 32, 20.5, 3.35, .8), JADE, 1.6)


def home(c):
    # Low crenellated fort gate, without the palace roof or religious symbols.
    c.path(P().M(8, 25).L(8, 19).L(12, 16).L(16, 19).L(16, 24).L(20, 24).L(20, 18)
           .L(24, 15).L(28, 18).L(28, 23).L(36, 23).L(36, 18).L(40, 15).L(44, 18)
           .L(44, 24).L(48, 24).L(48, 19).L(52, 16).L(56, 19).L(56, 48)
           .Q(56, 52, 51, 52).L(13, 52).Q(8, 52, 8, 48).Z(), TERRACOTTA)
    c.path(P().M(21, 52).L(21, 37).Q(21, 27, 32, 27).Q(43, 27, 43, 37).L(43, 52).Z(), BRASS)
    c.path(P().M(26, 52).L(26, 38).Q(26, 32, 32, 32).Q(38, 32, 38, 38).L(38, 52).Z(), INK)
    c.stroke(P().M(11, 32).L(17, 32).M(47, 32).L(53, 32).M(12, 43).L(17, 43)
             .M(47, 43).L(52, 43), CLAY, 1.75)


def recents(c):
    c.save_rotate(26, 33, -.18)
    c.round(10, 10, 34, 40, 6, TERRACOTTA)
    c.restore()
    c.round(22, 13, 32, 42, 6, TEAL)
    c.round(26, 18, 24, 26, 3, PAPER, outline=False)
    curl(c, 37, 31, 6.25, WOOD)
    c.line(30, 50, 46, 50, BRASS, 1.75)


def generic(c, variant):
    covers = (TEAL, TERRACOTTA, JADE, BRASS, BLUE, CLAY)
    c.round(10, 11, 44, 42, 9, covers[variant])
    c.round(15, 16, 34, 32, 6, PAPER)
    rosette(c, 32, 32, 9, TERRACOTTA)
    c.circle(19, 21, 1.25, BRASS, outline=False)
    c.circle(45, 43, 1.25, BRASS, outline=False)


BESPOKE = {
    "phone": handset, "messaging": messaging, "camera": camera, "files": files,
    "clock": clock, "settings": settings, "browser": browser, "mascot": home, "mascot_lavender": recents,
}


def draw(kind):
    c = MandalayCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("mandalay", "Mandalay", draw, __doc__)

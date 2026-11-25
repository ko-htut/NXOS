"""Pastel studio illustrations for the erosensi NX icon pack.

    python3 -I work/nx-home-icons/erosensi.py
    python3 -I work/nx-home-icons/erosensi.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import KINDS, generate_pack  # noqa: E402


INK = "#FF2D264C"
LILAC = "#FFC8BDF2"
LAVENDER = "#FFE6D8FA"
PERIWINKLE = "#FFB7BAED"
DEEP_LILAC = "#FF8075B7"
PINK = "#FFF2BDC7"
ROSE = "#FFCC7699"
ICE = "#FFEAF4FF"
BLUE = "#FFBAD8F0"
SEA_GLASS = "#FFB9DDD9"
PARCHMENT = "#FFFFE4BC"
PAPER = "#FFFFF3EC"
WHITE = "#FFFFFAFA"

PALETTE = {
    nx.INK: INK, nx.MINT: SEA_GLASS, nx.LAVENDER: LILAC, nx.PEACH: PARCHMENT, nx.PINK: PINK,
    nx.SKY: BLUE, nx.BUTTER: PARCHMENT, nx.CREAM: PAPER, nx.WHITE: WHITE,
    "#FF80B6A4": PERIWINKLE, "#FF85BEA6": DEEP_LILAC, "#FFABD0DE": ICE,
    "#FF79ADAF": DEEP_LILAC, "#FFCAD6CC": LAVENDER,
}


class StudioCanvas(Canvas):
    """Keep the readable NX objects and replace their colors and inset details."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        self.stroke(P().M(x - gap, y - 1.5).L(x + gap, y - 1.5)
                    .M(x - gap, y + 2.2).L(x + gap * .55, y + 2.2), DEEP_LILAC, 1.35)


def bow(c, x, y):
    c.path(P().M(x - 1.6, y + 1).Q(x - 4, y + 4, x - 7, y + 10).L(x - 4, y + 9)
           .L(x - 2, y + 10).Q(x - 1, y + 6, x + 1, y + 2).Z(), PINK)
    c.path(P().M(x, y + 1).Q(x + 3, y + 4, x + 6, y + 10).L(x + 7, y + 8.5)
           .L(x + 9.5, y + 8).Q(x + 6, y + 3, x + 2, y).Z(), PINK)
    c.path(P().M(x, y).C(x - 11, y - 9, x - 12, y + 4, x - 5, y + 4).L(x, y + 2)
           .C(x + 13, y + 10, x + 12, y - 8, x + 2, y - 1).Z(), PINK)
    c.circle(x, y + .6, 2.25, ROSE)


def star(c, x, y, radius):
    points = []
    for i in range(10):
        angle = i * math.pi / 5 - math.pi / 2
        r = radius if i % 2 == 0 else radius * .52
        points.append((x + r * math.cos(angle), y + r * math.sin(angle)))
    path = P().M(*points[0])
    for point in points[1:]:
        path.L(*point)
    c.path(path.Z(), PARCHMENT)


def pencil(c, x, y, length):
    c.save_rotate(x, y + length / 2, .54)
    c.round(x - 2.7, y, 5.4, length - 3, 1.6, PARCHMENT)
    c.path(P().M(x - 2.7, y + length - 4).L(x, y + length).L(x + 2.7, y + length - 4).Z(), PAPER)
    c.line(x - 2.2, y + 4, x + 2.2, y + 4, INK, 1.2)
    c.round(x - 2.55, y + .2, 5.1, 3.8, 1.3, PINK, outline=False)
    c.restore()


def phone(c):
    c.path(P().M(18, 7).C(13, 5, 8, 10, 9, 16).C(11, 36, 30, 54, 46, 56).C(53, 57, 58, 51, 55, 46)
           .L(47, 39).Q(43, 35, 39, 38).L(35, 42).Q(23, 36, 18, 25).L(22, 21)
           .Q(25, 18, 22, 14).Z(), LILAC)
    c.stroke(P().M(13, 14).Q(15, 10, 18, 11).M(33, 46).Q(39, 50, 47, 51), LAVENDER, 2.4)
    c.circle(14.5, 34.5, 3, WHITE)
    bow(c, 14.5, 43)


def messaging(c):
    c.path(P().M(17, 10).L(44, 10).L(57, 23).L(57, 37).Q(57, 47, 47, 47).L(27, 47)
           .L(16, 55).L(16, 47).Q(7, 46, 7, 37).L(7, 20).Q(7, 10, 17, 10).Z(), BLUE)
    c.path(P().M(44, 10).L(57, 23).L(49, 23).Q(44, 23, 44, 18).Z(), PINK)
    c.line(15, 18, 36, 18, ICE, 2.1)
    for x in (21, 31, 41):
        c.circle(x, 30, 2.15, INK, outline=False)


def camera(c):
    c.path(P().M(17, 17).L(21, 17).L(23, 12).Q(24, 9, 28, 9).L(37, 9).Q(41, 9, 42, 12)
           .L(44, 17).L(48, 17).Q(57, 17, 57, 26).L(57, 46).Q(57, 54, 49, 54).L(15, 54)
           .Q(7, 54, 7, 46).L(7, 26).Q(7, 17, 17, 17).Z(), PERIWINKLE)
    c.line(13, 22, 51, 22, ICE, 3)
    c.round(27, 13, 10, 3, 1.4, LILAC, outline=False)
    c.circle(32, 36, 13, PAPER)
    c.circle(32, 36, 9.2, DEEP_LILAC, outline=False)
    c.circle(33, 37, 6.8, LILAC, outline=False)
    c.circle(29.5, 33, 2.2, ICE, outline=False)
    c.circle(35.5, 39.6, 1.1, ICE, outline=False)
    c.round(45, 26, 7, 3.1, 1.5, PINK, outline=False)


def files(c):
    c.save_rotate(42, 28, .16)
    c.round(29, 12, 25, 29, 2, LAVENDER)
    c.restore()
    c.round(20, 8, 31, 33, 2, PAPER)
    c.round(13, 14, 32, 29, 2, WHITE)
    for y in (20, 24, 28):
        c.line(18, y, 39, y, LILAC, 1.4)
    c.path(P().M(11, 26).L(25, 26).Q(28, 26, 29, 29).L(30, 32).L(54, 32)
           .Q(58, 32, 57, 36).L(54, 49).Q(53, 54, 48, 54).L(13, 54)
           .Q(7, 54, 7, 48).L(7, 31).Q(7, 26, 11, 26).Z(), PARCHMENT)
    c.round(41, 36, 11, 6, 1.3, LILAC, outline=False)


def clock(c):
    c.stroke(P().M(17, 46).L(13, 57).M(46, 46).L(50, 57), INK, 2.9)
    c.path(P().M(10, 19).Q(6, 11, 11, 7).Q(18, 2, 23, 11).Z(), LILAC)
    c.path(P().M(41, 11).Q(46, 2, 53, 7).Q(58, 11, 54, 19).Z(), LILAC)
    c.circle(32, 32, 22, LILAC)
    c.circle(32, 32, 17.7, PAPER)
    for angle in (0, math.pi * .5, math.pi, math.pi * 1.5):
        c.line(32 + math.sin(angle) * 13, 32 - math.cos(angle) * 13,
               32 + math.sin(angle) * 15, 32 - math.cos(angle) * 15, DEEP_LILAC, 1.5)
    c.stroke(P().M(31, 25).L(32, 32).L(39, 28), INK, 2.2)
    c.circle(32, 32, 1.9, DEEP_LILAC, outline=False)
    star(c, 51, 49, 8.5)


def settings(c):
    points = []
    for i in range(32):
        angle = i * math.pi / 16 - math.pi / 2
        radius = 24.7 if i % 4 in (0, 3) else 19.5
        points.append((30 + math.cos(angle) * radius, 31 + math.sin(angle) * radius))

    def midpoint(a, b):
        return (a[0] + b[0]) / 2, (a[1] + b[1]) / 2

    path = P().M(*midpoint(points[-1], points[0]))
    for i, point in enumerate(points):
        path.Q(*point, *midpoint(point, points[(i + 1) % len(points)]))
    c.path(path.Z(), PERIWINKLE)
    c.circle(30, 31, 9.5, PAPER)
    pencil(c, 50, 41, 17)


def browser(c):
    c.circle(31, 31, 24, BLUE)
    c.stroke(nx.oval(21, 7, 20, 48), DEEP_LILAC, 1.7)
    c.stroke(P().M(9, 22).Q(31, 28, 53, 22).M(7, 32).L(55, 32)
             .M(9, 42).Q(31, 36, 53, 42), DEEP_LILAC, 1.65)
    c.path(P().M(39, 53).L(42, 44).Q(43, 42, 45, 42).L(54, 40).L(53, 48)
           .Q(52, 51, 49, 51).Z(), PINK)


def home(c):
    c.round(11, 8, 43, 46, 7, LILAC)
    c.round(15, 12, 35, 35, 4, ICE, outline=False)
    c.stroke(P().M(22, 36).Q(24, 24, 37, 31).Q(38, 33, 43, 25), DEEP_LILAC, 1.8)
    c.circle(32, 50, 1.4, PAPER, outline=False)
    pencil(c, 46, 37, 21)


def recents(c):
    c.save_rotate(25, 30, -.15)
    c.round(10, 9, 34, 41, 6, SEA_GLASS)
    c.restore()
    c.round(22, 13, 32, 42, 6, LILAC)
    c.round(26, 17, 24, 22, 3, PAPER, outline=False)
    c.line(29, 44, 46, 44, ICE, 1.8)
    c.circle(32, 25, 2.2, PINK, outline=False)
    c.path(P().M(28, 35).L(38, 25).L(48, 35).Z(), PERIWINKLE, outline=False)


def generic(c, variant):
    covers = (LILAC, PINK, BLUE, PARCHMENT, SEA_GLASS, PERIWINKLE)
    c.round(11, 10, 43, 45, 7, covers[variant])
    c.round(17, 15, 30, 34, 4, PAPER, outline=False)
    c.path(P().M(36, 12).L(45, 12).L(45, 29).L(41, 26).L(36, 29).Z(), PINK)
    for y in (32, 37, 42):
        c.line(21, y, 37, y, DEEP_LILAC, 1.5)


BESPOKE = {
    "phone": phone, "messaging": messaging, "camera": camera, "files": files,
    "clock": clock, "settings": settings, "browser": browser, "mascot": home, "mascot_lavender": recents,
}


def draw(kind):
    c = StudioCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("erosensi", "Erosensi", draw, __doc__)

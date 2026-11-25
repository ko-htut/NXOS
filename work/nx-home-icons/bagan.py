"""Bagan icons with stepped terracotta brick, limestone, and glazed details.

    python3 -I work/nx-home-icons/bagan.py
    python3 -I work/nx-home-icons/bagan.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import KINDS, generate_pack  # noqa: E402


INK = "#FF26343C"
CLAY = "#FFA64C34"
DARK_CLAY = "#FF743F30"
BRICK = "#FFC17355"
GOLD = "#FFD7AD63"
PAPER = "#FFF5E8D0"
IVORY = "#FFFFF5E1"
JADE = "#FF467C71"
SAGE = "#FF8EB1A0"
SLATE = "#FF66808C"
MIST = "#FFA9C0C3"

PALETTE = {
    nx.INK: INK, nx.MINT: SAGE, nx.LAVENDER: MIST, nx.PEACH: BRICK, nx.PINK: CLAY,
    nx.SKY: MIST, nx.BUTTER: GOLD, nx.CREAM: PAPER, nx.WHITE: IVORY,
    "#FF80B6A4": JADE, "#FF85BEA6": JADE, "#FFABD0DE": SAGE,
    "#FF79ADAF": SLATE, "#FFCAD6CC": GOLD,
}


def brick_corner(c, x, y, unit):
    """A three-step brick corner, worked into the face of a card or tile."""
    c.path(P().M(x, y).L(x, y - unit).L(x + unit, y - unit)
           .L(x + unit, y - 2 * unit).L(x + 2 * unit, y - 2 * unit)
           .L(x + 2 * unit, y - 3 * unit).L(x + 3 * unit, y - 3 * unit)
           .L(x + 3 * unit, y).Z(), CLAY, outline=False)
    c.stroke(P().M(x, y - unit).L(x + 3 * unit, y - unit)
             .M(x + unit, y - 2 * unit).L(x + 3 * unit, y - 2 * unit)
             .M(x + 2 * unit, y).L(x + 2 * unit, y - unit), GOLD, 1.1)


class BaganCanvas(Canvas):
    """Retain the familiar app objects and use the Bagan craft palette."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        self.stroke(P().M(x - gap, y + 1.6).L(x - gap * .52, y + 1.6).L(x - gap * .52, y - 1.4)
                    .L(x + gap * .52, y - 1.4).L(x + gap * .52, y + 1.6).L(x + gap, y + 1.6), INK, 1.35)

    def spark(self, x, y, color, radius=4):
        self.path(P().M(x, y - radius).L(x + radius * .68, y).L(x, y + radius)
                  .L(x - radius * .68, y).Z(), GOLD, outline=False)


def phone(c):
    c.path(P().M(18, 7).C(13, 5, 8, 9, 9, 16).C(11, 36, 30, 54, 47, 56)
           .C(54, 57, 58, 51, 54, 46).L(46, 39).Q(42, 35, 38, 39).L(35, 42)
           .Q(23, 36, 18, 25).L(22, 21).Q(25, 18, 22, 14).Z(), JADE)
    c.stroke(P().M(12, 15).Q(12, 28, 23, 40).Q(33, 50, 46, 52), SAGE, 2.35)
    c.stroke(P().M(14, 11).L(20, 20).M(40, 40).L(50, 49), GOLD, 1.2)


def messaging(c):
    c.path(P().M(18, 10).L(46, 10).Q(56, 10, 56, 20).L(56, 36).Q(56, 46, 46, 46)
           .L(27, 46).L(17, 54).L(17, 46).Q(8, 46, 8, 36).L(8, 20).Q(8, 10, 18, 10).Z(), PAPER)
    c.stroke(P().M(11, 34).L(11, 21).Q(11, 14, 18, 14).L(43, 14), GOLD, 2.1)
    c.stroke(P().M(26, 43).L(45, 43).Q(52, 43, 53, 37), CLAY, 1.45)
    for x in (22, 32, 42):
        c.circle(x, 28, 2.4, DARK_CLAY, outline=False)


def camera(c):
    c.path(P().M(21, 20).L(25, 12).L(39, 12).L(43, 20).Z(), CLAY)
    c.stroke(P().M(25, 17).L(28, 14.5).L(36.5, 14.5).L(39, 17), GOLD, 1.35)
    c.round(12, 16, 8, 4.5, 1.25, DARK_CLAY)
    c.round(7, 20, 50, 33, 6.5, CLAY)
    c.round(9, 25, 46, 22, 2, BRICK, outline=False)
    c.line(9, 28, 55, 28, GOLD, 1.4)
    c.line(10, 47.5, 54, 47.5, DARK_CLAY, 1.45)
    c.circle(32, 36, 13, GOLD)
    c.circle(32, 36, 9.7, JADE)
    c.stroke(nx.arc(32, 36, 6.6, 3.45, 1.45), SAGE, 1.7)
    c.circle(29.45, 33.5, 1.35, IVORY, outline=False)
    c.round(46, 23, 5.7, 3.4, 1.1, DARK_CLAY, outline=False)


def files(c):
    c.round(9, 16, 46, 34, 5, BRICK)
    c.save_rotate(35, 24, .12)
    c.round(20, 10, 31, 31, 2, IVORY)
    c.stroke(P().M(25, 16).L(46, 16).M(25, 20).L(44, 20), GOLD, 1.4)
    c.restore()
    c.path(P().M(12, 25).L(25, 25).Q(28, 25, 29, 29).L(30, 32).L(52, 32)
           .Q(56, 32, 56, 36).L(56, 48).Q(56, 54, 50, 54).L(13, 54)
           .Q(8, 54, 8, 49).L(8, 29).Q(8, 25, 12, 25).Z(), GOLD)
    brick_corner(c, 36, 51.5, 5.25)
    c.stroke(P().M(11, 46).L(11, 30).Q(11, 28, 15, 28).L(24, 28), IVORY, 1.25)


def clock(c):
    c.circle(32, 32, 24.6, DARK_CLAY)
    c.circle(32, 32, 22.3, GOLD, outline=False)
    c.circle(32, 32, 19.6, PAPER)
    for angle in (0, math.pi * .5, math.pi, math.pi * 1.5):
        x = 32 + math.sin(angle) * 16.8
        y = 32 - math.cos(angle) * 16.8
        c.round(x - 1.7, y - 1.7, 3.4, 3.4, .4, CLAY, outline=False)
    for angle in (math.pi * .25, math.pi * .75, math.pi * 1.25, math.pi * 1.75):
        sine, cosine = math.sin(angle), math.cos(angle)
        c.line(32 + sine * 14.5, 32 - cosine * 14.5, 32 + sine * 17, 32 - cosine * 17, GOLD, 1.35)
    c.stroke(P().M(23, 25).L(32, 32).L(42, 25), INK, 2.15)
    c.circle(32, 32, 1.95, CLAY, outline=False)


def settings(c):
    points = []
    for i in range(32):
        angle = i * math.pi / 16 - math.pi / 2
        radius = 26 if i % 4 in (0, 3) else 20.75
        points.append((32 + math.cos(angle) * radius, 32 + math.sin(angle) * radius))

    def midpoint(a, b):
        return (a[0] + b[0]) / 2, (a[1] + b[1]) / 2

    ring = P().M(*midpoint(points[-1], points[0]))
    for i, point in enumerate(points):
        ring.Q(*point, *midpoint(point, points[(i + 1) % len(points)]))
    c.path(ring.Z(), DARK_CLAY)
    c.circle(32, 32, 13.5, CLAY, outline=False)
    for i in range(8):
        c.save_rotate(32, 32, i * math.pi / 4)
        c.stroke(P().M(32, 29).Q(26.6, 24.6, 32, 20.2).Q(37.4, 24.6, 32, 29), IVORY, 1.35)
        c.restore()
    c.circle(32, 32, 3.2, GOLD)


def browser(c):
    c.circle(32, 32, 23.8, INK)
    c.circle(32, 32, 22.1, JADE, outline=False)
    c.stroke(nx.oval(22, 9.8, 20, 44.4), PAPER, 1.75)
    c.stroke(P().M(11, 23).Q(32, 28, 53, 23).M(9, 32).L(55, 32)
             .M(11, 41).Q(32, 36, 53, 41), PAPER, 1.6)
    c.line(32, 10, 32, 54, GOLD, 1.35)


def home(c):
    c.path(P().M(8, 52).L(8, 39).L(15, 39).L(15, 31).L(22, 31).L(22, 22)
           .L(29, 22).L(29, 14).L(35, 14).L(35, 22).L(42, 22).L(42, 31).L(49, 31)
           .L(49, 39).L(56, 39).L(56, 52).Z(), CLAY)
    c.stroke(P().M(9, 42).L(55, 42).M(16, 35).L(48, 35).M(23, 27).L(41, 27), GOLD, 1.45)
    c.path(P().M(25, 52).L(25, 42).Q(25, 37, 32, 34).Q(39, 37, 39, 42).L(39, 52).Z(), PAPER)


def recents(c):
    c.save_rotate(25, 32, -.16)
    c.round(12, 10, 31, 41, 5, JADE)
    c.restore()
    c.round(22, 13, 33, 42, 5, CLAY)
    c.round(26, 17, 25, 33, 3, PAPER, outline=False)
    brick_corner(c, 33, 47, 5.4)


def generic(c, variant):
    covers = (CLAY, JADE, GOLD, BRICK, SLATE, SAGE)
    c.round(10, 11, 44, 42, 8, covers[variant])
    c.round(15, 16, 34, 32, 5, PAPER)
    brick_corner(c, 22, 42, 6.6)


BESPOKE = {
    "phone": phone, "messaging": messaging, "camera": camera, "files": files,
    "clock": clock, "settings": settings, "browser": browser, "mascot": home, "mascot_lavender": recents,
}


def draw(kind):
    c = BaganCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("bagan", "Bagan", draw, __doc__)

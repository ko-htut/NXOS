"""Panda Cute icon art shared by NX Home and Android adaptive icons.

    python3 -I work/nx-home-icons/panda.py
    python3 -I work/nx-home-icons/panda.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import KINDS, generate_pack  # noqa: E402


INK = "#FF273C35"
BAMBOO_DARK = "#FF346D59"
BAMBOO = "#FFBEE0C6"
SAGE = "#FF80AE92"
PAPER = "#FFFFF5DF"
CREAM = "#FFFFFCF4"
SAND = "#FFF2DBA9"
BLUSH = "#FFF1B9BF"
SKY = "#FFA9D7E3"
RAIN = "#FF5C91A5"
LILAC = "#FFCDC1DD"

PALETTE = {
    nx.INK: INK, nx.MINT: BAMBOO, nx.LAVENDER: LILAC, nx.PEACH: SAND, nx.PINK: BLUSH,
    nx.SKY: SKY, nx.BUTTER: PAPER, nx.CREAM: CREAM, nx.WHITE: CREAM,
    "#FF80B6A4": SAGE, "#FF85BEA6": BAMBOO_DARK, "#FFABD0DE": SKY,
    "#FF79ADAF": RAIN, "#FFCAD6CC": SAGE,
}


def leaf(c, x, y, size, color=BAMBOO):
    c.path(P().M(x - size, y + size * .53)
           .Q(x - size * .7, y - size * .65, x + size, y - size * .85)
           .Q(x + size * .8, y + size * .7, x - size, y + size * .53).Z(), color)
    c.line(x - size * .73, y + size * .4, x + size * .48, y - size * .41, BAMBOO_DARK, 1.05)


class PandaCanvas(Canvas):
    """Preserve the NX app objects with bamboo tones and panda accents."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        for side in (-1, 1):
            eye = x + side * gap
            self.save_rotate(eye, y, side * .3)
            self.fill(nx.oval(eye - 2.05, y - 2.55, 4.1, 5.1), INK)
            self.restore()
            self.fill(nx.circle(eye - .42, y - .67, .65), CREAM)
        self.fill(nx.oval(x - 1.35, y + 2.3, 2.7, 1.75), INK)
        self.stroke(P().M(x - 1.8, y + 4.2).Q(x, y + 5.3, x + 1.8, y + 4.2), INK, 1.05)

    def spark(self, x, y, color, radius=4):
        self.fill(P().M(x - radius, y + radius * .68)
                  .Q(x - radius * .75, y - radius * .64, x + radius, y - radius * .78)
                  .Q(x + radius * .7, y + radius * .67, x - radius, y + radius * .68).Z(), BAMBOO_DARK)


def panda_head(c, x, y, radius):
    scale = radius / 15
    c.save_transform(x - radius, y - radius, scale)
    c.circle(5.8, 7.1, 4.8, INK, outline=False)
    c.circle(24.2, 7.1, 4.8, INK, outline=False)
    c.path(P().M(3, 17).C(3, 10, 7, 6.5, 15, 6.5).C(23, 6.5, 27, 10, 27, 17)
           .C(27, 23, 22, 26, 15, 26).C(8, 26, 3, 23, 3, 17).Z(), CREAM)
    c.face(15, 15, gap=4.6)
    c.fill(nx.oval(5.8, 18.7, 3.3, 2.1), BLUSH)
    c.fill(nx.oval(20.9, 18.7, 3.3, 2.1), BLUSH)
    c.restore()


def phone(c):
    c.path(P().M(18, 7).C(13, 5, 8, 10, 9, 16).C(11, 36, 30, 54, 47, 56)
           .C(54, 57, 58, 51, 54, 46).L(46, 39).Q(42, 35, 38, 39).L(35, 42)
           .Q(23, 36, 18, 25).L(22, 21).Q(25, 18, 22, 14).Z(), BAMBOO)
    c.stroke(P().M(13, 14).Q(15, 10, 18, 11).M(31, 46).Q(41, 51, 47, 51), CREAM, 2.3)
    c.stroke(P().M(15, 27).L(20, 27).M(18, 32).L(24, 32), BAMBOO_DARK, 1.65)
    c.line(39, 29, 54, 13, BAMBOO_DARK, 1.8)
    leaf(c, 47, 19, 7)


def messaging(c):
    c.circle(14, 13, 5.9, INK, outline=False)
    c.circle(50, 13, 5.9, INK, outline=False)
    c.path(P().M(18, 12).L(46, 12).Q(56, 12, 56, 22).L(56, 36).Q(56, 46, 46, 46)
           .L(28, 46).L(17, 54).L(17, 46).Q(8, 46, 8, 36).L(8, 22).Q(8, 12, 18, 12).Z(), CREAM)
    c.fill(nx.oval(14, 32, 6.2, 3.4), BLUSH)
    c.fill(nx.oval(43.8, 32, 6.2, 3.4), BLUSH)
    for x in (24, 32, 40):
        c.circle(x, 28, 2.2, BAMBOO_DARK, outline=False)


def camera(c):
    c.circle(17.5, 17.5, 5.2, INK, outline=False)
    c.circle(46.5, 17.5, 5.2, INK, outline=False)
    c.round(7, 20, 50, 33, 8.5, SKY)
    c.path(P().M(21, 20).L(25, 14).L(39, 14).L(43, 20).Z(), BAMBOO)
    c.stroke(P().M(13, 27).L(23, 27).M(42, 27).L(51, 27), CREAM, 2)
    c.circle(32, 36, 13.4, CREAM)
    c.circle(32, 36, 9.5, INK, outline=False)
    c.circle(33, 37, 6, RAIN, outline=False)
    c.stroke(nx.arc(32, 36, 6.4, 3.4, 1.45), SKY, 1.7)
    c.circle(34.2, 38.4, 1.15, CREAM, outline=False)
    c.round(44.5, 43, 7.6, 3.7, 1.5, BLUSH, outline=False)


def files(c):
    nx.files(c)
    leaf(c, 49, 42, 6.4)


def clock(c):
    c.circle(16, 14, 5.4, INK, outline=False)
    c.circle(48, 14, 5.4, INK, outline=False)
    c.round(15, 48, 9, 9, 3, SAGE)
    c.round(40, 48, 9, 9, 3, SAGE)
    c.circle(32, 32, 22.8, BAMBOO)
    c.circle(32, 32, 18.7, CREAM)
    for angle in (0, math.pi * .5, math.pi, math.pi * 1.5):
        sine, cosine = math.sin(angle), math.cos(angle)
        c.line(32 + sine * 14, 32 - cosine * 14, 32 + sine * 16, 32 - cosine * 16, BAMBOO_DARK, 1.5)
    c.stroke(P().M(31, 23).L(32, 32).L(42, 27), INK, 2.35)
    c.circle(32, 32, 2, BAMBOO_DARK, outline=False)
    c.fill(nx.oval(21, 38, 5.2, 2.6), BLUSH)
    c.fill(nx.oval(38, 38, 5.2, 2.6), BLUSH)


def settings(c):
    nx.settings(c)
    leaf(c, 47, 45, 7.2)


def browser(c):
    c.circle(32, 32, 23.9, SKY)
    c.stroke(nx.oval(22, 8, 20, 48), RAIN, 1.65)
    c.stroke(P().M(11, 22).Q(32, 29, 53, 22).M(9, 32).L(55, 32)
             .M(11, 42).Q(32, 35, 53, 42), RAIN, 1.65)
    c.stroke(nx.arc(32, 32, 20, 3.52, 1.3), CREAM, 1.8)
    leaf(c, 44, 45, 11.2)


def home(c):
    panda_head(c, 32, 30, 29)
    leaf(c, 49, 47, 8.3)


def recents(c):
    c.save_rotate(25, 30, -.19)
    c.round(11, 10, 33, 40, 6, SAGE)
    c.restore()
    c.round(21, 13, 33, 43, 6, BAMBOO)
    c.round(24, 17, 27, 30, 4, PAPER, outline=False)
    panda_head(c, 37.5, 32, 11.7)
    c.line(29, 51, 46, 51, BAMBOO_DARK, 1.55)


def generic(c, variant):
    covers = (BAMBOO, SKY, SAND, BLUSH, LILAC, SAGE)
    c.round(10, 12, 44, 43, 12, covers[variant])
    panda_head(c, 32, 30, 19.5)
    leaf(c, 49, 48, 5.6)


BESPOKE = {
    "phone": phone, "messaging": messaging, "camera": camera, "files": files,
    "clock": clock, "settings": settings, "browser": browser, "mascot": home, "mascot_lavender": recents,
}


def draw(kind):
    c = PandaCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("panda", "Panda", draw, __doc__)

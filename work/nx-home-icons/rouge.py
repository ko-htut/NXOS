"""Midnight Rouge icon art with rose glass, violet and champagne reflections.

    python3 -I work/nx-home-icons/rouge.py
    python3 -I work/nx-home-icons/rouge.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import KINDS, generate_pack  # noqa: E402


INK = "#FF282237"
NIGHT = "#FF39314F"
SLATE = "#FF54618D"
BLUE = "#FF9BAEDE"
VIOLET = "#FFBDAFF2"
LILAC = "#FFE4DAFE"
BURGUNDY = "#FF8C3F64"
ROSE = "#FFE9A2B5"
CHAMPAGNE = "#FFFFE5DE"
PAPER = "#FFF4E8F1"

PALETTE = {
    nx.INK: INK, nx.MINT: VIOLET, nx.LAVENDER: BLUE, nx.PEACH: ROSE, nx.PINK: ROSE,
    nx.SKY: BLUE, nx.BUTTER: CHAMPAGNE, nx.CREAM: LILAC, nx.WHITE: CHAMPAGNE,
    "#FF80B6A4": SLATE, "#FF85BEA6": SLATE, "#FFABD0DE": VIOLET,
    "#FF79ADAF": SLATE, "#FFCAD6CC": VIOLET,
}


class RougeCanvas(Canvas):
    """Retain each app's silhouette and use small light reflections for decoration."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        self.stroke(P().M(x - gap, y + 1.5).L(x - gap / 2, y - 1.4)
                    .M(x - .2, y + 1.5).L(x + gap / 2 - .2, y - 1.4), BURGUNDY, 1.55)


def handset(c):
    c.path(P().M(18, 7).C(13, 5, 8, 9, 9, 16).C(11, 36, 30, 54, 47, 56)
           .C(54, 57, 58, 51, 54, 46).L(46, 39).Q(42, 35, 38, 39).L(35, 42)
           .Q(23, 36, 18, 25).L(22, 21).Q(25, 18, 22, 14).Z(), ROSE)
    c.stroke(P().M(12, 16).Q(13, 23, 17, 30).Q(28, 48, 47, 53), BURGUNDY, 2.1)
    c.stroke(P().M(13, 12).Q(16, 9, 19, 13).M(38, 43).Q(42, 38, 46, 43), CHAMPAGNE, 2.45)
    c.stroke(nx.arc(44, 20, 7.8, -.4, 1.3), VIOLET, 2.15)
    c.stroke(nx.arc(44, 20, 12, -.45, 1.3), ROSE, 1.65)


def messaging(c):
    c.path(P().M(18, 10).L(46, 10).Q(56, 10, 56, 20).L(56, 36).Q(56, 46, 46, 46)
           .L(28, 46).L(17, 54).L(17, 46).Q(8, 46, 8, 36).L(8, 20).Q(8, 10, 18, 10).Z(), SLATE)
    c.stroke(P().M(11, 28).L(11, 20).Q(11, 13, 18, 13).L(43, 13), VIOLET, 2.1)
    c.stroke(P().M(28, 43).L(44, 43).Q(52, 43, 53, 36), ROSE, 1.9)
    for x in (22, 32, 42):
        c.circle(x, 28, 2.45, CHAMPAGNE, outline=False)


def camera(c):
    c.round(7, 19, 50, 34, 8, SLATE)
    c.path(P().M(7, 28).L(7, 26).Q(7, 19, 14, 19).L(20, 19).L(24, 12)
           .L(39, 12).L(43, 19).L(50, 19).Q(57, 19, 57, 26).L(57, 28).Z(), VIOLET)
    c.line(10, 45, 54, 45, ROSE, 2.2)
    c.round(45, 21, 7, 4, 1.6, CHAMPAGNE, outline=False)
    c.circle(31.5, 35.5, 13.4, ROSE)
    c.circle(31.5, 35.5, 9.8, NIGHT)
    c.stroke(nx.arc(31.5, 35.5, 6.3, 2.65, 1.6), LILAC, 1.9)
    c.circle(35.6, 38.6, 1.7, VIOLET, outline=False)
    c.line(27, 16, 35, 16, CHAMPAGNE, 1.6)


def files(c):
    c.path(P().M(13, 13).L(24, 13).L(30, 19).L(49, 19).Q(56, 19, 56, 26).L(56, 47)
           .Q(56, 53, 50, 53).L(14, 53).Q(8, 53, 8, 47).L(8, 19).Q(8, 13, 13, 13).Z(), BURGUNDY)
    c.save_rotate(40, 26, .18)
    c.round(29, 11, 20, 26, 2, ROSE)
    c.restore()
    c.round(15, 17, 25, 22, 2, CHAMPAGNE)
    c.stroke(P().M(20, 23).L(34, 23).M(20, 27).L(30, 27), BURGUNDY, 1.4)
    c.path(P().M(11, 31).L(53, 31).Q(58, 31, 57, 36).L(54, 48).Q(53, 54, 47, 54)
           .L(16, 54).Q(10, 54, 9, 48).L(7, 35).Q(6, 31, 11, 31).Z(), VIOLET)
    c.stroke(P().M(12, 35).L(35, 35).M(45, 35).L(51, 35), LILAC, 1.9)
    c.round(38, 41, 11, 6.5, 2, ROSE, outline=False)


def clock(c):
    c.round(13, 48, 9, 9, 3, BURGUNDY)
    c.round(42, 48, 9, 9, 3, BURGUNDY)
    c.circle(32, 30, 24, BURGUNDY)
    c.circle(32, 30, 19, NIGHT)
    c.stroke(nx.arc(32, 30, 21.4, 3.45, 1.3), CHAMPAGNE, 1.65)
    for angle in (0, math.pi * .5, math.pi, math.pi * 1.5):
        sine, cosine = math.sin(angle), math.cos(angle)
        c.line(32 + sine * 14, 30 - cosine * 14, 32 + sine * 16, 30 - cosine * 16, ROSE, 1.6)
    c.stroke(P().M(29, 21).L(32, 30).L(42, 25), CHAMPAGNE, 2.55)
    c.circle(32, 30, 2, VIOLET, outline=False)


def settings(c):
    nx.settings(c)
    c.stroke(nx.arc(32, 32, 10.3, 3.55, 1.45), CHAMPAGNE, 1.8)
    c.stroke(nx.arc(32, 32, 10.3, .15, 1.25), BURGUNDY, 1.55)


def browser(c):
    c.circle(32, 32, 23.5, SLATE)
    c.stroke(nx.oval(22, 9, 20, 46), VIOLET, 1.6)
    c.stroke(P().M(11, 22).Q(32, 29, 53, 22).M(9, 32).L(55, 32)
             .M(11, 42).Q(32, 35, 53, 42), VIOLET, 1.6)
    c.stroke(nx.arc(32, 32, 20.3, 3.55, 1.05), LILAC, 2.1)
    c.stroke(P().M(49, 17).C(59, 17, 61, 24, 53, 33).C(44, 44, 22, 50, 12, 45)
             .Q(7, 42, 12, 36), ROSE, 2.15)


def home(c):
    c.path(P().M(7, 29).L(28, 11).Q(32, 8, 36, 11).L(57, 29).Q(59, 33, 54, 34)
           .L(51, 32).L(51, 49).Q(51, 55, 45, 55).L(19, 55).Q(13, 55, 13, 49)
           .L(13, 32).L(10, 34).Q(5, 34, 7, 29).Z(), BURGUNDY)
    c.round(22, 30, 20, 16, 4, VIOLET)
    c.stroke(P().M(14, 26).L(30, 13).M(37, 14).L(52, 27), ROSE, 2)
    c.stroke(P().M(26, 41).L(32, 34).M(31, 42).L(37, 35), CHAMPAGNE, 1.7)


def recents(c):
    c.save_rotate(25, 31, -.17)
    c.round(11, 10, 32, 42, 7, BURGUNDY)
    c.restore()
    c.round(22, 13, 33, 44, 7, SLATE)
    c.round(26, 18, 25, 27, 4, NIGHT, outline=False)
    c.stroke(P().M(29, 24).L(48, 24).M(29, 30).L(43, 30), VIOLET, 1.7)
    c.line(31, 50, 46, 50, ROSE, 2.25)


def generic(c, variant):
    rims = (ROSE, VIOLET, BLUE, CHAMPAGNE, "#FFC87CAB", "#FF928CBE")
    c.round(10, 11, 44, 43, 11, rims[variant])
    c.round(14, 15, 36, 35, 8, NIGHT)
    c.stroke(P().M(21, 39).L(34, 24).M(28, 41).L(38, 30), rims[variant], 2.3)
    c.spark(42, 23, CHAMPAGNE, radius=4.3)


BESPOKE = {
    "phone": handset, "messaging": messaging, "camera": camera, "files": files,
    "clock": clock, "settings": settings, "browser": browser, "mascot": home, "mascot_lavender": recents,
}


def draw(kind):
    c = RougeCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("rouge", "Rouge", draw, __doc__)

"""Nuclear Cypher (hacker terminal) icon art shared by NX Home and the Android adaptive icons.

    python3 -I work/nx-home-icons/cypher.py
    python3 -I work/nx-home-icons/cypher.py --check
"""

import math
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import nxicons as nx  # noqa: E402
from nxicons import Canvas, P  # noqa: E402
from icon_pack_codegen import generate_pack  # noqa: E402


PHOSPHOR = "#FF39FF88"
ACID = "#FFB6FF3B"
GLASS = "#FF0B1A13"
PANEL = "#FF0F2A1E"
PANEL_2 = "#FF143A2C"
DIM = "#FF1F7A4A"
AMBER = "#FFFFB000"
ALARM = "#FFFF4D6A"
VOID = "#FF070B09"

PALETTE = {
    nx.INK: PHOSPHOR, nx.MINT: PANEL_2, nx.LAVENDER: PANEL, nx.PEACH: AMBER, nx.PINK: ALARM,
    nx.SKY: PANEL, nx.BUTTER: DIM, nx.CREAM: GLASS, nx.WHITE: GLASS,
    "#FF80B6A4": DIM, "#FF85BEA6": DIM, "#FFABD0DE": DIM,
    "#FF79ADAF": DIM, "#FFCAD6CC": PANEL_2,
}


def trefoil(c, x, y, r, color=ACID, hub_hole=True):
    """Radiation trefoil: hub and three 60-degree blades (one down, two up)."""
    r0, r1 = r * .2, r * .32
    c.fill(nx.circle(x, y, r0), color)
    for centre in (90, 210, 330):
        a0, a1 = math.radians(centre - 30), math.radians(centre + 30)
        x0, y0 = x + r1 * math.cos(a0), y + r1 * math.sin(a0)
        x1, y1 = x + r * math.cos(a0), y + r * math.sin(a0)
        x2, y2 = x + r * math.cos(a1), y + r * math.sin(a1)
        x3, y3 = x + r1 * math.cos(a1), y + r1 * math.sin(a1)
        c.fill(P().M(x0, y0).L(x1, y1).A(r, r, 0, 1, x2, y2).L(x3, y3).A(r1, r1, 0, 0, x0, y0).Z(), color)
    if hub_hole:
        c.fill(nx.circle(x, y, r0 * .45), VOID)


def prompt(c, x, y, s=1.0, color=PHOSPHOR):
    """'>_' terminal prompt."""
    c.stroke(P().M(x, y - 4 * s).L(x + 4.5 * s, y).L(x, y + 4 * s), color, 2.2 * s)
    c.stroke(P().M(x + 7 * s, y + 4 * s).L(x + 13 * s, y + 4 * s), color, 2.2 * s)


class CypherCanvas(Canvas):
    """Reuse each NX object's silhouette as dark glass with phosphor outlines and a tiny trefoil seal."""

    def fill(self, d, color):
        super().fill(d, PALETTE.get(color, color))

    def stroke(self, d, color=nx.INK, width=2.1):
        super().stroke(d, PALETTE.get(color, color), width)

    def face(self, x, y, gap=4.2):
        trefoil(self, x, y + 1.5, gap * 1.3)

    def spark(self, x, y, color, radius=4):
        r = radius * .8
        self.fill(P().M(x - r, y - r * .3).L(x + r, y - r * .3).L(x + r, y + r * .3).L(x - r, y + r * .3).Z(),
                  AMBER if color in (nx.PEACH, nx.PINK, AMBER) else ACID)


def phone(c):
    c.path(P().M(18, 8).C(14, 5, 8, 9, 9, 16).C(11, 35, 29, 53, 47, 55).C(54, 56, 59, 50, 54, 45)
           .L(46, 38).Q(42, 35, 39, 38).L(35, 42).Q(23, 37, 18, 25).L(22, 21)
           .Q(25, 18, 22, 14).Z(), PANEL)
    for i, (x, y) in enumerate(((42, 12), (46, 18), (50, 24))):
        c.stroke(P().M(x, y).Q(x + 4, y - 4 + i, x + 8, y - 2), ACID if i == 0 else PHOSPHOR, 1.8)
    c.fill(nx.circle(16, 15, 1.6), ACID)
    c.fill(nx.circle(48, 48, 1.6), ACID)


def messaging(c):
    c.path(P().M(15, 10).L(47, 10).Q(55, 10, 55, 18).L(55, 38).Q(55, 46, 47, 46).L(27, 46)
           .L(15, 54).L(16, 46).Q(7, 45, 7, 38).L(7, 18).Q(7, 10, 15, 10).Z(), GLASS)
    prompt(c, 16, 26, 1.2)
    c.round(36, 29, 5, 3, 1, ACID, outline=False)
    c.stroke(P().M(16, 37).L(42, 37), DIM, 2)


def camera(c):
    c.round(7, 19, 50, 34, 7, PANEL)
    c.path(P().M(7, 28).L(7, 25).Q(7, 19, 14, 19).L(20, 19).L(24, 12).L(39, 12)
           .L(43, 19).L(50, 19).Q(57, 19, 57, 26).L(57, 28).Z(), GLASS)
    c.circle(32, 36.5, 13.5, GLASS)
    c.circle(32, 36.5, 9.5, DIM)
    c.stroke(nx.circle(32, 36.5, 5.5), ACID, 1.6)
    c.fill(nx.circle(32, 36.5, 2), ACID)
    c.round(46, 23, 6, 3, 1, ALARM, outline=False)


def files(c):
    c.path(P().M(8, 18).Q(8, 12, 14, 12).L(25, 12).L(30, 17).L(50, 17).Q(56, 17, 56, 23)
           .L(56, 48).Q(56, 54, 50, 54).L(14, 54).Q(8, 54, 8, 48).Z(), PANEL)
    c.round(8, 24, 48, 30, 6, PANEL_2)
    # padlock
    c.stroke(P().M(27, 36).L(27, 32).Q(27, 27, 32, 27).Q(37, 27, 37, 32).L(37, 36), ACID, 2.2)
    c.round(24, 35, 16, 12, 2.5, GLASS)
    c.fill(nx.circle(32, 40.5, 1.8), ACID)
    c.stroke(P().M(32, 41).L(32, 44), ACID, 1.6)


def clock(c):
    c.circle(32, 32, 25, PANEL)
    c.circle(32, 32, 19, GLASS)
    for i in range(24):
        a = i * math.pi / 12
        r0 = 20.5 if i % 2 else 21.5
        c.line(32 + math.sin(a) * r0, 32 - math.cos(a) * r0, 32 + math.sin(a) * 23.5, 32 - math.cos(a) * 23.5,
               ACID if i % 6 == 0 else DIM, 1.4)
    c.stroke(P().M(32, 32).L(32, 19).M(32, 32).L(42, 36), PHOSPHOR, 2.4)
    c.fill(nx.circle(32, 32, 2.2), ACID)


def settings(c):
    points = []
    for i in range(32):
        angle = i * math.pi / 16 - math.pi / 2
        r = 25.5 if i % 4 in (0, 3) else 20.5
        points.append((32 + math.cos(angle) * r, 32 + math.sin(angle) * r))
    path = P().M(*points[0])
    for point in points[1:]:
        path.L(*point)
    c.path(path.Z(), PANEL)
    c.circle(32, 32, 13.5, GLASS)
    trefoil(c, 32, 32, 11)


def browser(c):
    c.circle(32, 32, 23, GLASS)
    c.stroke(nx.oval(22, 9, 20, 46), PHOSPHOR, 1.5)
    c.stroke(P().M(32, 9).L(32, 55), DIM, 1.3)
    c.stroke(P().M(10, 25).Q(32, 30, 54, 25).M(10, 39).Q(32, 34, 54, 39).M(9, 32).L(55, 32), DIM, 1.3)
    c.fill(nx.circle(44, 20, 2.2), ACID)
    c.fill(nx.circle(21, 41, 1.6), AMBER)


def core(c):
    c.circle(32, 32, 26, GLASS)
    c.stroke(nx.circle(32, 32, 22), DIM, 1.5)
    trefoil(c, 32, 32, 20)
    c.spark(55, 9, ACID, 4)
    c.spark(9, 55, AMBER, 3)


def terminals(c):
    c.round(8, 10, 38, 30, 4, PANEL)
    c.round(18, 22, 38, 32, 4, GLASS)
    c.round(18, 22, 38, 6, 3, PANEL_2)
    for i, color in enumerate((ALARM, AMBER, ACID)):
        c.fill(nx.circle(23 + i * 5, 25, 1.3), color)
    prompt(c, 24, 39, 1)
    c.stroke(P().M(24, 48).L(46, 48), DIM, 1.8)


def generic(c, variant):
    colors = (GLASS, PANEL, PANEL_2, DIM, GLASS, PANEL)
    c.round(10, 14, 44, 40, 9, colors[variant])
    c.round(14, 18, 36, 31, 6, GLASS, outline=False)
    trefoil(c, 32, 34, 11)


BESPOKE = {
    "phone": phone, "messaging": messaging, "camera": camera, "files": files, "clock": clock,
    "settings": settings, "browser": browser, "mascot": core, "mascot_lavender": terminals,
}


def draw(kind):
    c = CypherCanvas()
    if kind.startswith("generic_"):
        generic(c, int(kind.removeprefix("generic_")))
    else:
        BESPOKE.get(kind, nx.KINDS[kind])(c)
    return c.out


if __name__ == "__main__":
    generate_pack("cypher", "Cypher", draw, __doc__)

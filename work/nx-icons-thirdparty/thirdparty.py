"""NX art for third-party apps (not Google apps): one NX object per app, in the N1 style of nxicons.py.

Every drawing uses only the NX palette tokens (INK, MINT, LAVENDER, PEACH, PINK, SKY, BUTTER, CREAM, WHITE and the
nxicons mid greens), so each pack canvas (luffy.LuffyCanvas, bagan.BaganCanvas, ...) recolours it the same way it
recolours the built-in kinds, and every drawing calls face() once, where each pack puts its own seal.

The art says what the app is with a shape (bubble, wallet, bank, tower, tile and so on) plus the brand's colour
family and, where the shape is shared, a one-letter monogram. It is not the brands' own artwork.

    python3 -I work/nx-icons-thirdparty/thirdparty.py            # list kinds
"""
import math
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "nx-home-icons"))
import nxicons as nx  # noqa: E402
from nxicons import (BUTTER, CREAM, INK, LAVENDER, MINT, P, PEACH, PINK, SKY, WHITE,  # noqa: E402
                     arc, circle, oval)

GREEN = "#FF80B6A4"    # nxicons mid green (gallery hills)
LEAF = "#FF85BEA6"     # nxicons leaf green
STEEL = "#FFABD0DE"    # nxicons contacts spine blue
TEAL = "#FF79ADAF"     # nxicons browser meridians
SAGE = "#FFCAD6CC"     # nxicons files ruling


# -- helpers --------------------------------------------------------------------------------------------------------

def glyph(c, d, color=CREAM, width=4.2):
    """An outlined stroke letter or mark: an ink stroke with a narrower colour stroke on top."""
    c.stroke(d, INK, width + 2.6)
    c.stroke(d, color, width)


def mapped(path_ops, tx, ty, s):
    """Rebuild an absolute M/L/Q/C/Z path (list of (verb, coords)) moved by (tx, ty) and scaled by s."""
    p = P()
    for verb, *xy in path_ops:
        pts = [(tx + s * xy[i], ty + s * xy[i + 1]) for i in range(0, len(xy), 2)]
        flat = [v for pt in pts for v in pt]
        {"M": p.M, "L": p.L, "Q": p.Q, "C": p.C}.get(verb, lambda *a: p.Z())(*flat)
    return p


# The NX phone handset (nxicons.phone), as data so it can be drawn small inside other objects.
HANDSET = [("M", 18, 8), ("C", 14, 5, 8, 9, 9, 16), ("C", 11, 35, 29, 53, 47, 55), ("C", 54, 56, 59, 50, 54, 45),
           ("L", 46, 38), ("Q", 42, 35, 39, 38), ("L", 35, 42), ("Q", 23, 37, 18, 25), ("L", 22, 21),
           ("Q", 25, 18, 22, 14), ("Z",)]


def handset(c, cx, cy, s, color=CREAM):
    """The NX handset centred at (cx, cy), s times its size (its box is about 51 x 51)."""
    c.path(mapped(HANDSET, cx - s * 33.5, cy - s * 30.5, s), color)


def tile(c, color, r=14):
    c.round(8, 8, 48, 48, r, color)


def round_bubble(cx, cy, r, tail_x, tail_y):
    """A round speech bubble with a pointed tail toward the lower left."""
    a1, a2 = math.radians(150), math.radians(112)
    x1, y1 = cx + r * math.cos(a1), cy + r * math.sin(a1)
    x2, y2 = cx + r * math.cos(a2), cy + r * math.sin(a2)
    return P().M(x2, y2).A(r, r, 1, 0, x1, y1).L(tail_x, tail_y).Z()


def coin(c, x, y, r, color=BUTTER):
    c.circle(x, y, r, color)
    c.stroke(circle(x, y, r - 2.6), INK, 1)


def bank(c, body, letter):
    """A bank building: pediment with a monogram, two columns and a door panel with the face."""
    c.path(P().M(7, 25).L(32, 8).L(57, 25).Z(), body)
    c.round(9, 24, 46, 6, 2.5, STEEL)
    for x in (12.0, 46.0):
        c.round(x, 30, 6, 17, 2, CREAM)
    c.round(20, 30, 24, 17, 4, CREAM)
    c.face(32, 37, gap=4)
    c.round(6, 46, 52, 9, 3.5, body)
    letter(c)
    c.spark(57, 9, BUTTER, radius=3.2)


def keyboard_body(c, body, key, mark):
    c.round(5, 13, 54, 40, 10, body)
    c.round(11, 19, 24, 20, 5, CREAM)
    mark(c)
    c.face(46, 27, gap=3.2)
    for i, k in enumerate((MINT, LAVENDER, BUTTER, PINK)):
        c.round(11 + i * 11.5, 43, 8.5, 5, 2.2, k, outline=False)
    c.spark(58, 8, key, radius=3.2)


# -- social and messaging -------------------------------------------------------------------------------------------

def facebook(c):
    tile(c, SKY)
    glyph(c, P().M(38.5, 54.5).L(38.5, 30).Q(38.5, 19, 48.5, 19.5).M(30, 33).L(47, 33), CREAM, 5.4)
    c.face(20, 43, gap=3.4)
    c.spark(57, 8, BUTTER, radius=3.4)


def facebook_lite(c):
    tile(c, CREAM)
    glyph(c, P().M(38.5, 54.5).L(38.5, 30).Q(38.5, 19, 48.5, 19.5).M(30, 33).L(47, 33), SKY, 5.4)
    c.face(20, 43, gap=3.4)
    # "Lite": a small feather in the corner.
    c.path(P().M(12, 22).C(12, 14, 18, 10, 25, 10).C(25, 17, 20, 22, 12, 22).Z(), BUTTER)
    c.line(12, 22, 19, 15, INK, 1.2)


def messenger(c):
    c.path(P().M(32, 7).C(46, 7, 57, 16.5, 57, 29).C(57, 41.5, 46, 51, 32, 51).C(29.5, 51, 27.2, 50.7, 25, 50.1)
           .L(14, 56.5).L(14.8, 45.5).C(10, 41.3, 7, 35.5, 7, 29).C(7, 16.5, 18, 7, 32, 7).Z(), SKY)
    c.path(P().M(15.5, 33.5).L(27, 21.5).L(33.5, 27.5).L(48.5, 19.5).L(37, 31.5).L(30.5, 25.5).Z(), CREAM)
    c.face(32, 38.5, gap=3.6)
    c.heart(53, 8, .55, PINK)


def viber(c):
    c.path(P().M(18, 7).L(46, 7).Q(57, 7, 57, 18).L(57, 35).Q(57, 46, 46, 46).L(28, 46).L(17, 56).L(17.5, 46)
           .Q(7, 45, 7, 35).L(7, 18).Q(7, 7, 18, 7).Z(), LAVENDER)
    handset(c, 30, 21.5, .34)
    for r in (4.5, 8):
        c.stroke(arc(37.5, 14.5, r, -math.pi * .5, math.pi * .5), INK, 1.6)
    c.face(32, 37, gap=3.6)
    c.spark(5, 52, PEACH, radius=3)


def telegram(c):
    c.circle(32, 32, 25, SKY)
    c.path(P().M(11, 31).L(48, 15).L(41, 48).L(29, 39.5).Z(), CREAM)
    c.path(P().M(29, 39.5).L(27, 47.5).L(34, 43).Z(), STEEL)
    c.face(32, 29, gap=3.2)
    c.spark(57, 9, BUTTER, radius=3.2)


def _wa_bubble(c, color):
    c.path(P().M(33, 7).C(45.7, 7, 56, 17.3, 56, 30).C(56, 42.7, 45.7, 53, 33, 53).C(29, 53, 25.3, 52, 22, 50.2)
           .L(8, 56).L(13.5, 42.8).C(11.3, 39, 10, 34.6, 10, 30).C(10, 17.3, 20.3, 7, 33, 7).Z(), color)


def whatsapp(c):
    _wa_bubble(c, MINT)
    handset(c, 33, 23.5, .36)
    c.face(33, 39.5, gap=3.6)
    c.spark(56, 8, BUTTER, radius=3)


def whatsapp_business(c):
    _wa_bubble(c, MINT)
    glyph(c, P().M(28, 14).L(28, 33).M(28, 14).L(34.5, 14).Q(39.5, 14, 39.5, 18.5).Q(39.5, 23, 34.5, 23).L(28, 23)
          .M(34.5, 23).Q(41, 23, 41, 28).Q(41, 33, 35, 33).L(28, 33), CREAM, 3.4)
    c.face(33, 41, gap=3.6)
    c.spark(56, 8, PEACH, radius=3)


def instagram(c):
    tile(c, PEACH, r=15)
    c.path(P().M(8, 34).L(8, 41).Q(8, 56, 23, 56).L(41, 56).Q(56, 56, 56, 41).L(56, 34).Q(32, 48, 8, 34).Z(), PINK,
           outline=False)
    tile_outline = nx.rrect(8, 8, 48, 48, 15)
    c.stroke(tile_outline)
    glyph(c, nx.rrect(16, 16, 32, 32, 10), CREAM, 3.2)
    c.circle(32, 32, 9.2, CREAM)
    c.face(32, 31.5, gap=2.6)
    c.circle(41.5, 22.5, 2.1, CREAM, outline=False)
    c.spark(57, 8, BUTTER, radius=3)


def _note(c, dx, dy, color, disc):
    d = P().M(35 + dx, 40 + dy).L(35 + dx, 15 + dy).Q(37 + dx, 23 + dy, 46 + dx, 24 + dy)
    c.stroke(d, color, 5)
    c.fill(circle(27.5 + dx, 40 + dy, 7.8), disc if disc else color)


def tiktok(c):
    tile(c, INK)
    _note(c, -1.7, -1.7, SKY, None)
    _note(c, 1.7, 1.7, PINK, None)
    _note(c, 0, 0, CREAM, CREAM)
    c.face(27.5, 39.5, gap=2.5)
    c.spark(57, 8, BUTTER, radius=3)


def tiktok_lite(c):
    tile(c, SKY)
    _note(c, 1.7, 1.7, PINK, None)
    _note(c, 0, 0, INK, CREAM)
    c.stroke(circle(27.5, 40, 7.8))
    c.face(27.5, 39.5, gap=2.5)
    c.spark(57, 8, BUTTER, radius=3)


def capcut(c):
    c.save_rotate(9, 25, -.3)
    c.round(9, 17, 46, 9, 3, CREAM)
    for x in (16, 26, 36, 46):
        c.fill(P().M(x, 17).L(x + 5, 17).L(x + 1, 26).L(x - 4, 26).Z(), INK)
    c.restore()
    c.round(8, 27, 48, 28, 7, LAVENDER)
    c.round(8, 27, 48, 7, 3, CREAM)
    for x in (15, 25, 35, 45):
        c.fill(P().M(x, 27).L(x + 5, 27).L(x + 2, 34).L(x - 3, 34).Z(), INK)
    c.face(32, 43, gap=4.4)
    c.spark(57, 9, PINK, radius=3.2)


def wechat(c):
    c.path(P().M(23, 8).C(34.6, 8, 43, 15.4, 43, 25).C(43, 34.6, 34.6, 42, 23, 42).C(21, 42, 19, 41.8, 17.2, 41.3)
           .L(10, 45.5).L(10.8, 38).C(6, 34.8, 3.5, 30.2, 3.5, 25).C(3.5, 15.4, 11.4, 8, 23, 8).Z(), MINT)
    c.face(22, 22, gap=4.2)
    c.path(P().M(43, 26).C(52.4, 26, 60, 32.2, 60, 40).C(60, 44.4, 57.6, 48.2, 53.8, 50.8).L(55, 57).L(48.5, 53.4)
           .C(46.8, 53.8, 44.9, 54, 43, 54).C(33.6, 54, 26, 47.8, 26, 40).C(26, 32.2, 33.6, 26, 43, 26).Z(), CREAM)
    c.fill(circle(37.5, 38, 1.7), INK)
    c.fill(circle(48.5, 38, 1.7), INK)
    c.spark(57, 10, BUTTER, radius=3)


def line_app(c):
    tile(c, MINT)
    c.path(P().M(32, 15).C(43.6, 15, 51, 21.6, 51, 29.5).C(51, 37.4, 43.6, 44, 32, 44).C(31, 44, 30, 44, 29, 43.8)
           .L(22, 49).L(22.8, 42).C(16.4, 39.6, 13, 35, 13, 29.5).C(13, 21.6, 20.4, 15, 32, 15).Z(), CREAM)
    c.face(32, 28.5, gap=4)
    c.spark(57, 8, BUTTER, radius=3)


def signal(c):
    for i in range(16):
        a = i * math.pi / 8
        c.stroke(arc(32, 31, 26.5, a + .08, math.pi / 8 - .16), INK, 2.4)
    c.path(round_bubble(32, 31, 20.5, 13, 52), SKY)
    c.face(32, 30, gap=4.4)
    c.spark(58, 6, BUTTER, radius=2.8)


def x_app(c):
    tile(c, CREAM)
    c.stroke(P().M(20, 15).L(44, 39), INK, 5.6)
    c.stroke(P().M(44, 15).L(20, 39), INK, 2.2)
    c.face(32, 46, gap=3.6)
    c.spark(57, 8, SKY, radius=3)


def zoom(c):
    tile(c, SKY)
    c.round(14, 22, 25, 21, 6, CREAM)
    c.path(P().M(40, 29).L(49, 23.5).Q(51, 22.5, 51, 25).L(51, 40).Q(51, 42.5, 49, 41.5).L(40, 36).Z(), CREAM)
    c.face(26.5, 31, gap=3.4)
    c.spark(57, 8, BUTTER, radius=3)


# -- money ----------------------------------------------------------------------------------------------------------

def _wallet(c, body, pocket):
    c.round(12, 11, 30, 14, 4, CREAM)
    c.stroke(P().M(17, 16).L(30, 16), SAGE, 2)
    c.round(6, 19, 50, 36, 9, body)
    c.round(38, 30, 20, 14, 6, pocket)
    c.circle(45, 37, 2.2, CREAM)
    c.face(21, 37, gap=4)


def kbzpay(c):
    _wallet(c, SKY, STEEL)
    coin(c, 46, 15, 9.5)
    c.stroke(P().M(43, 10).L(43, 20).M(49, 10).L(43.4, 15.2).L(49.3, 20), INK, 2.1)


def kbz_mbanking(c):
    bank(c, SKY, lambda c: c.stroke(P().M(29.5, 14).L(29.5, 22).M(35, 14).L(29.8, 18).L(35.2, 22), INK, 1.8))


def wavepay(c):
    coin(c, 32, 24, 15)
    c.face(32, 23.5, gap=4.4)
    c.path(P().M(5, 45).Q(13, 37, 21, 45).Q(29, 53, 37, 45).Q(45, 37, 53, 45).Q(56, 48, 59, 46.5).L(59, 54)
           .Q(59, 58, 55, 58).L(9, 58).Q(5, 58, 5, 54).Z(), SKY)
    c.stroke(P().M(10, 51).Q(16, 47, 22, 51), CREAM, 2)
    c.spark(55, 10, PINK, radius=3.4)
    c.spark(8, 16, SKY, radius=2.6)


def ayapay(c):
    c.stroke(P().M(19, 27).Q(19, 12, 32, 12).Q(45, 12, 45, 27), INK, 2.6)
    c.path(P().M(10, 26).L(54, 26).L(57, 50).Q(58, 56, 52, 56).L(12, 56).Q(6, 56, 7, 50).Z(), PINK)
    c.circle(28, 26, 2.6, BUTTER)
    c.circle(36, 26, 2.6, BUTTER)
    c.face(32, 41, gap=4.4)
    coin(c, 50, 14, 8)
    c.stroke(P().M(46.6, 18.4).L(50, 9.8).L(53.4, 18.4).M(47.8, 15.5).L(52.2, 15.5), INK, 1.8)


def aya_mbanking(c):
    bank(c, PINK, lambda c: c.stroke(P().M(29, 22).L(32, 13.5).L(35, 22).M(30, 19.3).L(34, 19.3), INK, 1.8))


def cbpay(c):
    c.round(8, 8, 48, 48, 11, LAVENDER)
    for x, y in ((13, 13), (39, 13), (13, 39)):
        c.round(x, y, 12, 12, 3.5, CREAM)
        c.round(x + 3.5, y + 3.5, 5, 5, 1.5, INK, outline=False)
    for x, y in ((29, 14), (33, 20), (29, 26), (15, 29), (21, 31), (44, 30)):
        c.round(x, y, 3.4, 3.4, 1, INK, outline=False)
    c.round(28, 33, 24, 18, 6, CREAM)
    c.face(40, 41, gap=3.4)
    c.spark(58, 6, BUTTER, radius=2.8)


def uabpay(c):
    c.round(5, 14, 54, 36, 8, MINT)
    c.round(5, 21, 54, 6, 0.1, GREEN, outline=False)
    c.round(11, 32, 11, 9, 2.4, BUTTER)
    c.line(11, 36.5, 22, 36.5, INK, 1)
    c.face(41, 37, gap=4)
    c.stroke(P().M(12, 45).L(30, 45), CREAM, 2)
    c.spark(57, 8, PEACH, radius=3.2)


def yoma(c):
    # A piggy bank with a Y coin going into its slot.
    c.path(P().M(14, 30).Q(18, 25, 25, 25).L(19.5, 18).Q(25, 17.5, 30, 23.5).L(38, 23.5).Q(53, 23.5, 54, 36)
           .Q(54, 45, 46, 49).L(46, 55).L(39, 55).L(39, 51).L(25, 51).L(25, 55).L(18, 55).L(18, 48)
           .Q(13, 45, 11, 40).L(8, 40).L(8, 31).Z(), PEACH)
    c.round(5.5, 32, 6, 7, 2.5, PINK)
    c.stroke(P().M(54, 34).Q(60, 32, 58, 27), INK, 1.8)
    c.face(29, 37, gap=4)
    c.round(34, 25.5, 9, 2.6, 1.3, INK, outline=False)
    coin(c, 38.5, 13, 8)
    c.stroke(P().M(35.5, 9).L(38.5, 13).L(41.5, 9).M(38.5, 13).L(38.5, 17.2), INK, 1.8)


def mytelpay(c):
    c.round(14, 5, 28, 54, 8, PEACH)
    c.round(18, 11, 20, 36, 4, CREAM)
    c.face(28, 27, gap=3.4)
    c.round(24, 51, 8, 3, 1.5, INK, outline=False)
    coin(c, 46, 43, 10)
    c.stroke(P().M(41.5, 47.5).L(41.5, 38.5).L(46, 44).L(50.5, 38.5).L(50.5, 47.5), INK, 1.8)


def truemoney(c):
    # A stack of coins with a big coin leaning on it.
    for y in (49, 41.5, 34):
        c.round(5, y, 30, 8, 4, BUTTER)
        for x in (11, 17, 23, 29):
            c.line(x, y + 2.6, x, y + 5.4, INK, 1)
    c.circle(40, 33, 18, PEACH)
    c.circle(40, 33, 13.5, CREAM, outline=False)
    c.face(40, 33, gap=4.4)
    c.spark(12, 12, PEACH, radius=3.4)
    c.spark(55, 8, BUTTER, radius=2.8)


# -- telecom --------------------------------------------------------------------------------------------------------

def mpt4u(c):
    c.path(P().M(28.5, 17).L(35.5, 17).L(45, 57).L(19, 57).Z(), BUTTER)
    c.stroke(P().M(27, 24).L(37, 24), INK, 1.4)
    c.circle(32, 11, 4.6, SKY)
    for r in (8.5, 13.5):
        c.stroke(arc(32, 11, r, -math.pi * .25, math.pi * .5), INK, 1.8)
        c.stroke(arc(32, 11, r, math.pi * .75, math.pi * .5), INK, 1.8)
    c.face(32, 44, gap=3.6)
    c.spark(57, 50, PINK, radius=3)


def atom(c):
    for deg in (0, 60, 120):
        c.save_rotate(32, 32, math.radians(deg))
        glyph(c, oval(7, 23, 50, 18), LAVENDER, 2.4)
        c.restore()
    c.circle(32, 32, 10.5, PINK)
    c.face(32, 31.5, gap=3)
    c.circle(54.5, 32, 2.4, BUTTER)
    c.circle(20.75, 12.5, 2.4, MINT)
    c.spark(57, 54, BUTTER, radius=3)


def mytel(c):
    c.round(26, 7, 12, 8, 3, LAVENDER)
    c.round(7, 13, 50, 38, 8, PEACH)
    c.circle(22, 31, 9.5, CREAM)
    c.face(22, 30, gap=2.6)
    for y, w in ((24, 15), (31, 12), (38, 8)):
        c.stroke(P().M(36, y).L(36 + w, y), CREAM, 2.6)
    c.spark(57, 54, SKY, radius=3)


def u9(c):
    tile(c, LAVENDER)
    glyph(c, P().M(16, 16).L(16, 27).Q(16, 35, 23, 35).Q(30, 35, 30, 27).L(30, 16), CREAM, 3.6)
    glyph(c, circle(41.5, 22, 5.5), CREAM, 3.6)
    glyph(c, P().M(47, 22).L(47, 28).Q(47, 35, 40, 35), CREAM, 3.6)
    c.face(32, 45, gap=4)
    c.spark(57, 8, BUTTER, radius=3)


# -- video and music ------------------------------------------------------------------------------------------------

def netflix(c):
    tile(c, PINK)
    glyph(c, P().M(22, 39).L(22, 15).L(42, 39).L(42, 15), CREAM, 4.6)
    c.face(32, 46.5, gap=3.6)
    c.spark(57, 8, BUTTER, radius=3)


def mahar(c):
    c.stroke(P().M(25, 15).L(19, 6).M(39, 15).L(45, 6), INK, 2)
    c.circle(19, 6, 2.2, PINK)
    c.circle(45, 6, 2.2, PINK)
    c.round(6, 14, 52, 38, 9, PEACH)
    c.round(12, 20, 33, 26, 5, CREAM)
    c.face(28.5, 32, gap=4.2)
    c.circle(51.5, 25, 2.6, PINK)
    c.circle(51.5, 33, 2.6, BUTTER)
    c.round(18, 52, 28, 5, 2.5, PEACH)


def spotify(c):
    c.circle(32, 32, 25, MINT)
    c.stroke(P().M(15.5, 22).Q(32, 15, 48.5, 24.5), INK, 3.4)
    c.stroke(P().M(18, 29.5).Q(32, 24.5, 45.5, 31.5), INK, 2.9)
    c.stroke(P().M(20.5, 36.5).Q(32, 33, 42.5, 38), INK, 2.4)
    c.face(32, 45, gap=3.4)
    c.spark(57, 8, BUTTER, radius=3.2)


def mxplayer(c):
    c.path(P().M(20, 8.5).Q(13, 5, 13, 13).L(13, 51).Q(13, 59, 20, 55.5).L(53, 36.5).Q(59, 32, 53, 27.5).Z(), SKY)
    c.face(27, 32, gap=3.8)
    c.spark(57, 9, PEACH, radius=3.4)
    c.spark(52, 54, BUTTER, radius=2.6)


# -- shopping -------------------------------------------------------------------------------------------------------

def shopee(c):
    c.stroke(P().M(23, 23).Q(23, 9, 32, 9).Q(41, 9, 41, 23), INK, 2.6)
    c.path(P().M(10, 22).L(54, 22).L(51, 54).Q(50.6, 57.5, 47, 57.5).L(17, 57.5).Q(13.4, 57.5, 13, 54).Z(), PEACH)
    glyph(c, P().M(37, 28.5).Q(34.5, 26.5, 31.5, 26.8).Q(27, 27.4, 27.6, 30.6).Q(28.2, 33, 32, 33.6)
          .Q(36.6, 34.4, 36.6, 37.4).Q(36.4, 40.6, 31.6, 40.6).Q(28, 40.6, 26.6, 38.4), CREAM, 2.8)
    c.face(32, 48, gap=3.6)
    c.spark(57, 10, BUTTER, radius=3)


def lazada(c):
    def pt(px, py):
        return 32 + px * 4.6, 33 + py * 4.6
    c.path(P().M(*pt(0, 5)).C(*pt(-10, -1), *pt(-5, -8), *pt(0, -3)).C(*pt(5, -8), *pt(10, -1), *pt(0, 5)).Z(), PINK)
    c.path(P().M(24, 12).Q(19, 4, 27, 6).Q(31, 8, 32, 15).Q(33, 8, 37, 6).Q(45, 4, 40, 12).Q(36, 15, 32, 15)
           .Q(28, 15, 24, 12).Z(), LAVENDER)
    c.face(32, 31, gap=4.6)
    c.spark(57, 46, BUTTER, radius=3.2)


def temu(c):
    c.stroke(P().M(5, 13).L(11, 13).L(18, 45).L(49, 45), INK, 2.6)
    c.path(P().M(13, 17).L(55, 17).L(50, 38).Q(49.3, 41, 46, 41).L(18, 41).Z(), BUTTER)
    c.circle(21.5, 52, 4.2, LAVENDER)
    c.circle(45, 52, 4.2, LAVENDER)
    c.face(34, 28, gap=4.2)
    c.spark(57, 7, PEACH, radius=3)


# -- tools ----------------------------------------------------------------------------------------------------------

def psiphon(c):
    c.path(P().M(32, 6).L(54, 13).L(54, 30).Q(54, 48, 32, 58).Q(10, 48, 10, 30).L(10, 13).Z(), PINK)
    glyph(c, P().M(27.5, 34).L(27.5, 15).L(33, 15).Q(39.5, 15, 39.5, 21).Q(39.5, 27, 33, 27).L(27.5, 27), CREAM, 3.4)
    c.face(32, 42, gap=3.6)
    c.spark(57, 52, SKY, radius=3)


def warp(c):
    c.path(P().M(17, 47).Q(6, 47, 6, 38.5).Q(6, 30, 15.5, 30).Q(16.5, 18, 29, 17.5).Q(39.5, 17, 43.5, 26.5)
           .Q(57, 25.5, 58, 36.5).Q(58.5, 47, 47, 47).Z(), PEACH)
    c.face(31, 36, gap=4.4)
    c.round(14, 50, 36, 6, 3, BUTTER)
    c.spark(56, 11, SKY, radius=3.4)


def keyboard_bagan(c):
    def ka(c):  # a stylised Myanmar letter KA
        c.stroke(P().M(23, 31).C(23, 25, 15, 25, 15, 30.5).C(15, 35, 20, 35.5, 21, 33)
                 .M(23, 31).C(23, 25, 31, 25, 31, 30.5).L(31, 34), INK, 2.2)
    keyboard_body(c, PEACH, PINK, ka)


def keyboard_frozen(c):
    def flake(c):
        for i in range(3):
            a = i * math.pi / 3
            dx, dy = math.cos(a) * 7, math.sin(a) * 7
            glyph(c, P().M(23 - dx, 29 - dy).L(23 + dx, 29 + dy), SKY, 1.8)
    keyboard_body(c, LAVENDER, SKY, flake)


KINDS = {
    "facebook": facebook, "facebook_lite": facebook_lite, "messenger": messenger, "viber": viber,
    "telegram": telegram, "whatsapp": whatsapp, "whatsapp_business": whatsapp_business, "instagram": instagram,
    "tiktok": tiktok, "tiktok_lite": tiktok_lite, "capcut": capcut, "wechat": wechat, "line": line_app,
    "signal": signal, "x": x_app, "zoom": zoom,
    "kbzpay": kbzpay, "kbz_mbanking": kbz_mbanking, "wavepay": wavepay, "ayapay": ayapay,
    "aya_mbanking": aya_mbanking, "cbpay": cbpay, "uabpay": uabpay, "yoma": yoma, "mytelpay": mytelpay,
    "truemoney": truemoney,
    "mpt4u": mpt4u, "atom": atom, "mytel": mytel, "u9": u9,
    "netflix": netflix, "mahar": mahar, "spotify": spotify, "mxplayer": mxplayer,
    "shopee": shopee, "lazada": lazada, "temu": temu,
    "psiphon": psiphon, "warp": warp, "keyboard_bagan": keyboard_bagan, "keyboard_frozen": keyboard_frozen,
}


# nxicons.draw reads these prefixes as pack names, so no kind may start with one.
PACK_PREFIXES = ("mow_", "naruto_", "erosensi_", "rouge_", "panda_", "mandalay_", "bagan_", "luffy_", "cypher_")
assert not [k for k in KINDS if k.startswith(PACK_PREFIXES)]


def register():
    """Adds these kinds to nxicons.KINDS (in this process only), so every pack module can draw them."""
    clash = {k for k in KINDS if nx.KINDS.get(k, KINDS[k]) is not KINDS[k]}
    if clash:
        raise SystemExit(f"kind names clash with nxicons: {sorted(clash)}")
    nx.KINDS.update(KINDS)


if __name__ == "__main__":
    print(len(KINDS), "kinds:", " ".join(KINDS))

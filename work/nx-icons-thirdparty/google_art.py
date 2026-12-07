"""NX art for Google apps (google_apps.py): one NX object per app, in the N1 style of nxicons.py.

Same rules as thirdparty.py: only the NX palette tokens (so every pack recolours the drawing), face() exactly once
(where each pack puts its seal), and no kind name starting with a pack prefix. Google's four colours become the NX
family: blue -> SKY, red -> PINK, yellow -> BUTTER, green -> MINT. Each icon says what the app is with an object
(bag, envelope, pin, page, bulb ...); it is not Google's own artwork.

    python3 -I work/nx-icons-thirdparty/google_art.py            # list kinds
"""
import math
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
sys.path.insert(1, str(HERE.parent / "nx-home-icons"))
import nxicons as nx  # noqa: E402
from nxicons import (BUTTER, CREAM, INK, LAVENDER, MINT, P, PEACH, PINK, SKY, WHITE,  # noqa: E402
                     arc, circle, oval)
from thirdparty import GREEN, LEAF, STEEL, TEAL, glyph, keyboard_body  # noqa: E402


def sector(cx, cy, r, a0, a1):
    """A pie slice from angle a0 to a1 (radians, clockwise on screen)."""
    x0, y0 = cx + r * math.cos(a0), cy + r * math.sin(a0)
    x1, y1 = cx + r * math.cos(a1), cy + r * math.sin(a1)
    return P().M(cx, cy).L(x0, y0).A(r, r, 1 if a1 - a0 > math.pi else 0, 1, x1, y1).Z()


def page(c, color, fold=PEACH):
    """A page with a folded top-right corner (Docs, Sheets, Slides)."""
    c.path(P().M(16, 7).L(40, 7).L(50, 17).L(50, 57).Q(50, 57, 46, 57).L(16, 57).Q(12, 57, 12, 53).L(12, 11)
           .Q(12, 7, 16, 7).Z(), color)
    c.path(P().M(40, 7).L(40, 13).Q(40, 17, 44, 17).L(50, 17).Z(), fold)


def play_triangle(c, x, y, w, h, color, outline=True):
    c.path(P().M(x, y).L(x + w, y + h / 2).L(x, y + h).Z(), color, outline)


# -- Google and the Play Store ----------------------------------------------------------------------------------------

def play_store(c):
    # A shopping bag with the play triangle in Google's colours.
    c.stroke(P().M(23, 20).L(23, 15).Q(23, 8, 32, 8).Q(41, 8, 41, 15).L(41, 20), INK, 2.6)
    c.round(9, 18, 46, 39, 11, MINT)
    c.path(P().M(22, 25).L(46, 38).L(22, 51).Z(), SKY)
    c.path(P().M(22, 25).L(34, 38).L(22, 51).Z(), CREAM, outline=False)
    c.stroke(P().M(22, 25).L(46, 38).L(22, 51).Z())
    c.line(34, 38, 46, 38, INK, 1.3)
    c.face(29, 38, gap=2.6)
    c.spark(57, 11, BUTTER, radius=3.4)
    c.spark(8, 13, PINK, radius=2.6)


def google(c):
    # A round "G" in Google's colours, with the face in its bowl.
    c.circle(32, 32, 26, CREAM)
    # Open at the upper right, like a G: red top, yellow left, green bottom, blue lower right into the bar.
    for color, a0, a1 in ((PINK, -2.45, -.72), (BUTTER, 2.45, 3.83), (MINT, .7, 2.45), (SKY, -.08, .7)):
        c.stroke(arc(32, 32, 17, a0, a1 - a0), INK, 8)
        c.stroke(arc(32, 32, 17, a0, a1 - a0), color, 5.4)
    # The crossbar stops short of the bowl's middle, so the face (left of it, below) stays clear.
    c.stroke(P().M(35, 31).L(48.5, 31), INK, 6.2)
    c.stroke(P().M(35.8, 31).L(48.6, 31), SKY, 3.8)
    c.face(26.5, 36, gap=2.4)
    c.spark(55, 9, BUTTER, radius=3)


def gemini(c):
    # A four-point sparkle.
    c.path(P().M(32, 5).Q(34.5, 29.5, 59, 32).Q(34.5, 34.5, 32, 59).Q(29.5, 34.5, 5, 32).Q(29.5, 29.5, 32, 5).Z(),
           LAVENDER)
    c.path(P().M(32, 15).Q(33.5, 30.5, 49, 32).Q(33.5, 33.5, 32, 49).Q(30.5, 33.5, 15, 32).Q(30.5, 30.5, 32, 15).Z(),
           SKY, outline=False)
    c.face(32, 31, gap=3.2)
    c.spark(52, 12, PINK, radius=3.2)
    c.spark(12, 52, BUTTER, radius=2.6)


def assistant(c):
    # A speech bubble with four dots.
    c.path(P().M(16, 9).L(48, 9).Q(57, 9, 57, 18).L(57, 38).Q(57, 47, 48, 47).L(26, 47).L(15, 56).L(16, 47)
           .Q(7, 46, 7, 38).L(7, 18).Q(7, 9, 16, 9).Z(), CREAM)
    for x, col, r in ((17, SKY, 4.2), (27.5, PINK, 3.4), (37, BUTTER, 3.4), (46.5, MINT, 4.2)):
        c.circle(x, 21, r, col)
    c.face(32, 35, gap=4)


def lens(c):
    # A viewfinder: four corner brackets round a lens.
    for d, col in ((P().M(9, 22).L(9, 15).Q(9, 9, 15, 9).L(22, 9), SKY),
                   (P().M(42, 9).L(49, 9).Q(55, 9, 55, 15).L(55, 22), PINK),
                   (P().M(55, 42).L(55, 49).Q(55, 55, 49, 55).L(42, 55), MINT),
                   (P().M(22, 55).L(15, 55).Q(9, 55, 9, 49).L(9, 42), BUTTER)):
        glyph(c, d, col, 4.6)
    c.circle(32, 32, 13, LAVENDER)
    c.circle(32, 32, 8.5, CREAM, outline=False)
    c.face(32, 31.5, gap=3)


# -- web, mail, maps ----------------------------------------------------------------------------------------------

def chrome(c):
    # A ball in three bands with a sky window.
    c.path(sector(32, 32, 25, -math.pi * 5 / 6, -math.pi / 6), PINK, outline=False)
    c.path(sector(32, 32, 25, -math.pi / 6, math.pi / 2), BUTTER, outline=False)
    c.path(sector(32, 32, 25, math.pi / 2, math.pi * 7 / 6), MINT, outline=False)
    c.stroke(circle(32, 32, 25))
    for a in (-math.pi * 5 / 6, -math.pi / 6, math.pi / 2):
        c.line(32 + 12 * math.cos(a), 32 + 12 * math.sin(a), 32 + 25 * math.cos(a), 32 + 25 * math.sin(a), INK, 1.5)
    c.circle(32, 32, 12.5, CREAM)
    c.circle(32, 32, 9, SKY, outline=False)
    c.face(32, 31.5, gap=3)


def gmail(c):
    # An envelope with the M fold.
    c.round(7, 14, 50, 38, 8, CREAM)
    glyph(c, P().M(13, 46).L(13, 22).L(32, 36).L(51, 22).L(51, 46), PINK, 4.6)
    c.face(32, 45, gap=3)
    c.spark(56, 9, BUTTER, radius=3)


def maps(c):
    # A map pin over a patch of ground.
    c.path(oval(13, 46, 38, 11), MINT)
    c.path(P().M(32, 54).C(28, 46, 15, 37, 15, 24).A(17, 17, 0, 1, 49, 24).C(49, 37, 36, 46, 32, 54).Z(), PINK)
    c.circle(32, 24, 10, CREAM)
    c.face(32, 23.5, gap=3)
    c.spark(55, 10, BUTTER, radius=3)


def earth(c):
    # A globe with land.
    c.circle(32, 32, 25, SKY)
    c.path(P().M(14, 22).Q(20, 14, 29, 16).Q(32, 22, 26, 26).Q(20, 30, 14, 28).Z(), MINT, outline=False)
    c.path(P().M(38, 40).Q(46, 36, 53, 41).Q(50, 50, 42, 53).Q(36, 48, 38, 40).Z(), MINT, outline=False)
    c.stroke(circle(32, 32, 25))
    c.round(21, 30, 22, 14, 7, CREAM, outline=False)
    c.face(32, 36, gap=3.4)
    c.spark(55, 9, BUTTER, radius=3)


def translate(c):
    # Two cards: one with a script mark, one with the face.
    c.round(24, 8, 32, 32, 7, SKY)
    glyph(c, P().M(33, 17).L(47, 17).M(40, 13).L(40, 17).M(36, 17).Q(37, 27, 47, 31).M(44, 17).Q(42, 27, 33, 31),
          CREAM, 2.6)
    c.round(8, 24, 32, 32, 7, CREAM)
    glyph(c, P().M(14, 50).L(20.5, 32).L(27, 50).M(16.5, 44).L(24.5, 44), SKY, 2.8)
    c.face(32, 48, gap=2.4)


# -- video and music ------------------------------------------------------------------------------------------------

def youtube(c):
    c.round(6, 14, 52, 37, 13, PINK)
    play_triangle(c, 25, 21, 19, 23, CREAM)
    c.face(30.5, 32.5, gap=2.4)
    c.spark(56, 9, BUTTER, radius=3)


def youtube_music(c):
    c.circle(32, 32, 25, PINK)
    c.stroke(circle(32, 32, 18.5), CREAM, 2.2)
    c.circle(32, 33, 13, CREAM)
    play_triangle(c, 29, 18.5, 8, 9, PINK, outline=False)
    c.face(32, 36, gap=3)
    c.spark(55, 9, BUTTER, radius=3)


def youtube_kids(c):
    c.round(6, 14, 52, 37, 13, BUTTER)
    play_triangle(c, 25, 21, 19, 23, PINK)
    c.face(30.5, 32.5, gap=2.4)
    c.circle(54, 12, 5, SKY)
    c.line(54, 17, 51, 24, INK, 1.2)


def google_tv(c):
    # A screen on a stand.
    c.round(7, 11, 50, 34, 9, SKY)
    c.round(13, 17, 38, 22, 6, CREAM, outline=False)
    c.face(32, 27, gap=4)
    c.path(P().M(25, 45).L(39, 45).L(42, 53).L(22, 53).Z(), PEACH)
    c.spark(57, 7, BUTTER, radius=3)


def play_games(c):
    # A game controller.
    c.path(P().M(17, 20).L(47, 20).Q(57, 20, 58, 32).L(59, 43).Q(60, 52, 52, 52).Q(47, 52, 43, 45).L(21, 45)
           .Q(17, 52, 12, 52).Q(4, 52, 5, 43).L(6, 32).Q(7, 20, 17, 20).Z(), MINT)
    c.round(14, 28, 4, 12, 1.5, CREAM, outline=False)
    c.round(10, 32, 12, 4, 1.5, CREAM, outline=False)
    c.circle(48, 29, 2.6, PINK, outline=False)
    c.circle(53, 34, 2.6, SKY, outline=False)
    c.circle(43, 34, 2.6, BUTTER, outline=False)
    c.face(32, 31, gap=3.4)


def play_books(c):
    # An open book.
    c.path(P().M(32, 18).Q(21, 10, 7, 13).L(7, 50).Q(21, 47, 32, 55).Z(), SKY)
    c.path(P().M(32, 18).Q(43, 10, 57, 13).L(57, 50).Q(43, 47, 32, 55).Z(), CREAM)
    for y in (24, 30):
        c.line(12, y, 26, y + 1.5, CREAM, 2)
    c.face(44, 33, gap=3.2)
    c.spark(56, 7, BUTTER, radius=3)


def news(c):
    # A folded newspaper.
    c.round(8, 10, 48, 44, 7, CREAM)
    c.round(8, 10, 48, 11, 5, SKY)
    c.line(14, 28, 30, 28, INK, 1.6)
    c.line(14, 33, 30, 33, INK, 1.6)
    c.line(14, 38, 26, 38, INK, 1.6)
    c.round(34, 26, 16, 20, 4, BUTTER)
    c.face(42, 36, gap=2.4)


# -- files and work -------------------------------------------------------------------------------------------------

def drive(c):
    # A triangle of three bands.
    c.path(P().M(32, 9).L(56, 51).L(8, 51).Z(), CREAM, outline=False)
    c.stroke(P().M(32, 9).L(8, 51), MINT, 8)
    c.stroke(P().M(32, 9).L(56, 51), BUTTER, 8)
    c.stroke(P().M(8, 51).L(56, 51), SKY, 8)
    c.stroke(P().M(32, 4.5).L(61, 54.5).L(3, 54.5).Z(), INK, 1.8)
    c.stroke(P().M(32, 16.5).L(49.5, 47).L(14.5, 47).Z(), INK, 1.5)
    c.face(32, 37, gap=3)


def docs(c):
    page(c, SKY)
    for y, w in ((24, 26), (30, 26), (36, 18)):
        c.line(18, y, 18 + w, y, CREAM, 2.6)
    c.face(31, 46, gap=3)


def sheets(c):
    page(c, MINT)
    c.round(18, 22, 26, 17, 2, CREAM)
    c.line(18, 30.5, 44, 30.5, INK, 1.3)
    c.line(29, 22, 29, 39, INK, 1.3)
    c.face(31, 47, gap=3)


def slides(c):
    page(c, BUTTER)
    c.round(18, 23, 26, 15, 3, CREAM)
    c.face(31, 47, gap=3)


def keep(c):
    # A note with a light bulb.
    c.round(9, 7, 46, 50, 9, BUTTER)
    c.circle(32, 26, 11, CREAM)
    c.round(27, 36, 10, 8, 2.5, PEACH)
    c.line(28, 41, 36, 41, INK, 1.2)
    c.face(32, 26, gap=3)
    c.spark(48, 13, WHITE, radius=2.6)


def files_go(c):
    # A folder with a file peeking out.
    c.round(16, 10, 30, 22, 5, CREAM)
    c.path(P().M(7, 20).Q(7, 15, 12, 15).L(24, 15).L(28, 20).L(52, 20).Q(57, 20, 57, 25).L(57, 48).Q(57, 53, 52, 53)
           .L(12, 53).Q(7, 53, 7, 48).Z(), SKY)
    c.face(32, 37, gap=4)
    c.spark(55, 9, MINT, radius=3)


def google_photos(c):
    # A four-petal pinwheel.
    for col, rot in ((PINK, 0), (BUTTER, 90), (MINT, 180), (SKY, 270)):
        c.save_rotate(32, 32, math.radians(rot))
        c.path(P().M(32, 32).L(32, 10).Q(44, 10, 44, 22).L(44, 32).Z(), col)
        c.restore()
    c.circle(32, 32, 9, CREAM)
    c.face(32, 31.5, gap=2.6)


def snapseed(c):
    # A leaf.
    c.path(P().M(12, 52).C(10, 30, 24, 12, 53, 10).C(54, 38, 38, 54, 12, 52).Z(), LEAF)
    c.stroke(P().M(14, 50).Q(30, 34, 44, 20), CREAM, 2)
    c.round(26, 30, 18, 12, 6, CREAM, outline=False)
    c.face(35, 35, gap=3)


def classroom(c):
    # A chalkboard with a pupil.
    c.round(6, 10, 52, 38, 6, PEACH)
    c.round(11, 15, 42, 28, 4, GREEN)
    c.line(16, 21, 30, 21, CREAM, 1.8)
    c.line(16, 26, 26, 26, CREAM, 1.8)
    c.circle(42, 30, 7, CREAM)
    c.face(42, 29.5, gap=2.3)
    c.round(20, 48, 24, 6, 3, PEACH)


# -- talk -----------------------------------------------------------------------------------------------------------

def meet(c):
    # A video camera.
    c.round(7, 17, 36, 30, 8, MINT)
    c.path(P().M(43, 27).L(57, 18).L(57, 46).L(43, 37).Z(), SKY)
    c.face(25, 32, gap=4)
    c.spark(55, 9, BUTTER, radius=3)


def google_chat(c):
    # A square speech bubble.
    c.path(P().M(15, 8).L(49, 8).Q(56, 8, 56, 15).L(56, 38).Q(56, 45, 49, 45).L(24, 45).L(13, 55).L(13, 44)
           .Q(8, 42, 8, 37).L(8, 15).Q(8, 8, 15, 8).Z(), MINT)
    c.round(17, 18, 30, 17, 8, CREAM, outline=False)
    c.face(32, 26, gap=4)
    c.spark(55, 52, SKY, radius=3)


# -- account, money, safety -----------------------------------------------------------------------------------------

def google_one(c):
    c.circle(32, 32, 25, LAVENDER)
    glyph(c, P().M(38, 15).L(38, 49).M(38, 15).L(30, 22), CREAM, 5)
    c.face(22, 38, gap=2.6)
    c.spark(55, 9, BUTTER, radius=3)


def wallet(c):
    # A wallet with cards peeking out.
    for y, col in ((10, PINK), (15, BUTTER), (20, MINT)):
        c.round(12, y, 40, 14, 4, col)
    c.round(7, 25, 50, 31, 8, SKY)
    c.round(38, 34, 19, 12, 5, CREAM)
    c.face(22, 40, gap=3.2)
    c.circle(46, 40, 2.2, INK, outline=False)


def authenticator(c):
    # A shield with a key slot.
    c.path(P().M(32, 6).L(53, 14).L(53, 30).Q(53, 47, 32, 57).Q(11, 47, 11, 30).L(11, 14).Z(), SKY)
    c.round(20, 22, 24, 20, 8, CREAM, outline=False)
    c.face(32, 31, gap=3.4)
    c.spark(52, 51, BUTTER, radius=3)


def find_hub(c):
    # Rings round a found phone.
    c.stroke(circle(32, 32, 25), STEEL, 2.2)
    c.stroke(circle(32, 32, 18), STEEL, 2.2)
    c.round(22, 16, 20, 32, 6, MINT)
    c.round(25, 21, 14, 18, 3, CREAM, outline=False)
    c.face(32, 29, gap=2.4)
    c.circle(52, 14, 4.5, PINK)


def family_link(c):
    # A big and a small figure.
    c.path(P().M(8, 56).Q(8, 38, 24, 38).Q(40, 38, 40, 56).Z(), MINT)
    c.circle(24, 26, 11, CREAM)
    c.face(24, 26, gap=3)
    c.path(P().M(38, 56).Q(38, 45, 47, 45).Q(56, 45, 56, 56).Z(), PEACH)
    c.circle(47, 37, 6.5, BUTTER)


# -- home, health, car, keyboard ------------------------------------------------------------------------------------

def google_home(c):
    # A house.
    c.path(P().M(6, 30).L(32, 8).L(58, 30).Z(), SKY)
    c.round(12, 27, 40, 29, 4, CREAM)
    c.round(36, 39, 10, 17, 3, PEACH)
    c.face(24, 39, gap=3.2)
    c.spark(53, 10, BUTTER, radius=3)


def fit(c):
    # A heart.
    s, x, y = 2.5, 32, 35

    def pt(px, py):
        return x + px * s, y + py * s
    heart = P().M(*pt(0, 8)).C(*pt(-12, 1), *pt(-9, -10), *pt(0, -5)).C(*pt(9, -10), *pt(12, 1), *pt(0, 8)).Z()
    c.path(heart, PINK)
    c.round(22, 22, 20, 13, 6, CREAM, outline=False)
    c.face(32, 27.5, gap=3)
    c.spark(55, 9, MINT, radius=3)


def android_auto(c):
    # A car seen from the front.
    c.path(P().M(14, 26).L(20, 13).Q(22, 10, 26, 10).L(38, 10).Q(42, 10, 44, 13).L(50, 26).Z(), SKY)
    c.round(6, 24, 52, 22, 8, PEACH)
    c.round(10, 44, 9, 10, 3, INK, outline=False)
    c.round(45, 44, 9, 10, 3, INK, outline=False)
    c.circle(14, 33, 3.5, BUTTER)
    c.circle(50, 33, 3.5, BUTTER)
    c.face(32, 33, gap=4)


def gboard(c):
    def mark(c):
        # A G: open at the upper right, drawn anticlockwise round the left, ending in its bar.
        c.stroke(arc(23, 29, 6, -.7, -5.3), INK, 4.4)
        c.stroke(arc(23, 29, 6, -.7, -5.3), SKY, 2.4)
        c.line(23.5, 29, 29, 29, SKY, 2.4)
    keyboard_body(c, SKY, PINK, mark)


KINDS = {
    "play_store": play_store, "google": google, "gemini": gemini, "assistant": assistant, "lens": lens,
    "chrome": chrome, "gmail": gmail, "maps": maps, "earth": earth, "translate": translate,
    "youtube": youtube, "youtube_music": youtube_music, "youtube_kids": youtube_kids, "google_tv": google_tv,
    "play_games": play_games, "play_books": play_books, "news": news,
    "drive": drive, "docs": docs, "sheets": sheets, "slides": slides, "keep": keep, "files_go": files_go,
    "google_photos": google_photos, "snapseed": snapseed, "classroom": classroom,
    "meet": meet, "google_chat": google_chat,
    "google_one": google_one, "wallet": wallet, "authenticator": authenticator, "find_hub": find_hub,
    "family_link": family_link,
    "google_home": google_home, "fit": fit, "android_auto": android_auto, "gboard": gboard,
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

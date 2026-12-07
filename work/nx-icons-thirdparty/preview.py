"""Contact sheets of the third-party kinds in every NX icon pack (SVG, plus PNG through Quick Look).

    python3 -I work/nx-icons-thirdparty/preview.py [kind ...]

Writes out/sheet-<n>.svg and out/sheet-<n>.png: one row per kind, one column per pack, with the pack's built-in
phone, browser and generic_0 icons on top for comparison. Nothing outside this folder is written.
"""
from pathlib import Path
import subprocess
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import gen_dart  # noqa: E402
import nxicons as nx  # noqa: E402  (gen_dart put work/nx-home-icons on sys.path)

KINDS = gen_dart.load()[0]

# pack id (IconPacks.kt) -> nxicons.draw prefix, cell background (roughly the pack's home wallpaper tone)
PACKS = [
    ("nx", "", "#EAF3EE"), ("mowmow", "mow_", "#FBEFE3"), ("naruto", "naruto_", "#F6E7D2"),
    ("erosensi", "erosensi_", "#F4E9EE"), ("rouge", "rouge_", "#3A2230"), ("panda", "panda_", "#EEF3E6"),
    ("mandalay", "mandalay_", "#F3E6CF"), ("bagan", "bagan_", "#EAD8BF"), ("luffy", "luffy_", "#CFE8F3"),
    ("cypher", "cypher_", "#0E1512"),
]
CELL, ICON, LABEL = 84, 64, 120


def ops_svg(ops):
    out = []
    for op in ops:
        if op[0] in ("fill", "stroke"):
            color = op[2]
            hexc, alpha = "#" + color[3:], int(color[1:3], 16) / 255
            if op[0] == "fill":
                out.append(f'<path fill="{hexc}" fill-opacity="{alpha:.3f}" d="{op[1]}"/>')
            else:
                out.append(f'<path fill="none" stroke="{hexc}" stroke-opacity="{alpha:.3f}" stroke-width="{op[3]}" '
                           f'stroke-linecap="round" stroke-linejoin="round" d="{op[1]}"/>')
        elif op[0] == "group":
            out.append(f'<g transform="rotate({op[3]} {op[1]} {op[2]})">')
        elif op[0] == "xform":
            out.append(f'<g transform="translate({op[1]} {op[2]}) scale({op[3]})">')
        elif op[0] == "end":
            out.append("</g>")
    return "".join(out)


def draw(prefix, kind):
    if not prefix and kind.startswith("generic_"):
        c = nx.Canvas()
        nx.generic(int(kind[-1]))(c)
        return c.out
    return nx.draw(prefix + kind)


def sheet(kinds, path):
    w = LABEL + CELL * len(PACKS)
    h = 28 + CELL * len(kinds)
    w = h = max(w, h)  # square, so Quick Look's square thumbnail keeps all of it
    body = [f'<rect width="{w}" height="{h}" fill="#FFFFFF"/>']
    for i, (pack, _, _) in enumerate(PACKS):
        body.append(f'<text x="{LABEL + i * CELL + CELL / 2}" y="18" font-family="Helvetica" font-size="12" '
                    f'text-anchor="middle" fill="#333">{pack}</text>')
    for r, kind in enumerate(kinds):
        y = 28 + r * CELL
        body.append(f'<text x="8" y="{y + CELL / 2 + 4}" font-family="Helvetica" font-size="12" fill="#333">{kind}</text>')
        for i, (pack, prefix, bg) in enumerate(PACKS):
            x = LABEL + i * CELL
            body.append(f'<rect x="{x + 2}" y="{y + 2}" width="{CELL - 4}" height="{CELL - 4}" rx="10" fill="{bg}"/>')
            try:
                art = ops_svg(draw(prefix, kind))
            except Exception as e:  # show the failure in the cell instead of stopping the sheet
                art = f'<text x="4" y="32" font-size="7" fill="red">{type(e).__name__}</text>'
            off = (CELL - ICON) / 2
            body.append(f'<g transform="translate({x + off} {y + off}) scale({ICON / 64})">{art}</g>')
    path.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}">'
                    + "".join(body) + "</svg>")


def main():
    out = HERE / "out"
    out.mkdir(exist_ok=True)
    kinds = sys.argv[1:] or KINDS
    # Quick Look crops thumbnails to a square, so a page stays at most as tall as it is wide (10 rows).
    rows = ["phone", "browser", "generic_0"] + kinds if len(sys.argv) == 1 else kinds
    pages = [rows[i:i + 10] for i in range(0, len(rows), 10)]
    for old in out.glob("sheet-*"):
        old.unlink()
    for n, page in enumerate(pages, 1):
        svg = out / f"sheet-{n}.svg"
        sheet(page, svg)
        subprocess.run(["qlmanage", "-t", "-s", "1800", "-o", str(out), str(svg)], check=True, capture_output=True)
        (out / f"sheet-{n}.svg.png").replace(out / f"sheet-{n}.png")
        print(out / f"sheet-{n}.png")


if __name__ == "__main__":
    main()

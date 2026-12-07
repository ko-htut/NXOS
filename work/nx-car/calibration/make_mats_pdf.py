#!/usr/bin/env python3
"""NX Car 360 calibration mats -> one PDF (no dependencies).

Page 1: layout sheet (A3 landscape) - where the four mats go around a BYD Atto 3.
Pages 2-5: the four mats at full size, 1300 x 1300 mm pages, 1200 x 1200 mm checkerboard (4 x 4 squares of 300 mm),
for a flex / vinyl banner print shop. Print at 100 % (no "fit to page").

Square colours follow the renderer convention (bowl-renderer/index.html, squareCentres):
white when floor(x / 0.3) + floor(y / 0.3) is odd, in car coordinates (x forward from the car centre, y to the left).
Each mat page is drawn top-down with the car's FRONT towards the top of the page, the car's LEFT towards the page's left.
"""
import math
import pathlib

MM = 72 / 25.4                      # PDF points per millimetre
CAR_L, CAR_W = 4.455, 1.875          # Atto 3, metres
MATS = {                             # x0, x1, y0, y1 (metres, car coordinates) — must match MATS in index.html
    "FRONT": (2.7, 3.9, -0.6, 0.6),
    "REAR": (-3.9, -2.7, -0.6, 0.6),
    "LEFT": (-0.6, 0.6, 1.2, 2.4),
    "RIGHT": (-0.6, 0.6, -2.4, -1.2),
}
SQ = 0.3


def white(x, y):
    return (math.floor(x / SQ + 1e-6) + math.floor(y / SQ + 1e-6)) % 2 == 1


def esc(t):
    return t.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")


def text(x, y, size, t, bold=False):
    return f"0 g BT /{'F2' if bold else 'F1'} {size:.1f} Tf {x:.2f} {y:.2f} Td ({esc(t)}) Tj ET\n"   # always black text


def rect(x, y, w, h, gray=0.0, fill=True, lw=1.0):
    if fill:
        return f"{gray:.3f} g {x:.2f} {y:.2f} {w:.2f} {h:.2f} re f\n"
    return f"{gray:.3f} G {lw:.2f} w {x:.2f} {y:.2f} {w:.2f} {h:.2f} re S\n"


def arrow_up(cx, y0, length, width, gray=0.0):
    hw, hh = width / 2, width * 1.2
    pts = [(cx - hw / 3, y0), (cx + hw / 3, y0), (cx + hw / 3, y0 + length - hh), (cx + hw, y0 + length - hh),
           (cx, y0 + length), (cx - hw, y0 + length - hh), (cx - hw / 3, y0 + length - hh)]
    s = f"{gray:.3f} g {pts[0][0]:.2f} {pts[0][1]:.2f} m "
    s += " ".join(f"{x:.2f} {y:.2f} l" for x, y in pts[1:])
    return s + " h f\n"


def mat_page(name):
    x0, x1, y0, y1 = MATS[name]
    page = 1300 * MM
    m0 = 50 * MM                       # 50 mm margin; mat is 1200 mm
    s = rect(0, 0, page, page, 1.0)
    sq = 300 * MM
    for r in range(4):                 # r = row from the page top = towards the car's rear
        for c in range(4):             # c = column from the page left = towards the car's right
            x = x1 - SQ / 2 - SQ * r
            y = y1 - SQ / 2 - SQ * c
            px, py = m0 + c * sq, m0 + (3 - r) * sq
            s += rect(px, py, sq, sq, 0.97 if white(x, y) else 0.0)
    s += rect(m0, m0, 1200 * MM, 1200 * MM, 0.0, fill=False, lw=1.5)
    # margin labels
    s += text(m0, page - 32 * MM, 16 * MM / 2.835 * 2.835, f"NX CAR 360 CALIBRATION  -  {name} MAT", bold=True)
    s += text(m0, page - 44 * MM, 9 * MM, f"1200 x 1200 mm, 300 mm squares. Car coordinates x {x0:+.1f}..{x1:+.1f} m, y {y0:+.1f}..{y1:+.1f} m. Print at 100 %.")
    s += arrow_up(page - 26 * MM, page - 45 * MM, 38 * MM, 16 * MM)
    s += text(page - 120 * MM, page - 20 * MM, 9 * MM, "CAR FRONT", bold=True)
    s += text(m0, 30 * MM, 9 * MM, "Scale check: the bar below must measure exactly 100 mm.")
    s += rect(m0, 12 * MM, 100 * MM, 8 * MM, 0.0)
    s += text(m0 + 600 * MM, 18 * MM, 9 * MM, "Lay flat, no wrinkles. Top edge = towards the car's front.")
    return page, page, s


def layout_page():
    w, h = 420 * MM, 297 * MM          # A3 landscape
    s = rect(0, 0, w, h, 1.0)
    s += text(15 * MM, h - 18 * MM, 7 * MM, "NX CAR 360 CALIBRATION - MAT LAYOUT (BYD ATTO 3)", bold=True)
    s += text(15 * MM, h - 27 * MM, 4 * MM, "Top view. Car front points UP. Measure from the bumpers and the body side (not the mirrors). Flat, level ground.")
    sc = 29 * MM                       # 1 m on paper
    cx, cy = w / 2 - 40 * MM, h / 2 - 12 * MM
    P = lambda X, Y: (cx - Y * sc, cy + X * sc)   # car x -> page up, car y (left) -> page left
    # car
    (ax, ay), (bx, by) = P(CAR_L / 2, CAR_W / 2), P(-CAR_L / 2, -CAR_W / 2)
    s += rect(min(ax, bx), min(ay, by), abs(bx - ax), abs(by - ay), 0.85)
    s += rect(min(ax, bx), min(ay, by), abs(bx - ax), abs(by - ay), 0.0, fill=False, lw=1.2)
    s += arrow_up(cx, cy - 10 * MM, 22 * MM, 8 * MM, 0.25)
    s += text(cx - 10 * MM, cy - 18 * MM, 4 * MM, "FRONT", bold=True)
    for name, (x0, x1, y0, y1) in MATS.items():
        (px0, py0), (px1, py1) = P(x1, y1), P(x0, y0)
        mx, my, mw, mh = min(px0, px1), min(py0, py1), abs(px1 - px0), abs(py1 - py0)
        q = mw / 4
        for r in range(4):
            for c in range(4):
                x = x1 - SQ / 2 - SQ * r
                y = y1 - SQ / 2 - SQ * c
                s += rect(mx + c * q, my + (3 - r) * q, q, q, 0.97 if white(x, y) else 0.0)
        s += rect(mx, my, mw, mh, 0.0, fill=False, lw=0.8)
        s += text(mx, my - 5 * MM if name != "FRONT" else my + mh + 2 * MM, 4 * MM, name, bold=True)
    gap_fr = 2.7 - CAR_L / 2
    gap_side = 1.2 - CAR_W / 2
    notes = [
        f"FRONT mat: centred on the car's centre line, near edge {gap_fr * 1000:.0f} mm in front of the front bumper.",
        f"REAR mat: centred on the centre line, near edge {gap_fr * 1000:.0f} mm behind the rear bumper.",
        f"LEFT / RIGHT mats: centred on the car's length midpoint (halfway between the bumpers),",
        f"near edge {gap_side * 1000:.0f} mm out from the body side.",
        "Every mat: its CAR FRONT arrow points the same way as the car.",
        "Then open the NX 360 renderer -> Load frame -> Detect corners + solve.",
        "Accuracy: a placement error becomes a camera error of the same size - keep each mat within about 2 cm.",
    ]
    for i, t in enumerate(notes):
        s += text(w - 150 * MM, h - 60 * MM - i * 9 * MM, 3.6 * MM, t)
    return w, h, s


def write_pdf(pages, path):
    objs = []

    def add(body):
        objs.append(body)
        return len(objs)

    f1 = add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
    f2 = add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>")
    pages_id = len(objs) + 1 + 2 * len(pages)
    kids = []
    for w, h, content in pages:
        data = content.encode("latin-1")
        cid = add(f"<< /Length {len(data)} >>\nstream\n{content}endstream")
        pid = add(f"<< /Type /Page /Parent {pages_id} 0 R /MediaBox [0 0 {w:.2f} {h:.2f}] "
                  f"/Resources << /Font << /F1 {f1} 0 R /F2 {f2} 0 R >> >> /Contents {cid} 0 R >>")
        kids.append(pid)
    assert add(f"<< /Type /Pages /Kids [{' '.join(f'{k} 0 R' for k in kids)}] /Count {len(kids)} >>") == pages_id
    root = add(f"<< /Type /Catalog /Pages {pages_id} 0 R >>")
    out = bytearray(b"%PDF-1.4\n")
    offsets = []
    for i, body in enumerate(objs, 1):
        offsets.append(len(out))
        out += f"{i} 0 obj\n{body}\nendobj\n".encode("latin-1")
    xref = len(out)
    out += f"xref\n0 {len(objs) + 1}\n0000000000 65535 f \n".encode()
    for o in offsets:
        out += f"{o:010d} 00000 n \n".encode()
    out += f"trailer\n<< /Size {len(objs) + 1} /Root {root} 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    path.write_bytes(out)


if __name__ == "__main__":
    here = pathlib.Path(__file__).resolve().parent
    out = here / "nx-car-calibration-mats.pdf"
    write_pdf([layout_page()] + [mat_page(n) for n in MATS], out)
    print(out, out.stat().st_size, "bytes")

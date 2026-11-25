"""Mow Mow pack sheet (cat-object direction): every kind, as the RROs draw it."""
import os, re, sys
sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
import nxicons

kinds = [k for k in nxicons.KINDS if k != "mascot_lavender"]
parts = []
for i, k in enumerate(kinds):
    inner = re.sub(r"^<svg[^>]*>|</svg>$", "", nxicons.svg("mow_" + k).replace('fill="#F3F7F4"', 'fill="#FFF3E6"'))
    parts.append(f'<g transform="translate({(i%6)*112+6} {(i//6)*126+6})">{inner}<text x="54" y="118" font-size="10" text-anchor="middle" font-family="Helvetica">{k}</text></g>')
rows = (len(kinds) + 5) // 6
w, h = 6 * 112 + 6, rows * 126 + 6
open(os.path.join(sys.argv[1], "pack.svg"), "w").write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{w}" viewBox="0 0 {w} {w}"><rect width="100%" height="100%" fill="#F1E6DA"/>{"".join(parts)}</svg>')

"""Research: NX icon styles that follow the theme (Monet), previewed offline.

Each NX pastel maps to a Monet token, so an RRO that uses @android:color/system_* values recolours itself with
every theme (built-in or custom) and needs no switching. The preview approximates Monet tones from a seed with
simple HSL steps (not the real HCT tonal palette), only to judge contrast and variety.

    python3 -I research/icon_styles.py OUT_DIR
"""
import colorsys, os, re, sys
sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
import nxicons

# NX colour -> Monet token, per style.
THEMED = {"#FF35594D": "accent1_800", "#FFB9E4CF": "accent1_200", "#FFD9D1F1": "accent2_200",
          "#FFF6D2B8": "accent3_200", "#FFF1CAD8": "accent3_100", "#FFC6E1EF": "accent2_100",
          "#FFF5E6AD": "accent1_100", "#FFFFFCF1": "neutral1_10", "#FFFFFFFF": "neutral1_0",
          "#FF80B6A4": "accent1_300", "#FF85BEA6": "accent1_300", "#FFABD0DE": "accent2_300",
          "#FF79ADAF": "accent2_300", "#FFCAD6CC": "neutral2_200", "#FFF3F7F4": "accent1_50"}
MONO = {k: ("accent1_800" if v == "accent1_800" else "accent3_100" if k == "#FFF1CAD8" else
            "neutral1_10" if v in ("neutral1_10", "neutral1_0") else "accent1_100") for k, v in THEMED.items()}
MONO["#FFF3F7F4"] = "accent1_50"
TONE = {"0": 1.0, "10": .985, "50": .95, "100": .90, "200": .80, "300": .70, "800": .22}


def palette(seed):
    r, g, b = (int(seed[i:i + 2], 16) / 255 for i in (1, 3, 5))
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    hues = {"accent1": (h, s), "accent2": (h, s * .35), "accent3": ((h + 1 / 6) % 1, s * .6),
            "neutral1": (h, .04), "neutral2": (h, .08)}
    def tok(t):
        fam, tone = t.split("_")
        hh, ss = hues[fam]
        rr, gg, bb = colorsys.hls_to_rgb(hh, TONE[tone], min(ss, .9))
        return "#%02X%02X%02X" % (int(rr * 255), int(gg * 255), int(bb * 255))
    return tok


def recolour(svg, mapping, tok):
    def sub(m):
        col = "#FF" + m.group(1).upper()
        return tok(mapping[col]) if col in mapping else m.group(0)
    return re.sub(r"#([0-9A-Fa-f]{6})(?![0-9A-Fa-f])", sub, svg)


if __name__ == "__main__":
    out = sys.argv[1]; os.makedirs(out, exist_ok=True)
    kinds = ["phone", "messaging", "camera", "settings", "calculator", "compass", "remote", "gallery"]
    rows = [("NX Pastel", None, None)] + [(f"Themed {s}", THEMED, s) for s in ("#216B48", "#C9587F", "#3E84C0")] + \
           [(f"Mono {s}", MONO, s) for s in ("#6E5BB8", "#D9774A")]
    parts = []
    for r, (label, mapping, seed) in enumerate(rows):
        parts.append(f'<text x="8" y="{r * 120 + 66}" font-size="13" font-family="Helvetica">{label}</text>')
        for i, k in enumerate(kinds):
            svg = nxicons.svg(k)
            if mapping:
                svg = recolour(svg, mapping, palette(seed))
            inner = re.sub(r"^<svg[^>]*>|</svg>$", "", svg)
            parts.append(f'<g transform="translate({120 + i * 112} {r * 120 + 8})">{inner}</g>')
    w, h = 120 + len(kinds) * 112, len(rows) * 120 + 8
    open(os.path.join(out, "styles.svg"), "w").write(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">'
        f'<rect width="100%" height="100%" fill="#FFFFFF"/>{"".join(parts)}</svg>')
    print(os.path.join(out, "styles.svg"))

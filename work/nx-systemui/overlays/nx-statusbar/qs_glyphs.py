"""NX glyphs for quick settings tiles and the QS footer (NX Theme Pro, standard N2).

Same language as glyphs.py: 24-unit grid, 2-unit round strokes, soft corners, no faces (faces are kept for the
hero glyphs: Wi-Fi, battery, NX1).

Stock Android 17 tile icons (qs_*_icon_on/off) are <animated-vector>s that SystemUI loads as animated images, so
each replacement is an <animated-vector> with no targets around a static NX <vector>; plain vectors there would
break the animated loader. Footer/cast/edit/wallet icons are plain vectors with a colorControlNormal tint, as stock.

    python3 -I qs_glyphs.py   # writes res/drawable/nx_qs_*.xml and the NX-QS block of res/xml/nx_resources.xml
"""
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE / "res/drawable"
MAP = HERE / "res/xml/nx_resources.xml"
S, F = "stroke", "fill"


def c(cx, cy, r):
    return f"M{cx - r},{cy} a{r},{r} 0 1 0 {2 * r},0 a{r},{r} 0 1 0 {-2 * r},0 Z"


SLASH = [("M4,4 L20,20", S)]
BLUETOOTH = [("M7,7.5 L17,16.5 L12,21 V3 L17,7.5 L7,16.5", S)]
AIRPLANE = [("M12,3 c1,0 1.6,1 1.6,2 v4.5 l6.9,4 v2 l-6.9,-2 v4.2 l2,1.6 v1.7 l-3.6,-1 l-3.6,1 v-1.7 l2,-1.6 v-4.2 "
             "l-6.9,2 v-2 l6.9,-4 v-4.5 c0,-1 0.6,-2 1.6,-2 Z", S)]
ROTATE = [("M10.2,6 h3.6 a1.8,1.8 0 0 1 1.8,1.8 v8.4 a1.8,1.8 0 0 1 -1.8,1.8 h-3.6 a1.8,1.8 0 0 1 -1.8,-1.8 v-8.4 "
           "a1.8,1.8 0 0 1 1.8,-1.8 Z", S),
          ("M3.5,12 a8.5,8.5 0 0 1 3.6,-7", S), ("M4.6,4.6 l2.6,0.4 l-0.4,2.6", S),
          ("M20.5,12 a8.5,8.5 0 0 1 -3.6,7", S), ("M19.4,19.4 l-2.6,-0.4 l0.4,-2.6", S)]
BATTERY_SAVER = [("M9.5,4.5 h5 a2.5,2.5 0 0 1 2.5,2.5 v11.5 a2.5,2.5 0 0 1 -2.5,2.5 h-5 a2.5,2.5 0 0 1 -2.5,-2.5 v-11.5 "
                  "a2.5,2.5 0 0 1 2.5,-2.5 Z", S), ("M10.5,2.5 h3", S), ("M12,10 v6", S), ("M9,13 h6", S)]
FLASHLIGHT = [("M7,3 h10 v3 l-2.5,4 v9.5 a1.5,1.5 0 0 1 -1.5,1.5 h-2 a1.5,1.5 0 0 1 -1.5,-1.5 v-9.5 l-2.5,-4 Z", S),
              ("M7,6 h10", S), (c(12, 14, 1.2), F)]
MODES = [(c(12, 12, 8.5), S), ("M8,12 h8", S)]
LOCATION = [("M12,21 s-6.5,-6.2 -6.5,-11 a6.5,6.5 0 0 1 13,0 c0,4.8 -6.5,11 -6.5,11 Z", S), (c(12, 10, 2.2), S)]
HOTSPOT = [(c(12, 12, 1.6), F), ("M8.8,15.2 a4.5,4.5 0 1 1 6.4,0", S), ("M6,18 a8.5,8.5 0 1 1 12,0", S)]
DATA_SAVER = [("M12,3.5 a8.5,8.5 0 1 0 8.2,6.2", S), ("M15,3.9 a8.5,8.5 0 0 1 3.9,3", S), ("M12,8.5 v7", S),
              ("M8.5,12 h7", S)]
NIGHT = [("M19.5,14.6 A8,8 0 1 1 9.4,4.5 a6.3,6.3 0 0 0 10.1,10.1 Z", S)]
INVERT = [("M12,3.5 l4.9,5.2 a6.8,6.8 0 1 1 -9.8,0 Z", S), ("M12,3.5 v17.8 a6.8,6.8 0 0 1 -4.9,-12.6 Z", F)]
THEME = [(c(12, 12, 8.5), S), ("M12,3.5 a8.5,8.5 0 0 1 0,17 Z", F)]
CAST = [("M3,8.5 V7 a2.5,2.5 0 0 1 2.5,-2.5 h13 a2.5,2.5 0 0 1 2.5,2.5 v10 a2.5,2.5 0 0 1 -2.5,2.5 h-4.5", S),
        ("M3,12 a7.5,7.5 0 0 1 7.5,7.5", S), ("M3,15.5 a4,4 0 0 1 4,4", S), (c(3.6, 19.4, 1.1), F)]
CAST_ON = CAST + [("M7,8 h11 v7.5 h-2", S)]
POWER = [("M12,3.5 v7.5", S), ("M7.2,6.4 a8,8 0 1 0 9.6,0", S)]
GEAR = [("M10.3,3 h3.4 l0.6,2.3 l2,0.9 l2.1,-1.2 l2.4,2.4 l-1.2,2.1 l0.9,2 l2.3,0.6 v3.4 l-2.3,0.6 l-0.9,2 l1.2,2.1 "
         "l-2.4,2.4 l-2.1,-1.2 l-2,0.9 l-0.6,2.3 h-3.4 l-0.6,-2.3 l-2,-0.9 l-2.1,1.2 l-2.4,-2.4 l1.2,-2.1 l-0.9,-2 "
         "l-2.3,-0.6 v-3.4 l2.3,-0.6 l0.9,-2 l-1.2,-2.1 l2.4,-2.4 l2.1,1.2 l2,-0.9 Z", S), (c(12, 12, 3), S)]
EDIT = [("M4,20 l1,-4.5 L15.5,5 a2.1,2.1 0 0 1 3,0 l0.5,0.5 a2.1,2.1 0 0 1 0,3 L8.5,19 Z", S),
        ("M13.5,7 l3.5,3.5", S)]
WALLET = [("M5,6.5 h12.5 a2.5,2.5 0 0 1 2.5,2.5 v8.5 a2.5,2.5 0 0 1 -2.5,2.5 h-11 a2.5,2.5 0 0 1 -2.5,-2.5 v-9.5 "
           "a2.5,2.5 0 0 1 2.5,-2.5 Z", S), ("M5,6.5 l9,-2.5 a1.5,1.5 0 0 1 1.9,1.4 v1.1", S),
          ("M15,13 h5", S), (c(16.5, 13, 0.9), F)]

# Animated-vector targets (tile icons): target drawable -> glyph.
ANIMATED = {
    "qs_bluetooth_icon_on": BLUETOOTH, "qs_bluetooth_icon_off": BLUETOOTH,
    "qs_bluetooth_icon_disconnected": BLUETOOTH, "qs_bluetooth_icon_search": BLUETOOTH + [(c(20, 6, 1.1), F)],
    "qs_airplane_icon_on": AIRPLANE, "qs_airplane_icon_off": AIRPLANE,
    "qs_auto_rotate_icon_on": ROTATE, "qs_auto_rotate_icon_off": ROTATE,
    "qs_battery_saver_icon_on": BATTERY_SAVER, "qs_battery_saver_icon_off": BATTERY_SAVER,
    "qs_flashlight_icon_on": FLASHLIGHT, "qs_flashlight_icon_off": FLASHLIGHT,
    "qs_dnd_icon_on": MODES, "qs_dnd_icon_off": MODES,
    "qs_location_icon_on": LOCATION, "qs_location_icon_off": LOCATION,
    "qs_hotspot_icon_on": HOTSPOT, "qs_hotspot_icon_off": HOTSPOT, "qs_hotspot_icon_search": HOTSPOT,
    "qs_data_saver_icon_on": DATA_SAVER, "qs_data_saver_icon_off": DATA_SAVER,
    "qs_nightlight_icon_on": NIGHT, "qs_nightlight_icon_off": NIGHT,
    "qs_invert_colors_icon_on": INVERT, "qs_invert_colors_icon_off": INVERT,
    "qs_light_dark_theme_icon_on": THEME, "qs_light_dark_theme_icon_off": THEME,
}
# Plain vector targets, tinted like stock (colorControlNormal) or white like stock.
PLAIN = {
    "ic_cast": (CAST, True), "ic_cast_connected": (CAST_ON, True),
    "ic_qs_footer_power": (POWER, False), "ic_qs_footer_settings": (GEAR, False),
    "ic_edit": (EDIT, True), "ic_wallet_lockscreen": (WALLET, True),
    "ic_qs_dnd_on": (MODES, False), "ic_do_not_disturb": (MODES, False),
}
# Footer power/settings carry the stock tint attribute too.
TINTED = {"ic_qs_footer_power", "ic_qs_footer_settings"}


def vector(paths, tint):
    body = []
    for d, kind in paths:
        if kind == S:
            body.append('    <path android:fillColor="#00000000" android:strokeColor="#FFFFFFFF" android:strokeWidth="2"\n'
                        '        android:strokeLineCap="round" android:strokeLineJoin="round"\n'
                        f'        android:pathData="{d}" />')
        else:
            body.append(f'    <path android:fillColor="#FFFFFFFF" android:pathData="{d}" />')
    t = '\n    android:tint="?android:attr/colorControlNormal"' if tint else ""
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- NX quick-settings glyph (generated by qs_glyphs.py). -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"'
            f'{t}>\n' + "\n".join(body) + "\n</vector>\n")


def animated(name):
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- NX tile glyph as an animated-vector with no targets. -->\n'
            '<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:drawable="@drawable/nx_qs_{name}" />\n')


def main():
    lines = []
    for target, paths in ANIMATED.items():
        (OUT / f"nx_qs_{target}.xml").write_text(vector(paths, False))
        (OUT / f"nx_qs_{target}_anim.xml").write_text(animated(target))
        lines.append(f'  <item target="drawable/{target}" value="@drawable/nx_qs_{target}_anim" />')
    for target, (paths, tint) in PLAIN.items():
        (OUT / f"nx_qs_{target}.xml").write_text(vector(paths, tint or target in TINTED))
        lines.append(f'  <item target="drawable/{target}" value="@drawable/nx_qs_{target}" />')
    text = MAP.read_text()
    block = "  <!-- NX-QS -->\n" + "\n".join(lines) + "\n  <!-- /NX-QS -->\n"
    if "<!-- NX-QS -->" in text:
        head, rest = text.split("  <!-- NX-QS -->\n", 1)
        text = head + block + rest.split("  <!-- /NX-QS -->\n", 1)[1]
    else:
        text = text.replace("</overlay>", block + "</overlay>")
    MAP.write_text(text)
    print(f"{len(ANIMATED)} tile glyphs, {len(PLAIN)} plain glyphs")


if __name__ == "__main__":
    main()

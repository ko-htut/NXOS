"""Generates the second NX glyph set (S10): icons on Settings' inner pages, in the line language of the home set (S2).

Two kinds:
  * Row icons (Network & internet, Connected devices, Sound, Storage, System): plain 24 dp vectors tinted with
    ?android:attr/colorControlNormal, like the stock ones they replace.
  * Accessibility tiles: the stock ones are grey or pink squircles with a white glyph; the NX ones are the sky pastel
    tile of the Accessibility home row with a sky-ink glyph, like the home icons.

Writes ../overlay/res/drawable/nx2_*.xml and the mapping into ../overlay/res/xml/overlays.xml (between the
NX-GLYPHS-INNER markers).

    python3 make_inner_glyphs.py [preview.html]
"""
import sys
from pathlib import Path

from make_glyphs import F, GLYPHS, MAP, OUT, S, c

W = 2  # stroke width on the 24-unit grid, as in the home set


def rect(x0, y0, x1, y1, r):
    """Rounded rectangle outline."""
    return (f"M{x0 + r},{y0} H{x1 - r} a{r},{r} 0 0 1 {r},{r} V{y1 - r} a{r},{r} 0 0 1 {-r},{r} H{x0 + r} "
            f"a{r},{r} 0 0 1 {-r},{-r} V{y0 + r} a{r},{r} 0 0 1 {r},{-r} Z")


home = lambda name: GLYPHS[name][1]

PHONE = rect(6.5, 3, 17.5, 21, 2.2)
HANDSET = ("M6.5,3.5 h2.8 l1.4,4 l-2,1.6 a11,11 0 0 0 6.2,6.2 l1.6,-2 l4,1.4 v2.8 a2,2 0 0 1 -2,2 "
           "A15.5,15.5 0 0 1 4.5,5.5 a2,2 0 0 1 2,-2 Z")
BELL = [("M7,16.5 V11.5 a5,5 0 0 1 10,0 v5 l1.5,1.5 H5.5 Z", S), ("M10.3,20.5 h3.4", S)]
GAMEPAD = [("M7.5,7 h9 a5,5 0 0 1 0,10 a3,3 0 0 1 -2.4,-1.2 l-0.6,-0.8 h-3 l-0.6,0.8 A3,3 0 0 1 7.5,17 "
            "a5,5 0 0 1 0,-10 Z", S), ("M7.5,10.5 v3 M6,12 h3", S), (c(16, 10.8, 1), F), (c(17.6, 13.2, 1), F)]
TRASH = [("M4.5,6.5 h15 M9.5,6.5 V4.5 h5 v2", S),
         ("M6.5,6.5 l1,12.2 a2,2 0 0 0 2,1.8 h5 a2,2 0 0 0 2,-1.8 l1,-12.2", S), ("M10.3,10.5 v6 M13.7,10.5 v6", S)]
CAPTIONS = rect(3.5, 5, 20.5, 19, 2)

# Row icons: stock drawable name -> paths.
ROWS = {
    # Network & internet
    "ic_settings_wireless": home("ic_settings_wireless_expressive"),
    "ic_sim_card": [("M8.5,3 h6 l4,4 v12 a2,2 0 0 1 -2,2 h-8 a2,2 0 0 1 -2,-2 V5 a2,2 0 0 1 2,-2 Z", S),
                    (rect(9.5, 11.5, 14.5, 17, 1), S)],
    "ic_airplanemode_active": [("M12,3 c1,0 1.6,1 1.6,2.2 V9.5 l6.9,4 v1.8 l-6.9,-2 v4 l2.2,1.7 v1.5 l-3.8,-1 "
                                "l-3.8,1 v-1.5 l2.2,-1.7 v-4 l-6.9,2 v-1.8 l6.9,-4 V5.2 C10.4,4 11,3 12,3 Z", S)],
    "ic_wifi_tethering": [(c(12, 12, 1.6), F), ("M8.8,15.2 a4.5,4.5 0 1 1 6.4,0", S),
                          ("M6.3,17.7 a8,8 0 1 1 11.4,0", S)],
    "ic_settings_data_usage": [("M12,3.5 a8.5,8.5 0 1 0 8.5,8.5", S), ("M14.8,4 A8.5,8.5 0 0 1 20,9.2", S)],
    "ic_vpn_key": home("ic_settings_passwords_expressive"),
    "ic_calls_sms": [("M5,4.5 h14 a2,2 0 0 1 2,2 v8 a2,2 0 0 1 -2,2 h-8 l-4,3.5 v-3.5 h-2 a2,2 0 0 1 -2,-2 v-8 "
                      "a2,2 0 0 1 2,-2 Z", S), (c(8.5, 10.5, 1.1), F), (c(12, 10.5, 1.1), F), (c(15.5, 10.5, 1.1), F)],
    # Connected devices
    "ic_add_24dp": [("M12,5 v14 M5,12 h14", S)],
    "ic_cast_24dp": [("M3.5,8.5 V6.5 a2,2 0 0 1 2,-2 h13 a2,2 0 0 1 2,2 v11 a2,2 0 0 1 -2,2 h-5", S),
                     ("M3.5,12.5 a7,7 0 0 1 7,7", S), ("M3.5,16 a3.5,3.5 0 0 1 3.5,3.5", S), (c(3.9, 19.1, 1), F)],
    "ic_nfc": [(rect(4, 4, 20, 20, 3), S), ("M9,15.5 V8.5 l6,7 V8.5", S)],
    # Sound & vibration (volume sliders)
    "ic_media_stream": [("M9,17.5 V5.5 l10,-2 v12", S), (c(6.8, 17.5, 2.2), S), (c(16.8, 15.5, 2.2), S)],
    "ic_local_phone_24_lib": [(HANDSET, S)],
    "ic_ring_volume": BELL + [("M3.5,8.5 Q4,5.5 6,3.8 M20.5,8.5 Q20,5.5 18,3.8", S)],
    "ic_notifications": BELL,
    # Storage
    "ic_storage": [(rect(4, 4.5, 20, 19.5, 2.5), S), ("M4,14 h16", S), (c(16.5, 16.8, 1), F)],
    "ic_storage_apps": [(rect(4, 4, 10.5, 10.5, 2.2), S), (rect(13.5, 4, 20, 10.5, 2.2), S),
                        (rect(4, 13.5, 10.5, 20, 2.2), S), (rect(13.5, 13.5, 20, 20, 2.2), S)],
    "ic_photo_library": [("M7.5,3.5 h11 a2,2 0 0 1 2,2 v11", S), (rect(3.5, 7, 17, 20.5, 2), S),
                         ("M5,18 l3.2,-3.6 2.2,2.2 1.6,-1.6 2.6,3", S), (c(12.8, 10.8, 1.2), F)],
    "ic_local_movies": [(rect(3.5, 5, 20.5, 19, 2.5), S), ("M10.2,9.3 v5.4 l4.6,-2.7 Z", S)],
    "ic_videogame_vd_theme_24": GAMEPAD,
    "ic_folder_vd_theme_24": home("ic_storage_expressive"),
    "ic_category_vd_theme_24": [("M12,3.5 l4,6.5 h-8 Z", S), (c(7.5, 16.5, 3.2), S), (rect(14, 13.5, 20, 19.5, 1), S)],
    "ic_trash_can": TRASH,
    "ic_delete": TRASH,
    "ic_android_vd_theme_24": [(PHONE, S), ("M10.5,17.8 h3", S)],
    "ic_database_vd_theme_24": [("M5,6.5 a7,2.8 0 1 0 14,0 a7,2.8 0 1 0 -14,0 Z", S),
                                ("M5,6.5 v11 a7,2.8 0 0 0 14,0 v-11", S), ("M5,12 a7,2.8 0 0 0 14,0", S)],
    # System
    "ic_settings_languages": [(c(12, 12, 8.5), S), ("M3.5,12 h17", S),
                              ("M12,3.5 c-2.4,2.3 -3.6,5.1 -3.6,8.5 s1.2,6.2 3.6,8.5 c2.4,-2.3 3.6,-5.1 3.6,-8.5 "
                               "S14.4,5.8 12,3.5 Z", S)],
    "ic_settings_keyboards": [(rect(2.5, 6, 21.5, 18, 2.5), S), (c(6.8, 9.8, 1), F), (c(10.3, 9.8, 1), F),
                              (c(13.7, 9.8, 1), F), (c(17.2, 9.8, 1), F), ("M8.5,14.3 h7", S)],
    "ic_gesture_24px": [("M3.5,16.5 C6,10 8,8.5 10,11 s2.5,5 4.5,2 S18,6.5 20.5,7", S)],
    "ic_settings_gestures": [(PHONE, S), ("M12,15 V8.5 M9.8,10.7 L12,8.5 l2.2,2.2", S)],
    "ic_settings_date_time": [(c(12, 12, 8.5), S), ("M12,7.5 V12 l3,2", S)],
    "ic_settings_multiuser": [(c(9, 8, 3), S), ("M3.5,19 a5.5,5.5 0 0 1 11,0", S), (c(16.5, 9, 2.4), S),
                              ("M15.8,13.8 a4.7,4.7 0 0 1 4.7,5.2", S)],
    "ic_restore": [("M3.5,12 a8.5,8.5 0 1 0 2.5,-6", S), ("M6,2.5 V6 H9.5", S), ("M12,8 v4.5 l3,1.8", S)],
    "ic_system_update": [(PHONE, S), ("M12,7.5 v6.5 M9.5,11.5 L12,14 l2.5,-2.5", S)],
    "ic_device_diagnostics": [("M3,12 h4 l2,-5 l4,10 l2,-5 h6", S)],
    "ic_default_controller": GAMEPAD,
    "ic_settings_mouse": [("M12,3.5 a6,6 0 0 1 6,6 v5 a6,6 0 0 1 -12,0 v-5 a6,6 0 0 1 6,-6 Z", S), ("M12,7 v3", S)],
    "ic_settings_touchpad": [(rect(3.5, 5, 20.5, 19, 2.5), S), ("M3.5,14.5 h17 M12,14.5 v4.5", S)],
}

# Accessibility tiles: stock drawable name -> glyph paths.
A11Y = {
    "ic_adaptive_font_download": [("M3.5,18.5 l4.5,-12 l4.5,12 M5.2,14 h5.6", S), (c(17, 15.8, 2.7), S),
                                  ("M19.7,12.5 v6", S)],
    "ic_color_and_motion": [(c(12, 12, 8), S), ("M12,4 a8,8 0 0 0 0,16 Z", F)],
    "ic_accessibility_magnification": [(c(10.5, 10.5, 6), S), ("M15,15 l5,5", S), ("M10.5,8 v5 M8,10.5 h5", S)],
    "ic_tap_assistance": [(c(12, 13.5, 7), S), ("M12,10 v3.5 l2.2,1.6 M10,3.5 h4", S)],
    "ic_system_controls": home("ic_settings_system_dashboard_expressive"),
    "ic_vibration": [(rect(8.5, 4, 15.5, 20, 1.6), S), ("M5,8.5 v7 M2.5,10 v4 M19,8.5 v7 M21.5,10 v4", S)],
    "ic_pointer_and_touchpad": [("M6,4 L18,12.5 l-5.5,1 l3,5.5 l-2.2,1.2 l-3,-5.5 L6,18.5 Z", S)],
    "ic_sticky_keys": [(rect(4.5, 4.5, 19.5, 19.5, 3), S), ("M12,8 l4,4.5 h-2.2 V16 h-3.6 v-3.5 H8 Z", S)],
    "ic_captioning": [(CAPTIONS, S), ("M7,11 h4 M13.5,11 h3.5 M7,14.5 h7 M16.5,14.5 h0.5", S)],
    "ic_live_caption": [(CAPTIONS, S), ("M7,11 h10 M7,14.5 h3 M12.5,14.5 h4.5", S)],
    "ic_rtt_settings": [("M5,4.5 h14 a2,2 0 0 1 2,2 v8 a2,2 0 0 1 -2,2 h-8 l-4,3.5 v-3.5 h-2 a2,2 0 0 1 -2,-2 v-8 "
                         "a2,2 0 0 1 2,-2 Z", S), ("M7.5,9 h9 M7.5,12.3 h5", S)],
    "ic_audio_description": [(CAPTIONS, S), ("M6.5,15.5 l2.5,-7 l2.5,7 M7.4,13 h3.2", S),
                             ("M13.8,8.5 v7 h1.2 a3.5,3.5 0 0 0 0,-7 Z", S)],
    "ic_flash_notification": [("M13,3 L6,13.5 h5.5 L10.5,21 L18,10.5 h-5.5 Z", S)],
    "ic_hearing_aid": [("M7,9.5 a5,5 0 0 1 10,0 c0,3 -2.5,4 -3,6.5 a3,3 0 0 1 -5.5,1", S),
                       ("M10,9.5 a2,2 0 0 1 4,0", S)],
    "ic_audio_adjustment": [("M5,10 v4 M8.5,7 v10 M12,4.5 v15 M15.5,7 v10 M19,10 v4", S)],
    "ic_reduce_bright_colors": [(c(12, 12, 4), S), ("M12,4.8 v1 M12,18.2 v1 M4.8,12 h1 M18.2,12 h1 M6.9,6.9 l0.7,0.7 "
                                                     "M16.4,16.4 l0.7,0.7 M6.9,17.1 l0.7,-0.7 M16.4,7.6 l0.7,-0.7", S)],
    "ic_color_inversion": [("M12,3.5 C9,7.5 6,10.5 6,14 a6,6 0 0 0 12,0 c0,-3.5 -3,-6.5 -6,-10.5 Z", S),
                           ("M12,20 a6,6 0 0 0 6,-6 c0,-3.5 -3,-6.5 -6,-10.5 Z", F)],
}


def paths_xml(paths, ink="#FF000000"):
    out = []
    for d, kind in paths:
        if kind == S:
            out.append(f'    <path android:fillColor="#00000000" android:strokeColor="{ink}" android:strokeWidth="{W}"\n'
                       f'        android:strokeLineCap="round" android:strokeLineJoin="round"\n'
                       f'        android:pathData="{d}" />')
        else:
            out.append(f'    <path android:fillColor="{ink}" android:pathData="{d}" />')
    return "\n".join(out)


HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- NX glyph, inner pages (generated by work/nx-settings/glyphs/make_inner_glyphs.py). -->\n')
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def row_icon(paths):
    return (HEAD + f'<vector {NS}\n'
            '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"\n'
            '    android:tint="?android:attr/colorControlNormal">\n' + paths_xml(paths) + "\n</vector>\n")


def a11y_tile(paths):
    glyph = paths_xml(paths).replace("\n    ", "\n                ").replace("    <path", "                <path", 1)
    return (HEAD + f'<layer-list {NS}>\n'
            '    <item>\n'
            '        <com.android.settingslib.widget.AdaptiveIconShapeDrawable\n'
            '            android:width="@*com.android.settings:dimen/accessibility_icon_size"\n'
            '            android:height="@*com.android.settings:dimen/accessibility_icon_size"\n'
            '            android:color="@*com.android.settings:color/homepage_accessibility_background" />\n'
            '    </item>\n'
            '    <item android:gravity="center">\n'
            '        <vector\n'
            '            android:width="@*com.android.settings:dimen/accessibility_icon_foreground_size"\n'
            '            android:height="@*com.android.settings:dimen/accessibility_icon_foreground_size"\n'
            '            android:viewportWidth="24" android:viewportHeight="24" android:tint="@*com.android.settings:color/homepage_accessibility_foreground">\n'
            + glyph + "\n        </vector>\n    </item>\n</layer-list>\n")


def preview(path):
    """An HTML sheet of every glyph (row icons on the dark card colour, tiles as on the phone)."""
    def svg(paths, ink):
        body = "".join(
            f'<path d="{d}" fill="none" stroke="{ink}" stroke-width="{W}" stroke-linecap="round" '
            f'stroke-linejoin="round"/>' if k == S else f'<path d="{d}" fill="{ink}"/>' for d, k in paths)
        return f'<svg viewBox="0 0 24 24" width="48" height="48">{body}</svg>'
    cells = [f'<figure><div class="row">{svg(p, "#E8E1DC")}</div><figcaption>{n[3:]}</figcaption></figure>'
             for n, p in ROWS.items()]
    cells += [f'<figure><div class="tile">{svg(p, "#2D5C77")}</div><figcaption>{n[3:]}</figcaption></figure>'
              for n, p in A11Y.items()]
    Path(path).write_text(
        "<!doctype html><meta charset=utf-8><title>NX inner glyphs</title><style>"
        "body{background:#231d1a;color:#cfc6c0;font:11px system-ui;margin:16px;display:flex;flex-wrap:wrap;gap:6px}"
        "figure{margin:0;width:92px;text-align:center}.row,.tile{width:72px;height:72px;margin:auto;display:grid;"
        "place-items:center;border-radius:16px;background:#3a312d}.tile{background:#DDEBF4;border-radius:24px}"
        "</style>" + "".join(cells))


def main():
    items = []
    for name, paths in ROWS.items():
        (OUT / f"nx2_{name}.xml").write_text(row_icon(paths))
        items.append(f'    <item target="drawable/{name}" value="@drawable/nx2_{name}" />')
    for name, paths in A11Y.items():
        (OUT / f"nx2_{name}.xml").write_text(a11y_tile(paths))
        items.append(f'    <item target="drawable/{name}" value="@drawable/nx2_{name}" />')
    text = MAP.read_text()
    start, end = "    <!-- NX-GLYPHS-INNER (S10) -->\n", "    <!-- /NX-GLYPHS-INNER -->\n"
    if start in text:
        text = text[:text.index(start)] + text[text.index(end) + len(end):]
    text = text.replace("</overlay>", start + "\n".join(items) + "\n" + end + "</overlay>")
    MAP.write_text(text)
    print(f"{len(ROWS)} row icons, {len(A11Y)} accessibility tiles")


if __name__ == "__main__":
    if len(sys.argv) > 1:
        preview(sys.argv[1])
    else:
        main()

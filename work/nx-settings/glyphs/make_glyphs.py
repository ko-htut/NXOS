"""Generates the NX glyph set for the Settings home page (S2).

Each stock home icon is a layer-list: NX-coloured squircle + a glyph drawable tinted with the entry's foreground
colour. This writes NX replacements for those glyph drawables into ../overlay/res/drawable and their mapping into
../overlay/res/xml/overlays.xml (between the NX-GLYPHS markers). Style: 24-unit grid, 2-unit rounded strokes,
soft corners — the line language of the NX Home icons.
"""
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "overlay/res/drawable"
MAP = HERE.parent / "overlay/res/xml/overlays.xml"


def c(cx, cy, r):
    return f"M{cx - r},{cy} a{r},{r} 0 1 0 {2 * r},0 a{r},{r} 0 1 0 {-2 * r},0 Z"


S, F = "stroke", "fill"
# glyph drawable name: (tint colour, [(path, kind), ...])
GLYPHS = {
    "ic_settings_wireless_expressive": ("homepage_network_foreground", [
        ("M3.5,9.5 Q12,2.5 20.5,9.5", S), ("M6.5,12.8 Q12,8.2 17.5,12.8", S), ("M9.5,16 Q12,14 14.5,16", S),
        (c(12, 19, 1.4), F)]),
    "ic_devices_other_expressive": ("homepage_connected_device_foreground", [
        ("M8,3.5 h6 a2,2 0 0 1 2,2 v13 a2,2 0 0 1 -2,2 h-6 a2,2 0 0 1 -2,-2 v-13 a2,2 0 0 1 2,-2 Z", S),
        ("M10,17.5 h2", S), (c(19, 15, 2.2), S)]),
    "ic_settings_display_expressive": ("homepage_display_foreground", [
        (c(12, 12, 4), S), ("M12,2.8 v1.8 M12,19.4 v1.8 M2.8,12 h1.8 M19.4,12 h1.8 "
                            "M5.5,5.5 l1.3,1.3 M17.2,17.2 l1.3,1.3 M5.5,18.5 l1.3,-1.3 M17.2,6.8 l1.3,-1.3", S)]),
    "ic_settings_wallpaper_expressive": ("homepage_wallpaper_foreground", [
        ("M6,3.5 h12 a2.5,2.5 0 0 1 2.5,2.5 v12 a2.5,2.5 0 0 1 -2.5,2.5 h-12 a2.5,2.5 0 0 1 -2.5,-2.5 v-12 "
         "a2.5,2.5 0 0 1 2.5,-2.5 Z", S), ("M6.5,17 l4,-4.5 3,3 2,-2 2.5,3.5", S), (c(15.5, 8.5, 1.6), F)]),
    "ic_volume_up_expressive": ("homepage_sound_foreground", [
        ("M4,9.5 h3 l4.5,-4 v13 l-4.5,-4 h-3 a1,1 0 0 1 -1,-1 v-3 a1,1 0 0 1 1,-1 Z", S),
        ("M15,9 Q17,12 15,15", S), ("M17.8,6.3 Q22,12 17.8,17.7", S)]),
    "ic_notifications_expressive": ("homepage_notification_foreground", [
        ("M6.5,16.5 V11 a5.5,5.5 0 0 1 11,0 v5.5 l1.5,1.5 H5 Z", S), ("M10.3,20.5 h3.4", S)]),
    "ic_zen_priority_modes_expressive": ("homepage_modes_foreground", [
        ("M19,14.5 A8,8 0 1 1 9.5,5 A6.5,6.5 0 0 0 19,14.5 Z", S)]),
    "ia_settings_communal_expressive": ("homepage_hub_mode_foreground", [
        ("M6.5,4.5 h11 a2,2 0 0 1 2,2 v8 a2,2 0 0 1 -2,2 h-11 a2,2 0 0 1 -2,-2 v-8 a2,2 0 0 1 2,-2 Z", S),
        ("M12,16.5 v3.5 M9,20 h6", S)]),
    "ic_apps_expressive": ("homepage_apps_foreground", [
        ("M6.5,4 h1.5 a2.5,2.5 0 0 1 2.5,2.5 v1.5 a2.5,2.5 0 0 1 -2.5,2.5 h-1.5 a2.5,2.5 0 0 1 -2.5,-2.5 v-1.5 "
         "a2.5,2.5 0 0 1 2.5,-2.5 Z", S),
        ("M16,4 h1.5 a2.5,2.5 0 0 1 2.5,2.5 v1.5 a2.5,2.5 0 0 1 -2.5,2.5 h-1.5 a2.5,2.5 0 0 1 -2.5,-2.5 v-1.5 "
         "a2.5,2.5 0 0 1 2.5,-2.5 Z", S),
        ("M6.5,13.5 h1.5 a2.5,2.5 0 0 1 2.5,2.5 v1.5 a2.5,2.5 0 0 1 -2.5,2.5 h-1.5 a2.5,2.5 0 0 1 -2.5,-2.5 v-1.5 "
         "a2.5,2.5 0 0 1 2.5,-2.5 Z", S),
        (c(16.75, 16.75, 3.25), S)]),
    "ic_settings_battery_expressive": ("homepage_battery_foreground", [
        ("M10,5 h4 a2.5,2.5 0 0 1 2.5,2.5 v11 a2.5,2.5 0 0 1 -2.5,2.5 h-4 a2.5,2.5 0 0 1 -2.5,-2.5 v-11 "
         "a2.5,2.5 0 0 1 2.5,-2.5 Z", S), ("M10.5,3 h3", S),
        ("M10.8,13.5 h2.4 a0.8,0.8 0 0 1 0.8,0.8 v3 a0.8,0.8 0 0 1 -0.8,0.8 h-2.4 a0.8,0.8 0 0 1 -0.8,-0.8 v-3 "
         "a0.8,0.8 0 0 1 0.8,-0.8 Z", F)]),
    "ic_storage_expressive": ("homepage_storage_foreground", [
        ("M3.5,7 a2,2 0 0 1 2,-2 h4 l2,2 h7 a2,2 0 0 1 2,2 v8.5 a2,2 0 0 1 -2,2 h-13 a2,2 0 0 1 -2,-2 Z", S),
        ("M3.5,10 h17", S)]),
    "ic_settings_security_expressive": ("homepage_security_foreground", [
        ("M8,10.5 h8 a2.5,2.5 0 0 1 2.5,2.5 v5 a2.5,2.5 0 0 1 -2.5,2.5 h-8 a2.5,2.5 0 0 1 -2.5,-2.5 v-5 "
         "a2.5,2.5 0 0 1 2.5,-2.5 Z", S), ("M8.5,10.5 V8 a3.5,3.5 0 0 1 7,0 v2.5", S), (c(12, 15.5, 1.4), F)]),
    "ic_settings_safety_center_expressive": ("homepage_security_foreground", [
        ("M12,3 l7,3 v5.5 c0,4.5 -3,8 -7,9.5 c-4,-1.5 -7,-5 -7,-9.5 V6 Z", S), ("M9,12 l2.2,2.2 L15.3,10", S)]),
    "ic_settings_privacy_expressive": ("homepage_security_foreground", [
        ("M2.5,12 Q12,3.5 21.5,12 Q12,20.5 2.5,12 Z", S), (c(12, 12, 3), S)]),
    "ic_settings_location_expressive": ("homepage_location_foreground", [
        ("M12,21 C8,16.5 5.5,13 5.5,9.5 a6.5,6.5 0 0 1 13,0 c0,3.5 -2.5,7 -6.5,11.5 Z", S), (c(12, 9.5, 2.3), S)]),
    "ic_settings_emergency_expressive": ("homepage_safety_foreground", [
        ("M12,4.5 v15 M5.5,8.25 l13,7.5 M5.5,15.75 l13,-7.5", S)]),
    "ic_account_child_invert_expressive": ("homepage_supervision_foreground", [
        (c(9, 8, 3), S), ("M3.5,19 a5.5,5.5 0 0 1 11,0", S), (c(17, 10, 2.2), S), ("M14.8,19 a3.6,3.6 0 0 1 6,-2.7", S)]),
    "ic_settings_system_dashboard_expressive": ("homepage_system_foreground", [
        ("M4,7 h4 M12,7 h8 M4,12 h10 M18,12 h2 M4,17 h2 M10,17 h10", S),
        (c(10, 7, 2), S), (c(16, 12, 2), S), (c(8, 17, 2), S)]),
    "ic_settings_accessibility_expressive": ("homepage_accessibility_foreground", [
        (c(12, 5.5, 1.6), F), ("M5.5,9 Q12,10.5 18.5,9", S), ("M12,10 v4.5 l-3,5.5 M12,14.5 l3,5.5", S)]),
    "ic_settings_passwords_expressive": ("homepage_accounts_foreground", [
        (c(8, 12, 3.5), S), ("M11.5,12 h9 M17.5,12 v3 M20.5,12 v2.5", S)]),
    "ic_settings_accounts_and_backup_expressive": ("homepage_accounts_foreground", [
        ("M7.2,18.5 a4,4 0 0 1 -0.4,-8 a5.5,5.5 0 0 1 10.5,-1.2 a4.3,4.3 0 0 1 0.3,9.2 Z", S),
        ("M12,16 v-5 M9.8,13 L12,10.8 L14.2,13", S)]),
    "ic_settings_about_device_expressive": ("homepage_about_foreground", [
        (c(12, 12, 8.5), S), ("M12,11 v5.5", S), (c(12, 7.8, 1.3), F)]),
    "ic_help_expressive": ("homepage_support_foreground", [
        ("M5.5,4.5 h13 a2.5,2.5 0 0 1 2.5,2.5 v8 a2.5,2.5 0 0 1 -2.5,2.5 h-6 l-4,3.5 v-3.5 h-3 "
         "a2.5,2.5 0 0 1 -2.5,-2.5 v-8 a2.5,2.5 0 0 1 2.5,-2.5 Z", S),
        ("M10,9.3 a2,2 0 1 1 2.8,1.8 c-0.6,0.3 -0.8,0.7 -0.8,1.3", S), (c(12, 14.6, 1), F)]),
}


def vector(tint, paths):
    body = []
    for d, kind in paths:
        if kind == S:
            body.append(f'    <path android:fillColor="#00000000" android:strokeColor="#FF000000" android:strokeWidth="2"\n'
                        f'        android:strokeLineCap="round" android:strokeLineJoin="round"\n'
                        f'        android:pathData="{d}" />')
        else:
            body.append(f'    <path android:fillColor="#FF000000" android:pathData="{d}" />')
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- NX glyph (generated by work/nx-settings/glyphs/make_glyphs.py). -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"\n'
            f'    android:tint="@*com.android.settings:color/{tint}">\n' + "\n".join(body) + "\n</vector>\n")


def main():
    items = []
    for name, (tint, paths) in GLYPHS.items():
        (OUT / f"nx_{name}.xml").write_text(vector(tint, paths))
        items.append(f'    <item target="drawable/{name}" value="@drawable/nx_{name}" />')
    text = MAP.read_text()
    start, end = "    <!-- NX-GLYPHS -->\n", "    <!-- /NX-GLYPHS -->\n"
    if start in text:
        text = text[:text.index(start)] + text[text.index(end) + len(end):]
    text = text.replace("</overlay>", start + "\n".join(items) + "\n" + end + "</overlay>")
    MAP.write_text(text)
    print(f"{len(GLYPHS)} glyphs")


if __name__ == "__main__":
    main()

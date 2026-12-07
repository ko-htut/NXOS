"""Copies a Settings style (from `aapt2 dump resources`) as overlay source, with some items changed.

An RRO that overrides a style replaces the whole style, so the copy keeps every item and the parent; only the items
named in OVERRIDES change. Framework attrs (0x0101…) are named from the phone's framework-res-target.apk.

    python3 -I style2xml.py Settings-target.apk > overlay/res/values/nx_styles.xml
"""
import re
import subprocess
import sys
from pathlib import Path
from xml.sax.saxutils import escape

BT = Path.home() / "Library/Android/sdk/build-tools/36.1.0/aapt2"
HERE = Path(__file__).resolve().parent

# S7 (320 dp density): style -> {attr: new value}. Values are literal so the overlay needs no own references.
OVERRIDES = {
    # Two-target row (Adaptive brightness, Dark theme, Storage manager ...): 8 dp each side of the divider line
    # (stock: ?listPreferredItemPaddingEnd = 16 dp before it, 12 dp after it).
    "ExpressiveTwoTargetDividerStyle": {
        "android:paddingLeft": "8dp",
        "android:paddingStart": "8dp",
        "android:paddingEnd": "8dp",
    },
    # Space after a row's text 16 -> 8 dp: before a two-target divider (which has its own 8 dp) or a widget. With a
    # wider pack font (NX Classic serif) "Adaptive brightness" still fits on one line.
    "ExpressivePreferenceTextFrameStyle": {
        "android:paddingEnd": "8dp",
    },
    # S9 (G2): the home search bar takes the card colour (surface bright) instead of the Material default surface,
    # which is near-black in the dark theme.
    "SearchBarStyle_v2": {
        "*com.android.settings:cardBackgroundColor": "@*com.android.settings:color/settingslib_materialColorSurfaceBright",
    },
    # S8 (G5): action buttons (Safety & emergency "Open emergency information", Modes ...) in sentence case and at
    # the Material 3 button size (14 sp, stock 16 sp all caps), so they fit on one line at 320 dp.
    "ActionPrimaryButton": {
        "android:textAllCaps": "false",
        "android:textSize": "14sp",
    },
}


def dump(apk):
    return subprocess.run([str(BT), "dump", "resources", str(apk)], capture_output=True, text=True).stdout


def framework_names():
    """id -> "type/name" for every framework resource on the phone."""
    out = dump(HERE / "framework-res-target.apk")
    return {int(m.group(1), 16): m.group(2) for m in re.finditer(r"resource 0x(01[0-9a-f]{6}) (\S+)", out)}


def styles(text, wanted):
    found, cur = {}, None
    for line in text.splitlines():
        m = re.match(r"    resource 0x\w+ style/(\S+)$", line)
        if m:
            cur = m.group(1) if m.group(1) in wanted else None
            continue
        if line.startswith("    resource"):
            cur = None
        if cur is None:
            continue
        m = re.match(r"\s+\(\) \(style\) size=\d+(?: parent=(\S+))?", line)
        if m:
            found[cur] = {"parent": m.group(1), "items": []}
            continue
        m = re.match(r"\s+(\S+?)=(.*)$", line)
        if m and cur in found:
            found[cur]["items"].append((m.group(1), m.group(2)))
    return found


GRAVITY = {0x30: "top", 0x50: "bottom", 0x10: "center_vertical", 0x01: "center_horizontal",
           0x00800003: "start", 0x00800005: "end", 0x03: "left", 0x05: "right", 0x11: "center"}
SIZES = {"-1": "match_parent", "-2": "wrap_content"}


def enum(attr, value):
    """Flag and enum values the dump prints as numbers."""
    if attr in ("android:gravity", "android:layout_gravity") and value.startswith("0x"):
        n, names = int(value, 16), []
        for bits, name in sorted(GRAVITY.items(), key=lambda kv: -kv[0]):
            if n & bits == bits:
                names.append(name)
                n &= ~bits
        return "|".join(names) if n == 0 else value
    if attr == "android:hyphenationFrequency":
        return {"0": "none", "1": "normal", "2": "full", "3": "normalFast", "4": "fullFast"}.get(value, value)
    if attr == "android:lineBreakWordStyle":
        return {"0": "none", "1": "phrase"}.get(value, value)
    if attr == "android:lineBreakStyle":
        return {"0": "none", "1": "loose", "2": "normal", "3": "strict"}.get(value, value)
    if attr == "android:textStyle":
        return {"0": "normal", "1": "bold", "2": "italic", "3": "bold|italic"}.get(value, value)
    if attr == "android:orientation":
        return {"0": "horizontal", "1": "vertical"}.get(value, value)
    if attr in ("android:layout_width", "android:layout_height"):
        return SIZES.get(value, value)
    return value


def ref(value, fw):
    value = value.strip()
    m = re.match(r"([@?])0x(01[0-9a-f]{6})$", value)
    if m:
        name = fw[int(m.group(2), 16)]
        return f"?android:attr/{name.split('/')[1]}" if m.group(1) == "?" else f"@*android:{name}"
    m = re.match(r"([@?])(\w+/.+)$", value)
    if m:
        return f"{m.group(1)}*com.android.settings:{m.group(2)}"
    m = re.match(r"(-?[\d.]+)(dp|sp|px)$", value)
    if m:
        return f"{float(m.group(1)):g}{m.group(2)}"
    return value


def render(apk, overrides, note):
    """Overlay values XML for `overrides` (style -> {attr: value}); `note` goes in the header comment."""
    fw = framework_names()
    attr_name = lambda rid: fw[rid].split("/")[1]
    found = styles(dump(apk), overrides)
    out = ['<?xml version="1.0" encoding="utf-8"?>', f"<!-- {note} -->", "<resources>"]
    for name, changes in overrides.items():
        style = found[name]
        p = style["parent"]
        parent = "" if not p else (f' parent="@*android:{fw[int(p, 16)]}"' if p.startswith("0x")
                                   else f' parent="@*com.android.settings:{p}"')
        out.append(f'    <style name="{name}"{parent}>')
        for key, value in style["items"]:
            m = re.match(r"0x(0101[0-9a-f]{4})$", key)
            attr = "android:" + attr_name(int(m.group(1), 16)) if m else "*com.android.settings:" + key.split("(")[0]
            new = changes.get(attr)
            out.append(f'        <item name="{attr}">{escape(new if new else enum(attr, ref(value, fw)))}</item>'
                       + ("  <!-- NX -->" if new else ""))
        missing = set(changes) - {("android:" + attr_name(int(k[2:], 16))) for k, _ in style["items"] if k.startswith("0x")}
        for attr in sorted(missing):
            out.append(f'        <item name="{attr}">{changes[attr]}</item>  <!-- NX -->')
        out.append("    </style>")
    out.append("</resources>")
    return "\n".join(out) + "\n"


def main(apk):
    sys.stdout.write(render(apk, OVERRIDES,
                            "Generated by style2xml.py from the phone's Settings; edit OVERRIDES there, not this file."))


if __name__ == "__main__":
    main(sys.argv[1])

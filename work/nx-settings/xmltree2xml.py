"""Turns `aapt2 dump xmltree` of a Settings XML back into source XML that the NX Settings RRO can compile.

Resource references (@0x7f…) become @*com.android.settings:type/name (looked up in `aapt2 dump resources`),
framework ones (@0x01…) @*android:type/name from the phone's framework-res-target.apk, and res-auto attributes use the `settings:` prefix, which the overlay
links against Settings-target.apk (see overlay/build.sh).

    python3 -I xmltree2xml.py Settings-target.apk res/xml/sound_settings.xml > stock-sound_settings.xml
"""
import re
import subprocess
import sys
from pathlib import Path
from xml.sax.saxutils import escape, quoteattr

BT = Path.home() / "Library/Android/sdk/build-tools/36.1.0/aapt2"
ANDROID = "http://schemas.android.com/apk/res/android"
AUTO = "http://schemas.android.com/apk/res-auto"


def names(apk):
    out = subprocess.run([str(BT), "dump", "resources", apk], capture_output=True, text=True).stdout
    return {int(m.group(1), 16): m.group(2) for m in re.finditer(r"resource 0x([0-9a-f]+) (\S+)", out)}


# Framework names come from the phone's own framework-res (ids of private resources differ from the SDK's).
FRAMEWORK = Path(__file__).resolve().parent / "framework-res-target.apk"
_framework = None


def framework_name(rid):
    global _framework
    if _framework is None:
        _framework = names(str(FRAMEWORK))
    return _framework.get(rid)


GRAVITY = {0x30: "top", 0x50: "bottom", 0x10: "center_vertical", 0x01: "center_horizontal",
           0x00800003: "start", 0x00800005: "end", 0x03: "left", 0x05: "right", 0x11: "center"}
ENUMS = {
    "orientation": ["horizontal", "vertical"],
    "visibility": ["visible", "invisible", "gone"],
    "scaleType": ["matrix", "fitXY", "fitStart", "fitCenter", "fitEnd", "center", "centerCrop", "centerInside"],
    "textAlignment": ["inherit", "gravity", "textStart", "textEnd", "center", "viewStart", "viewEnd"],
    "importantForAccessibility": ["auto", "yes", "no", "noHideDescendants"],
    "ellipsize": ["none", "start", "middle", "end", "marquee"],
}


def enum_name(name, value):
    """Enum and flag values the dump prints as numbers, back to their names (aapt2 compile wants names)."""
    if name in ("gravity", "layout_gravity") and value.startswith("0x"):
        n, names = int(value, 16), []
        for bits, label in sorted(GRAVITY.items(), key=lambda kv: -kv[0]):
            if n & bits == bits and bits:
                names.append(label)
                n &= ~bits
        return "|".join(names) if n == 0 and names else value
    if name in ENUMS and value.isdigit() and int(value) < len(ENUMS[name]):
        return ENUMS[name][int(value)]
    if name.startswith("layout_") and value in ("-1", "-2"):
        return {"-1": "match_parent", "-2": "wrap_content"}[value]
    m = re.match(r"(-?\d+)\.0+(dp|sp|px)$", value)
    if m:
        return m.group(1) + m.group(2)
    return value


def main(apk, path):
    table = names(apk)
    dump = subprocess.run([str(BT), "dump", "xmltree", "--file", path, apk], capture_output=True, text=True).stdout
    root, stack = None, []
    for line in dump.splitlines():
        indent = len(line) - len(line.lstrip())
        text = line.strip()
        if text.startswith("N:"):
            continue
        if text.startswith("E: "):
            node = {"tag": text[3:].split(" (")[0], "attrs": [], "children": [], "indent": indent}
            while stack and stack[-1]["indent"] >= indent:
                stack.pop()
            (stack[-1]["children"] if stack else []).append(node)
            root = root or node
            stack.append(node)
        elif text.startswith("A: "):
            m = re.match(r"(?:(\S+?):)?([\w]+)(?:\(0x[0-9a-f]+\))?=(.*)$", text[3:].replace("http://", "http§//"))
            if not m:
                sys.exit("cannot parse: " + repr(text))
            ns, name, value = m.group(1), m.group(2), m.group(3)
            ns = ns.replace("http§//", "http://") if ns else None
            raw = re.search(r'\(Raw: "(.*)"\)$', value)
            if raw:
                value = raw.group(1)
            elif value.startswith('"'):
                value = value.strip('"')
            elif value.startswith("@0x"):
                rid = int(value[3:], 16)
                if rid >> 24 == 0x7f:
                    value = "@*com.android.settings:" + table[rid]
                else:
                    value = "@*android:" + framework_name(rid)
            elif value.startswith("?0x"):
                rid = int(value[3:], 16)
                value = ("?*com.android.settings:" + table[rid].split("/")[1]) if rid >> 24 == 0x7f else "?android:attr/" + framework_name(rid).split("/")[-1]
            prefix = "android:" if ns == ANDROID else "settings:" if ns == AUTO else ""
            if prefix == "android:":
                value = enum_name(name, value)
            stack[-1]["attrs"].append((prefix + name, value))

    def emit(node, depth):
        pad = "    " * depth
        attrs = "".join(f"\n{pad}    {k}={quoteattr(v)}" for k, v in node["attrs"])
        if depth == 0:
            attrs = (f'\n    xmlns:android="{ANDROID}"\n    xmlns:settings="http://schemas.android.com/apk/prv/res/com.android.settings"'
                     + attrs)
        if not node["children"]:
            return f"{pad}<{node['tag']}{attrs} />\n"
        return (f"{pad}<{node['tag']}{attrs}>\n" + "".join(emit(c, depth + 1) for c in node["children"])
                + f"{pad}</{node['tag']}>\n")

    sys.stdout.write('<?xml version="1.0" encoding="utf-8"?>\n' + emit(root, 0))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])

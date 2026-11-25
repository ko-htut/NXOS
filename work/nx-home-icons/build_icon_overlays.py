"""Builds one NX icon RRO per app: the app's own launcher icon resources point at the NX adaptive icon.

Every surface that reads the package icon (Recents, notifications, Settings > Apps, the app chooser, the splash
screen) then shows the same NX icon NX Home draws. Icons come from nxicons.py (a port of nx_icons.dart).

    python3 -I build_icon_overlays.py        # -> out/NXIcons-<name>.apk (platform-signed, for /product/overlay)
"""
import os
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import nxicons  # noqa: E402

SDK = os.environ.get("ANDROID_SDK_ROOT", os.path.expanduser("~/Library/Android/sdk"))
BT = os.path.join(SDK, "build-tools", "36.1.0")
ANDROID_JAR = os.path.join(SDK, "platforms", "android-36", "android.jar")
KEYS = os.path.join(HERE, "..", "nx-systemui", "aosp-development-signing")
OUT = os.path.join(HERE, "out")

# name: (target package, NX icon kind, the target's icon resources from its manifest)
TARGETS = {
    "Calculator": ("com.android.calculator2", "calculator", ["mipmap/ic_app_calculator"]),
    "Calendar": ("com.android.calendar", "calendar", ["mipmap/ic_launcher_calendar"]),
    "Camera": ("com.mediatek.camera", "camera", ["mipmap/ic_launcher_camera"]),
    "Clock": ("com.android.deskclock", "clock", ["mipmap/ic_launcher_alarmclock"]),
    "Compass": ("com.wtwd.compass", "compass", ["mipmap/ic_app_compass"]),
    "Contacts": ("com.android.contacts", "contacts", ["mipmap/ic_contacts_launcher"]),
    "Dialer": ("com.android.dialer", "phone", ["mipmap/ic_launcher_phone"]),
    # Files declares <overlayable>; NX OS ships a DocumentsUI whose DocumentsUICustomization overlayable also
    # lists its icon (work/nx-files/patch_documentsui.py), so this RRO names that group.
    "Files": ("com.android.documentsui", "files", ["mipmap/ic_app_icon", "drawable/app_icon", "drawable/launcher_icon"]),
    "Messaging": ("com.android.messaging", "messaging", ["drawable/ic_launcher"]),
    "MiRemote": ("com.duokan.phone.remotecontroller", "remote", ["mipmap/ic_launcher", "mipmap/ic_launcher_r"]),
    "NXBrowser": ("dev.nx1.browser", "browser", ["drawable/ic_launcher"]),
    "NXGallery": ("dev.nx1.gallery", "gallery", ["drawable/ic_launcher"]),
    "NXHome": ("dev.nx1.home", "mascot", ["mipmap/ic_launcher", "mipmap/ic_launcher_round"]),
    "Search": ("com.android.quicksearchbox", "search", ["mipmap/search_app_icon"]),
    "Settings": ("com.android.settings", "settings", ["mipmap/ic_launcher_settings"]),
    "SoundRecorder": ("com.android.soundrecorder", "recorder", ["mipmap/ic_app_soundrecorder"]),
    "NXThemes": ("dev.nx1.themes", "themes", ["drawable/nx_icon_themes"]),
    "NXRecents": ("dev.nx1.quickstep", "mascot_lavender", ["drawable/nx_icon_mascot_lavender"]),
    # No launcher entry, but shown in Settings > Apps, the chooser and splash screens.
    "Keyboard": ("com.android.inputmethod.latin", "keyboard", ["drawable/ic_launcher_keyboard"]),
    "Wallpapers": ("com.android.wallpaper", "wallpaper", ["drawable/ic_home"]),
    "LiveWallpapers": ("com.android.wallpaper.livepicker", "live_wallpaper", ["mipmap/ic_launcher_live_wallpaper"]),
    "SimToolkit": ("com.android.stk", "sim", ["drawable/ic_launcher_sim_toolkit"]),
    "Gallery3D": ("com.android.gallery3d", "mascot_lavender", ["mipmap/ic_launcher_gallery"]),
    "WebViewShell": ("org.chromium.webview_shell", "mascot_lavender", ["drawable/ic_launcher"]),
    "Camera2": ("com.android.camera2", "mascot_lavender", ["mipmap/logo_camera_color"]),
}


# Broken app labels fixed in the same overlay: name -> (target string, {values folder: label}).
LABELS = {
    # com.wtwd.compass ships "DefaultBootActivity" as its only non-Chinese app_name.
    "Compass": ("string/app_name", {"values": "Compass", "values-my": "သံလိုက်အိမ်မြှောင်",
                                    "values-zh-rTW": "指南針"}),
}


# Targets whose resources sit in a named <overlayable>: the RRO must name it.
TARGET_NAMES = {"Files": "DocumentsUICustomization"}
VERSION_CODE = 4  # 2: anydpi resources; 3: Files names its overlayable; 4: icon-pack category

# Icon packs: every pack has one RRO per target, all in one overlay category, so enabling a pack's overlay for an
# app (OverlayManager.setEnabledExclusiveInCategory) turns the other packs' overlays for that app off.
CATEGORY = "dev.nx1.iconpack"
PACKS = {
    # pack id: (overlay package prefix, APK name prefix, kind prefix, adaptive-icon paper, enabled by default)
    "nx": ("dev.nx1.overlay.icons", "NXIcons", "", nxicons.PAPER, True),
    "mowmow": ("dev.nx1.overlay.iconpack.mowmow", "NXMowMow", "mow_", "#FFFFF3E6", False),
    "naruto": ("dev.nx1.overlay.iconpack.naruto", "NXNaruto", "naruto_", "#FFFFF0D6", False),
    "erosensi": ("dev.nx1.overlay.iconpack.erosensi", "NXErosensi", "erosensi_", "#FFFFF3EC", False),
    "rouge": ("dev.nx1.overlay.iconpack.rouge", "NXRouge", "rouge_", "#FFF4E8F1", False),
    "panda": ("dev.nx1.overlay.iconpack.panda", "NXPanda", "panda_", "#FFFFF5DF", False),
    "mandalay": ("dev.nx1.overlay.iconpack.mandalay", "NXMandalay", "mandalay_", "#FFF6EDD9", False),
    "bagan": ("dev.nx1.overlay.iconpack.bagan", "NXBagan", "bagan_", "#FFF5E8D0", False),
    "luffy": ("dev.nx1.overlay.iconpack.luffy", "NXLuffy", "luffy_", "#FFFFF3DA", False),
    "cypher": ("dev.nx1.overlay.iconpack.cypher", "NXCypher", "cypher_", "#FF0B1410", False),
}

# Hidden by default on NX OS, but these packages still surface in Settings and choosers.
HIDDEN_APP_KINDS = {"Gallery3D": "gallery", "WebViewShell": "browser", "Camera2": "camera"}


def outputs():
    """(overlay package, APK file name, enabled by default) for every pack RRO, for the super build."""
    return [(f"{prefix}.{name.lower()}", f"{apk}-{name}.apk", on)
            for prefix, apk, _k, _p, on in PACKS.values() for name, t in TARGETS.items() if t[2]]


def run(*cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL)


def build(name, target, base_kind, resources, pack="nx"):
    prefix, apk_prefix, kind_prefix, paper, _on = PACKS[pack]
    if pack in ("naruto", "erosensi", "rouge", "panda", "mandalay", "bagan", "luffy", "cypher"):
        base_kind = HIDDEN_APP_KINDS.get(name, base_kind)
    kind = kind_prefix + base_kind
    work = os.path.join(OUT, f"tmp-{pack}-{name}")
    shutil.rmtree(work, ignore_errors=True)
    res = os.path.join(work, "res")
    nxicons.write_res(res, [kind], folder="drawable-anydpi-v26", paper=paper)
    os.makedirs(os.path.join(res, "xml"))
    items = "\n".join(f'    <item target="{r}" value="@drawable/nx_icon_{kind}" />' for r in resources)
    if name in LABELS:
        target_res, labels = LABELS[name]
        for folder, text in labels.items():
            os.makedirs(os.path.join(res, folder), exist_ok=True)
            with open(os.path.join(res, folder, "nx_labels.xml"), "w") as fh:
                fh.write(f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
                         f'    <string name="nx_label">{text}</string>\n</resources>\n')
        items += f'\n    <item target="{target_res}" value="@string/nx_label" />'

    with open(os.path.join(res, "xml", "nx_icons.xml"), "w") as fh:
        fh.write(f'<?xml version="1.0" encoding="utf-8"?>\n<overlay>\n{items}\n</overlay>\n')
    short = name.lower()
    target_name = f' android:targetName="{TARGET_NAMES[name]}"' if name in TARGET_NAMES else ""
    with open(os.path.join(work, "AndroidManifest.xml"), "w") as fh:
        fh.write(f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="{prefix}.{short}" android:versionCode="{VERSION_CODE}" android:versionName="1.{VERSION_CODE - 1}">
    <!-- NX icon pack "{pack}" for {target}: its launcher icon resources become the "{kind}" icon. -->
    <overlay android:targetPackage="{target}"{target_name} android:isStatic="false" android:priority="2"
        android:category="{CATEGORY}" android:resourcesMap="@xml/nx_icons" />
    <application android:hasCode="false" android:label="NX icon ({pack}): {name}"
        android:icon="@drawable/nx_icon_{kind}" />
</manifest>
''')
    run(f"{BT}/aapt2", "compile", "--dir", res, "-o", f"{work}/compiled.zip")
    run(f"{BT}/aapt2", "link", "-I", ANDROID_JAR, "--manifest", f"{work}/AndroidManifest.xml",
        "--min-sdk-version", "31", "--target-sdk-version", "36", "--no-resource-removal",
        "-o", f"{work}/unsigned.apk", f"{work}/compiled.zip")
    run(f"{BT}/zipalign", "-f", "4", f"{work}/unsigned.apk", f"{work}/aligned.apk")
    apk = os.path.join(OUT, f"{apk_prefix}-{name}.apk")
    run(f"{BT}/apksigner", "sign", "--key", f"{KEYS}/platform.pk8", "--cert", f"{KEYS}/platform.x509.pem",
        "--out", apk, f"{work}/aligned.apk")
    shutil.rmtree(work)
    if os.path.exists(apk + ".idsig"):
        os.remove(apk + ".idsig")
    return apk


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    only = set(sys.argv[1:])
    for pack in PACKS:
        for name, (target, kind, resources) in TARGETS.items():
            if (only and name not in only and pack not in only) or not resources:
                continue
            print(f"{build(name, target, kind, resources, pack)}  {target}  {pack}/{kind}")

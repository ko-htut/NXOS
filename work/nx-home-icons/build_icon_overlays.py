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
    "Files": ("com.android.documentsui", "files", ["drawable/app_icon", "drawable/launcher_icon"]),
    "Messaging": ("com.android.messaging", "messaging", ["drawable/ic_launcher"]),
    "MiRemote": ("com.duokan.phone.remotecontroller", "remote", ["mipmap/ic_launcher", "mipmap/ic_launcher_r"]),
    "NXBrowser": ("dev.nx1.browser", "browser", ["drawable/ic_launcher"]),
    "NXGallery": ("dev.nx1.gallery", "gallery", ["drawable/ic_launcher"]),
    "NXHome": ("dev.nx1.home", "mascot", ["mipmap/ic_launcher", "mipmap/ic_launcher_round"]),
    "Search": ("com.android.quicksearchbox", "search", ["mipmap/search_app_icon"]),
    "Settings": ("com.android.settings", "settings", ["mipmap/ic_launcher_settings"]),
    "SoundRecorder": ("com.android.soundrecorder", "recorder", ["mipmap/ic_app_soundrecorder"]),
}


def run(*cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL)


def build(name, target, kind, resources):
    work = os.path.join(OUT, f"tmp-{name}")
    shutil.rmtree(work, ignore_errors=True)
    res = os.path.join(work, "res")
    nxicons.write_res(res, [kind])
    os.makedirs(os.path.join(res, "xml"))
    items = "\n".join(f'    <item target="{r}" value="@drawable/nx_icon_{kind}" />' for r in resources)
    with open(os.path.join(res, "xml", "nx_icons.xml"), "w") as fh:
        fh.write(f'<?xml version="1.0" encoding="utf-8"?>\n<overlay>\n{items}\n</overlay>\n')
    short = name.lower()
    with open(os.path.join(work, "AndroidManifest.xml"), "w") as fh:
        fh.write(f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="dev.nx1.overlay.icons.{short}" android:versionCode="1" android:versionName="1.0">
    <!-- NX icon for {target}: its launcher icon resources become the NX "{kind}" icon. -->
    <overlay android:targetPackage="{target}" android:isStatic="false" android:priority="2"
        android:resourcesMap="@xml/nx_icons" />
    <application android:hasCode="false" android:label="NX icon: {name}"
        android:icon="@drawable/nx_icon_{kind}" />
</manifest>
''')
    run(f"{BT}/aapt2", "compile", "--dir", res, "-o", f"{work}/compiled.zip")
    run(f"{BT}/aapt2", "link", "-I", ANDROID_JAR, "--manifest", f"{work}/AndroidManifest.xml",
        "--min-sdk-version", "31", "--target-sdk-version", "36", "--no-resource-removal",
        "-o", f"{work}/unsigned.apk", f"{work}/compiled.zip")
    run(f"{BT}/zipalign", "-f", "4", f"{work}/unsigned.apk", f"{work}/aligned.apk")
    apk = os.path.join(OUT, f"NXIcons-{name}.apk")
    run(f"{BT}/apksigner", "sign", "--key", f"{KEYS}/platform.pk8", "--cert", f"{KEYS}/platform.x509.pem",
        "--out", apk, f"{work}/aligned.apk")
    shutil.rmtree(work)
    if os.path.exists(apk + ".idsig"):
        os.remove(apk + ".idsig")
    return apk


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    only = set(sys.argv[1:])
    for name, (target, kind, resources) in TARGETS.items():
        if only and name not in only:
            continue
        print(f"{build(name, target, kind, resources)}  {target}  {kind}")

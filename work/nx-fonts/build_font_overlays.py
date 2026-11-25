"""NX font styles as framework font overlays (one per style), for NX Themes' theme packs.

Each overlay targets "android" in the category SystemUI's theme engine uses for fonts
(android.theme.customization.font), and points the framework's headline/body font family configs at font families
AOSP already ships in /system/etc/fonts.xml, so no font files are added:

  soft     headline "casual" (Coming Soon)             body stock
  classic  headline + body "serif" (Noto Serif)
  script   headline "cursive" (Dancing Script)         body stock
  clean    headline + body "source-sans-pro"

Myanmar and other scripts keep their Noto fallbacks. Overlays ship disabled; NX Themes writes the overlay name into
the Monet JSON key and SystemUI enables it.

    python3 -I build_font_overlays.py     # -> out/NXFont-<style>.apk
"""
import os
import shutil
import subprocess

HERE = os.path.dirname(os.path.abspath(__file__))
SDK = os.environ.get("ANDROID_SDK_ROOT", os.path.expanduser("~/Library/Android/sdk"))
BT = os.path.join(SDK, "build-tools", "36.1.0")
ANDROID_JAR = os.path.join(SDK, "platforms", "android-36", "android.jar")
KEYS = os.path.join(HERE, "..", "nx-systemui", "aosp-development-signing")
OUT = os.path.join(HERE, "out")
CATEGORY = "android.theme.customization.font"

# style: (headline family, headline medium, body family, body medium, label)
STYLES = {
    "soft": ("casual", "casual", None, None, "NX Soft"),
    "classic": ("serif", "serif", "serif", "serif", "NX Classic"),
    "script": ("cursive", "cursive", None, None, "NX Script"),
    "clean": ("source-sans-pro", "source-sans-pro", "source-sans-pro", "source-sans-pro", "NX Clean"),
}
TARGETS = ["config_headlineFontFamily", "config_headlineFontFamilyMedium", "config_bodyFontFamily",
           "config_bodyFontFamilyMedium"]


def run(*cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL)


def outputs():
    """(overlay package, APK file name) for the super build; all ship disabled."""
    return [(f"dev.nx1.overlay.font.{s}", f"NXFont-{s}.apk") for s in STYLES]


def build(style):
    families = STYLES[style][:4]
    label = STYLES[style][4]
    work = os.path.join(OUT, f"tmp-{style}")
    shutil.rmtree(work, ignore_errors=True)
    os.makedirs(os.path.join(work, "res", "values"))
    os.makedirs(os.path.join(work, "res", "xml"))
    strings, items = [], []
    for target, family in zip(TARGETS, families):
        if family is None:
            continue
        strings.append(f'    <string name="{target}" translatable="false">{family}</string>')
        items.append(f'    <item target="string/{target}" value="@string/{target}" />')
    with open(os.path.join(work, "res", "values", "fonts.xml"), "w") as fh:
        fh.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + "\n".join(strings) + "\n</resources>\n")
    with open(os.path.join(work, "res", "xml", "overlays.xml"), "w") as fh:
        fh.write('<?xml version="1.0" encoding="utf-8"?>\n<overlay>\n' + "\n".join(items) + "\n</overlay>\n")
    with open(os.path.join(work, "AndroidManifest.xml"), "w") as fh:
        fh.write(f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="dev.nx1.overlay.font.{style}" android:versionCode="1" android:versionName="1.0">
    <!-- {label}: system font style for NX Themes packs (work/nx-fonts/build_font_overlays.py). -->
    <overlay android:targetPackage="android" android:category="{CATEGORY}" android:isStatic="false"
        android:priority="1" android:resourcesMap="@xml/overlays" />
    <application android:hasCode="false" android:label="{label}" />
</manifest>
''')
    run(f"{BT}/aapt2", "compile", "--dir", os.path.join(work, "res"), "-o", f"{work}/compiled.zip")
    run(f"{BT}/aapt2", "link", "-I", ANDROID_JAR, "--manifest", f"{work}/AndroidManifest.xml",
        "--min-sdk-version", "31", "--target-sdk-version", "36", "--no-resource-removal",
        "-o", f"{work}/unsigned.apk", f"{work}/compiled.zip")
    run(f"{BT}/zipalign", "-f", "4", f"{work}/unsigned.apk", f"{work}/aligned.apk")
    apk = os.path.join(OUT, f"NXFont-{style}.apk")
    run(f"{BT}/apksigner", "sign", "--key", f"{KEYS}/platform.pk8", "--cert", f"{KEYS}/platform.x509.pem",
        "--out", apk, f"{work}/aligned.apk")
    shutil.rmtree(work)
    if os.path.exists(apk + ".idsig"):
        os.remove(apk + ".idsig")
    return apk


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for s in STYLES:
        print(build(s))

"""Builds the NX1 system image and super with NX baked in, from a GSI system.img.

Repeatable for every new AOSP GSI: point --gsi at its raw ext4 system.img.

  * /system/media + /system/product/media/bootanimation.zip   Cute NX boot animation
  * /system/product/app/NXHome/NXHome.apk                     NX Home (plain system app)
  * /system/product/overlay/NX1Cutout.apk, NXStatusBar.apk    NX1 cutout + status bar RROs
  * /system/product/overlay/config/config.xml                 those RROs enabled by default
  * /system/priv-app/PackageInstaller/PackageInstaller.apk    NX Installer (stale oat removed)
  * /system/product/overlay/NXIdentity.apk                    NX icon shape + default home/lock wallpaper RRO
  * /system/product/overlay/NXShade.apk                       NX quick settings / notification corners RRO
  * /system/app/NXQuickstep/NXQuickstep.apk                   NX Recents provider (platform key; must be preloaded
                                                              for its signature permissions)
  * /system/product/overlay/NXRecentsProvider.apk             points config_recentsComponentName at NX Quickstep;
                                                              enabled by default since R4 (2026-11-24)
  * /system/product/overlay/NXSettings.apk                    NX Settings: NX1 entry, regrouped home, NX glyphs and
                                                              colours, 24dp cards, NX header (../nx-settings)
  * /system/system_ext/priv-app/SystemUI/SystemUI.apk         NX combined status SystemUI 0.3.2 (stale oat removed)
  * /system/product/overlay/NXDialer|NXMessaging|NXContacts   NX phone-app colours (Monet accent) RROs
  * /system/app/NXCamera/NXCamera.apk + lib/arm64/*.so        NX Camera: the CN20260602 MediaTek camera ported to AOSP 17
                                                              (v17); native libs placed beside it (system apps do not
                                                              extract them). Camera2's camera entry points are off.
  * /system/app/NXBrowser/NXBrowser.apk                       NX Browser (system WebView); NXClock/NXFiles/NXCalendar RROs
  * /system/product/media/audio/{ringtones,notifications,alarms,ui}/  NX sound pack (defaults via ro.config.*)
  * /system/priv-app/NXSetup/NXSetup.apk                       NX first-boot setup wizard (HOME + SETUP_WIZARD, priority 5)
  * /system/etc/permissions/privapp-permissions-nx-setup.xml  its privileged-permission allowlist (enforce mode)
  * /system/product/etc/sysconfig/nx-component-overrides.xml  Launcher3's Home activity off: it stays only as
                                                              the fallback recents engine, out of the Home chooser;
                                                              stock Clock / Calendar / Contacts / Files screens off
  * /system/app/NX{Calculator,Clock,Files,CalendarApp,ContactsApp,Messages,Phone}  NX core apps (../../nx_*)
  * build.prop (system, product, system_ext)                  NX OS identity: brand NX, model NX1

Then the canonical CN20260602 super is rewritten (see ../nx-bootanim-gsi/build_super.py):
product_a removed, system_a = the new image, every other China partition byte-identical.

Nothing touches a device. Needs e2fsprogs (debugfs, e2fsck, resize2fs).
usage: python3 -I build_nx_system.py [--gsi PATH] [--out DIR]
"""
import argparse
import hashlib
import json
import os
import shutil
import struct
import subprocess
import sys
import time
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
sys.path.insert(0, str(HERE.parent / "nx-bootanim-gsi"))
import lp  # noqa: E402
sys.path.insert(0, str(HERE.parent / "nx-microg"))
import microg_payload  # noqa: E402

E2FS = Path("/opt/homebrew/opt/e2fsprogs/sbin")  # replaced by find_e2fs() in main()
E2FS_TOOLS = ("debugfs", "e2fsck", "resize2fs", "dumpe2fs")
LABEL = b"u:object_r:system_file:s0\0"
SUPER = HERE.parent / "nx-camera/cn20260602-update/final-images/super.img"

INPUTS = {
    "bootanimation": ROOT / "outputs/nx-cute-startup/bootanimation.zip",
    # 1.2: drawer motion, home backdrop, double-tap Home to lock; NX icons for every drawer app (0.18.2).
    # Use the release lineage from nx_home/tool/sign_release.sh for in-place updates.
    # 0.19.0: draws a .nxtheme pack's own PNG icons (NX Themes state provider); Luffy and Nuclear Cypher icons.
    # 0.19.1: the keyboard (app search) no longer makes the home screen move icons to the next screen.
    # 0.19.3: every icon pack draws its own icon for 41 third-party and 37 Google apps (work/nx-icons-thirdparty).
    # 0.19.4: smooth All apps motion (Impeller, finger-following drawer, snapshot Home, icon bitmaps; nx_home/README.md).
    "nx_home": ROOT / "outputs/NX-Home-0.19.4-release-arm64.apk",
    "nx_installer": ROOT / "outputs/NX-Installer.apk",
    # 0.2.0: the real camera hole, a 220x68 px stadium at (160,21)-(380,89) (work/nx-island/GEOMETRY.md).
    "rro_cutout": ROOT / "outputs/nx-global-status/NX1-Cutout-0.2.0.apk",
    # C5: + NX volume glyphs, coral Emergency, 24dp power menu.
    # 1.2 (0.3.0): + NX quick-settings tile and footer glyphs (qs_glyphs.py).
    "rro_statusbar": HERE.parent / "nx-systemui/overlays/nx-statusbar/build/NX-StatusBar-0.3.1.apk",
    "rro_identity": HERE.parent / "nx-identity/overlay/out/NXIdentity.apk",
    "rro_shade": HERE.parent / "nx-shade/overlay/out/NXShade.apk",
    # 0.14.0: NX Island (work/nx-island). Its music pill and in-call tap need MEDIA_CONTENT_CONTROL and
    # READ_PRIVILEGED_PHONE_STATE, which only a /system copy that requests them can hold.
    "nx_quickstep": ROOT / "outputs/NX-Quickstep-0.14.0-island.apk",
    "rro_recents": HERE.parent / "nx-recents/overlay/out/NXRecentsProvider.apk",
    "rro_settings": HERE.parent / "nx-settings/overlay/out/NXSettings.apk",
    "nx_setup": ROOT / "outputs/NX-Setup.apk",
    # C1: combined NX status ring (battery level colours, SIM/roaming/4G) as the system SystemUI.
    # C5 (0.3.0): the volume dialog's settings button opens the NX volume panel (NxVolumeBridge).
    # 1.2 (0.3.2): QS tile colours snap after a theme change (NxQsColorBridge); the flashlight tile toggles
    # on/off torches (ToggleClick).
    "systemui": ROOT / "outputs/NX-SystemUI-CP3A-Combined-0.3.2.apk",
    # C3: NX look for the phone apps; Dialer/Contacts use another key, so these only work preinstalled.
    "rro_dialer": HERE.parent / "nx-phone/out/NXDialerOverlay.apk",
    "rro_messaging": HERE.parent / "nx-phone/out/NXMessagingOverlay.apk",
    "rro_contacts": HERE.parent / "nx-phone/out/NXContactsOverlay.apk",
    # C6: NX Browser (BROWSER role via config_defaultBrowser in NXIdentity) and core-app colour RROs.
    "nx_browser": ROOT / "outputs/NX-Browser.apk",
    "rro_deskclock": HERE.parent / "nx-apps/out/NXDeskclockOverlay.apk",
    "rro_documentsui": HERE.parent / "nx-apps/out/NXDocumentsuiOverlay.apk",
    "rro_calendar": HERE.parent / "nx-apps/out/NXCalendarOverlay.apk",
    # P3: NX Gallery replaces Gallery3D (its launcher/VIEW activity is disabled below).
    "nx_gallery": ROOT / "outputs/NX-Gallery.apk",
    # 1.2: NX Camera, the China ROM (CN20260602) MediaTek camera ported to AOSP 17 (v17, Pixel night + preview).
    "nx_camera": ROOT / "outputs/nx-camera-repair/CN20260602-Camera-AOSP17-Pixel-night-preview-v17.apk",
    # 1.2: NX Themes (custom themes, NX wallpapers for home + lock, live wallpaper, SET_WALLPAPER).
    # Platform-signed and preinstalled, so it holds WRITE_SECURE_SETTINGS / MODIFY_DAY_NIGHT_MODE /
    # SET_WALLPAPER_COMPONENT (Android 15+ grants platform signature permissions to preinstalled apps only).
    # 2.0: Theme Store redesign (banner carousel, art thumbnails, bottom nav, pack pages with sticky Apply).
    # 2.10: Luffy and Nuclear Cypher packs, pack haptics, .nxtheme data packs (import, icons, MediaStore sounds,
    # PackLiveWallpaper live.json engine), FRRO lab (adb only, DUMP).
    # 2.13: dark (S9) and light (S11) pages in the pack's Monet colours, Sounds page (S6), font companions (S8).
    # 2.15: apply result sheet, pack info, search and tags (work/nx-themes-store/RESEARCH.md A1–A6).
    "nx_themes": ROOT / "outputs/NX-Themes-2.15.apk",
    # NX core apps (work/nx-core-apps/PLAN.md), platform key, /system/app. Calculator, Clock, Calendar, Files and
    # Contacts replace the stock ones (their launcher and intent entries are off below). Since NX Messages 1.1 (MMS)
    # NX Phone and NX Messages replace the stock Dialer / Messaging too: default holders through NXIdentity, stock
    # launchers off below.
    "nx_calculator": ROOT / "outputs/NX-Calculator.apk",
    "nx_clock": ROOT / "outputs/NX-Clock.apk",
    "nx_files": ROOT / "outputs/NX-Files.apk",
    "nx_calendar": ROOT / "outputs/NX-Calendar.apk",
    "nx_contacts": ROOT / "outputs/NX-Contacts.apk",
    "nx_messages": ROOT / "outputs/NX-Messages.apk",
    "nx_phone": ROOT / "outputs/NX-Phone.apk",
    # 1.2: stock DocumentsUI (sha256 f7db1705…) with its icon added to the DocumentsUICustomization overlayable
    # (work/nx-files/patch_documentsui.py), so the Files icon RRO and NX icon packs can change it. Same dex,
    # re-signed with the platform key it already used.
    "documentsui": HERE.parent / "nx-files/out/DocumentsUI-nx.apk",
}

# 1.2: NX app icons everywhere (Recents, notifications, Settings, chooser, splash): one RRO per app pointing its
# launcher icon resources at the NX icon (work/nx-home-icons/build_icon_overlays.py). Preinstalled only: most
# targets use other keys, and RROs installed as data must share the target's certificate.
sys.path.insert(0, str(HERE.parent / "nx-home-icons"))
from build_icon_overlays import outputs as _icon_outputs  # noqa: E402
# (overlay package, APK name, enabled by default): only NX Pastel is on in a fresh image.
ICON_RROS = _icon_outputs()
# Font styles for theme packs (work/nx-fonts): shipped disabled; SystemUI enables the one NX Themes names.
sys.path.insert(0, str(HERE.parent / "nx-fonts"))
from build_font_overlays import outputs as _font_outputs  # noqa: E402
FONT_RROS = _font_outputs()
for _pkg, _apk in FONT_RROS:
    INPUTS[f"rro_{_apk[:-4]}"] = HERE.parent / f"nx-fonts/out/{_apk}"
for _pkg, _apk, _on in ICON_RROS:
    INPUTS[f"rro_{_apk[:-4]}"] = HERE.parent / f"nx-home-icons/out/{_apk}"

# Keys added (not replaced) at the end of a build.prop; stock does not define them.
PROP_APPEND = {
    "/system/product/etc/build.prop": {"ro.config.alarm_alert": "NX_Morning.ogg"},
}

# C4: NX sound pack (work/nx-sounds). UI names match stock files, so those are replaced.
SOUNDS = HERE.parent / "nx-sounds/out"
NX_SOUNDS = {
    "ringtones": ["NX_Hello", "NX_Bubbles"],
    "notifications": ["NX_Pop", "NX_Chime", "NX_Leaf"],
    "alarms": ["NX_Morning"],
    "ui": ["Lock", "Unlock", "ChargingStarted", "WirelessChargingStarted", "LowBattery"],
}
# Pack sounds (work/nx-sounds/make_pack_sounds.py): ringtone, notification and alarm per character pack, indexed by
# MediaStore, and UI sounds under ui/nx/<pack>/ that NX Themes points Settings.Global at.
sys.path.insert(0, str(HERE.parent / "nx-sounds"))
from make_pack_sounds import PACKS as _SOUND_PACKS, outputs as _pack_sound_outputs  # noqa: E402
PACK_SOUNDS = _pack_sound_outputs()
PACK_SOUND_DIRS = ["/system/product/media/audio/ui/nx"] + [f"/system/product/media/audio/ui/nx/{p}" for p in _SOUND_PACKS]
# Pack haptics (work/nx-sounds/make_pack_haptics.py): ringtone vibration patterns the ringtone URI points at.
from make_pack_haptics import outputs as _pack_haptic_outputs  # noqa: E402
PACK_HAPTICS = _pack_haptic_outputs()
PACK_SOUND_DIRS += ["/system/product/media/audio/vibrations", "/system/product/media/audio/vibrations/nx"]

# NX OS identity. ro.product.*.device/name stay generic: only the names people see change.
NX_DISPLAY_ID = "NX OS 1.2 (CP3A.260905.010)"
PROP_EDITS = {
    "/system/build.prop": {"ro.product.system.brand": "NX", "ro.product.system.manufacturer": "NX",
                           "ro.product.system.model": "NX1", "ro.build.display.id": NX_DISPLAY_ID},
    "/system/product/etc/build.prop": {"ro.product.product.brand": "NX", "ro.product.product.manufacturer": "NX",
                                       "ro.product.product.model": "NX1", "ro.build.display.id": NX_DISPLAY_ID,
                                       # C4: NX sound pack defaults (used when the settings are first created).
                                       "ro.config.ringtone": "NX_Hello.ogg",
                                       "ro.config.notification_sound": "NX_Pop.ogg"},
    "/system/system_ext/etc/build.prop": {"ro.product.system_ext.brand": "NX",
                                          "ro.product.system_ext.manufacturer": "NX",
                                          "ro.product.system_ext.model": "NX1"},
}

OVERLAY_CONFIG = """<?xml version="1.0" encoding="utf-8"?>
<!-- NX1: enable the NX overlays by default, also after a factory reset. -->
<config>
    <!-- Immutable: system_server reads its dream configs (DreamManager) once at boot, and only immutable
         framework overlays are loaded that early (NX OS 1.2 flash showed the stock values).
         Immutable overlays must come before every mutable one, or zygote throws and boot loops. -->
    <overlay package="dev.nx1.overlay.framework.identity" enabled="true" mutable="false" />
    <overlay package="dev.nx1.overlay.framework.cutout" enabled="true" />
    <overlay package="dev.nx1.overlay.systemui" enabled="true" />
    <overlay package="dev.nx1.overlay.systemui.shade" enabled="true" />
    <!-- NX Quickstep is the recents provider and draws the navigation bar; gesture navigation by default. -->
    <overlay package="dev.nx1.overlay.framework.recents" enabled="true" />
    <overlay package="com.android.internal.systemui.navbar.gestural" enabled="true" />
    <overlay package="com.android.internal.systemui.navbar.threebutton" enabled="false" />
    <overlay package="dev.nx1.overlay.settings" enabled="true" />
    <overlay package="dev.nx1.overlay.dialer" enabled="true" />
    <overlay package="dev.nx1.overlay.messaging" enabled="true" />
    <overlay package="dev.nx1.overlay.contacts" enabled="true" />
    <overlay package="dev.nx1.overlay.deskclock" enabled="true" />
    <overlay package="dev.nx1.overlay.documentsui" enabled="true" />
    <overlay package="dev.nx1.overlay.calendar" enabled="true" />
<!-- NX-ICONS -->
</config>
"""
OVERLAY_CONFIG = OVERLAY_CONFIG.replace("<!-- NX-ICONS -->\n", "    <!-- NX app icons on every surface (work/nx-home-icons). -->\n" + "".join(
    f'    <overlay package="{pkg}" enabled="{str(on).lower()}" />\n' for pkg, _a, on in ICON_RROS)
    + "    <!-- NX font styles (work/nx-fonts); NX Themes picks one through the Monet font key. -->\n"
    + "".join(f'    <overlay package="{pkg}" enabled="false" />\n' for pkg, _a in FONT_RROS))


def check_overlay_order(xml):
    """OverlayConfigParser throws in zygote (boot loop) if an immutable overlay follows a mutable one."""
    import re
    seen_mutable = False
    for tag in re.findall(r"<overlay\b[^>]*>", re.sub(r"<!--.*?-->", "", xml, flags=re.S)):
        immutable = 'mutable="false"' in tag
        if immutable and seen_mutable:
            raise SystemExit(f"overlay config: immutable overlay after a mutable one: {tag}")
        seen_mutable |= not immutable


check_overlay_order(OVERLAY_CONFIG)


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def find_e2fs():
    """The e2fsprogs sbin directory: $NX_E2FS, then Homebrew (Apple Silicon, Intel), then PATH (Linux)."""
    candidates = [Path(os.environ["NX_E2FS"])] if os.environ.get("NX_E2FS") else []
    candidates += [Path("/opt/homebrew/opt/e2fsprogs/sbin"), Path("/usr/local/opt/e2fsprogs/sbin")]
    found = shutil.which("debugfs") or shutil.which("debugfs", path="/usr/sbin:/sbin")
    if found:
        candidates.append(Path(found).resolve().parent)
    for c in candidates:
        if all((c / tool).exists() for tool in E2FS_TOOLS):
            return c
    raise SystemExit("e2fsprogs not found. macOS: brew install e2fsprogs. Linux: apt install e2fsprogs. "
                     "Or set NX_E2FS to the directory that holds debugfs, e2fsck, resize2fs and dumpe2fs.")


def e2fs_version():
    proc = subprocess.run([str(E2FS / "debugfs"), "-V"], capture_output=True, text=True)
    lines = (proc.stdout + proc.stderr).strip().splitlines()
    return lines[0] if lines else "unknown"


def run(*args, ok=(0,)):
    proc = subprocess.run([str(a) for a in args], capture_output=True, text=True)
    if proc.returncode not in ok:
        raise SystemExit(f"{args[0]} failed ({proc.returncode}): {proc.stderr[-800:]}")
    return proc.stdout


def debugfs(image, script_lines, work):
    """Runs a debugfs script from inside [work]; script paths must be relative
    because debugfs splits its commands on spaces."""
    script = work / "edit.debugfs"
    script.write_text("\n".join(script_lines) + "\n")
    proc = subprocess.run([str(E2FS / "debugfs"), "-w", "-f", "edit.debugfs", str(image)],
                          capture_output=True, text=True, cwd=work)
    if proc.returncode != 0:
        raise SystemExit(f"debugfs failed: {proc.stderr[-800:]}")
    return proc.stdout + proc.stderr


COMPONENT_OVERRIDES = """<?xml version="1.0" encoding="utf-8"?>
<!-- NX1: NX Home is the only Home. Launcher3 stays installed as the fallback recents engine
     (used if dev.nx1.overlay.framework.recents is disabled), but leaves the Home chooser. -->
<config>
    <component-override package="com.android.launcher3">
        <component class="com.android.launcher3.uioverrides.QuickstepLauncher" enabled="false" />
    </component-override>
    <!-- C6: the WebView test shell leaves the launcher and link handling; NX Browser is the browser. -->
    <!-- P3: NX Gallery is the gallery; Gallery3D stays installed but leaves the launcher and VIEW handling. -->
    <component-override package="com.android.gallery3d">
        <component class="com.android.gallery3d.app.GalleryActivity" enabled="false" />
        <!-- 1.2: NX Themes answers "Set wallpaper"; Gallery3D's wallpaper cropper leaves the chooser. -->
        <component class="com.android.gallery3d.app.Wallpaper" enabled="false" />
    </component-override>
    <!-- 1.2: NX Camera (com.mediatek.camera) is the camera; Camera2 stays installed but leaves the launcher
         and every camera intent, so the power-button gesture and other apps open NX Camera directly. -->
    <component-override package="com.android.camera2">
        <component class="com.android.camera.CameraActivity" enabled="false" />
        <component class="com.android.camera.CameraLauncher" enabled="false" />
        <component class="com.android.camera.CaptureActivity" enabled="false" />
        <component class="com.android.camera.VideoCamera" enabled="false" />
        <component class="com.android.camera.SecureCameraActivity" enabled="false" />
    </component-override>
    <component-override package="org.chromium.webview_shell">
        <component class="org.chromium.webview_shell.WebViewBrowserActivity" enabled="false" />
    </component-override>
    <!-- NX core apps: NX Clock is the clock. DeskClock stays installed (its alarm receivers keep working) but
         leaves the launcher and the SET_ALARM / SET_TIMER / SHOW_ALARMS handling. -->
    <component-override package="com.android.deskclock">
        <component class="com.android.deskclock.DeskClock" enabled="false" />
        <component class="com.android.deskclock.HandleApiCalls" enabled="false" />
        <component class="com.android.deskclock.HandleSetAlarmApiCalls" enabled="false" />
    </component-override>
    <!-- NX Calendar is the calendar (event INSERT / EDIT / VIEW and reminders); the stock app's screens and its
         reminder receiver are off, so NX Calendar posts reminders and nothing notifies twice. -->
    <component-override package="com.android.calendar">
        <component class="com.android.calendar.AllInOneActivity" enabled="false" />
        <component class="com.android.calendar.EditEventActivity" enabled="false" />
        <component class="com.android.calendar.EventInfoActivity" enabled="false" />
        <component class="com.android.calendar.alerts.AlertReceiver" enabled="false" />
    </component-override>
    <!-- NX Contacts is the contacts list; the stock Contacts app stays for its other screens. -->
    <component-override package="com.android.contacts">
        <component class="com.android.contacts.activities.PeopleActivity" enabled="false" />
    </component-override>
    <!-- NX Files is the file manager; DocumentsUI stays the system file picker but leaves the launcher. -->
    <component-override package="com.android.documentsui">
        <component class="com.android.documentsui.LauncherActivity" enabled="false" />
    </component-override>
    <!-- NX Phone and NX Messages (with MMS since 1.1) are the phone and SMS apps (NXIdentity names them the default
         DIALER / SMS holders). The stock Dialer and Messaging stay installed, with their in-call and SMS parts, but
         leave the launcher; a phone that still has them as defaults keeps working through the default-app settings. -->
    <component-override package="com.android.dialer">
        <component class="com.android.dialer.main.impl.MainActivity" enabled="false" />
    </component-override>
    <component-override package="com.android.messaging">
        <component class="com.android.messaging.ui.conversationlist.ConversationListActivity" enabled="false" />
    </component-override>
</config>
"""


# P3: NX Gallery gets its photo/video access on first boot (system app default grant), like a stock gallery.
DEFAULT_PERMISSIONS_NX = """<?xml version="1.0" encoding="utf-8"?>
<exceptions>
    <exception package="dev.nx1.gallery">
        <permission name="android.permission.READ_MEDIA_IMAGES" fixed="false" />
        <permission name="android.permission.READ_MEDIA_VIDEO" fixed="false" />
    </exception>
    <!-- 1.2: NX Camera opens ready to shoot, like a stock camera. Location stays the user's choice. -->
    <exception package="com.mediatek.camera">
        <permission name="android.permission.CAMERA" fixed="false" />
        <permission name="android.permission.RECORD_AUDIO" fixed="false" />
    </exception>
</exceptions>
"""


# ro.control_privapp_permissions=enforce: every privileged permission a priv-app requests must be listed,
# or the device does not boot. NX Setup's three are all signature|privileged.
PRIVAPP_NX_SETUP = """<?xml version="1.0" encoding="utf-8"?>
<permissions>
    <privapp-permissions package="dev.nx1.setup">
        <permission name="android.permission.WRITE_SECURE_SETTINGS" />
        <permission name="android.permission.CHANGE_CONFIGURATION" />
        <permission name="android.permission.CHANGE_OVERLAY_PACKAGES" />
    </privapp-permissions>
</permissions>
"""


# NX core apps: INPUTS key -> /system/app folder and APK name.
NX_CORE = {"nx_calculator": "NXCalculator", "nx_clock": "NXClock", "nx_files": "NXFiles", "nx_calendar": "NXCalendarApp",
           "nx_contacts": "NXContactsApp", "nx_messages": "NXMessages", "nx_phone": "NXPhone"}


def mode_of(path):
    """The GSI ships its build.prop files as 0600; everything else NX adds is 0644."""
    return "0600" if path in PROP_EDITS else "0644"


def edit_props(image, work):
    """Returns {path: local edited copy} for every build.prop in PROP_EDITS."""
    edited = {}
    for index, (path, edits) in enumerate(PROP_EDITS.items()):
        text = run(E2FS / "debugfs", "-R", f"cat {path}", image)
        assert "ro.build.fingerprint" in text or "ro.product" in text, path
        lines, seen = text.split("\n"), set()
        for i, line in enumerate(lines):
            key = line.split("=", 1)[0]
            if key in edits and not line.startswith("#"):
                lines[i] = f"{key}={edits[key]}"
                seen.add(key)
        assert seen == set(edits), (path, set(edits) - seen)
        for key, value in PROP_APPEND.get(path, {}).items():
            assert not any(l.split("=", 1)[0] == key for l in lines), (path, key)
            lines.append(f"{key}={value}")
        local = work / f"prop{index}.txt"
        local.write_text("\n".join(lines))
        edited[path] = local
    return edited


def camera_libs(work):
    """NX Camera's arm64 native libs, extracted to lib/arm64 beside the APK (system apps load them from there)."""
    import zipfile
    out = work / "camera-lib"
    out.mkdir(exist_ok=True)
    libs = {}
    with zipfile.ZipFile(INPUTS["nx_camera"]) as z:
        for info in z.infolist():
            if info.filename.startswith("lib/arm64-v8a/") and info.filename.endswith(".so"):
                name = info.filename.rsplit("/", 1)[1]
                (out / name).write_bytes(z.read(info))
                libs[f"/system/app/NXCamera/lib/arm64/{name}"] = out / name
    assert len(libs) == 6, sorted(libs)
    return libs


# MindTheGapps (dev builds for the owner's own NX1 only; NX OS releases ship without GApps).
# Skipped: tablet-only Google app, Google's setup wizard (NX Setup stays the only setup flow), recovery addon.d.
GAPPS_SKIP = ("addon.d/", "product/priv-app/VelvetTitan/", "system_ext/priv-app/SetupWizard/",
              "product/overlay/GmsSetupWizardOverlay.apk")


def gapps_files(zip_path, work):
    """Extracts the zip's system/ tree; returns ({image path: local file}, [image dirs, parents first], total bytes)."""
    dest = work / "gapps"
    shutil.rmtree(dest, ignore_errors=True)
    files, dirs, total = {}, set(), 0
    with zipfile.ZipFile(zip_path) as z:
        for info in z.infolist():
            name = info.filename
            if info.is_dir() or not name.startswith("system/"):
                continue
            rel = name[len("system/"):]
            if any(rel.startswith(p) for p in GAPPS_SKIP) or ".." in rel.split("/"):
                continue
            local = dest / rel
            local.parent.mkdir(parents=True, exist_ok=True)
            with z.open(info) as src, local.open("wb") as dst:
                shutil.copyfileobj(src, dst)
            image_path = "/system/" + rel
            files[image_path] = local
            total += info.file_size
            parts = image_path.split("/")[1:-1]
            for i in range(2, len(parts) + 1):
                dirs.add("/" + "/".join(parts[:i]))
    return files, sorted(dirs, key=lambda d: (d.count("/"), d)), total


def build_system(gsi, out_dir, gapps=None, microg=None):
    work = out_dir / "work"
    work.mkdir(parents=True, exist_ok=True)
    image = out_dir / "system-nx.img"
    shutil.copyfile(gsi, image)
    size = image.stat().st_size
    g_files, g_dirs, g_bytes = gapps_files(gapps, work) if gapps else ({}, [], 0)
    m_files, m_dirs, m_rm, m_receipt = microg_payload.files(microg, gsi, work) if microg else ({}, [], [], None)
    g_bytes += sum(Path(f).stat().st_size for f in m_files.values())
    # Only create directories the GSI lacks; existing ones keep their own mode and SELinux label.
    g_dirs = [d for d in g_dirs if "Inode:" not in run(E2FS / "debugfs", "-R", f"stat {d}", gsi)]
    with open(image, "r+b") as f:
        f.truncate(size + (768 << 20) + int(g_bytes * 1.15) + (256 << 20 if gapps or microg else 0))
    run(E2FS / "resize2fs", image)
    run(E2FS / "e2fsck", "-fy", "-E", "unshare_blocks", image, ok=(0, 1))

    (work / "selinux.label").write_bytes(LABEL)
    label = "selinux.label"
    config = work / "config.xml"
    config.write_text(OVERLAY_CONFIG)
    overrides = work / "nx-component-overrides.xml"
    overrides.write_text(COMPONENT_OVERRIDES)
    privapp = work / "privapp-permissions-nx-setup.xml"
    privapp.write_text(PRIVAPP_NX_SETUP)
    defperms = work / "default-permissions-nx.xml"
    defperms.write_text(DEFAULT_PERMISSIONS_NX)
    files = {
        "/system/media/bootanimation.zip": INPUTS["bootanimation"],
        "/system/product/media/bootanimation.zip": INPUTS["bootanimation"],
        "/system/product/app/NXHome/NXHome.apk": INPUTS["nx_home"],
        "/system/product/overlay/NX1Cutout.apk": INPUTS["rro_cutout"],
        "/system/product/overlay/NXStatusBar.apk": INPUTS["rro_statusbar"],
        "/system/product/overlay/config/config.xml": config,
        "/system/priv-app/PackageInstaller/PackageInstaller.apk": INPUTS["nx_installer"],
        "/system/product/overlay/NXIdentity.apk": INPUTS["rro_identity"],
        "/system/product/overlay/NXShade.apk": INPUTS["rro_shade"],
        "/system/app/NXQuickstep/NXQuickstep.apk": INPUTS["nx_quickstep"],
        "/system/product/overlay/NXRecentsProvider.apk": INPUTS["rro_recents"],
        "/system/product/overlay/NXSettings.apk": INPUTS["rro_settings"],
        "/system/product/etc/sysconfig/nx-component-overrides.xml": overrides,
        "/system/priv-app/NXSetup/NXSetup.apk": INPUTS["nx_setup"],
        "/system/etc/permissions/privapp-permissions-nx-setup.xml": privapp,
        "/system/system_ext/priv-app/SystemUI/SystemUI.apk": INPUTS["systemui"],
        "/system/product/overlay/NXDialer.apk": INPUTS["rro_dialer"],
        "/system/product/overlay/NXMessaging.apk": INPUTS["rro_messaging"],
        "/system/product/overlay/NXContacts.apk": INPUTS["rro_contacts"],
        "/system/app/NXBrowser/NXBrowser.apk": INPUTS["nx_browser"],
        "/system/app/NXGallery/NXGallery.apk": INPUTS["nx_gallery"],
        "/system/app/NXCamera/NXCamera.apk": INPUTS["nx_camera"],
        "/system/app/NXThemes/NXThemes.apk": INPUTS["nx_themes"],
        **{f"/system/app/{NX_CORE[k]}/{NX_CORE[k]}.apk": INPUTS[k] for k in NX_CORE},
        "/system/priv-app/DocumentsUI/DocumentsUI.apk": INPUTS["documentsui"],
        **camera_libs(work),
        "/system/etc/default-permissions/default-permissions-nx.xml": defperms,
        "/system/product/overlay/NXClock.apk": INPUTS["rro_deskclock"],
        "/system/product/overlay/NXFiles.apk": INPUTS["rro_documentsui"],
        "/system/product/overlay/NXCalendar.apk": INPUTS["rro_calendar"],
        **{f"/system/product/overlay/{apk}": INPUTS[f"rro_{apk[:-4]}"] for _p, apk, _o in ICON_RROS},
        **{f"/system/product/overlay/{apk}": INPUTS[f"rro_{apk[:-4]}"] for _p, apk in FONT_RROS},
        **{f"/system/product/media/audio/{group}/{name}.ogg": SOUNDS / group / f"{name}.ogg"
           for group, names in NX_SOUNDS.items() for name in names},
        **PACK_SOUNDS,
        **PACK_HAPTICS,
        **edit_props(image, work),
        **g_files,
        **m_files,
    }
    dirs = ["/system/media", "/system/product/app/NXHome", "/system/product/overlay/config", "/system/app/NXQuickstep",
            "/system/priv-app/NXSetup", "/system/app/NXBrowser",
            "/system/app/NXGallery", "/system/app/NXCamera", "/system/app/NXThemes", "/system/app/NXCamera/lib",
            *[f"/system/app/{d}" for d in NX_CORE.values()],
            "/system/app/NXCamera/lib/arm64", *PACK_SOUND_DIRS, *g_dirs, *m_dirs]

    lines = []
    # Stock PackageInstaller's precompiled oat/vdex no longer match its APK.
    for stale in ("oat/arm64/PackageInstaller.odex", "oat/arm64/PackageInstaller.vdex"):
        lines.append(f"rm /system/priv-app/PackageInstaller/{stale}")
    lines += ["rmdir /system/priv-app/PackageInstaller/oat/arm64", "rmdir /system/priv-app/PackageInstaller/oat"]
    # Same for SystemUI, now the NX combined-status build.
    for stale in ("oat/arm64/SystemUI.odex", "oat/arm64/SystemUI.vdex"):
        lines.append(f"rm /system/system_ext/priv-app/SystemUI/{stale}")
    lines += ["rmdir /system/system_ext/priv-app/SystemUI/oat/arm64", "rmdir /system/system_ext/priv-app/SystemUI/oat"]
    # microG: the prebuilt services odex/vdex/art (and fs-verity metadata) belong to the unpatched services.jar.
    lines += [f"rm {stale}" for stale in m_rm]
    for path, src in files.items():
        lines.append(f"rm {path}")  # harmless "not found" for new files
    for d in dirs:
        lines += [f"mkdir {d}", f"set_inode_field {d} mode 040755", f"set_inode_field {d} uid 0",
                  f"set_inode_field {d} gid 0", f"ea_set -f {label} {d} security.selinux"]
    staged = {}
    for index, (path, src) in enumerate(files.items()):
        local = f"in{index}.bin"
        shutil.copyfile(src, work / local)
        staged[path] = local
    for path, src in files.items():
        parent, name = path.rsplit("/", 1)
        lines += [f"cd {parent}", f"write {staged[path]} {name}", f"set_inode_field {path} mode 0100{mode_of(path)[1:]}",
                  f"set_inode_field {path} uid 0", f"set_inode_field {path} gid 0",
                  f"ea_set -f {label} {path} security.selinux", "cd /"]
    debugfs(image, lines, work)

    run(E2FS / "e2fsck", "-fy", image, ok=(0, 1))
    run(E2FS / "resize2fs", "-M", image)
    blocks = int(next(l.split()[-1] for l in run(E2FS / "dumpe2fs", "-h", image).splitlines()
                      if l.startswith("Block count")))
    with open(image, "r+b") as f:
        f.truncate(blocks * 4096)
    run(E2FS / "e2fsck", "-fn", image)

    # Verify every injected file byte-for-byte, its owner, mode and label.
    checked = {}
    for path, src in files.items():
        dump = work / "check.bin"
        dump.unlink(missing_ok=True)
        subprocess.run([str(E2FS / "debugfs"), "-R", f"dump {path} check.bin", str(image)],
                       capture_output=True, cwd=work, check=True)
        assert sha(dump) == sha(src), path
        stat = run(E2FS / "debugfs", "-R", f"stat {path}", image)
        assert f"Mode:  {mode_of(path)}" in stat and "User:     0   Group:     0" in stat, path
        assert "system_file" in run(E2FS / "debugfs", "-R", f"ea_list {path}", image), path
        checked[path] = sha(src)
    oat = run(E2FS / "debugfs", "-R", "ls /system/priv-app/PackageInstaller", image)
    assert "oat" not in oat, "stale PackageInstaller oat still present"
    oat = run(E2FS / "debugfs", "-R", "ls /system/system_ext/priv-app/SystemUI", image)
    assert "oat" not in oat, "stale SystemUI oat still present"
    for stale in m_rm:
        assert "Inode:" not in run(E2FS / "debugfs", "-R", f"stat {stale}", image), f"{stale} still present"
    return image, checked, m_receipt, files


BLK = 4096
CHUNK = 4096 * BLK


def build_super(system, out):
    """Same layout rule as ../nx-bootanim-gsi/build_super.py, parameterised."""
    sysdata = system.stat().st_size
    with SUPER.open("rb") as f:
        geom = lp.read_geometry(f)
        md = lp.read_metadata(f, geom, 0)
        f.seek(0)
        head = bytearray(f.read(lp.metadata_offset(geom, 0, backup=True) + geom["metadata_max_size"] * geom["slot_count"]))
    old_end = max(e["target_data"] + e["num_sectors"] for p in md["partitions"] for e in p["extents"])
    md["partitions"] = [p for p in md["partitions"] if p["name"] != "product_a"]
    sysp = next(p for p in md["partitions"] if p["name"] == "system_a")
    start = old_end
    sysp["extents"] = [dict(num_sectors=sysdata // 512, target_type=0, target_data=start, target_source=0)]
    new_end = start + sysdata // 512
    assert new_end * 512 <= md["block_devices"][0]["size"]
    blob = lp.build_metadata(md, geom)
    for s in range(geom["slot_count"]):
        for backup in (False, True):
            off = lp.metadata_offset(geom, s, backup)
            head[off:off + geom["metadata_max_size"]] = blob + b"\0" * (geom["metadata_max_size"] - len(blob))
    total = new_end * 512
    nchunks = -(-total // CHUNK)
    h = hashlib.sha256()
    with SUPER.open("rb") as src, system.open("rb") as sysf, out.open("wb") as dst:
        dst.write(struct.pack("<IHHHHIIII", 0xED26FF3A, 1, 0, 28, 12, BLK, total // BLK, nchunks, 0))
        pos = 0
        while pos < total:
            n = min(CHUNK, total - pos)
            buf, cur = bytearray(), pos
            while cur < pos + n:
                if cur < len(head):
                    take = min(pos + n, len(head)) - cur
                    buf += head[cur:cur + take]
                elif cur < start * 512:
                    take = min(pos + n, start * 512) - cur
                    src.seek(cur)
                    buf += src.read(take)
                else:
                    take = pos + n - cur
                    sysf.seek(cur - start * 512)
                    buf += sysf.read(take)
                cur += take
            dst.write(struct.pack("<HHII", 0xCAC1, 0, n // BLK, 12 + n))
            dst.write(buf)
            h.update(buf)
            pos += n
    return {"expanded_bytes": total, "chunks": nchunks, "expanded_sha256": h.hexdigest(),
            "system_extent_sectors": [start, sysdata // 512]}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--gsi", type=Path, default=HERE.parent / "dsu-android17/system.img")
    ap.add_argument("--out", type=Path, default=HERE / "out")
    ap.add_argument("--gapps", type=Path, help="MindTheGapps zip: owner's dev build only (never a release)")
    ap.add_argument("--microg", type=Path, help="dir with the microG APKs + SHA256SUMS.txt (firmware/microg)")
    ap.add_argument("--epoch", type=int, default=int(os.environ.get("SOURCE_DATE_EPOCH") or time.time()),
                    help="timestamp for every file and superblock time the build writes (default: now). The same "
                         "epoch and the same inputs give a byte-identical image; reuse the epoch from a release "
                         "receipt to reproduce it. A new release needs a new (later) epoch: PackageManager's "
                         "parse cache trusts an APK whose path and mtime did not change.")
    args = ap.parse_args()
    global E2FS
    E2FS = find_e2fs()
    # libext2fs (debugfs, resize2fs) reads E2FSPROGS_FAKE_TIME / SOURCE_DATE_EPOCH; e2fsck reads E2FSCK_TIME.
    for var in ("SOURCE_DATE_EPOCH", "E2FSPROGS_FAKE_TIME", "E2FSCK_TIME"):
        os.environ[var] = str(args.epoch)
    gsi = args.gsi.resolve()
    out = args.out.resolve()
    sounds = {**{f"sound {g}/{n}": SOUNDS / g / f"{n}.ogg" for g, names in NX_SOUNDS.items() for n in names},
              **{f"pack sound {k}": v for k, v in PACK_SOUNDS.items()},
              **{f"pack haptic {k}": v for k, v in PACK_HAPTICS.items()}}
    missing = [f"{name}: {path}" for name, path in {**INPUTS, **sounds}.items() if not path.exists()]
    if not gsi.exists():
        missing.insert(0, f"GSI system.img: {gsi}")
    if not SUPER.exists():
        missing.insert(0, f"CN20260602 super: {SUPER}")
    if missing:
        raise SystemExit(f"{len(missing)} build inputs are missing (first: {missing[0]}). "
                         "Run tools/nxkit/nxkit.py fetch, or see docs/INSTALL-NEW-NX1.md.")
    out.mkdir(parents=True, exist_ok=True)
    gapps = args.gapps.resolve() if args.gapps else None
    microg = args.microg.resolve() if args.microg else None
    assert not (gapps and microg), "--gapps and --microg are exclusive (both provide com.google.android.gms)"
    image, checked, m_receipt, files = build_system(gsi, out, gapps, microg)
    super_out = out / "super-nx-prefix.sparse.img"
    sup = build_super(image, super_out)
    receipt = {
        "epoch": args.epoch,
        "e2fsprogs": e2fs_version(),
        "gsi": str(gsi), "gsi_sha256": sha(gsi),
        "inputs": {k: {"path": str(v), "rel": str(v.relative_to(ROOT)), "sha256": sha(v)} for k, v in INPUTS.items()},
        "system_image": str(image), "system_sha256": sha(image), "system_bytes": image.stat().st_size,
        "injected_files_verified": checked, "super": str(super_out), **sup,
        # Where each injected file came from, for files in this repository that the build does not generate
        # (INPUTS plus the sound pack): tools/nxkit/nxkit.py pack bundles exactly these.
        "sources": {path: str(Path(src).resolve().relative_to(ROOT)) for path, src in files.items()
                    if Path(src).resolve().is_relative_to(ROOT) and not Path(src).resolve().is_relative_to(out)},
        "gapps": {"zip": str(gapps), "sha256": sha(gapps), "skipped": list(GAPPS_SKIP)} if gapps else None,
        "microg": m_receipt,
    }
    (out / "receipt.json").write_text(json.dumps(receipt, indent=1))
    print(json.dumps({k: receipt[k] for k in ("system_bytes", "system_sha256", "expanded_bytes", "chunks", "expanded_sha256")}, indent=1))


if __name__ == "__main__":
    main()

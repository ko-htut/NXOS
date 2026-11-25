"""Make the Files (DocumentsUI) icon overlayable, so the NX icon RRO (and NX icon packs) can change it.

DocumentsUI declares <overlayable name="DocumentsUICustomization">, and idmap2 refuses any resource outside an
app's overlayable list ("target resource has no overlayable declaration"), whatever the overlay's partition or
signature. NX OS owns the system image and the platform key DocumentsUI is signed with, so this tool adds the
icon resources to that overlayable's policy chunk in resources.arsc and re-signs the APK with the platform key.
classes.dex is untouched (byte-identical), so the image's precompiled oat/vdex stay valid.

    python3 -I patch_documentsui.py STOCK.apk OUT.apk
"""
import hashlib
import os
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
SDK = os.environ.get("ANDROID_SDK_ROOT", os.path.expanduser("~/Library/Android/sdk"))
BT = os.path.join(SDK, "build-tools", "36.1.0")
KEYS = os.path.join(HERE, "..", "nx-systemui", "aosp-development-signing")

OVERLAYABLE = "DocumentsUICustomization"
# mipmap/ic_app_icon (the app icon), drawable/app_icon and drawable/launcher_icon (aliases that point at it).
NAMES = ["mipmap/ic_app_icon", "drawable/app_icon", "drawable/launcher_icon"]
PLATFORM_SHA256 = "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8"

T_TABLE, T_PACKAGE, T_OVERLAYABLE, T_POLICY = 0x0002, 0x0200, 0x0204, 0x0205


def resource_ids(apk):
    out = subprocess.run([f"{BT}/aapt2", "dump", "resources", apk], capture_output=True, text=True, check=True).stdout
    ids = {}
    for line in out.splitlines():
        parts = line.split()
        if len(parts) >= 3 and parts[0] == "resource" and parts[2] in NAMES:
            ids[parts[2]] = int(parts[1], 16)
    missing = set(NAMES) - set(ids)
    if missing:
        raise SystemExit(f"resources not found: {missing}")
    return ids


def chunk(buf, off):
    ctype, hsize, size = struct.unpack_from("<HHI", buf, off)
    return ctype, hsize, size


def patch_arsc(arsc: bytes, ids):
    buf = bytearray(arsc)
    ctype, hsize, tsize = chunk(buf, 0)
    assert ctype == T_TABLE and tsize == len(buf)
    off = hsize
    while off < len(buf):
        ctype, chs, csize = chunk(buf, off)
        if ctype == T_PACKAGE:
            sub = off + chs
            while sub < off + csize:
                stype, shs, ssize = chunk(buf, sub)
                if stype == T_OVERLAYABLE:
                    name = bytes(buf[sub + 8: sub + 8 + 512]).decode("utf-16-le").split("\0", 1)[0]
                    if name == OVERLAYABLE:
                        return insert(buf, off, sub, shs, ssize, ids)
                sub += ssize
        off += csize
    raise SystemExit(f"overlayable {OVERLAYABLE} not found")


def insert(buf, pkg_off, ov_off, ov_hs, ov_size, ids):
    # Use the first policy chunk (DocumentsUI has one: product|system|vendor).
    pol = ov_off + ov_hs
    ptype, phs, psize = chunk(buf, pol)
    assert ptype == T_POLICY
    flags, count = struct.unpack_from("<II", buf, pol + 8)
    existing = list(struct.unpack_from(f"<{count}I", buf, pol + phs))
    new = sorted(set(existing) | set(ids.values()))
    added = len(new) - len(existing)
    if added == 0:
        return bytes(buf), flags, 0
    body = struct.pack(f"<{len(new)}I", *new)
    buf[pol + phs: pol + phs + 4 * count] = body
    grow = 4 * added
    struct.pack_into("<I", buf, pol + 4, psize + grow)          # policy chunk size
    struct.pack_into("<I", buf, pol + 12, len(new))             # entry count
    struct.pack_into("<I", buf, ov_off + 4, ov_size + grow)     # overlayable chunk size
    pkg_size = chunk(buf, pkg_off)[2]
    struct.pack_into("<I", buf, pkg_off + 4, pkg_size + grow)   # package chunk size
    struct.pack_into("<I", buf, 4, len(buf))                    # table size
    return bytes(buf), flags, added


def main(src, dst):
    ids = resource_ids(src)
    with zipfile.ZipFile(src) as z:
        arsc = z.read("resources.arsc")
        dex_sha = {n: hashlib.sha256(z.read(n)).hexdigest() for n in z.namelist() if n.endswith(".dex")}
    patched, flags, added = patch_arsc(arsc, ids)
    work = tempfile.mkdtemp()
    try:
        unsigned = os.path.join(work, "unsigned.apk")
        with zipfile.ZipFile(src) as zin, zipfile.ZipFile(unsigned, "w") as zout:
            for info in zin.infolist():
                if info.filename.startswith("META-INF/") and info.filename.split("/")[-1].split(".")[-1] in ("SF", "RSA", "MF", "EC"):
                    continue
                data = patched if info.filename == "resources.arsc" else zin.read(info.filename)
                ni = zipfile.ZipInfo(info.filename, date_time=info.date_time)
                ni.compress_type = info.compress_type
                ni.external_attr = info.external_attr
                zout.writestr(ni, data)
        aligned = os.path.join(work, "aligned.apk")
        subprocess.run([f"{BT}/zipalign", "-f", "-P", "16", "4", unsigned, aligned], check=True)
        subprocess.run([f"{BT}/apksigner", "sign", "--key", f"{KEYS}/platform.pk8", "--cert", f"{KEYS}/platform.x509.pem",
                        "--v2-signing-enabled", "true", "--v3-signing-enabled", "true", "--out", dst, aligned], check=True)
    finally:
        shutil.rmtree(work)
    if os.path.exists(dst + ".idsig"):
        os.remove(dst + ".idsig")
    # Checks: platform signer, dex unchanged, the overlayable now lists the icons.
    certs = subprocess.run([f"{BT}/apksigner", "verify", "--print-certs", dst], capture_output=True, text=True).stdout
    assert PLATFORM_SHA256 in certs, "not platform-signed"
    with zipfile.ZipFile(dst) as z:
        for n, h in dex_sha.items():
            assert hashlib.sha256(z.read(n)).hexdigest() == h, f"{n} changed"
        assert z.getinfo("resources.arsc").compress_type == zipfile.ZIP_STORED
    dump = subprocess.run([f"{BT}/aapt2", "dump", "overlayable", dst], capture_output=True, text=True).stdout
    for n in NAMES:
        assert n in dump, f"{n} not overlayable after patch"
    print(f"added {added} resources to {OVERLAYABLE} (policy flags 0x{flags:x}); dex unchanged; {dst}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2])

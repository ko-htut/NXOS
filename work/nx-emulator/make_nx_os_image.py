"""Makes an emulator system image directory that boots NX OS: the Android 17 emulator image with its `system`
dynamic partition replaced by the NX system image (work/nx-system/out/system-nx.img).

    python3 -I work/nx-emulator/make_nx_os_image.py [--system IMG] [--out DIR]

The SDK image directory is cloned (APFS clone: no extra disk until a file changes), so other AVDs that share the
SDK image are never touched. Only the clone's system.img changes:
- system.img is a GPT disk (vbmeta + super).
- The NX system goes into free space at the end of super, and the LP metadata points `system` at it.
- The emulator's own system_ext and product stay in super, but NX OS skips them: the GSI's
  /system/system_ext/etc/init/config/skip_mount.cfg lists /product and /system_ext, as on the NX1.
- The emulator fstab mounts `system` without dm-verity, so vbmeta needs no change.

Emulator-only system changes, made in a clone of system-nx.img and never in the phone's image (see EMULATOR_PROPS):
- The emulator's adb setup lives in its own system_ext (init.adb-setup/start.ranchu.sh), which NX OS skips.
- So adb is turned on from build.prop.
- This Mac's adb public key goes in /system/product/etc/security/adb_keys (the target of the /adb_keys symlink).
  NX OS is a user build (ro.debuggable=0), so adbd always wants a key, as on the NX1.
"""
import argparse
import os
import shutil
import struct
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
sys.path.insert(0, str(HERE.parent / "nx-bootanim-gsi"))
import lp  # noqa: E402

SDK = Path(os.environ.get("ANDROID_HOME", Path.home() / "Library/Android/sdk"))
E2FS = Path("/opt/homebrew/opt/e2fsprogs/sbin")
# /system/build.prop changes for the emulator copy: adb on at boot, no key needed.
EMULATOR_PROPS = {"ro.adb.secure": "0", "persist.sys.usb.config": "adb"}
KEYS = "/system/product/etc/security/adb_keys"
SRC = SDK / "system-images/android-37.2/google_apis_ps16k/arm64-v8a"
SECTOR = 512


class At:
    """A file object whose offset 0 is `base` (super inside the GPT disk)."""

    def __init__(self, f, base):
        self.f, self.base = f, base

    def seek(self, n, whence=0):
        return self.f.seek(n + self.base)

    def read(self, n):
        return self.f.read(n)

    def write(self, b):
        return self.f.write(b)


def gpt_partitions(f):
    f.seek(SECTOR)
    hdr = f.read(92)
    assert hdr[:8] == b"EFI PART", "not a GPT disk"
    lba, count, size = struct.unpack_from("<QII", hdr, 72)
    f.seek(lba * SECTOR)
    out = {}
    for _ in range(count):
        e = f.read(size)
        if e[:16] == b"\0" * 16:
            continue
        first, last = struct.unpack_from("<QQ", e, 32)
        out[e[56:128].decode("utf-16le").rstrip("\0")] = (first * SECTOR, (last - first + 1) * SECTOR)
    return out


def emulator_system(src, work):
    """A clone of the NX system image with EMULATOR_PROPS in /system/build.prop (same size, mode, owner, label)."""
    work.mkdir(parents=True, exist_ok=True)
    img = work / "system-nx-emulator.img"
    img.unlink(missing_ok=True)
    subprocess.run(["cp", "-c", str(src), str(img)], check=True)
    dfs = str(E2FS / "debugfs")
    text = subprocess.run([dfs, "-R", "cat /system/build.prop", str(img)], capture_output=True, text=True,
                          check=True).stdout
    assert "ro.build.fingerprint" in text or "ro.product" in text, "could not read /system/build.prop"
    lines, seen = text.split("\n"), set()
    for i, line in enumerate(lines):
        key = line.split("=", 1)[0]
        if key in EMULATOR_PROPS and not line.startswith("#"):
            lines[i] = f"{key}={EMULATOR_PROPS[key]}"
            seen.add(key)
    lines += [f"{k}={v}" for k, v in EMULATOR_PROPS.items() if k not in seen]
    (work / "build.prop").write_text("\n".join(lines))
    subprocess.run([dfs, "-R", "ea_get -f build.label /system/build.prop security.selinux", str(img)],
                   cwd=work, capture_output=True, check=True)
    assert (work / "build.label").read_bytes().startswith(b"u:object_r:"), "no SELinux label"
    key = Path.home() / ".android/adbkey.pub"
    assert key.exists(), "no ~/.android/adbkey.pub (run adb once)"
    shutil.copyfile(key, work / "adb_keys")
    (work / "adb_keys.label").write_bytes(b"u:object_r:adb_keys_file:s0\0")
    subprocess.run([dfs, "-R", "ea_get -f etc.label /system/product/etc security.selinux", str(img)],
                   cwd=work, capture_output=True, check=True)
    (work / "edit.debugfs").write_text("\n".join([
        "cd /system/product/etc", "mkdir security", "set_inode_field /system/product/etc/security mode 040755",
        "set_inode_field /system/product/etc/security uid 0", "set_inode_field /system/product/etc/security gid 0",
        "ea_set -f etc.label /system/product/etc/security security.selinux",
        "cd /system/product/etc/security", "write adb_keys adb_keys",
        f"set_inode_field {KEYS} mode 0100644", f"set_inode_field {KEYS} uid 0", f"set_inode_field {KEYS} gid 0",
        f"ea_set -f adb_keys.label {KEYS} security.selinux",
        "cd /system", "rm build.prop", "write build.prop build.prop",
        "set_inode_field /system/build.prop mode 0100600", "set_inode_field /system/build.prop uid 0",
        "set_inode_field /system/build.prop gid 0", "ea_set -f build.label /system/build.prop security.selinux",
        "cd /"]) + "\n")
    proc = subprocess.run([dfs, "-w", "-f", "edit.debugfs", str(img)], cwd=work, capture_output=True, text=True)
    assert proc.returncode == 0, proc.stderr[-600:]
    check = subprocess.run([dfs, "-R", "cat /system/build.prop", str(img)], capture_output=True, text=True).stdout
    assert all(f"{k}={v}" in check for k, v in EMULATOR_PROPS.items()), "build.prop edit did not stick"
    keys = subprocess.run([dfs, "-R", f"cat {KEYS}", str(img)], capture_output=True, text=True).stdout
    assert keys.strip() == key.read_text().strip(), "adb key was not written"
    return img


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--system", type=Path, default=ROOT / "work/nx-system/out/system-nx.img")
    ap.add_argument("--out", type=Path, default=Path.home() / ".android/nx-os-sysimg/arm64-v8a")
    args = ap.parse_args()

    out = args.out
    if out.exists():
        shutil.rmtree(out)
    system = emulator_system(args.system, out.parent / "work")
    out.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["cp", "-cR", str(SRC), str(out)], check=True)  # APFS clone
    disk = out / "system.img"
    system_size = system.stat().st_size

    with open(disk, "r+b") as f:
        super_off, super_size = gpt_partitions(f)["super"]
        sup = At(f, super_off)
        geom = lp.read_geometry(sup)
        md = lp.read_metadata(sup, geom, 0)
        lbs = geom["logical_block_size"]
        assert system_size % lbs == 0, "system image size is not a multiple of the logical block size"
        parts = {p["name"]: p for p in md["partitions"]}
        others = [p for p in md["partitions"] if p["name"] != "system"]
        end = max(e["target_data"] + e["num_sectors"] for p in others for e in p["extents"])
        align = md["block_devices"][0]["alignment"] // SECTOR
        start = -(-end // align) * align
        sectors = system_size // SECTOR
        assert (start + sectors) * SECTOR <= md["block_devices"][0]["size"], "super has no room for the NX system"
        group = md["groups"][parts["system"]["group"]]
        used = sum(e["num_sectors"] for p in others if p["group"] == parts["system"]["group"] for e in p["extents"])
        assert group["maximum_size"] == 0 or (used + sectors) * SECTOR <= group["maximum_size"], "group too small"

        # Copy the NX system into super, then point the `system` partition at it.
        f.seek(super_off + start * SECTOR)
        with open(system, "rb") as s:
            shutil.copyfileobj(s, f, 16 << 20)
        parts["system"]["extents"] = [dict(num_sectors=sectors, target_type=0, target_data=start, target_source=0)]
        blob = lp.build_metadata(md, geom)
        for slot in range(geom["slot_count"]):
            for backup in (False, True):
                sup.seek(lp.metadata_offset(geom, slot, backup))
                sup.write(blob + b"\0" * (geom["metadata_max_size"] - len(blob)))
        check = lp.read_metadata(sup, geom, 1)
        assert [e["target_data"] for e in {p["name"]: p for p in check["partitions"]}["system"]["extents"]] == [start]

    (out / "NX-OS-IMAGE.txt").write_text(
        f"system = {args.system} + {EMULATOR_PROPS} ({system_size} bytes) at super sector {start}\nsource = {SRC}\n")
    print(f"{out}: system {system_size} bytes at super sector {start} (super {super_size} bytes)")


if __name__ == "__main__":
    main()

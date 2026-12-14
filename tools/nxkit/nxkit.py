#!/usr/bin/env python3
"""nxkit: put NX OS on a BLUEFOX NX1 from this repository and its private GitHub release.

    python3 tools/nxkit/nxkit.py doctor               what is still missing on this machine
    python3 tools/nxkit/nxkit.py fetch                release assets + Google's GSI -> the paths the build expects
    python3 tools/nxkit/nxkit.py build                build and validate the super; compare with the release hashes
    python3 tools/nxkit/nxkit.py flash --new-phone    first install on a stock CN20260602 phone (ERASES the phone)
    python3 tools/nxkit/nxkit.py flash --update       a newer NX build on a phone that already runs NX OS (keeps data)
    python3 tools/nxkit/nxkit.py flash --restore-china  back to the stock China CN20260602 OS (ERASES the phone)
    python3 tools/nxkit/nxkit.py keys                 AOSP public platform key (only to build the apps from source)
    python3 tools/nxkit/nxkit.py pack --tag TAG       maintainer: make the release assets on the build Mac

Standard library only (Python 3.9+). The step-by-step guide is docs/INSTALL-NEW-NX1.md.
"""
import argparse
import hashlib
import io
import json
import lzma
import os
import shutil
import struct
import subprocess
import sys
import tarfile
import time
import urllib.request
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
NXSYS = ROOT / "work/nx-system"
MANIFEST = HERE / "release.json"
KIT_DIR = ROOT / "work/nx-camera/cn20260602-update/final-images"
GSI_DEST = ROOT / "work/dsu-android17/system.img"
DEFAULT_OUT = NXSYS / "out-nxkit"     # git ignores it; work/nx-system/out holds the maintainer's tracked receipts
CACHE = Path(os.environ.get("NXKIT_CACHE") or Path.home() / ".cache/nxkit")

# The CN20260602 OS images the phone needs on slot a, in the order the 2026-11 update wrote them.
SLOT_A_IMAGES = ("boot_a", "vendor_boot_a", "init_boot_a", "dtbo_a", "vbmeta_system_a", "vbmeta_vendor_a")
KIT_FILES = ("super.img",) + tuple(f"{p}.img" for p in SLOT_A_IMAGES) + ("vbmeta_a.img",
                                                                          "derivation-proof.json",
                                                                          "independent-review.json")
# AOSP's public test platform key (identical to work/nx-systemui/aosp-development-signing on the build Mac).
AOSP_KEY_URL = "https://android.googlesource.com/platform/build/+/refs/heads/main/target/product/security/{}?format=TEXT"
AOSP_KEYS = {
    "platform.pk8": "1ad8ef556870edb70f69a9d3c112544c07de5162ba440d84d33f8bb0c5962875",
    "platform.x509.pem": "9837de028f460c35cc8d3fa45f14eecce30f6fbfe4b93d399aef1acb80c20d14",
}
KEY_DIR = ROOT / "work/nx-systemui/aosp-development-signing"
PART_BYTES = 1_900_000_000          # GitHub release assets must stay under 2 GiB
BLK = 4096
SPARSE_MAGIC = 0xED26FF3A
RAW, FILL, DONT_CARE, CRC = 0xCAC1, 0xCAC2, 0xCAC3, 0xCAC4


# ---------------------------------------------------------------------------------------------- helpers

def say(msg=""):
    print(msg, flush=True)


def die(msg):
    raise SystemExit(f"\nSTOP: {msg}")


def human(n):
    for unit in ("B", "KiB", "MiB", "GiB"):
        if n < 1024 or unit == "GiB":
            return f"{n:.1f} {unit}" if unit != "B" else f"{n} B"
        n /= 1024


def sha256_file(path, label=None):
    h = hashlib.sha256()
    size = path.stat().st_size
    done, last = 0, 0.0
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(8 << 20), b""):
            h.update(block)
            done += len(block)
            if label and time.time() - last > 2:
                last = time.time()
                print(f"\r  checking {label}: {done * 100 // max(size, 1)}%", end="", flush=True)
    if label:
        print(f"\r  checking {label}: done      ", flush=True)
    return h.hexdigest()


def load_manifest():
    if not MANIFEST.exists():
        die(f"{MANIFEST.relative_to(ROOT)} is missing. Pull the repository again.")
    return json.loads(MANIFEST.read_text())


def find_e2fs():
    sys.path.insert(0, str(NXSYS))
    import build_nx_system  # noqa: E402  (also checks that the pipeline imports cleanly)
    return build_nx_system.find_e2fs()


def find_fastboot():
    sys.path.insert(0, str(NXSYS))
    import flash_resumable  # noqa: E402
    return flash_resumable.find_fastboot()


def find_adb():
    fb = find_fastboot()
    adb = fb.with_name("adb")
    return adb if adb.exists() else Path(shutil.which("adb") or "adb")


def gh_download(manifest, name, dest_dir):
    """Downloads one asset of the private release with the GitHub CLI (needs `gh auth login` once)."""
    if not shutil.which("gh"):
        die("the GitHub CLI (gh) is not installed. brew install gh, then gh auth login. Or download "
            f"{name} from the release page in a browser and run: nxkit.py fetch --from-dir <that folder>")
    dest_dir.mkdir(parents=True, exist_ok=True)
    say(f"  downloading {name} from {manifest['repo']} release {manifest['tag']} …")
    proc = subprocess.run(["gh", "release", "download", manifest["tag"], "-R", manifest["repo"], "-p", name,
                           "-D", str(dest_dir), "--clobber"])
    if proc.returncode != 0:
        die(f"gh could not download {name}. Run `gh auth status`; the account needs read access to "
            f"{manifest['repo']}.")


def http_download(url, dest, size):
    """Plain HTTPS download with resume (used for Google's public GSI)."""
    part = dest.with_name(dest.name + ".part")
    have = part.stat().st_size if part.exists() else 0
    if have > size:
        part.unlink()
        have = 0
    req = urllib.request.Request(url, headers={"Range": f"bytes={have}-"} if have else {})
    with urllib.request.urlopen(req, timeout=60) as resp, open(part, "ab" if have else "wb") as out:
        if have and resp.status != 206:      # the server ignored the range: start again
            out.seek(0)
            out.truncate()
            have = 0
        last = 0.0
        for block in iter(lambda: resp.read(1 << 20), b""):
            out.write(block)
            have += len(block)
            if time.time() - last > 2:
                last = time.time()
                print(f"\r  {dest.name}: {human(have)} / {human(size)}", end="", flush=True)
    print(f"\r  {dest.name}: {human(have)} / {human(size)}", flush=True)
    part.rename(dest)


def find_asset(name, dirs):
    for d in dirs:
        if d and (d / name).exists():
            return d / name
    return None


def checked_asset(manifest, asset, from_dir, cache):
    """Returns a local copy of a release asset whose SHA-256 matches the manifest; downloads it if needed."""
    path = find_asset(asset["name"], [from_dir, cache])
    if path and path.stat().st_size == asset["bytes"] and sha256_file(path, asset["name"]) == asset["sha256"]:
        return path
    if path and from_dir and path.parent == from_dir:
        die(f"{path} does not match the release (size or SHA-256). Download it again.")
    gh_download(manifest, asset["name"], cache)
    path = cache / asset["name"]
    if path.stat().st_size != asset["bytes"] or sha256_file(path, asset["name"]) != asset["sha256"]:
        die(f"{asset['name']} was downloaded but its SHA-256 does not match the release manifest.")
    return path


class ConcatReader(io.RawIOBase):
    """Reads several files as one stream (the split kit parts)."""

    def __init__(self, paths):
        self.paths = list(paths)
        self.f = None

    def readable(self):
        return True

    def readinto(self, buf):
        while True:
            if self.f is None:
                if not self.paths:
                    return 0
                self.f = open(self.paths.pop(0), "rb")
            n = self.f.readinto(buf)
            if n:
                return n
            self.f.close()
            self.f = None


def read_exact(stream, n):
    data = bytearray()
    while len(data) < n:
        chunk = stream.read(min(n - len(data), 8 << 20))
        if not chunk:
            raise EOFError("sparse image ended early")
        data += chunk
    return bytes(data)


# ---------------------------------------------------------------------------- Android sparse images

def to_sparse(raw_path, out_path):
    """raw (e.g. the 9 GiB CN20260602 super.img) -> Android sparse image: zero blocks become DONT_CARE."""
    size = raw_path.stat().st_size
    assert size % BLK == 0, "image size is not a multiple of 4 KiB"
    total = size // BLK
    zero = bytes(BLK)
    chunks = []                          # (type, start_block, n_blocks)
    with open(raw_path, "rb") as f:
        block_no, last = 0, 0.0
        while block_no < total:
            window = f.read(256 * BLK)
            for i in range(0, len(window), BLK):
                kind = DONT_CARE if window[i:i + BLK] == zero else RAW
                if chunks and chunks[-1][0] == kind and (kind == DONT_CARE or chunks[-1][2] < 4096):
                    chunks[-1][2] += 1
                else:
                    chunks.append([kind, block_no, 1])
                block_no += 1
            if time.time() - last > 2:
                last = time.time()
                print(f"\r  scanning {raw_path.name}: {block_no * 100 // total}%", end="", flush=True)
        print(f"\r  scanning {raw_path.name}: done", flush=True)
        with open(out_path, "wb") as out:
            out.write(struct.pack("<IHHHHIIII", SPARSE_MAGIC, 1, 0, 28, 12, BLK, total, len(chunks), 0))
            for kind, start, n in chunks:
                if kind == DONT_CARE:
                    out.write(struct.pack("<HHII", DONT_CARE, 0, n, 12))
                else:
                    out.write(struct.pack("<HHII", RAW, 0, n, 12 + n * BLK))
                    f.seek(start * BLK)
                    out.write(f.read(n * BLK))
    return sum(n for k, _, n in chunks if k == RAW) * BLK


def expand_sparse(stream, out_path):
    """Android sparse stream -> raw file (zero runs left as holes). Returns the SHA-256 of the raw image."""
    magic, major, _minor, fhs, chs, blk, total_blks, total_chunks, _ = struct.unpack(
        "<IHHHHIIII", read_exact(stream, 28))
    if (magic, major) != (SPARSE_MAGIC, 1):
        die("the kit's super image is not an Android sparse image")
    read_exact(stream, fhs - 28)
    h = hashlib.sha256()
    zeros = bytes(1 << 20)
    with open(out_path, "wb") as out:
        for _ in range(total_chunks):
            ctype, _r, n, tot = struct.unpack("<HHII", read_exact(stream, 12))
            read_exact(stream, chs - 12)
            length = n * blk
            if ctype == RAW:
                left = length
                while left:
                    data = read_exact(stream, min(left, 8 << 20))
                    out.write(data)
                    h.update(data)
                    left -= len(data)
            elif ctype in (DONT_CARE, FILL):
                pattern = read_exact(stream, 4) if ctype == FILL else b"\0\0\0\0"
                if pattern == b"\0\0\0\0":
                    out.seek(length, os.SEEK_CUR)
                    left = length
                    while left:
                        step = min(left, len(zeros))
                        h.update(zeros[:step])
                        left -= step
                else:
                    data = pattern * (length // 4)
                    out.write(data)
                    h.update(data)
            elif ctype == CRC:
                read_exact(stream, 4)
            else:
                die(f"unknown sparse chunk type {ctype:#x}")
        out.truncate(total_blks * blk)
    return h.hexdigest()


# ------------------------------------------------------------------------------------------- commands

def cmd_doctor(args):
    m = load_manifest()
    say(f"NX OS release: {m['name']} ({m['tag']})\n")
    problems = []

    def check(ok, label, fix=""):
        say(f"  [{'ok' if ok else '--'}] {label}")
        if not ok:
            problems.append(fix or label)

    check(sys.version_info >= (3, 9), f"Python {sys.version.split()[0]} (3.9 or newer)", "Install Python 3.9+")
    try:
        e2 = find_e2fs()
        check(True, f"e2fsprogs: {e2}")
    except SystemExit as e:
        check(False, "e2fsprogs (debugfs, e2fsck, resize2fs)", str(e))
    fb = find_fastboot()
    check(fb.exists() or bool(shutil.which(str(fb))), f"fastboot: {fb}",
          "Install Android platform-tools (brew install --cask android-platform-tools)")
    adb = find_adb()
    check(adb.exists() or bool(shutil.which(str(adb))), f"adb: {adb}", "Install Android platform-tools")
    gh = shutil.which("gh")
    if gh:
        auth = subprocess.run(["gh", "auth", "status"], capture_output=True, text=True).returncode == 0
        check(auth, "GitHub CLI signed in (to download the private release)", "Run: gh auth login")
    else:
        check(False, "GitHub CLI (gh)", "brew install gh && gh auth login, or download the assets in a browser")
    free = shutil.disk_usage(ROOT).free
    check(free > 25 << 30, f"free disk space here: {human(free)} (25 GiB or more)", "Free some disk space")
    say("")
    present = sum(1 for rel in m["inputs"]["files"] if (ROOT / rel).exists())
    check(present == len(m["inputs"]["files"]), f"NX build inputs: {present}/{len(m['inputs']['files'])}",
          "Run: nxkit.py fetch")
    kit_ok = all((KIT_DIR / f).exists() for f in KIT_FILES)
    check(kit_ok, f"CN20260602 firmware kit in {KIT_DIR.relative_to(ROOT)}", "Run: nxkit.py fetch")
    check(GSI_DEST.exists() and GSI_DEST.stat().st_size == m["gsi"]["system_img_bytes"],
          f"AOSP GSI system.img in {GSI_DEST.relative_to(ROOT)}", "Run: nxkit.py fetch")
    receipt = DEFAULT_OUT / "receipt.json"
    built = receipt.exists() and json.loads(receipt.read_text()).get("expanded_sha256") == m["expected"]["expanded_sha256"]
    check(built, "NX super built and identical to the release", "Run: nxkit.py build")
    say("")
    if problems:
        say("Next: " + problems[0])
        return 1
    say("Everything is ready. Next: nxkit.py flash --new-phone (first install) or flash --update.")
    return 0


def fetch_inputs(m, from_dir, cache):
    inp = m["inputs"]
    files = inp["files"]
    if all((ROOT / rel).exists() for rel in files) and not from_dir:
        bad = [rel for rel, digest in files.items() if sha256_file(ROOT / rel) != digest]
        if not bad:
            say(f"  NX build inputs: all {len(files)} present and verified")
            return
    bundle = checked_asset(m, inp["asset"], from_dir, cache)
    say(f"  unpacking {bundle.name} …")
    with zipfile.ZipFile(bundle) as z:
        names = set(z.namelist())
        for rel, digest in files.items():
            if rel not in names:
                die(f"{bundle.name} lacks {rel}")
            dest = ROOT / rel
            dest.parent.mkdir(parents=True, exist_ok=True)
            tmp = dest.with_name(dest.name + ".nxkit-tmp")
            with z.open(rel) as src, open(tmp, "wb") as out:
                shutil.copyfileobj(src, out, 8 << 20)
            if sha256_file(tmp) != digest:
                tmp.unlink()
                die(f"{rel} in the bundle does not match the manifest")
            tmp.replace(dest)
    say(f"  NX build inputs: {len(files)} files unpacked and verified")


def fetch_kit(m, from_dir, cache):
    kit = m["kit"]
    want = kit["files"]
    if all((KIT_DIR / f).exists() and (KIT_DIR / f).stat().st_size == want[f]["bytes"] for f in want):
        if all(sha256_file(KIT_DIR / f, f if f == "super.img" else None) == want[f]["sha256"] for f in want):
            say("  CN20260602 firmware kit: present and verified")
            return
    parts = [checked_asset(m, a, from_dir, cache) for a in kit["assets"]]
    KIT_DIR.mkdir(parents=True, exist_ok=True)
    say(f"  unpacking the firmware kit ({len(parts)} parts) …")
    with tarfile.open(fileobj=io.BufferedReader(ConcatReader(parts), 8 << 20), mode="r|xz") as tar:
        for member in tar:
            name = member.name
            if "/" in name or name.startswith(".") or not member.isfile():
                die(f"unexpected entry in the kit: {name}")
            src = tar.extractfile(member)
            if name == "super.simg":
                target = KIT_DIR / "super.img"
                say("  expanding super.img (9 GiB, mostly empty) …")
                digest = expand_sparse(src, target)
                expected = want["super.img"]["sha256"]
            elif name in want:
                target = KIT_DIR / name
                with open(target, "wb") as out:
                    shutil.copyfileobj(src, out, 8 << 20)
                digest = sha256_file(target)
                expected = want[name]["sha256"]
            else:
                die(f"unexpected entry in the kit: {name}")
            if digest != expected:
                die(f"{target.name} from the kit does not match the manifest")
            say(f"    {target.name}: verified")
    missing = [f for f in want if not (KIT_DIR / f).exists()]
    if missing:
        die(f"the kit lacks {', '.join(missing)}")
    say("  CN20260602 firmware kit: unpacked and verified")


def fetch_gsi(m, from_dir, cache):
    g = m["gsi"]
    if GSI_DEST.exists() and GSI_DEST.stat().st_size == g["system_img_bytes"]:
        if sha256_file(GSI_DEST, "system.img") == g["system_img_sha256"]:
            say("  AOSP GSI system.img: present and verified")
            return
    local = find_asset(g["zip"], [from_dir, ROOT / "firmware/GSI/Android-17", cache])
    if not (local and local.stat().st_size == g["zip_bytes"] and sha256_file(local, g["zip"]) == g["zip_sha256"]):
        cache.mkdir(parents=True, exist_ok=True)
        local = cache / g["zip"]
        say(f"  downloading the AOSP GSI from Google ({human(g['zip_bytes'])}) …")
        http_download(g["url"], local, g["zip_bytes"])
        if sha256_file(local, g["zip"]) != g["zip_sha256"]:
            local.unlink()
            die("the GSI download does not match its published SHA-256; run fetch again")
    GSI_DEST.parent.mkdir(parents=True, exist_ok=True)
    say("  extracting system.img …")
    tmp = GSI_DEST.with_name("system.img.nxkit-tmp")
    with zipfile.ZipFile(local) as z, z.open("system.img") as src, open(tmp, "wb") as out:
        shutil.copyfileobj(src, out, 8 << 20)
    if sha256_file(tmp, "system.img") != g["system_img_sha256"]:
        tmp.unlink()
        die("system.img from the GSI zip does not match the manifest")
    tmp.replace(GSI_DEST)
    say("  AOSP GSI system.img: extracted and verified")


def cmd_fetch(args):
    m = load_manifest()
    from_dir = Path(args.from_dir).expanduser().resolve() if args.from_dir else None
    cache = Path(args.cache).expanduser().resolve() if args.cache else CACHE / m["tag"]
    say(f"Fetching {m['name']} ({m['tag']}); downloads go to {cache}\n")
    fetch_inputs(m, from_dir, cache)
    fetch_kit(m, from_dir, cache)
    if not args.skip_gsi:
        fetch_gsi(m, from_dir, cache)
    say("\nDone. Next: python3 tools/nxkit/nxkit.py build")


def cmd_build(args):
    m = load_manifest()
    out = Path(args.out).expanduser().resolve() if args.out else DEFAULT_OUT
    epoch = args.epoch if args.epoch is not None else m["epoch"]
    say(f"Building the NX OS super into {out} (epoch {epoch}) …")
    proc = subprocess.run([sys.executable, "-I", str(NXSYS / "build_nx_system.py"), "--epoch", str(epoch),
                           "--out", str(out)])
    if proc.returncode:
        die("the build failed (see the message above)")
    say("Validating it independently …")
    proc = subprocess.run([sys.executable, "-I", str(NXSYS / "validate_super.py"), str(out)],
                          capture_output=True, text=True)
    say(proc.stdout.strip().splitlines()[-1] if proc.stdout.strip() else proc.stderr[-400:])
    if proc.returncode or not proc.stdout.rstrip().endswith("OK"):
        die("validate_super.py did not pass")
    r = json.loads((out / "receipt.json").read_text())
    exp = m["expected"]
    say(f"\nexpanded super SHA-256: {r['expanded_sha256']}")
    if r["expanded_sha256"] == exp["expanded_sha256"] and epoch == m["epoch"]:
        say("IDENTICAL to the release build: this is exactly the image the release was made from.")
    else:
        say(f"release build SHA-256:  {exp['expanded_sha256']}")
        if r["e2fsprogs"] != exp["e2fsprogs"]:
            say(f"Different because this machine has {r['e2fsprogs']}, the release used {exp['e2fsprogs']}.")
        say("It differs from the release build. It passed validation, so it is usable, but it is not the "
            "byte-identical release. See docs/INSTALL-NEW-NX1.md, section 13: 'build hash differs'.")
    say(f"\nNext: python3 tools/nxkit/nxkit.py flash --new-phone   (image: {out / 'super-nx-prefix.sparse.img'})")


def fastboot_vars(fb):
    names = ["product", "unlocked", "secure", "current-slot", "slot-count", "version-bootloader",
             "version-baseband"]
    names += [f"partition-size:{p}" for p in ("super",) + SLOT_A_IMAGES + ("vbmeta_a",)]
    found = {}
    for n in names:
        p = subprocess.run([str(fb), "getvar", n], capture_output=True, text=True, timeout=20)
        for line in (p.stdout + p.stderr).splitlines():
            if line.startswith(f"{n}:"):
                found[n] = line.split(":", 1)[1].strip() if not n.startswith("partition-size") else \
                    line.split(":", 2)[2].strip()
    return found


def preflight(m, fb, new_phone, force):
    devs = subprocess.run([str(fb), "devices"], capture_output=True, text=True).stdout.split("\n")
    devs = [d for d in devs if d.strip()]
    if len(devs) != 1:
        die(f"fastboot sees {len(devs)} devices; connect exactly one NX1 in bootloader (fastboot) mode:\n"
            "  adb reboot bootloader   (docs/INSTALL-NEW-NX1.md, section 13: 'fastboot sees 0 devices')")
    v = fastboot_vars(fb)
    d = m["device"]
    say("Phone in fastboot mode:")
    for k in ("product", "unlocked", "current-slot", "version-bootloader", "version-baseband"):
        say(f"  {k}: {v.get(k, '?')}")
    hard = []
    if v.get("product") != d["product"]:
        hard.append(f"product is {v.get('product')}, not {d['product']}: this is not a BLUEFOX NX1")
    if v.get("unlocked") != "yes":
        hard.append("the bootloader is locked. Unlock it first (docs/INSTALL-NEW-NX1.md, section 7)")
    for part, size in d["partition_sizes"].items():
        got = v.get(f"partition-size:{part}")
        if got is None:
            hard.append(f"partition {part}: fastboot did not report its size (replug the cable and run again)")
        elif int(got, 16) != size:
            hard.append(f"partition {part} is {int(got, 16)} bytes, expected {size}")
    if new_phone and not v.get("version-bootloader", "").startswith(d["bootloader_prefix"]):
        hard.append(f"bootloader {v.get('version-bootloader')} is not the CN20260602 one "
                    f"({d['bootloader_prefix']}…). Update the stock China OS to 20260602 first (docs/INSTALL-NEW-NX1.md, section 5)")
    if new_phone and v.get("current-slot") != "a":
        # Every official OTA also rewrites lk, tee, gz, modem, preloader, scp, sspm and spmfw on the slot it
        # installs to. On a phone that runs slot b, slot a still holds the older firmware, and the NX super
        # only has slot-a partitions. That mix has never been tested, so stop (docs/INSTALL-NEW-NX1.md, section 13: 'slot b').
        hard.append(f"the phone runs slot {v.get('current-slot')}; NX OS is only tested on slot a "
                    "(docs/INSTALL-NEW-NX1.md, section 13: 'slot b')")
    soft = []
    if v.get("version-baseband") != d["baseband"]:
        soft.append(f"modem {v.get('version-baseband')} differs from the tested {d['baseband']}")
    for h in hard:
        say(f"  STOP: {h}")
    for s in soft:
        say(f"  WARNING: {s}")
    if hard:
        die("the phone is not ready (see above)")
    if soft and not force:
        die("warnings above; fix them, or add --force if you are sure")
    return v


def confirm(word, yes):
    if yes:
        return
    answer = input(f"\nType {word} to continue, anything else to stop: ").strip()
    if answer != word:
        die("stopped; nothing was written")


def run_fb(fb, *args, dry):
    say("  $ fastboot " + " ".join(args))
    if dry:
        return
    p = subprocess.run([str(fb), *args])
    if p.returncode:
        die(f"fastboot {' '.join(args)} failed. Do not reboot; see docs/INSTALL-NEW-NX1.md, section 13.")


def make_china_prefix(m, cache):
    """RAW-only sparse of the kit super's first china_prefix bytes: the image that restored China OS in 2026-11."""
    cp = m["device"]["china_prefix"]
    dest = cache / "china-super-prefix.sparse.img"
    raw_per_chunk = 8192                  # 32 MiB RAW chunks, as in the tested image
    total = cp["bytes"] // BLK
    if dest.exists() and dest.with_suffix(".ok").exists():
        return dest
    cache.mkdir(parents=True, exist_ok=True)
    say("  making the China super prefix image from the kit …")
    h = hashlib.sha256()
    nchunks = -(-total // raw_per_chunk)
    with open(KIT_DIR / "super.img", "rb") as src, open(dest, "wb") as out:
        out.write(struct.pack("<IHHHHIIII", SPARSE_MAGIC, 1, 0, 28, 12, BLK, total, nchunks, 0))
        left = total
        while left:
            n = min(left, raw_per_chunk)
            data = read_exact(src, n * BLK)
            out.write(struct.pack("<HHII", RAW, 0, n, 12 + n * BLK))
            out.write(data)
            h.update(data)
            left -= n
    if h.hexdigest() != cp["sha256"]:
        dest.unlink()
        die("the China prefix made from the kit does not match the tested image; run nxkit.py fetch again")
    dest.with_suffix(".ok").write_text(cp["sha256"] + "\n")
    return dest


def cmd_flash(args):
    m = load_manifest()
    first = args.new_phone or args.restore_china        # writes the slot-a OS images and wipes
    if first:
        missing = [f for f in KIT_FILES if not (KIT_DIR / f).exists()]
        if missing:
            die(f"firmware kit files missing ({', '.join(missing)}). Run: nxkit.py fetch")
    if args.restore_china:
        image = make_china_prefix(m, CACHE / m["tag"])
    else:
        out = Path(args.out).expanduser().resolve() if args.out else DEFAULT_OUT
        image = out / "super-nx-prefix.sparse.img"
        receipt = out / "receipt.json"
        if not image.exists() or not receipt.exists():
            die(f"no built super in {out}. Run: nxkit.py build")
        r = json.loads(receipt.read_text())
        if r["expanded_sha256"] != m["expected"]["expanded_sha256"] and not args.force:
            die("the built super is not the release build (run nxkit.py build). Add --force to flash it anyway.")
    fb = find_fastboot()
    if args.dry_run:
        say("DRY RUN: the phone is not touched; these are the commands a real run sends.\n")
    else:
        preflight(m, fb, first, args.force)   # stops unless product, lock, slot and bootloader fit
    resumable = [sys.executable, "-I", str(NXSYS / "flash_resumable.py"), str(image)]
    if first:
        if args.restore_china:
            say("\nBack to the stock China OS (CN20260602). This ERASES everything on the phone.")
            say("It writes the stock slot-a images with verified boot ON, the China super, then wipes.")
        else:
            say("\nFirst install. This ERASES everything on the phone (apps, photos, accounts).")
            say("It writes the CN20260602 OS images to slot a, verified boot off, the NX super, then wipes.")
        if not args.dry_run:
            confirm("ERASE", args.yes)
        for part in SLOT_A_IMAGES:
            run_fb(fb, "flash", part, str(KIT_DIR / f"{part}.img"), dry=args.dry_run)
        verity_off = [] if args.restore_china else ["--disable-verity", "--disable-verification"]
        run_fb(fb, *verity_off, "flash", "vbmeta_a", str(KIT_DIR / "vbmeta_a.img"), dry=args.dry_run)
        cmd = resumable + ["--from-mib", "0"]
    else:
        say("\nUpdate: writes only the NX super's system region. Apps and data stay.")
        if not args.dry_run:
            confirm("FLASH", args.yes)
        cmd = resumable + ["--from-mib", "2320"]
    say("  $ " + " ".join(Path(c).name if i < 3 else c for i, c in enumerate(cmd)))
    if not args.dry_run:
        if subprocess.run(cmd).returncode:
            die("the super was not fully written. Keep the phone in fastboot mode and run the same command "
                "again: it resumes at the piece that failed.")
    if first:
        run_fb(fb, "-w", dry=args.dry_run)   # the old OS's data cannot be read by the new one; slot a was checked
    run_fb(fb, "reboot", dry=args.dry_run)
    if not args.dry_run:
        if args.restore_china:
            say("\nRebooting into the stock China OS. The first boot takes a few minutes.")
        else:
            say("\nRebooting. The first boot takes 1-3 minutes; then the NX setup screen appears.")
            say("Checks after setup: docs/INSTALL-NEW-NX1.md, section 10.")


def cmd_keys(args):
    KEY_DIR.mkdir(parents=True, exist_ok=True)
    for name, digest in AOSP_KEYS.items():
        dest = KEY_DIR / name
        if dest.exists() and sha256_file(dest) == digest:
            say(f"  {name}: present")
            continue
        import base64
        with urllib.request.urlopen(AOSP_KEY_URL.format(name), timeout=60) as resp:
            data = base64.b64decode(resp.read())
        if hashlib.sha256(data).hexdigest() != digest:
            die(f"{name} from android.googlesource.com does not match the pinned SHA-256")
        dest.write_bytes(data)
        say(f"  {name}: downloaded and verified")
    say(f"AOSP platform key in {KEY_DIR.relative_to(ROOT)} (public test key; git ignores it)")


def make_kit(assets):
    """super.img as an Android sparse image plus the slot-a images, in one tar.xz split into parts under 2 GiB."""
    def clean(ti):                       # no local owner names or times in the archive
        ti.mtime, ti.uid, ti.gid, ti.uname, ti.gname = 0, 0, 0, "", ""
        return ti
    simg = assets / "super.simg"
    to_sparse(KIT_DIR / "super.img", simg)
    xz_path = assets / "nx1-cn20260602-kit.tar.xz"
    with open(xz_path, "wb") as xzout:
        xz = subprocess.Popen(["xz", "-T0", "-6", "-c"], stdin=subprocess.PIPE, stdout=xzout)
        with tarfile.open(fileobj=xz.stdin, mode="w|", format=tarfile.PAX_FORMAT) as tar:
            tar.add(simg, "super.simg", filter=clean)
            for f in KIT_FILES[1:]:
                tar.add(KIT_DIR / f, f, filter=clean)
        xz.stdin.close()
        if xz.wait():
            die("xz failed (brew install xz)")
    simg.unlink()
    for old_part in assets.glob("nx1-cn20260602-kit.tar.xz.part*"):
        old_part.unlink()
    parts = []
    with open(xz_path, "rb") as f:
        for i in range(1000):
            data = f.read(PART_BYTES)
            if not data:
                break
            p = assets / f"nx1-cn20260602-kit.tar.xz.part{i:02d}"
            p.write_bytes(data)
            parts.append(p)
    xz_path.unlink()
    return parts


def release_notes(m):
    """Short notes for the GitHub release page; the guide itself lives in the repository."""
    rows = [f"| `{a['name']}` | {human(a['bytes'])} | `{a['sha256']}` |"
            for a in [m["inputs"]["asset"]] + m["kit"]["assets"]]
    return "\n".join([
        f"# {m['name']}",
        "",
        "**PRIVATE.** The firmware kit holds BLUEFOX's CN20260602 OS images. Do not make this release or the "
        "repository public, and do not share these files outside it.",
        "",
        "ထည့်သွင်းနည်း အဆင့်ဆင့် (မြန်မာလို): repository ထဲက `docs/INSTALL-NEW-NX1.md`",
        "",
        "Step-by-step install guide: `docs/INSTALL-NEW-NX1.md` in this repository. The short path, from a clone:",
        "",
        "```",
        "python3 tools/nxkit/nxkit.py doctor",
        "python3 tools/nxkit/nxkit.py fetch",
        "python3 tools/nxkit/nxkit.py build",
        "python3 tools/nxkit/nxkit.py flash --new-phone",
        "```",
        "",
        "| Asset | Size | SHA-256 |",
        "|---|---|---|",
        *rows,
        "",
        f"`nxkit.py build` makes the super with epoch {m['epoch']}. On a Mac with {m['expected']['e2fsprogs']} its "
        f"expanded SHA-256 is `{m['expected']['expanded_sha256']}`.",
        "",
        "Not in this release: Google's AOSP GSI. `nxkit.py fetch` downloads it from dl.google.com and checks "
        f"SHA-256 `{m['gsi']['zip_sha256']}`.",
    ]) + "\n"


def cmd_pack(args):
    """Maintainer only: builds the release with a fixed epoch and writes every asset plus release.json."""
    old = json.loads(MANIFEST.read_text()) if MANIFEST.exists() else {}
    tag = args.tag
    assets = Path(args.assets or CACHE / f"release-{tag}").expanduser().resolve()
    assets.mkdir(parents=True, exist_ok=True)
    epoch = args.epoch or int(time.time())
    out = assets / "build"
    say(f"1/4 building with epoch {epoch} into {out}")
    if subprocess.run([sys.executable, "-I", str(NXSYS / "build_nx_system.py"), "--epoch", str(epoch),
                       "--out", str(out)]).returncode:
        die("build failed")
    v = subprocess.run([sys.executable, "-I", str(NXSYS / "validate_super.py"), str(out)],
                       capture_output=True, text=True)
    if v.returncode or not v.stdout.rstrip().endswith("OK"):
        die("validate_super.py failed:\n" + v.stdout[-600:] + v.stderr[-600:])
    r = json.loads((out / "receipt.json").read_text())

    say("2/4 inputs bundle")
    files = {i["rel"]: i["sha256"] for i in r["inputs"].values()}
    for path, rel in r.get("sources", {}).items():          # the sound pack and anything else the build copies in
        files.setdefault(rel, r["injected_files_verified"][path])
    bundle = assets / f"nx-inputs-{tag}.zip"
    with zipfile.ZipFile(bundle, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for rel in sorted(files):
            z.write(ROOT / rel, rel)
        z.writestr("nx-inputs.json", json.dumps(files, indent=1))

    say("3/4 firmware kit (Android sparse super + slot-a images, tar.xz, split)")
    kit_files = {}
    for f in KIT_FILES:
        kit_files[f] = {"bytes": (KIT_DIR / f).stat().st_size, "sha256": sha256_file(KIT_DIR / f, f)}
    old_kit = old.get("kit", {})
    reuse = bool(old_kit.get("assets")) and old_kit.get("files") == kit_files and all(
        (assets / a["name"]).exists() and (assets / a["name"]).stat().st_size == a["bytes"]
        and sha256_file(assets / a["name"]) == a["sha256"] for a in old_kit["assets"])
    if reuse:
        say("  the kit has not changed and its parts are already here: reusing them (no new upload needed)")
        parts = [assets / a["name"] for a in old_kit["assets"]]
    else:
        parts = make_kit(assets)

    say("4/4 manifest")
    def asset(p):
        return {"name": p.name, "bytes": p.stat().st_size, "sha256": sha256_file(p)}
    gsi_zip = ROOT / "firmware/GSI/Android-17" / old["gsi"]["zip"]
    manifest = {
        "schema": "nxkit-release-v1",
        "tag": tag,
        "name": args.title or old.get("name", tag),
        "repo": old.get("repo", "ko-htut/NXOS"),
        "epoch": epoch,
        "device": old["device"],
        "gsi": {**old["gsi"], "system_img_sha256": r["gsi_sha256"],
                "system_img_bytes": Path(r["gsi"]).stat().st_size,
                "zip_bytes": gsi_zip.stat().st_size if gsi_zip.exists() else old["gsi"]["zip_bytes"]},
        "inputs": {"asset": asset(bundle), "files": files},
        "kit": {"assets": [asset(p) for p in parts], "files": kit_files},
        "expected": {"system_sha256": r["system_sha256"], "expanded_sha256": r["expanded_sha256"],
                     "expanded_bytes": r["expanded_bytes"], "e2fsprogs": r["e2fsprogs"]},
    }
    MANIFEST.write_text(json.dumps(manifest, indent=1) + "\n")
    sums = [f"{a['sha256']}  {a['name']}" for a in [manifest["inputs"]["asset"]] + manifest["kit"]["assets"]]
    (assets / "SHA256SUMS.txt").write_text("\n".join(sums) + "\n")
    (assets / "RELEASE-NOTES.md").write_text(release_notes(manifest))
    say(f"\nAssets in {assets}:")
    for p in [bundle] + parts:
        say(f"  {p.name}  {human(p.stat().st_size)}")
    say(f"Manifest: {MANIFEST.relative_to(ROOT)}. Commit and push it, then upload with:\n  gh release create {tag} "
        f"-R {manifest['repo']} --prerelease --target <that commit> --title '{manifest['name']}' "
        f"--notes-file {assets / 'RELEASE-NOTES.md'} "
        f"{bundle} {' '.join(str(p) for p in parts)} {assets / 'SHA256SUMS.txt'}")


def main():
    ap = argparse.ArgumentParser(prog="nxkit.py", description=__doc__.split("\n\n")[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("doctor", help="check tools, files and the build on this machine")
    f = sub.add_parser("fetch", help="download and verify the release assets and the GSI")
    f.add_argument("--from-dir", help="folder that already holds the release assets (downloaded in a browser)")
    f.add_argument("--cache", help=f"download folder (default {CACHE}/<tag>)")
    f.add_argument("--skip-gsi", action="store_true", help="do not fetch the GSI")
    b = sub.add_parser("build", help="build and validate the NX super")
    b.add_argument("--out", help=f"output folder (default {DEFAULT_OUT.relative_to(ROOT)})")
    b.add_argument("--epoch", type=int, help="override the release epoch (not needed normally)")
    fl = sub.add_parser("flash", help="flash the phone over USB from fastboot mode")
    mode = fl.add_mutually_exclusive_group(required=True)
    mode.add_argument("--new-phone", action="store_true", help="first install from stock China OS (erases)")
    mode.add_argument("--update", action="store_true", help="phone already runs NX OS (keeps data)")
    mode.add_argument("--restore-china", action="store_true", help="back to stock China CN20260602 (erases)")
    fl.add_argument("--out", help=f"folder with the built super (default {DEFAULT_OUT.relative_to(ROOT)})")
    fl.add_argument("--dry-run", action="store_true", help="print the commands; do not touch the phone")
    fl.add_argument("--force", action="store_true", help="continue past warnings")
    fl.add_argument("--yes", action="store_true", help="do not ask for the typed confirmation")
    sub.add_parser("keys", help="AOSP public platform key, for building the apps from source")
    p = sub.add_parser("pack", help="maintainer: build the release assets")
    p.add_argument("--tag", required=True)
    p.add_argument("--title")
    p.add_argument("--epoch", type=int)
    p.add_argument("--assets", help="where to write the assets")
    a = ap.parse_args()
    return {"doctor": cmd_doctor, "fetch": cmd_fetch, "build": cmd_build, "flash": cmd_flash,
            "keys": cmd_keys, "pack": cmd_pack}[a.cmd](a)


if __name__ == "__main__":
    sys.exit(main())

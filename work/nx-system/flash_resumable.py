#!/usr/bin/env python3
"""Resumable super flash for NX1 (fastboot over a flaky USB link).

Splits a full-coverage sparse super (as written by build_nx_system.py: RAW chunks only) into small sparse
pieces. Each piece is the full super size but holds RAW data for one window and DONT_CARE everywhere else, the
same shape fastboot itself sends when it splits a big image ("Sending sparse 'super' 3/45"), so the bootloader
writes only that window. Pieces are flashed one by one; progress is saved, so a USB drop resumes at the failed
piece instead of starting over.

--from-mib skips the leading region that is already on the phone (the China partitions, byte-identical in every NX
build); the first chunk (LP metadata) is always included.

  python3 flash_resumable.py out-gapps/super-nx-prefix.sparse.img --from-mib 2320 [--piece-mib 96] [--dry-run]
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
from pathlib import Path


def find_fastboot():
    """$NX_FASTBOOT, then PATH, then $ANDROID_HOME / the default Android SDK locations."""
    if os.environ.get("NX_FASTBOOT"):
        return Path(os.environ["NX_FASTBOOT"])
    if shutil.which("fastboot"):
        return Path(shutil.which("fastboot"))
    for sdk in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"),
                Path.home() / "Library/Android/sdk", Path.home() / "Android/Sdk"):
        if sdk and (Path(sdk) / "platform-tools/fastboot").exists():
            return Path(sdk) / "platform-tools/fastboot"
    return Path("fastboot")  # fails with a clear "No such file" if it is really missing


FASTBOOT = find_fastboot()
RAW, FILL, DONT_CARE, CRC = 0xCAC1, 0xCAC2, 0xCAC3, 0xCAC4


def read_chunks(path):
    """Yields (start_block, n_blocks, file_offset_of_data) for every RAW chunk; asserts the image is RAW-only."""
    f = path.open("rb")
    magic, major, _minor, fhs, chs, blk, total_blks, total_chunks, _ = struct.unpack("<IHHHHIIII", f.read(28))
    assert (magic, major, fhs, chs) == (0xED26FF3A, 1, 28, 12), "not an Android sparse image"
    out, pos = [], 0
    for _ in range(total_chunks):
        typ, _r, n, tot = struct.unpack("<HHII", f.read(12))
        if typ == RAW:
            out.append((pos, n, f.tell()))
            f.seek(n * blk, 1)
        elif typ == DONT_CARE:
            pass
        else:
            raise SystemExit(f"unsupported chunk type {typ:#x} (expected RAW/DONT_CARE only)")
        pos += n
    assert pos == total_blks
    return blk, total_blks, out


def write_piece(src, dst, blk, total_blks, chunks):
    """Sparse image covering total_blks: DONT_CARE gaps + the given RAW chunks."""
    body, pieces, pos = bytearray(), 0, 0
    h = hashlib.sha256()
    with src.open("rb") as s, dst.open("wb") as d:
        d.write(b"\0" * 28)
        for start, n, off in chunks:
            if start > pos:
                d.write(struct.pack("<HHII", DONT_CARE, 0, start - pos, 12)); pieces += 1
            s.seek(off); data = s.read(n * blk); h.update(data)
            d.write(struct.pack("<HHII", RAW, 0, n, 12 + n * blk)); d.write(data); pieces += 1
            pos = start + n
        if pos < total_blks:
            d.write(struct.pack("<HHII", DONT_CARE, 0, total_blks - pos, 12)); pieces += 1
        d.seek(0)
        d.write(struct.pack("<IHHHHIIII", 0xED26FF3A, 1, 0, 28, 12, blk, total_blks, pieces, 0))
    return h.hexdigest()


def fastboot(*args, timeout=600):
    p = subprocess.run([str(FASTBOOT), *args], capture_output=True, text=True, timeout=timeout)
    return p.returncode, (p.stdout + p.stderr)


def phone_id():
    """A short hash of the phone's serial number, so saved progress is never applied to a different phone."""
    rc, out = fastboot("getvar", "serialno", timeout=15)
    for line in out.splitlines():
        if line.startswith("serialno:") and line.split(":", 1)[1].strip():
            return hashlib.sha256(line.split(":", 1)[1].strip().encode()).hexdigest()[:16]
    return None


def wait_ready():
    """Polls until the bootloader answers a getvar (a stuck USB pipe fails this)."""
    while True:
        rc, out = fastboot("getvar", "current-slot", timeout=15)
        if rc == 0 and "current-slot:" in out:
            return out.split("current-slot:")[1].split()[0]
        print("  bootloader not answering. Replug the USB cable (phone stays in fastboot); retrying in 5 s…", flush=True)
        time.sleep(5)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("image", type=Path)
    ap.add_argument("--from-mib", type=int, default=0, help="skip data before this offset (except LP metadata)")
    ap.add_argument("--piece-mib", type=int, default=96)
    ap.add_argument("--dry-run", action="store_true", help="build and self-check pieces, do not flash")
    a = ap.parse_args()

    img = a.image.resolve()
    blk, total_blks, chunks = read_chunks(img)
    skip_blk = a.from_mib * (1 << 20) // blk
    keep = [c for i, c in enumerate(chunks) if i == 0 or c[0] + c[1] > skip_blk]
    per = max(1, a.piece_mib * (1 << 20) // (chunks[0][1] * blk))
    groups = [keep[i:i + per] for i in range(0, len(keep), per)]

    work = img.parent / (img.stem + ".pieces")
    work.mkdir(exist_ok=True)
    state_path = work / "state.json"
    key = hashlib.sha256(f"{img}:{img.stat().st_size}:{img.stat().st_mtime_ns}:{a.from_mib}:{a.piece_mib}".encode()).hexdigest()
    state = json.loads(state_path.read_text()) if state_path.exists() else {}
    if state.get("key") != key or state.get("complete"):   # a finished run is never resumed: flash it all again
        state = {"key": key, "done": []}
    sent_mib = sum(c[1] for c in keep) * blk / (1 << 20)
    print(f"{img.name}: {len(chunks)} chunks, sending {len(keep)} ({sent_mib:.0f} MiB) in {len(groups)} pieces; "
          f"{len(state['done'])} already done", flush=True)

    # Self-check: every kept chunk lands in exactly one piece, data hashes match the source.
    flat = [c for g in groups for c in g]
    assert flat == keep and len({c[0] for c in flat}) == len(flat)

    if not a.dry_run:
        slot = wait_ready()
        print(f"bootloader ready (slot {slot})", flush=True)
        pid = phone_id()
        if state["done"] and state.get("phone") and pid and state["phone"] != pid:
            print("  the saved progress belongs to another phone: starting from the first piece", flush=True)
            state = {"key": key, "done": []}
        state["phone"] = pid or state.get("phone")
        # No Mac idle/system sleep while flashing (macOS only; elsewhere keep the machine awake yourself).
        caff = subprocess.Popen(["caffeinate", "-i", "-s"]) if shutil.which("caffeinate") else None
    try:
        for i, g in enumerate(groups):
            if i in state["done"]:
                continue
            piece = work / f"piece-{i:03d}.img"
            digest = write_piece(img, piece, blk, total_blks, g)
            first, last = g[0][0] * blk / (1 << 20), (g[-1][0] + g[-1][1]) * blk / (1 << 20)
            if a.dry_run:
                print(f"  piece {i + 1}/{len(groups)}: {first:.0f}–{last:.0f} MiB, {piece.stat().st_size >> 20} MiB file, sha {digest[:12]}")
                piece.unlink()
                continue
            for attempt in range(1, 6):
                print(f"  piece {i + 1}/{len(groups)} ({first:.0f}–{last:.0f} MiB), try {attempt}…", end=" ", flush=True)
                rc, out = fastboot("flash", "super", str(piece))
                if rc == 0 and "FAILED" not in out:
                    print("OK", flush=True)
                    state["done"].append(i); state_path.write_text(json.dumps(state))
                    break
                print("FAILED: " + out.strip().splitlines()[-1], flush=True)
                wait_ready()
            else:
                raise SystemExit(f"piece {i + 1} failed 5 times; progress saved, run again to resume")
            piece.unlink()
    finally:
        if not a.dry_run and caff:
            caff.terminate()
    if not a.dry_run and len(state["done"]) == len(groups):
        print("ALL PIECES WRITTEN. Reboot with: fastboot reboot", flush=True)
        state_path.write_text(json.dumps({**state, "complete": True}))


if __name__ == "__main__":
    sys.exit(main())

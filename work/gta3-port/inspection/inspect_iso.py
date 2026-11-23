#!/usr/bin/env python3
"""Inspect a PS2 ISO without running it; partial downloads are reported explicitly.

Example:
  python3 inspect_iso.py ~/Downloads/GTA3.iso --output ./result

Only selected files whose complete ranges exist in the size snapshot are copied.
Range availability is not a disc-integrity or download-completion verification.
"""

import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
import re
import struct
from datetime import datetime, timezone


def inspect(source, output):
    source = source.resolve(strict=True)
    output = output.resolve()
    entries = []
    visited = set()
    with source.open("rb") as iso:
        snapshot_bytes = os.fstat(iso.fileno()).st_size

        def read_at(offset, size):
            if offset < 0 or size < 0 or offset + size > snapshot_bytes:
                raise ValueError(f"Range not present: offset={offset}, size={size}")
            iso.seek(offset)
            data = iso.read(size)
            if len(data) != size:
                raise ValueError("Source changed or could not be read completely")
            return data

        pvd = read_at(16 * 2048, 2048)
        if pvd[:7] != b"\x01CD001\x01":
            raise ValueError("Expected an ISO9660 primary volume descriptor at sector 16")
        block_bytes = struct.unpack_from("<H", pvd, 128)[0]
        blocks = struct.unpack_from("<I", pvd, 80)[0]
        if block_bytes != struct.unpack_from(">H", pvd, 130)[0] or blocks != struct.unpack_from(">I", pvd, 84)[0]:
            raise ValueError("ISO descriptor endian copies disagree")
        if block_bytes != 2048:
            raise ValueError(f"Unsupported ISO logical block size: {block_bytes}")
        declared_bytes = blocks * block_bytes

        def walk(extent, size, parent="", depth=0):
            if depth > 32 or size > 16 * 1024 * 1024:
                raise ValueError("Directory exceeds inspection limits")
            if (extent, size) in visited:
                return
            visited.add((extent, size))
            data = read_at(extent * block_bytes, size)
            pos = 0
            while pos < len(data):
                length = data[pos]
                if not length:
                    pos = (pos // block_bytes + 1) * block_bytes
                    continue
                record = data[pos:pos + length]
                pos += length
                if length < 34 or len(record) != length:
                    raise ValueError("Invalid ISO directory record")
                name_bytes = record[33:33 + record[32]]
                if name_bytes in (b"\x00", b"\x01"):
                    continue
                if len(name_bytes) != record[32] or record[25] & 0x80:
                    raise ValueError("Malformed name or unsupported multi-extent file")
                name = name_bytes.decode("ascii").split(";", 1)[0]
                if not name or name in (".", "..") or any(c in name for c in "/\\\x00"):
                    raise ValueError("Unsafe ISO path component")
                path = f"{parent}/{name}" if parent else name
                start_block = struct.unpack_from("<I", record, 2)[0] + record[1]
                file_bytes = struct.unpack_from("<I", record, 10)[0]
                offset = start_block * block_bytes
                if offset + file_bytes > declared_bytes:
                    raise ValueError(f"File exceeds declared ISO size: {path}")
                item = {
                    "path": path,
                    "directory": bool(record[25] & 2),
                    "offset": offset,
                    "size": file_bytes,
                    "end_offset": offset + file_bytes,
                    "range_present_in_snapshot": offset + file_bytes <= snapshot_bytes,
                }
                entries.append(item)
                if len(entries) > 100000:
                    raise ValueError("Too many ISO entries")
                if item["directory"] and item["range_present_in_snapshot"]:
                    walk(start_block, file_bytes, path, depth + 1)

        root = pvd[156:190]
        walk(struct.unpack_from("<I", root, 2)[0] + root[1], struct.unpack_from("<I", root, 10)[0])
        by_path = {item["path"]: item for item in entries}
        system = by_path.get("SYSTEM.CNF")
        cnf = ""
        if system and system["range_present_in_snapshot"]:
            if system["size"] > 65536:
                raise ValueError("SYSTEM.CNF exceeds inspection limit")
            cnf = read_at(system["offset"], system["size"]).decode("ascii")
        boot_match = re.search(r"^BOOT2\s*=\s*cdrom0:[\\/](.+?)(?:;\d+)?\s*$", cnf, re.MULTILINE)
        boot_path = boot_match.group(1).replace("\\", "/") if boot_match else None
        selected = ["SYSTEM.CNF", "DATA/GTA3.DAT", "MODELS/GTA3.DIR", "TXD/SPLASH1.TXD", "MODELS/GENERIC/ARROW.DFF"]
        if boot_path:
            selected.append(boot_path)
        extracted = []
        for path in selected:
            item = by_path.get(path)
            if not item or item["directory"] or not item["range_present_in_snapshot"]:
                continue
            if item["size"] > 16 * 1024 * 1024:
                continue
            data = read_at(item["offset"], item["size"])
            destination = output / "extracted" / path
            destination.parent.mkdir(parents=True, exist_ok=True)
            destination.write_bytes(data)
            detail = {"path": path, "size": len(data), "sha256": hashlib.sha256(data).hexdigest()}
            if path == boot_path:
                if data[:7] != b"\x7fELF\x01\x01\x01" or len(data) < 52:
                    detail["elf_error"] = "Not a valid ELF32 little-endian header"
                else:
                    detail["elf_header"] = {
                        "machine": struct.unpack_from("<H", data, 18)[0],
                        "entry_point": hex(struct.unpack_from("<I", data, 24)[0]),
                        "flags": hex(struct.unpack_from("<I", data, 36)[0]),
                        "program_header_count": struct.unpack_from("<H", data, 44)[0],
                        "section_header_count": struct.unpack_from("<H", data, 48)[0],
                    }
            extracted.append(detail)

    report = {
        "inspected_at_utc": datetime.now(timezone.utc).isoformat(),
        "source": str(source),
        "snapshot_bytes": snapshot_bytes,
        "declared_iso_bytes": declared_bytes,
        "source_has_download_suffix": source.suffix.lower() in (".crdownload", ".part", ".download"),
        "all_declared_bytes_present": snapshot_bytes >= declared_bytes,
        "integrity_verified": False,
        "volume_identifier": pvd[40:72].decode("ascii").strip(),
        "publisher": pvd[318:446].decode("ascii").strip(),
        "preparer": pvd[446:574].decode("ascii").strip(),
        "system_cnf": cnf,
        "boot_executable": by_path.get(boot_path),
        "directory_entry_count": len(entries),
        "file_count": sum(not item["directory"] for item in entries),
        "available_file_ranges": sum(not item["directory"] and item["range_present_in_snapshot"] for item in entries),
        "selected_files": [by_path[path] for path in selected if path in by_path],
        "extracted": extracted,
        "limitations": [
            "Directory listings do not prove the corresponding file bytes have downloaded.",
            "Range presence is based on a size snapshot, not authenticity or disc-hash verification.",
            "SYSTEM.CNF VER is recorded as boot configuration; no game revision is inferred from it.",
            "No game executable is run and no playable Android-port claim is made.",
        ],
    }
    output.mkdir(parents=True, exist_ok=True)
    (output / "report.json").write_text(json.dumps(report, indent=2) + "\n")
    with (output / "files.csv").open("w", newline="") as manifest:
        writer = csv.DictWriter(manifest, fieldnames=list(entries[0]))
        writer.writeheader()
        writer.writerows(entries)
    print(json.dumps({"report": str(output / "report.json"), "snapshot_bytes": snapshot_bytes,
                      "declared_iso_bytes": declared_bytes, "boot_executable": report["boot_executable"],
                      "extracted": [item["path"] for item in extracted]}, indent=2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("iso", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        inspect(args.iso, args.output)
    except (OSError, ValueError, struct.error) as error:
        parser.exit(1, f"Inspection failed: {error}\n")

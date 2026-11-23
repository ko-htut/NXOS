"""New offline prefix-only sparse representation of verified canonical super.

Retains all 77 RAW chunks from the independently validated coverage-only sparse,
changes only the Android sparse expanded size/chunk count, and omits its final
DONT_CARE chunk. Canonical LP device geometry inside RAW metadata stays 9GiB.
"""
import hashlib
import json
import os
from pathlib import Path
import struct

HERE = Path(__file__).resolve().parent
DIR = HERE / 'recovery-sparse'
SOURCE = DIR / 'super-required-raw-tail-dontcare.sparse.img'
SOURCE_SHA = 'f815b79fe3a1bc25e3e7ce805d3d993e7cc2f046c17e2dd540d53971acddbdba'
DEST = DIR / 'super-required-prefix-only.sparse.img'
PREFIX = 2433130496
PARTITION = 9663676416


def need(ok, reason):
    if not ok:
        raise ValueError(reason)


def sha_file(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for b in iter(lambda: f.read(8 << 20), b''):
            h.update(b)
    return h.hexdigest()


def main():
    need(not DEST.exists(), 'New output path required; existing artifacts never overwritten')
    before = SOURCE.stat()
    need(sha_file(SOURCE) == SOURCE_SHA, 'Validated source sparse bytes differ')
    raw_hash, copied_raw, count = hashlib.sha256(), 0, 0
    with SOURCE.open('rb') as src, DEST.open('xb') as dst:
        values = list(struct.unpack('<IHHHHIIII', src.read(28)))
        need(values == [0xED26FF3A, 1, 0, 28, 12, 4096, PARTITION // 4096, 78, 0],
             'Validated source header differs')
        values[6], values[7] = PREFIX // 4096, 77
        dst.write(struct.pack('<IHHHHIIII', *values))
        for index in range(77):
            header = src.read(12)
            kind, reserved, blocks, total_size = struct.unpack('<HHII', header)
            length = blocks * 4096
            need(kind == 0xCAC1 and reserved == 0 and 0 < length <= 32 << 20 and
                 total_size == 12 + length and copied_raw + length <= PREFIX,
                 'Source RAW structure differs')
            dst.write(header)
            remain = length
            while remain:
                data = src.read(min(8 << 20, remain))
                need(data, 'Truncated source RAW chunk')
                dst.write(data)
                raw_hash.update(data)
                copied_raw += len(data)
                remain -= len(data)
            count += 1
        tail = struct.unpack('<HHII', src.read(12))
        need(tail == (0xCAC3, 0, (PARTITION - PREFIX) // 4096, 12) and
             src.read(1) == b'' and copied_raw == PREFIX, 'Source final skipped tail differs')
        dst.flush()
        os.fsync(dst.fileno())
    after = SOURCE.stat()
    need((before.st_dev, before.st_ino, before.st_size, before.st_mtime_ns, before.st_ctime_ns) ==
         (after.st_dev, after.st_ino, after.st_size, after.st_mtime_ns, after.st_ctime_ns),
         'Source changed')
    manifest = {'schema': 'nx1-prefix-only-sparse-super-v1', 'phone_io': False,
        'source_sparse': str(SOURCE), 'source_sparse_sha256': SOURCE_SHA,
        'sparse': str(DEST), 'sparse_bytes': DEST.stat().st_size, 'sparse_sha256': sha_file(DEST),
        'raw_chunk_count': count, 'fill_chunk_count': 0, 'dontcare_chunk_count': 0,
        'block_size': 4096, 'expanded_prefix_bytes': PREFIX,
        'actual_canonical_device_bytes': PARTITION,
        'canonical_super_sha256': '1ca057e65d48a2b281325c9fb3ece988721fc64ed06f2989ed29bfa2300741df',
        'required_RAW_stream_sha256': raw_hash.hexdigest(), 'source_modified': False,
        'representation': 'Partial physical partition prefix: sparse file expands through the last allocated logical byte only. Embedded LP real device geometry remains 9GiB.',
        'limits': ['No phone operations; this does not establish bootloader acceptance or successful recovery.',
                   'No requirement or claim of writing or zeroing the remaining unallocated physical tail.']}
    (DIR / 'prefix-build-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
    print(json.dumps(manifest), flush=True)


if __name__ == '__main__':
    main()

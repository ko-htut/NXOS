"""Create NEW, offline-only Android sparse super with required bytes + skipped tail.

Source remains read-only. RAW metadata + allocated A filesystem bytes are copied
exactly. Unallocated tail is DONT_CARE, never FILL. No phone or writer access.
"""
import hashlib
import json
import os
from pathlib import Path
import struct

ROOT = Path(__file__).resolve().parent
SOURCE = ROOT / 'final-images/super.img'
PROOF = ROOT / 'final-images/derivation-proof.json'
DEST = ROOT / 'recovery-sparse'
BLOCK = 4096
MAX_RAW = 32 * 1024**2
EXPECTED_SOURCE_SHA = '1ca057e65d48a2b281325c9fb3ece988721fc64ed06f2989ed29bfa2300741df'
SOURCE_BYTES = 9663676416
PREFIX_BYTES = 1048576
LOGICAL_BYTES = 2432081920


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def digest_file(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for data in iter(lambda: f.read(8 << 20), b''):
            h.update(data)
    return h.hexdigest()


def main():
    require(not DEST.exists(), 'New output directory required; nothing overwritten')
    require(SOURCE.is_file() and not SOURCE.is_symlink() and SOURCE.stat().st_size == SOURCE_BYTES,
            'Canonical source geometry differs')
    before = SOURCE.stat()
    require(digest_file(SOURCE) == EXPECTED_SOURCE_SHA, 'Canonical source SHA256 differs')
    proof = json.loads(PROOF.read_text())
    require(proof['derived_super_sha256'] == EXPECTED_SOURCE_SHA and
            proof['active_logical_bytes'] == LOGICAL_BYTES, 'Derivation proof differs')
    allocated = sorted((v['physical_offset'], v['bytes'], k)
                       for k, v in proof['maps'].items() if v['bytes'])
    position = PREFIX_BYTES
    for offset, length, name in allocated:
        require(name.endswith('_a') and offset == position and length % BLOCK == 0,
                'Allocated A extents not contiguous/aligned')
        position += length
    require(len(allocated) == 7 and position == PREFIX_BYTES + LOGICAL_BYTES,
            'Allocated partition coverage differs')
    raw_ranges = [(0, PREFIX_BYTES, 'LP_metadata_prefix')]
    for offset, length, name in allocated:
        for delta in range(0, length, MAX_RAW):
            raw_ranges.append((offset + delta, min(MAX_RAW, length - delta), name))
    chunks = []
    for offset, length, name in raw_ranges:
        require(offset % BLOCK == 0 and length % BLOCK == 0 and length > 0,
                'RAW extent not block aligned')
        require(length + 12 < 2**32, 'RAW total_sz exceeds uint32')
        chunks.append((0xCAC1, offset, length, name))
    tail = SOURCE_BYTES - position
    require(tail > 0 and tail % BLOCK == 0, 'Unallocated tail invalid')
    chunks.append((0xCAC3, position, tail, 'unallocated_physical_tail'))
    require(SOURCE_BYTES // BLOCK < 2**32 and len(chunks) < 2**32 and
            tail // BLOCK < 2**32, 'Sparse uint32 field bound exceeded')
    DEST.mkdir(mode=0o700)
    output = DEST / 'super-required-raw-tail-dontcare.sparse.img'
    manifest_chunks = []
    prefix_hash = hashlib.sha256()
    with SOURCE.open('rb') as src, output.open('xb') as dst:
        dst.write(struct.pack('<IHHHHIIII', 0xED26FF3A, 1, 0, 28, 12, BLOCK,
                              SOURCE_BYTES // BLOCK, len(chunks), 0))
        for kind, logical_at, length, name in chunks:
            header_at = dst.tell()
            total_size = 12 + (length if kind == 0xCAC1 else 0)
            dst.write(struct.pack('<HHII', kind, 0, length // BLOCK, total_size))
            item = {'type': 'RAW' if kind == 0xCAC1 else 'DONT_CARE',
                    'sparse_header_offset': header_at, 'logical_offset': logical_at,
                    'expanded_bytes': length, 'chunk_blocks': length // BLOCK,
                    'total_sz': total_size, 'owner': name}
            if kind == 0xCAC1:
                src.seek(logical_at)
                h = hashlib.sha256()
                remain = length
                while remain:
                    data = src.read(min(8 << 20, remain))
                    require(data, 'Truncated canonical source')
                    dst.write(data)
                    h.update(data)
                    prefix_hash.update(data)
                    remain -= len(data)
                item['raw_sha256'] = h.hexdigest()
            manifest_chunks.append(item)
        dst.flush()
        os.fsync(dst.fileno())
    after = SOURCE.stat()
    require((before.st_dev, before.st_ino, before.st_size, before.st_mtime_ns, before.st_ctime_ns) ==
            (after.st_dev, after.st_ino, after.st_size, after.st_mtime_ns, after.st_ctime_ns),
            'Canonical source changed')
    manifest = {
        'schema': 'nx1-coverage-only-android-sparse-super-v1', 'phone_io': False,
        'source': str(SOURCE), 'source_sha256': EXPECTED_SOURCE_SHA,
        'source_bytes': SOURCE_BYTES, 'source_modified': False,
        'sparse_file': str(output), 'sparse_file_bytes': output.stat().st_size,
        'sparse_sha256': digest_file(output), 'block_size': BLOCK,
        'sparse_major': 1, 'sparse_minor': 0, 'chunk_count': len(chunks),
        'raw_chunk_count': len(raw_ranges), 'fill_chunk_count': 0,
        'dontcare_chunk_count': 1, 'required_raw_bytes': position,
        'required_prefix_sha256': prefix_hash.hexdigest(),
        'tail_offset': position, 'tail_bytes': tail,
        'max_raw_chunk_bytes': MAX_RAW, 'uint32_header_fields_valid': True,
        'chunks': manifest_chunks,
        'semantics': 'Every required byte is RAW and exactly canonical. Tail DONT_CARE does not request a write or define existing device contents.',
        'limits': ['This changes host sparse representation only; it is not a phone write or recovery success claim.',
                   'Bootloader handling of this representation still requires independent review and root-controlled device execution.',
                   'Single DONT_CARE expanded byte span exceeds uint32 but its specified block count fits uint32; no byte-length field stores that span.'],
    }
    (DEST / 'build-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
    print(json.dumps({k: manifest[k] for k in ['sparse_file', 'sparse_file_bytes', 'sparse_sha256',
          'chunk_count', 'required_raw_bytes', 'tail_bytes']}), flush=True)


if __name__ == '__main__':
    main()

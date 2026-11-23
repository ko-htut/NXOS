"""Independent read-only sparse parser/coverage validation against canonical LP.

Does not import the builder or trust its chunk manifest. Only parses the actual
sparse bytes and frozen LP reader, and compares streamed RAW bytes with source.
"""
import hashlib
import importlib.util
import json
from pathlib import Path
import struct

HERE = Path(__file__).resolve().parent
RAW = HERE / 'final-images/super.img'
SPARSE = HERE / 'recovery-sparse/super-required-raw-tail-dontcare.sparse.img'
EXPECTED_RAW_SHA = '1ca057e65d48a2b281325c9fb3ece988721fc64ed06f2989ed29bfa2300741df'
FROZEN = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom/inspect_cn_super_offline.py')
FROZEN_SHA = '066175647ca3854a7d53ab5632e2569ec7e14326cbe12d9428154124be06bc73'


def need(value, reason):
    if not value:
        raise ValueError(reason)


def file_sha(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for b in iter(lambda: f.read(8 << 20), b''):
            h.update(b)
    return h.hexdigest()


def main():
    need(file_sha(FROZEN) == FROZEN_SHA, 'Frozen LP parser changed')
    spec = importlib.util.spec_from_file_location('independent_frozen_lp_reader', FROZEN)
    reader = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(reader)
    canonical = reader.Super(RAW, reader.load_reference(), 0)
    need(canonical.size == 9663676416 and canonical.metadata['slots'] == 3 and
         canonical.metadata['checksum_valid'], 'Canonical LP geometry differs')
    allocated = []
    for name, part in canonical.parts.items():
        for logical, length, kind, physical in part['extents']:
            need(name.endswith('_a') and kind == 0, 'Unexpected allocated B or zero extent')
            allocated.append((physical, physical + length, name))
    allocated.sort()
    need(len(allocated) == 7 and allocated[0][0] == 1048576 and
         all(x[1] == y[0] for x, y in zip(allocated, allocated[1:])), 'LP map is not expected contiguous A')
    required_end = allocated[-1][1]
    need(required_end == 1048576 + 2432081920, 'Required LP end differs')
    raw_ranges, skipped, chunk_rows = [], [], []
    owners = {'metadata_prefix': (0, 1048576), **{name: (start, end) for start, end, name in allocated}}
    owner_hashes = {name: hashlib.sha256() for name in owners}
    prefix_digest = hashlib.sha256()
    with SPARSE.open('rb') as src, RAW.open('rb') as raw:
        header = src.read(28)
        need(len(header) == 28, 'Truncated sparse header')
        magic, major, minor, file_hs, chunk_hs, block, total_blocks, chunks, checksum = struct.unpack('<IHHHHIIII', header)
        need((magic, major, minor, file_hs, chunk_hs, block, checksum) ==
             (0xED26FF3A, 1, 0, 28, 12, 4096, 0), 'Unsupported sparse header')
        need(total_blocks * block == canonical.size, 'Sparse expanded geometry differs')
        position = 0
        for index in range(chunks):
            chunk_at = src.tell()
            h = src.read(12)
            need(len(h) == 12, 'Truncated chunk header')
            kind, reserved, count, total_size = struct.unpack('<HHII', h)
            length = count * block
            need(reserved == 0 and count > 0 and position + length <= canonical.size,
                 'Sparse chunk bounds/reserved differ')
            need(kind in (0xCAC1, 0xCAC3), 'Unsupported chunk type (FILL/CRC not allowed)')
            row = {'index': index, 'file_offset': chunk_at, 'type': kind, 'logical_offset': position,
                   'expanded_bytes': length, 'blocks': count, 'total_size': total_size}
            if kind == 0xCAC1:
                need(total_size == 12 + length and length <= 32 * 1024**2, 'RAW dimensions differ')
                need(position + length <= required_end, 'RAW extends into skipped tail')
                raw.seek(position)
                remaining, current = length, position
                digest = hashlib.sha256()
                while remaining:
                    data = src.read(min(8 << 20, remaining))
                    expected = raw.read(len(data))
                    need(data and len(data) <= remaining and data == expected,
                         'RAW bytes differ from canonical source')
                    digest.update(data)
                    prefix_digest.update(data)
                    for name, (start, end) in owners.items():
                        a, b = max(start, current), min(end, current + len(data))
                        if b > a:
                            owner_hashes[name].update(data[a - current:b - current])
                    current += len(data)
                    remaining -= len(data)
                row['raw_sha256'] = digest.hexdigest()
                raw_ranges.append((position, position + length))
            else:
                need(total_size == 12 and position >= required_end, 'DONT_CARE inside required area or wrong payload')
                skipped.append((position, position + length))
            position += length
            chunk_rows.append(row)
        need(position == canonical.size and src.read(1) == b'', 'Expanded size or sparse file EOF differs')
    need(raw_ranges and raw_ranges[0][0] == 0 and raw_ranges[-1][1] == required_end and
         all(a[1] == b[0] for a, b in zip(raw_ranges, raw_ranges[1:])), 'Required RAW coverage gap/overlap')
    need(skipped == [(required_end, canonical.size)], 'Skipped tail coverage differs')
    need(all(not (start < hole_end and end > hole_start)
             for start, end, _ in allocated for hole_start, hole_end in skipped), 'Allocated LP extent overlaps DONT_CARE')
    owner_rows = []
    with RAW.open('rb') as raw:
        for name, (start, end) in owners.items():
            raw.seek(start)
            remaining, h = end - start, hashlib.sha256()
            while remaining:
                data = raw.read(min(8 << 20, remaining))
                need(data, 'Canonical owner range truncated')
                h.update(data)
                remaining -= len(data)
            actual = owner_hashes[name].hexdigest()
            need(actual == h.hexdigest(), 'Reconstructed owner-range hash differs')
            owner_rows.append({'owner': name, 'physical_offset': start, 'bytes': end - start,
                               'sparse_RAW_sha256': actual, 'canonical_sha256': h.hexdigest(), 'equal': True})
    source_hash = file_sha(RAW)
    need(source_hash == EXPECTED_RAW_SHA, 'Canonical full source hash differs')
    report = {'schema': 'nx1-independent-sparse-required-coverage-v1', 'phone_io': False,
              'validation_pass': True, 'source': str(RAW), 'source_full_sha256': source_hash,
              'sparse': str(SPARSE), 'sparse_bytes': SPARSE.stat().st_size,
              'sparse_sha256': file_sha(SPARSE), 'expanded_bytes': position, 'block_size': block,
              'chunk_count': chunks, 'raw_chunk_count': len(raw_ranges), 'dontcare_chunk_count': len(skipped),
              'fill_chunk_count': 0, 'unsupported_chunk_types': [], 'required_raw_bytes': required_end,
              'required_prefix_sha256': prefix_digest.hexdigest(), 'owner_ranges': owner_rows,
              'all_allocated_LP_ranges_are_RAW': True, 'no_allocated_holes': True,
              'all_32bit_header_fields_valid': True, 'raw_chunk_max_bytes': max(b - a for a, b in raw_ranges),
              'dontcare_range': skipped[0], 'chunks': chunk_rows,
              'lp_metadata': canonical.metadata,
              'limits': ['Coverage-only representation. DONT_CARE leaves unallocated device tail contents undefined.',
                         'No claim that sparse expanded whole-image SHA equals canonical raw: skipped bytes are not written.',
                         'Valid sparse format does not prove device bootloader implementation supports it or that flashing has succeeded.']}
    (SPARSE.parent / 'independent-validation.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({k: report[k] for k in ['validation_pass', 'sparse_sha256', 'sparse_bytes',
                                          'chunk_count', 'required_raw_bytes', 'no_allocated_holes']}), flush=True)


if __name__ == '__main__':
    main()

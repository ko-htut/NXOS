"""Independently parse prefix-only sparse against external full-size canonical LP.

No builder imports, no phone access. Prefix file is intentionally shorter than
the external actual 9GiB block device; its embedded LP geometry is verified from
canonical metadata and exact RAW comparison.
"""
import hashlib
import importlib.util
import json
from pathlib import Path
import struct

HERE = Path(__file__).resolve().parent
SOURCE = HERE / 'final-images/super.img'
SPARSE = HERE / 'recovery-sparse/super-required-prefix-only.sparse.img'
EXPECTED_CANONICAL = '1ca057e65d48a2b281325c9fb3ece988721fc64ed06f2989ed29bfa2300741df'
FROZEN = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom/inspect_cn_super_offline.py')


def need(ok, reason):
    if not ok:
        raise ValueError(reason)


def sha_file(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for data in iter(lambda: f.read(8 << 20), b''):
            h.update(data)
    return h.hexdigest()


def main():
    need(sha_file(FROZEN) == '066175647ca3854a7d53ab5632e2569ec7e14326cbe12d9428154124be06bc73',
         'Frozen LP reader changed')
    spec = importlib.util.spec_from_file_location('prefix_independent_lp', FROZEN)
    lp = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(lp)
    canonical = lp.Super(SOURCE, lp.load_reference(), 0)
    need(canonical.size == 9663676416 and canonical.metadata['slots'] == 3 and
         canonical.metadata['checksum_valid'] is True, 'External actual LP device geometry differs')
    ranges = {'LP_metadata_prefix': (0, 1048576)}
    for name, part in canonical.parts.items():
        for logical, length, kind, physical in part['extents']:
            need(name.endswith('_a') and kind == 0 and logical == 0 and len(part['extents']) == 1,
                 'Unexpected allocated LP extent')
            ranges[name] = (physical, physical + length)
    ordered = sorted((start, end, name) for name, (start, end) in ranges.items())
    need(len(ordered) == 8 and ordered[0][0] == 0 and
         all(a[1] == b[0] for a, b in zip(ordered, ordered[1:])), 'Allocated coverage has gap/overlap')
    expected_end = ordered[-1][1]
    need(expected_end == 2433130496 and expected_end < 2**32, 'Expected prefix bound differs')
    hashes = {name: hashlib.sha256() for name in ranges}
    stream_hash, rows, position = hashlib.sha256(), [], 0
    with SPARSE.open('rb') as f, SOURCE.open('rb') as raw:
        magic, major, minor, file_hs, chunk_hs, block, total_blocks, count, checksum = struct.unpack('<IHHHHIIII', f.read(28))
        need((magic, major, minor, file_hs, chunk_hs, block, checksum) ==
             (0xED26FF3A, 1, 0, 28, 12, 4096, 0), 'Unsupported prefix sparse header')
        need(total_blocks * block == expected_end and 0 < count < 2**32, 'Expanded prefix size differs')
        for index in range(count):
            header_at = f.tell()
            header = f.read(12)
            need(len(header) == 12, 'Truncated chunk header')
            kind, reserved, blocks, total_size = struct.unpack('<HHII', header)
            length = blocks * block
            need(kind == 0xCAC1 and reserved == 0 and 0 < length <= 32 << 20 and
                 total_size == 12 + length, 'Non-RAW/oversized prefix chunk')
            need(position + length <= expected_end and position + length < 2**32,
                 'Expanded prefix chunk arithmetic exceeds uint32 bounds')
            raw.seek(position)
            chunk_hash, remaining, current = hashlib.sha256(), length, position
            while remaining:
                data = f.read(min(8 << 20, remaining))
                need(data and data == raw.read(len(data)), 'Sparse RAW differs from canonical bytes')
                chunk_hash.update(data)
                stream_hash.update(data)
                for name, (start, end) in ranges.items():
                    a, b = max(start, current), min(end, current + len(data))
                    if b > a:
                        hashes[name].update(data[a - current:b - current])
                current += len(data)
                remaining -= len(data)
            rows.append({'index': index, 'sparse_header_offset': header_at,
                         'logical_offset': position, 'expanded_bytes': length,
                         'blocks': blocks, 'total_sz': total_size,
                         'RAW_sha256': chunk_hash.hexdigest()})
            position += length
        need(position == expected_end and f.read(1) == b'', 'Prefix expanded end or EOF differs')
    owners = []
    with SOURCE.open('rb') as raw:
        for name, (start, end) in ranges.items():
            raw.seek(start)
            remaining, h = end - start, hashlib.sha256()
            while remaining:
                data = raw.read(min(8 << 20, remaining))
                need(data, 'Truncated canonical LP range')
                h.update(data)
                remaining -= len(data)
            actual = hashes[name].hexdigest()
            need(actual == h.hexdigest(), 'Reconstructed LP owner SHA differs')
            owners.append({'name': name, 'physical_offset': start, 'bytes': end - start,
                           'prefix_reconstructed_sha256': actual, 'canonical_sha256': h.hexdigest(),
                           'equal': True})
    need(sha_file(SOURCE) == EXPECTED_CANONICAL, 'External canonical full SHA differs')
    report = {'schema': 'nx1-independent-prefix-sparse-coverage-v1', 'phone_io': False,
        'validation_pass': True, 'canonical_full_device_bytes': canonical.size,
        'canonical_full_sha256': EXPECTED_CANONICAL, 'sparse': str(SPARSE),
        'sparse_bytes': SPARSE.stat().st_size, 'sparse_sha256': sha_file(SPARSE),
        'expanded_prefix_bytes': position, 'last_allocated_byte_exclusive': expected_end,
        'LP_metadata_real_device_geometry_unchanged': True,
        'raw_chunk_count': count, 'fill_chunk_count': 0, 'dontcare_chunk_count': 0,
        'unsupported_chunk_types': [], 'max_RAW_bytes': max(row['expanded_bytes'] for row in rows),
        'entire_expanded_prefix_below_uint32_max': True, 'all_header_uint32_fields_valid': True,
        'all_7_allocated_LP_images_covered_RAW': True, 'no_allocated_holes': True,
        'required_RAW_stream_sha256': stream_hash.hexdigest(), 'owner_ranges': owners,
        'chunks': rows, 'canonical_LP_metadata': canonical.metadata,
        'limits': ['This is a prefix write representation for an externally confirmed actual 9GiB physical partition.',
                   'It does not shrink the device or alter LP device geometry.',
                   'Remaining unallocated tail receives no chunk or write request.',
                   'Sparse format/coverage checks do not establish phone bootloader acceptance or flashing success.']}
    (SPARSE.parent / 'prefix-independent-validation.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({k: report[k] for k in ['validation_pass', 'sparse_sha256', 'sparse_bytes',
                       'expanded_prefix_bytes', 'raw_chunk_count', 'no_allocated_holes']}), flush=True)


if __name__ == '__main__':
    main()

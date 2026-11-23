"""Read-only coverage review of a new sparse representation of canonical super."""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
import struct

HERE = Path(__file__).resolve().parent
WORK = HERE.parent
CANONICAL = WORK / 'cn20260602-update/final-images/super.img'
EXPECTED_SHA = '1ca057e65d48a2b281325c9fb3ece988721fc64ed06f2989ed29bfa2300741df'
FROZEN = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom/inspect_cn_super_offline.py')
FROZEN_SHA = '066175647ca3854a7d53ab5632e2569ec7e14326cbe12d9428154124be06bc73'
FS = {'system', 'system_ext', 'vendor', 'product', 'system_dlkm', 'vendor_dlkm', 'odm_dlkm'}


def need(value, text):
    if not value:
        raise ValueError(text)


def sha(path):
    before = path.stat()
    h = hashlib.sha256()
    with path.open('rb') as stream:
        for data in iter(lambda: stream.read(8 * 1024**2), b''):
            h.update(data)
    after = path.stat()
    need((before.st_ino, before.st_size, before.st_mtime_ns, before.st_ctime_ns) ==
         (after.st_ino, after.st_size, after.st_mtime_ns, after.st_ctime_ns), 'Input changed')
    return h.hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('sparse', type=Path)
    parser.add_argument('--prefix', action='store_true',
                        help='Require a short RAW-only partition-prefix representation; physical capacity remains 9GiB')
    parser.add_argument('--output', type=Path, default=HERE / 'coverage-sparse-independent-review.json')
    args = parser.parse_args()
    report = {'phone_IO': False, 'all_checks_pass': False, 'prior_failure_cause_established': False,
              'scope': 'New host representation coverage and active LP bytes; not device readback'}
    try:
        need(sha(CANONICAL) == EXPECTED_SHA, 'Canonical super changed')
        need(sha(FROZEN) == FROZEN_SHA, 'Frozen validator changed')
        spec = importlib.util.spec_from_file_location('frozen_sparse_lp', FROZEN)
        frozen = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(frozen)
        avb = frozen.load_reference()
        base = frozen.Super(CANONICAL, avb, 0)
        canonical_metadata = {slot: frozen.Super(CANONICAL, avb, slot).metadata for slot in range(3)}
        required = [(0, 1048576)]
        for name in sorted(FS):
            for logical, length, kind, physical in base.parts[name + '_a']['extents']:
                need(kind == 0, 'Canonical allocated non-linear extent')
                required.append((physical, physical + length))
        required.sort()
        need(all(a[1] == b[0] for a, b in zip(required, required[1:])), 'Required coverage not contiguous')
        required_end = required[-1][1]
        need(required_end == 2433130496 and required_end < 2**32, 'Unexpected active coverage end')
        rows, position, raw_hash = [], 0, hashlib.sha256()
        with args.sparse.open('rb') as stream, CANONICAL.open('rb') as canonical:
            header = stream.read(28)
            magic, major, minor, fh, ch, block, blocks, chunks, checksum = struct.unpack('<I4H4I', header)
            need((magic, major, minor, fh, ch, block) == (0xed26ff3a, 1, 0, 28, 12, 4096), 'Sparse header differs')
            expanded_size = blocks * block
            need(expanded_size == (required_end if args.prefix else base.size) and checksum == 0,
                 'Expanded size/checksum policy differs')
            for index in range(chunks):
                raw = stream.read(ch)
                need(len(raw) == ch, 'Truncated chunk header')
                kind, reserved, count, total = struct.unpack('<HHII', raw)
                length = count * block
                need(reserved == 0 and count > 0 and position + length <= expanded_size, 'Chunk bounds/reserved invalid')
                if kind == 0xCAC1:
                    need(total == ch + length and length <= 32 * 1024**2 and position + length <= required_end,
                         'RAW length or coverage invalid')
                    data = stream.read(length)
                    canonical.seek(position)
                    need(len(data) == length and data == canonical.read(length), 'RAW bytes differ from canonical')
                    raw_hash.update(data)
                    label = 'RAW'
                elif kind == 0xCAC3:
                    need(not args.prefix and total == ch and position >= required_end,
                         'DONT_CARE intersects required coverage or prefix policy')
                    label = 'DONT_CARE'
                else:
                    raise ValueError('Only RAW and unallocated-tail DONT_CARE permitted')
                rows.append({'type': label, 'start': position, 'bytes': length})
                position += length
            need(position == expanded_size and stream.tell() == args.sparse.stat().st_size,
                 'Block total or encoded EOF differs')
        raw_rows = [r for r in rows if r['type'] == 'RAW']
        need(sum(r['bytes'] for r in raw_rows) == required_end and raw_rows[0]['start'] == 0,
             'Required region lacks complete RAW coverage')
        logical_checks = []
        targets = {p['name']: p['new'] for p in json.loads((WORK / 'online-cn20260602/payload-manifests.json').read_text())[-1]['partitions']}
        real_handler = avb.ImageHandler
        class PhysicalCapacityPrefixView:
            """Expose known hardware capacity without inventing any missing tail data."""
            def __init__(self, path, read_only=True):
                self.actual = real_handler(path, read_only=read_only)
                need(self.actual.image_size == required_end, 'Prefix view length differs')
                self.image_size = base.size
                self.position = 0
            def seek(self, offset):
                need(0 <= offset <= required_end, 'Validator attempted to access unprovided tail')
                self.actual.seek(offset)
                self.position = offset
            def read(self, length):
                need(self.position + length <= required_end, 'Validator attempted to read unprovided tail')
                data = self.actual.read(length)
                self.position += len(data)
                return data
        if args.prefix:
            avb.ImageHandler = PhysicalCapacityPrefixView
        try:
            for slot in range(3):
                image = frozen.Super(args.sparse, avb, slot)
                need(image.metadata == canonical_metadata[slot] and image.parts == base.parts,
                     'Sparse LP metadata/maps differ')
                for name in sorted(FS):
                    view = frozen.Partition(image, name + '_a')
                    h = hashlib.sha256()
                    left = view.size
                    while left:
                        data = view.read(min(left, 8 * 1024**2))
                        h.update(data)
                        left -= len(data)
                    need(h.hexdigest() == targets[name]['sha256'], 'Mapped logical OTA hash differs: ' + name)
                    logical_checks.append({'metadata_slot': slot, 'name': name, 'OTA_target_hash_matches': True})
        finally:
            avb.ImageHandler = real_handler
        report.update(all_checks_pass=True, sparse_path=str(args.sparse.resolve()), sparse_sha256=sha(args.sparse),
                      canonical_sha256=EXPECTED_SHA, expanded_size=expanded_size,
                      actual_physical_super_capacity=base.size, partition_prefix_only=args.prefix,
                      RAW_required_bytes=required_end,
                      max_written_offset=required_end, all_writes_below_4GiB=True,
                      chunk_types={label: sum(r['type'] == label for r in rows) for label in {'RAW', 'DONT_CARE'}},
                      raw_covered_region_sha256=raw_hash.hexdigest(), chunks=rows, logical_checks=logical_checks,
                      no_FILL_chunks=True, no_DONT_CARE_in_prefix_or_allocated_extents=True,
                      unused_tail_physical_zeroing_promised=False,
                      note='DONT_CARE preserves/ignores unallocated physical tail bytes. All assigned LP bytes are exact canonical OTA data. No device success inferred.')
    except Exception as error:
        report['error'] = str(error)
    args.output.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({k: report[k] for k in ('all_checks_pass', 'prior_failure_cause_established')}))
    if 'error' in report:
        print(report['error'])
    return 0 if report['all_checks_pass'] else 1


if __name__ == '__main__':
    raise SystemExit(main())

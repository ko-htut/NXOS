"""Build a prefix-only Android sparse super for NX1 slot A:
- keeps China vendor/system_ext/odm_dlkm/system_dlkm/vendor_dlkm extents and bytes unchanged
- system_a -> new extent after the last used byte, containing system-nx.img
- product_a removed from the LP metadata (Option A)
Only RAW chunks, expanded size == last used byte (same shape as the Nov 16 prefix flash that succeeded).
"""
import copy
import hashlib
import json
import struct
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import lp  # noqa: E402

SUPER = HERE.parent / 'nx-camera/cn20260602-update/final-images/super.img'
SYSTEM = HERE / 'system-nx.img'
OUT = HERE / 'super-nx-prefix.sparse.img'
BLK = 4096
CHUNK = 4096 * BLK  # 16 MiB RAW chunks


def main():
    assert not OUT.exists(), 'output exists'
    sysdata = SYSTEM.stat().st_size
    assert sysdata % BLK == 0
    with SUPER.open('rb') as f:
        geom = lp.read_geometry(f)
        md = lp.read_metadata(f, geom, 0)
        for s in range(1, geom['slot_count']):
            assert lp.read_metadata(f, geom, s)['header_raw'] == md['header_raw'], 'slots differ'
        f.seek(0)
        head = bytearray(f.read(lp.metadata_offset(geom, 0, backup=True) + geom['metadata_max_size'] * geom['slot_count']))

    old_end = max(e['target_data'] + e['num_sectors'] for p in md['partitions'] for e in p['extents'])
    new = copy.deepcopy(md)
    new['partitions'] = [p for p in new['partitions'] if p['name'] != 'product_a']
    sysp = next(p for p in new['partitions'] if p['name'] == 'system_a')
    old_sys = sysp['extents'][0]
    start = old_end
    assert (start * 512) % BLK == 0
    sysp['extents'] = [dict(num_sectors=sysdata // 512, target_type=0, target_data=start, target_source=0)]
    new_end = start + sysdata // 512
    group = new['groups'][1]
    used = sum(e['num_sectors'] * 512 for p in new['partitions'] if p['group'] == 1 for e in p['extents'])
    assert used <= group['maximum_size'] and new_end * 512 <= new['block_devices'][0]['size']

    blob = lp.build_metadata(new, geom)
    for s in range(geom['slot_count']):
        for backup in (False, True):
            off = lp.metadata_offset(geom, s, backup)
            head[off:off + geom['metadata_max_size']] = blob + b'\0' * (geom['metadata_max_size'] - len(blob))

    # Self-check: reparse generated metadata
    import io
    chk = io.BytesIO(bytes(head))
    g2 = lp.read_geometry(chk)
    for s in range(g2['slot_count']):
        m2 = lp.read_metadata(chk, g2, s)
        assert [p['name'] for p in m2['partitions']] == [p['name'] for p in new['partitions']]

    total = new_end * 512
    nchunks = -(-total // CHUNK)
    h = hashlib.sha256()  # hash of the expanded image
    with SUPER.open('rb') as src, SYSTEM.open('rb') as sysf, OUT.open('xb') as dst:
        dst.write(struct.pack('<IHHHHIIII', 0xED26FF3A, 1, 0, 28, 12, BLK, total // BLK, nchunks, 0))
        pos = 0
        while pos < total:
            n = min(CHUNK, total - pos)
            buf = bytearray()
            # assemble [pos, pos+n) from: head metadata, China super bytes, system-nx
            cur = pos
            while cur < pos + n:
                if cur < len(head):
                    take = min(pos + n, len(head)) - cur
                    buf += head[cur:cur + take]
                elif cur < start * 512:
                    take = min(pos + n, start * 512) - cur
                    src.seek(cur)
                    buf += src.read(take)
                else:
                    take = pos + n - cur
                    sysf.seek(cur - start * 512)
                    buf += sysf.read(take)
                cur += take
            assert len(buf) == n
            dst.write(struct.pack('<HHII', 0xCAC1, 0, n // BLK, 12 + n))
            dst.write(buf)
            h.update(buf)
            pos += n

    receipt = dict(
        source_super=str(SUPER), system_image=str(SYSTEM),
        system_sha256=hashlib.sha256(SYSTEM.read_bytes()).hexdigest(),
        old_system_extent=old_sys, new_system_extent=sysp['extents'][0], removed=['product_a'],
        partitions=[(p['name'], p['group'], p['extents']) for p in new['partitions']],
        expanded_bytes=total, chunks=nchunks, expanded_sha256=h.hexdigest(),
        sparse=str(OUT), sparse_bytes=OUT.stat().st_size,
    )
    (HERE / 'super-build-receipt.json').write_text(json.dumps(receipt, indent=1))
    print(json.dumps({k: receipt[k] for k in ('old_system_extent', 'new_system_extent', 'expanded_bytes', 'chunks', 'sparse_bytes', 'expanded_sha256')}, indent=1))


if __name__ == '__main__':
    main()

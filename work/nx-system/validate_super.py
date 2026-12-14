import hashlib, io, struct, sys
from pathlib import Path
# usage: python3 -I validate_super.py [OUT_DIR]   (default: out/ next to this script; runs from any directory)
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / 'nx-bootanim-gsi'))
import lp
OUT = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else HERE / 'out'
SP = OUT / 'super-nx-prefix.sparse.img'; SUPER = HERE.parent / 'nx-camera/cn20260602-update/final-images/super.img'; SYS = OUT / 'system-nx.img'
f = open(SP, 'rb')
magic, maj, mnr, fh, ch, blk, tblk, tch, _ = struct.unpack('<IHHHHIIII', f.read(28))
assert (magic, maj, fh, ch, blk) == (0xED26FF3A, 1, 28, 12, 4096)
# expand lazily: map of chunk offsets
chunks = []; pos = 0
for i in range(tch):
    t, _, n, tot = struct.unpack('<HHII', f.read(12)); assert t == 0xCAC1 and tot == 12 + n * blk
    chunks.append((pos, f.tell(), n * blk)); f.seek(n * blk, 1); pos += n * blk
assert pos == tblk * blk and f.read(1) == b''
def read(off, size):
    out = bytearray()
    for p, fo, n in chunks:
        if p + n <= off or p >= off + size: continue
        a = max(off, p); b = min(off + size, p + n); f.seek(fo + a - p); out += f.read(b - a)
    return bytes(out)
headlen = 4096 + 8192 + 65536 * 3 * 2
img = io.BytesIO(read(0, headlen))
g = lp.read_geometry(img)
for s in range(3):
    m = lp.read_metadata(img, g, s)
names = {p['name']: p['extents'] for p in m['partitions']}
assert 'product_a' not in names
src = open(SUPER, 'rb'); gs = lp.read_geometry(src); ms = lp.read_metadata(src, gs, 0)
# geometry + reserved identical
src.seek(0); assert src.read(12288) == read(0, 12288)
def h_range(fh_read, off, size):
    h = hashlib.sha256(); done = 0
    while done < size:
        n = min(64 << 20, size - done); h.update(fh_read(off + done, n)); done += n
    return h.hexdigest()
def src_read(o, n): src.seek(o); return src.read(n)
for p in ms['partitions']:
    if p['name'] in ('system_a', 'product_a') or not p['extents']: continue
    e = p['extents'][0]; assert names[p['name']] == p['extents'], p['name']
    o, n = e['target_data'] * 512, e['num_sectors'] * 512
    assert h_range(read, o, n) == h_range(src_read, o, n), p['name']; print('match', p['name'])
e = names['system_a'][0]
sysh = hashlib.sha256(open(SYS, 'rb').read()).hexdigest()
assert h_range(read, e['target_data'] * 512, e['num_sectors'] * 512) == sysh; print('match system_a == system-nx.img', sysh[:12])
print('end', tblk * blk, 'chunks', tch, 'OK')

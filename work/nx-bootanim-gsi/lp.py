"""Minimal Android LP (dynamic partition) metadata reader/writer for super images."""
import hashlib
import struct

GEOMETRY_MAGIC = 0x616C4467
HEADER_MAGIC = 0x414C5030
SECTOR = 512
GEOMETRY_OFFSET = 4096
GEOMETRY_SIZE = 4096
RESERVED = 4096  # bytes before primary geometry

GEOM_FMT = '<II32sIII'          # magic, struct_size, checksum, metadata_max_size, slot_count, logical_block_size
HDR_FMT = '<IHHI32sI32s' + 'III' * 4 + 'I124s'  # v1.2 header (256 bytes)
PART_FMT = '<36sIIII'           # name, attributes, first_extent_index, num_extents, group_index
EXT_FMT = '<QIQI'               # num_sectors, target_type, target_data, target_source
GROUP_FMT = '<36sIQ'            # name, flags, maximum_size
BDEV_FMT = '<QIIQ36sI'          # first_logical_sector, alignment, alignment_offset, size, partition_name, flags


def read_geometry(f):
    f.seek(GEOMETRY_OFFSET)
    raw = f.read(GEOMETRY_SIZE)
    magic, ssize, csum, max_size, slots, lbs = struct.unpack_from(GEOM_FMT, raw)
    assert magic == GEOMETRY_MAGIC, 'bad geometry magic'
    body = bytearray(raw[:ssize])
    body[8:40] = b'\0' * 32
    assert hashlib.sha256(body).digest() == csum, 'geometry checksum'
    return dict(struct_size=ssize, metadata_max_size=max_size, slot_count=slots, logical_block_size=lbs)


def metadata_offset(geom, slot, backup=False):
    base = RESERVED + GEOMETRY_SIZE * 2
    if backup:
        base += geom['metadata_max_size'] * geom['slot_count']
    return base + geom['metadata_max_size'] * slot


def cstr(b):
    return b.split(b'\0', 1)[0].decode()


def read_metadata(f, geom, slot=0):
    f.seek(metadata_offset(geom, slot))
    raw = f.read(geom['metadata_max_size'])
    hsz = struct.unpack_from('<I', raw, 8)[0]
    h = list(struct.unpack_from(HDR_FMT if hsz >= 256 else HDR_FMT[:-5], raw))
    magic, major, minor, hsize, tables_size, tables_csum = h[0], h[1], h[2], h[3], h[5], h[6]
    assert magic == HEADER_MAGIC, 'bad header magic'
    hdr = bytearray(raw[:hsize])
    hdr[12:44] = b'\0' * 32
    assert hashlib.sha256(hdr).digest() == h[4], 'header checksum'
    tables = raw[hsize:hsize + tables_size]
    assert hashlib.sha256(tables).digest() == tables_csum, 'tables checksum'
    descs = h[7:19]
    flags = h[19] if hsize >= 256 else 0

    def table(i, fmt):
        off, num, esize = descs[i * 3], descs[i * 3 + 1], descs[i * 3 + 2]
        assert esize == struct.calcsize(fmt), (i, esize)
        return [struct.unpack_from(fmt, tables, off + n * esize) for n in range(num)]

    parts = [dict(name=cstr(p[0]), attributes=p[1], first_extent=p[2], num_extents=p[3], group=p[4])
             for p in table(0, PART_FMT)]
    exts = [dict(num_sectors=e[0], target_type=e[1], target_data=e[2], target_source=e[3]) for e in table(1, EXT_FMT)]
    groups = [dict(name=cstr(g[0]), flags=g[1], maximum_size=g[2]) for g in table(2, GROUP_FMT)]
    bdevs = [dict(first_logical_sector=b[0], alignment=b[1], alignment_offset=b[2], size=b[3],
                  name=cstr(b[4]), flags=b[5]) for b in table(3, BDEV_FMT)]
    for p in parts:
        p['extents'] = exts[p['first_extent']:p['first_extent'] + p['num_extents']]
    return dict(major=major, minor=minor, header_size=hsize, flags=flags, partitions=parts,
                groups=groups, block_devices=bdevs, header_raw=bytes(raw[:hsize]))


def pad_name(s):
    b = s.encode()
    assert len(b) < 36
    return b + b'\0' * (36 - len(b))


def build_metadata(md, geom):
    """Serialize metadata (header + tables) with fresh checksums. Returns bytes."""
    parts, exts = b'', b''
    idx = 0
    for p in md['partitions']:
        parts += struct.pack(PART_FMT, pad_name(p['name']), p['attributes'], idx, len(p['extents']), p['group'])
        for e in p['extents']:
            exts += struct.pack(EXT_FMT, e['num_sectors'], e['target_type'], e['target_data'], e['target_source'])
        idx += len(p['extents'])
    groups = b''.join(struct.pack(GROUP_FMT, pad_name(g['name']), g['flags'], g['maximum_size']) for g in md['groups'])
    bdevs = b''.join(struct.pack(BDEV_FMT, b['first_logical_sector'], b['alignment'], b['alignment_offset'],
                                 b['size'], pad_name(b['name']), b['flags']) for b in md['block_devices'])
    sizes = [struct.calcsize(x) for x in (PART_FMT, EXT_FMT, GROUP_FMT, BDEV_FMT)]
    blobs = [parts, exts, groups, bdevs]
    tables, descs, off = b'', [], 0
    for blob, esz in zip(blobs, sizes):
        descs += [off, len(blob) // esz, esz]
        tables += blob
        off += len(blob)
    hsize = md['header_size']
    # Keep the original header bytes, rewrite only checksums / table descriptors.
    hdr = bytearray(md['header_raw'])
    struct.pack_into('<I', hdr, 44, len(tables))
    hdr[48:80] = hashlib.sha256(tables).digest()
    for i in range(4):
        struct.pack_into('<III', hdr, 80 + i * 12, descs[i * 3], descs[i * 3 + 1], descs[i * 3 + 2])
    hdr[12:44] = b'\0' * 32
    hdr[12:44] = hashlib.sha256(bytes(hdr)).digest()
    out = bytes(hdr) + tables
    assert len(out) <= geom['metadata_max_size'], 'metadata too large'
    return out

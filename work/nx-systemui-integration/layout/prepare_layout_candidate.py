#!/usr/bin/env python3
"""Prepare one pinned binary-XML candidate. Never edits an input APK."""
import hashlib
import json
from pathlib import Path
import struct
import zipfile

ROOT = Path(__file__).resolve().parent
APK = ROOT.parents[1] / 'nx-systemui' / 'SystemUI-android17.apk'
APK_SHA = '8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789'
ENTRY = 'res/layout/system_icons.xml'
CLASS = 'dev.nx1.status.NxStatusView'
U32 = 0xffffffff


def sha(data):
    return hashlib.sha256(data).hexdigest()


def chunks(data, start=8):
    pos = start
    while pos < len(data):
        kind, header, size = struct.unpack_from('<HHI', data, pos)
        if header < 8 or size < header or size % 4 or pos + size > len(data):
            raise ValueError('Invalid chunk boundary')
        yield kind, data[pos:pos + size]
        pos += size
    if pos != len(data):
        raise ValueError('Trailing bytes')


def length(data, pos):
    n = data[pos]
    return (((n & 0x7f) << 8) | data[pos + 1], pos + 2) if n & 0x80 else (n, pos + 1)


def strings(pool):
    kind, hs, size, count, styles, flags, start, style_start = struct.unpack_from('<HH6I', pool)
    if kind != 1 or hs != 28 or styles or style_start or flags != 0x100 or start != 28 + 4 * count:
        raise ValueError('Only exact UTF-8/no-style pinned string-pool profile is supported')
    offsets = struct.unpack_from('<' + 'I' * count, pool, 28)
    result = []
    for off in offsets:
        chars, pos = length(pool, start + off)
        size_bytes, pos = length(pool, pos)
        value = pool[pos:pos + size_bytes].decode('utf-8')
        if pool[pos + size_bytes] != 0 or len(value.encode('utf-16le')) // 2 != chars:
            raise ValueError('Invalid string')
        result.append(value)
    return result


def append_string(pool, value):
    old = strings(pool)
    raw = value.encode('utf-8')
    if len(raw) > 127 or len(value) > 127:
        raise ValueError('Only bounded ASCII class names supported')
    count = len(old)
    start = 28 + count * 4
    old_data = pool[start:]
    offsets = pool[28:start] + struct.pack('<I', len(old_data))
    new_data = old_data + bytes((len(value), len(raw))) + raw + b'\0'
    new_data += b'\0' * (-len(new_data) % 4)
    new_start = start + 4
    new_size = 28 + len(offsets) + len(new_data)
    head = struct.pack('<HH6I', 1, 28, new_size, count + 1, 0, 0x100, new_start, 0)
    result = head + offsets + new_data
    if strings(result) != old + [value]:
        raise ValueError('Original string indices changed')
    return result, count, old


def attribute(ns, name, kind, value):
    return struct.pack('<IIIHBBI', ns, name, U32, 8, 0, kind, value)


def main():
    source = APK.read_bytes()
    if sha(source) != APK_SHA:
        raise ValueError('Source APK changed')
    with zipfile.ZipFile(APK) as z:
        original = z.read(ENTRY)
        arsc = z.read('resources.arsc')
        manifest = z.read('AndroidManifest.xml')
    if struct.unpack_from('<HHI', original) != (3, 8, len(original)):
        raise ValueError('Invalid XML header')
    parts = list(chunks(original))
    if len([1 for kind, _ in parts if kind == 1]) != 1:
        raise ValueError('Expected one string pool')
    pool_index = next(i for i, (kind, _) in enumerate(parts) if kind == 1)
    pool, class_index, names = append_string(parts[pool_index][1], CLASS)
    pool, visibility_index, _ = append_string(pool, 'visibility')
    ns = names.index('http://schemas.android.com/apk/res/android')
    expected_attrs = {'layout_width': 0x010100f4, 'layout_height': 0x010100f5}
    resource_map = next(raw for kind, raw in parts if kind == 0x180)
    ids = struct.unpack_from('<' + 'I' * ((len(resource_map) - 8) // 4), resource_map, 8)
    for name, rid in expected_attrs.items():
        index = names.index(name)
        if index >= len(ids) or ids[index] != rid:
            raise ValueError('Android attribute resource-ID mismatch: ' + name)
    # New attribute-name resource mapping is appended; every existing resource-ID entry stays exact.
    map_ids = list(ids) + [0] * (visibility_index + 1 - len(ids))
    map_ids[visibility_index] = 0x010100dc
    new_resource_map = struct.pack('<HHI', 0x180, 8, 8 + 4 * len(map_ids))
    new_resource_map += struct.pack('<' + 'I' * len(map_ids), *map_ids)
    if tuple(map_ids[:len(ids)]) != ids:
        raise ValueError('Existing resource-map ID changed')
    # This exact source has only root LinearLayout and StatusIconContainer. Fail closed otherwise.
    starts = [raw for kind, raw in parts if kind == 0x102]
    ends = [i for i, (kind, _) in enumerate(parts) if kind == 0x103]
    if len(starts) != 2 or len(ends) != 2:
        raise ValueError('Unexpected source layout structure')
    element_names = [names[struct.unpack_from('<I', raw, 20)[0]] for raw in starts]
    if element_names != ['LinearLayout', 'com.android.systemui.statusbar.phone.StatusIconContainer']:
        raise ValueError('Unexpected source nodes')
    attrs = b''.join([
        # XML enum gone=2 (View's runtime GONE flag is8, which is NOT this enum value).
        attribute(ns, visibility_index, 0x10, 2),
        attribute(ns, names.index('layout_width'), 0x05, 0x00002001),
        attribute(ns, names.index('layout_height'), 0x05, 0x00002001),
    ])
    node_header = lambda kind, size: struct.pack('<HHIII', kind, 16, size, U32, U32)
    start_node = node_header(0x102, 96) + struct.pack('<II6H', U32, class_index, 20, 20, 3, 0, 0, 0) + attrs
    end_node = node_header(0x103, 24) + struct.pack('<II', U32, class_index)
    output = []
    for i, (kind, raw) in enumerate(parts):
        if i == ends[-1]:
            output.extend([start_node, end_node])
        output.append(pool if i == pool_index else new_resource_map if kind == 0x180 else raw)
    body = b''.join(output)
    candidate = struct.pack('<HHI', 3, 8, 8 + len(body)) + body
    check = list(chunks(candidate))
    # All original non-string-pool chunks are byte-for-byte identical and in the same order.
    kept = [raw for kind, raw in check if kind not in (1, 0x180) and raw not in (start_node, end_node)]
    if kept != [raw for kind, raw in parts if kind not in (1, 0x180)]:
        raise ValueError('Existing XML nodes/attributes/references changed')
    (ROOT / 'system_icons.original.xml.bin').write_bytes(original)
    (ROOT / 'system_icons.nx.xml.bin').write_bytes(candidate)
    # Inspection-only incomplete ZIP: original manifest/table let AAPT2 parse it, but NO code
    # or other referenced files are present. Never install this inspection artifact.
    with zipfile.ZipFile(ROOT / 'layout-inspection.zip', 'w') as z:
        z.writestr('AndroidManifest.xml', manifest)
        z.writestr('resources.arsc', arsc)
        z.writestr(ENTRY, candidate)
    report = {'source_apk': str(APK), 'source_apk_sha256': APK_SHA,
              'source_resources_arsc_sha256': sha(arsc), 'resources_arsc_modified': False,
              'entry': ENTRY, 'source_xml_sha256': sha(original),
              'candidate_xml_sha256': sha(candidate), 'candidate_xml_bytes': len(candidate),
              'new_class': CLASS, 'new_id_allocated': False, 'bounds_dp': [32, 32],
              'gravity': 'inherited from parent center_vertical', 'initial_visibility': 'gone',
              'all_original_nodes_attributes_references_identical': True,
              'original_resource_map_ids_preserved': True,
              'original_string_indices_preserved': True,
              'new_string_indices': {CLASS: class_index, 'visibility': visibility_index},
              'original_apk_modified': False, 'installable_apk_built': False,
              'runtime_inflation_tested': False}
    (ROOT / 'candidate-audit.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps(report, indent=2))


if __name__ == '__main__':
    main()

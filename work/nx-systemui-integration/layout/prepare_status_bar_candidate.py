#!/usr/bin/env python3
"""Insert the custom View outside the legacy22sp system-icons include. Host-only."""
import json
import struct
import zipfile
from pathlib import Path
from prepare_layout_candidate import ROOT, APK, APK_SHA, CLASS, U32, sha, chunks, append_string, attribute

ENTRY = 'res/layout/status_bar.xml'


def attributes(raw):
    attr_start, attr_size, count = struct.unpack_from('<HHH', raw, 24)
    if attr_size != 20:
        raise ValueError('Unexpected attribute size')
    return [struct.unpack_from('<IIIHBBI', raw, 16 + attr_start + i * attr_size)
            for i in range(count)]


def main():
    if sha(APK.read_bytes()) != APK_SHA:
        raise ValueError('Source APK changed')
    with zipfile.ZipFile(APK) as z:
        original = z.read(ENTRY)
        arsc = z.read('resources.arsc')
        manifest = z.read('AndroidManifest.xml')
    if struct.unpack_from('<HHI', original) != (3, 8, len(original)):
        raise ValueError('Invalid XML header')
    parts = list(chunks(original))
    pool_index = next(i for i, (kind, _) in enumerate(parts) if kind == 1)
    pool, class_index, names = append_string(parts[pool_index][1], CLASS)
    ns = names.index('http://schemas.android.com/apk/res/android')
    attr_ids = {'layout_gravity': 0x010100b3, 'visibility': 0x010100dc,
                'layout_width': 0x010100f4, 'layout_height': 0x010100f5}
    resource_map = next(raw for kind, raw in parts if kind == 0x180)
    ids = struct.unpack_from('<' + 'I' * ((len(resource_map) - 8) // 4), resource_map, 8)
    for name, rid in attr_ids.items():
        if ids[names.index(name)] != rid:
            raise ValueError('Attribute ID mismatch')
    stack = []
    target_end = None
    target_start = None
    target_name = 'com.android.keyguard.AlphaOptimizedLinearLayout'
    for i, (kind, raw) in enumerate(parts):
        if kind == 0x102:
            name = names[struct.unpack_from('<I', raw, 20)[0]]
            is_target = any(a[1] == names.index('id') and a[-2] == 1 and a[-1] == 0x7f0a0835
                            for a in attributes(raw))
            if is_target:
                if target_start is not None or name != target_name:
                    raise ValueError('Target end-side container not unique/exact')
                target_start = i
            stack.append((name, is_target))
        elif kind == 0x103:
            name = names[struct.unpack_from('<I', raw, 20)[0]]
            if not stack or stack[-1][0] != name:
                raise ValueError('Unbalanced source XML')
            if stack.pop()[1]:
                target_end = i
    if stack or target_start is None or target_end is None:
        raise ValueError('Missing target container')
    included = [raw for kind, raw in parts[target_start:target_end] if kind == 0x102
                and names[struct.unpack_from('<I', raw, 20)[0]] == 'include'
                and any(a[-2] == 1 and a[-1] == 0x7f0d038a for a in attributes(raw))]
    if len(included) != 1:
        raise ValueError('Expected one unchanged system_icons include')
    attrs = b''.join([
        attribute(ns, names.index('layout_gravity'), 0x11, 0x10),
        attribute(ns, names.index('visibility'), 0x10, 2),
        attribute(ns, names.index('layout_width'), 0x05, 0x00002001),
        attribute(ns, names.index('layout_height'), 0x05, 0x00002001),
    ])
    node_header = lambda kind, size: struct.pack('<HHIII', kind, 16, size, U32, U32)
    start_node = node_header(0x102, 116) + struct.pack('<II6H', U32, class_index, 20, 20, 4, 0, 0, 0) + attrs
    end_node = node_header(0x103, 24) + struct.pack('<II', U32, class_index)
    output = []
    for i, (_, raw) in enumerate(parts):
        if i == target_end:
            output.extend([start_node, end_node])
        output.append(pool if i == pool_index else raw)
    body = b''.join(output)
    candidate = struct.pack('<HHI', 3, 8, 8 + len(body)) + body
    check = list(chunks(candidate))
    kept = [raw for kind, raw in check if kind != 1 and raw not in (start_node, end_node)]
    if kept != [raw for kind, raw in parts if kind != 1]:
        raise ValueError('Original XML chunks changed')
    (ROOT / 'status_bar.original.xml.bin').write_bytes(original)
    (ROOT / 'status_bar.nx.xml.bin').write_bytes(candidate)
    with zipfile.ZipFile(ROOT / 'status-bar-inspection.zip', 'w') as z:
        z.writestr('AndroidManifest.xml', manifest)
        z.writestr('resources.arsc', arsc)
        z.writestr(ENTRY, candidate)
    report = {'source_apk_sha256': APK_SHA, 'source_resources_arsc_sha256': sha(arsc),
              'source_xml_sha256': sha(original), 'candidate_xml_sha256': sha(candidate),
              'candidate_xml_bytes': len(candidate), 'entry': ENTRY, 'new_class': CLASS,
              'new_id_allocated': False, 'bounds_dp': [32, 32], 'initial_visibility': 'gone',
              'target_parent_id': '0x7f0a0835', 'target_parent': target_name,
              'position': 'after system_icons include, before end-side-content closing node',
              'legacy_system_icons_include_height_unchanged': True,
              'all_original_non_string_pool_chunks_byte_identical': True,
              'original_resource_map_byte_identical': True,
              'original_string_indices_preserved': True,
              'resources_arsc_modified': False, 'original_apk_modified': False,
              'runtime_inflation_tested': False,
              'landscape_32dp_height_fit_unverified': True}
    (ROOT / 'status-bar-candidate-audit.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps(report, indent=2))


if __name__ == '__main__':
    main()

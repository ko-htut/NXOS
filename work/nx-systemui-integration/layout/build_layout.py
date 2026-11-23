#!/usr/bin/env python3
"""Host-only, resource-ID-preserving SystemUI status-bar XML candidate builder."""
import argparse
import json
from pathlib import Path
import re
import struct
import subprocess
import zipfile
from prepare_layout_candidate import U32, sha, chunks, append_string, attribute

ENTRY = 'res/layout/status_bar.xml'
CLASS = 'dev.nx1.status.NxStatusView'
DEFAULT_AAPT2 = '/Users/minthanhtut/Library/Android/sdk/build-tools/36.1.0/aapt2'


def attributes(raw):
    start, size, count = struct.unpack_from('<HHH', raw, 24)
    if size != 20 or 16 + start + size * count != len(raw):
        raise ValueError('Unsupported attribute profile')
    return [struct.unpack_from('<IIIHBBI', raw, 16 + start + i * size)
            for i in range(count)]


def resource_id(resource_dump, name):
    found = re.findall(r'^\s*resource (0x[0-9a-fA-F]+) ' + re.escape(name) + r'\s*$',
                       resource_dump, re.MULTILINE)
    if len(found) != 1:
        raise ValueError('Resource name must resolve uniquely: ' + name)
    return int(found[0], 16)


def prepare(source_apk, expected_sha256, output_dir, aapt2):
    source_apk = source_apk.resolve(strict=True)
    source = source_apk.read_bytes()
    if not re.fullmatch('[0-9a-f]{64}', expected_sha256) or sha(source) != expected_sha256:
        raise ValueError('Explicit source APK hash mismatch')
    if output_dir.resolve() == source_apk.parent or output_dir.resolve() == source_apk:
        raise ValueError('Use a separate candidate-output directory')
    result = subprocess.run([aapt2, 'dump', 'resources', str(source_apk)],
                            capture_output=True, text=True, timeout=60, check=True)
    resources = result.stdout
    if 'Package name=com.android.systemui id=7f\n' not in resources:
        raise ValueError('Expected SystemUI resource package0x7f')
    target_id = resource_id(resources, 'id/status_bar_end_side_content')
    legacy_layout_id = resource_id(resources, 'layout/system_icons')
    with zipfile.ZipFile(source_apk) as z:
        if len([n for n in z.namelist() if n == ENTRY]) != 1:
            raise ValueError('Expected one exact status_bar.xml entry')
        original = z.read(ENTRY)
        arsc = z.read('resources.arsc')
        manifest = z.read('AndroidManifest.xml')
    if struct.unpack_from('<HHI', original) != (3, 8, len(original)):
        raise ValueError('Invalid XML header')
    parts = list(chunks(original))
    pool_indices = [i for i, (kind, _) in enumerate(parts) if kind == 1]
    maps = [raw for kind, raw in parts if kind == 0x180]
    if len(pool_indices) != 1 or len(maps) != 1:
        raise ValueError('Expected exactly one string pool and resource map')
    pool_index = pool_indices[0]
    pool, class_index, names = append_string(parts[pool_index][1], CLASS)
    if CLASS in names:
        raise ValueError('Already contains custom class; never apply twice')
    ns = names.index('http://schemas.android.com/apk/res/android')
    attr_ids = {'id': 0x010100d0, 'layout_gravity': 0x010100b3, 'visibility': 0x010100dc,
                'layout_width': 0x010100f4, 'layout_height': 0x010100f5}
    resource_map = maps[0]
    ids = struct.unpack_from('<' + 'I' * ((len(resource_map) - 8) // 4), resource_map, 8)
    for name, rid in attr_ids.items():
        index = names.index(name)
        if index >= len(ids) or ids[index] != rid:
            raise ValueError('Attribute-ID mismatch: ' + name)
    stack = []
    target_start = target_end = None
    target_name = 'com.android.keyguard.AlphaOptimizedLinearLayout'
    for i, (kind, raw) in enumerate(parts):
        if kind == 0x102:
            name = names[struct.unpack_from('<I', raw, 20)[0]]
            is_target = any(a[0] == ns and a[1] == names.index('id') and a[-2] == 1
                            and a[-1] == target_id for a in attributes(raw))
            if is_target:
                if target_start is not None or name != target_name:
                    raise ValueError('Unsupported/duplicate end-side container')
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
    includes = [raw for kind, raw in parts[target_start:target_end] if kind == 0x102
                and names[struct.unpack_from('<I', raw, 20)[0]] == 'include'
                and any(a[-2] == 1 and a[-1] == legacy_layout_id for a in attributes(raw))]
    if len(includes) != 1:
        raise ValueError('Expected one unchanged system_icons include')
    # Sorted by framework attribute resource ID. XML gone enum=2, runtime View.GONE flag=8.
    attrs = b''.join([
        attribute(ns, names.index('layout_gravity'), 0x11, 0x10),
        attribute(ns, names.index('visibility'), 0x10, 2),
        attribute(ns, names.index('layout_width'), 0x05, 0x00002001),
        attribute(ns, names.index('layout_height'), 0x10, U32),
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
    kept = [raw for kind, raw in chunks(candidate) if kind != 1 and raw not in (start_node, end_node)]
    if kept != [raw for kind, raw in parts if kind != 1]:
        raise ValueError('Original non-string-pool chunks changed')
    # No input ZIP is edited or rewritten. Candidate output names are fixed and independent.
    output_dir.mkdir(parents=True, exist_ok=True)
    (output_dir / 'status_bar.original.xml.bin').write_bytes(original)
    (output_dir / 'status_bar.nx.xml.bin').write_bytes(candidate)
    probe = output_dir / 'status-bar-inspection.zip'
    with zipfile.ZipFile(probe, 'w') as z:
        z.writestr('AndroidManifest.xml', manifest)
        z.writestr('resources.arsc', arsc)
        z.writestr(ENTRY, candidate)
    parsed = subprocess.run([aapt2, 'dump', 'xmltree', str(probe), '--file', ENTRY],
                            capture_output=True, text=True, timeout=60, check=True)
    (output_dir / 'status-bar-candidate-aapt2-xmltree.txt').write_text(parsed.stdout)
    (output_dir / 'status-bar-candidate-aapt2-warnings.txt').write_text(parsed.stderr)
    if CLASS not in parsed.stdout or 'layout_height(0x010100f5)=-1' not in parsed.stdout:
        raise ValueError('AAPT2 did not validate the intended node')
    report = {'source_apk': str(source_apk), 'source_apk_sha256': expected_sha256,
              'source_resources_arsc_sha256': sha(arsc), 'source_xml_sha256': sha(original),
              'candidate_xml_sha256': sha(candidate), 'candidate_xml_bytes': len(candidate),
              'entry': ENTRY, 'new_class': CLASS, 'new_id_allocated': False,
              'width_dp': 32, 'height': 'match_parent', 'initial_visibility': 'gone',
              'target_parent_id': hex(target_id), 'target_parent': target_name,
              'legacy_system_icons_layout_id': hex(legacy_layout_id),
              'position': 'after system_icons include, before end-side-content closing node',
              'all_original_non_string_pool_chunks_byte_identical': True,
              'original_resource_map_byte_identical': True,
              'original_string_indices_preserved': True,
              'resources_arsc_modified': False, 'original_apk_modified': False,
              'aapt2_parse_exit': parsed.returncode, 'runtime_inflation_tested': False,
              'incomplete_inspection_zip_not_for_installation': True,
              'builder_sha256': sha(Path(__file__).read_bytes()),
              'helper_sha256': sha(Path(__file__).with_name('prepare_layout_candidate.py').read_bytes())}
    (output_dir / 'status-bar-candidate-audit.json').write_text(json.dumps(report, indent=2) + '\n')
    return report


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--source-apk', type=Path, required=True)
    p.add_argument('--expected-sha256', required=True)
    p.add_argument('--output-dir', type=Path, required=True)
    p.add_argument('--aapt2', default=DEFAULT_AAPT2)
    a = p.parse_args()
    print(json.dumps(prepare(a.source_apk, a.expected_sha256, a.output_dir, a.aapt2), indent=2))


if __name__ == '__main__':
    main()

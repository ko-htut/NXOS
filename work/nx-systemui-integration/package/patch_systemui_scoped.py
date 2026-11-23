#!/usr/bin/env python3
"""Scoped v2: audited one-reference classes2 change, one layout, one appended DEX. Host-only."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
import tempfile
import zipfile
import zlib

ROOT = Path(__file__).resolve().parent
LAYOUT_TOOLS = ROOT.parent / 'layout'
sys.path.insert(0, str(LAYOUT_TOOLS))
from prepare_layout_candidate import chunks, strings

SDK_TOOLS = Path('/Users/minthanhtut/Library/Android/sdk/build-tools/36.1.0')
KEYS = ROOT.parents[1] / 'nx-systemui' / 'aosp-development-signing'
CERT_SHA = 'c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8'
CERT_FILE_SHA = '9837de028f460c35cc8d3fa45f14eecce30f6fbfe4b93d399aef1acb80c20d14'
KEY_FILE_SHA = '1ad8ef556870edb70f69a9d3c112544c07de5162ba440d84d33f8bb0c5962875'
ENTRY = 'res/layout/status_bar.xml'
VIEW = 'Ldev/nx1/status/NxStatusView;'
ORIGINAL_DEX2_SHA = 'ac9ae2cc6498ad362afa74adfce374e1287c1005b7b28f39e90352cd7476f006'
REVIEWED_RETARGETER_SHA = '6242043a6d19e96c978f5561d7f1c038e2fa133abf195c6e90bce98bf52f3a8b'
RETARGETER_SOURCE = ROOT.parent / 'dex-tooling' / 'ExactBatteryInvokeRetarget.java'
BATTERY_ARGS = '(Lcom/android/systemui/statusbar/pipeline/battery/ui/viewmodel/BatteryViewModel;Lkotlin/jvm/functions/Function0;Landroidx/compose/ui/Modifier;Landroidx/compose/runtime/Composer;I)V'
OLD_CALL = 'Lcom/android/systemui/statusbar/pipeline/battery/ui/composable/UnifiedBatteryKt;->UnifiedBattery' + BATTERY_ARGS
NEW_CALL = 'Ldev/nx1/status/NxComposeBridge;->UnifiedBattery' + BATTERY_ARGS
EXPECTED_COUNTS = dict(annotations=162, classes=17241, code_units=2073560, debug_items=1560,
                       fields=60377, handlers=3042, implementations=44167, instructions=1053421,
                       methods=45558, registers=215674, try_blocks=2841)


def verify_audit_digest(raw, expected_sha256):
    if not re.fullmatch('[0-9a-f]{64}', expected_sha256) or sha(raw) != expected_sha256:
        raise ValueError('Explicit independently reviewed retarget-audit hash mismatch')


def verify_producer_source(path=RETARGETER_SOURCE):
    measured = sha(path.read_bytes())
    if measured != REVIEWED_RETARGETER_SHA:
        raise ValueError('Actual retarget producer source differs from frozen reviewed source')
    return measured


def parse_retarget_audit(raw):
    if len(raw) > 16384:
        raise ValueError('Retarget audit exceeds bounded producer schema')
    report = {}
    for line in raw.decode('utf-8').splitlines():
        key, sep, value = line.partition('=')
        if not sep or key in report or not key:
            raise ValueError('Malformed/duplicate retarget audit field')
        report[key] = value
    expected = {'canonical_classes': '17241',
                'changed_classes': '[com/android/systemui/statusbar/pipeline/shared/ui/composable/StatusBarRootKt.smali]',
                'exact_one_reference_only': 'true', 'old': OLD_CALL, 'new': NEW_CALL,
                'registers_opcodes_instruction_lengths_tries_debug_preserved': 'true',
                'apk_modified': 'false', 'device_operations': 'false', 'runtime_tested': 'false'}
    required = set(expected) | {'source_sha256', 'output_sha256', 'bridge_sha256', 'counts'}
    if set(report) != required or any(report[k] != v for k, v in expected.items()):
        raise ValueError('Retarget audit is not the exact successful one-reference proof')
    for key in ('source_sha256', 'output_sha256', 'bridge_sha256'):
        if not re.fullmatch('[0-9a-f]{64}', report[key]):
            raise ValueError('Malformed retarget hash')
    if not report['counts'].startswith('{') or not report['counts'].endswith('}'):
        raise ValueError('Malformed retarget structural counts')
    pairs = [item.split('=') for item in report['counts'][1:-1].split(', ')]
    if (any(len(pair) != 2 or not re.fullmatch('[0-9]+', pair[1]) for pair in pairs)
            or len(pairs) != len({pair[0] for pair in pairs})
            or {pair[0]: int(pair[1]) for pair in pairs} != EXPECTED_COUNTS):
        raise ValueError('Retarget structural counts differ from exact original baseline')
    if (any(len(p) != 2 or not p[1].isdigit() for p in pairs)
            or len({p[0] for p in pairs}) != len(pairs)
            or {k: int(v) for k, v in pairs} != EXPECTED_COUNTS):
        raise ValueError('Retarget structural counts differ from original baseline')
    return report


def bind_retarget_audit(original, patched, bridge, audit_raw):
    report = parse_retarget_audit(audit_raw)
    if sha(original) != ORIGINAL_DEX2_SHA or report['source_sha256'] != ORIGINAL_DEX2_SHA:
        raise ValueError('Original classes2 hash differs from reviewed retarget input')
    if patched == original or report['output_sha256'] != sha(patched):
        raise ValueError('Patched classes2 is unchanged or not bound to the success audit')
    if report['bridge_sha256'] != sha(bridge):
        raise ValueError('Extra bridge DEX is not bound to the success audit')
    return report


def sha(data):
    return hashlib.sha256(data).hexdigest()


def run(args):
    r = subprocess.run([str(a) for a in args], capture_output=True, text=True,
                       errors='replace', timeout=120)
    if r.returncode:
        raise ValueError('Host tool failed: ' + str(args[0]) + '\n' + (r.stdout + r.stderr)[-4000:])
    return r.stdout + r.stderr


def old_signature(name):
    name = name.upper()
    if not name.startswith('META-INF/'):
        return False
    leaf = name[len('META-INF/'):]
    return '/' not in leaf and (leaf == 'MANIFEST.MF' or leaf.endswith(('.SF', '.RSA', '.DSA', '.EC')))


def verify_signer(path):
    text = run([SDK_TOOLS / 'apksigner', 'verify', '--verbose', '--print-certs', path])
    found = re.findall(r'^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-f]+)$', text, re.MULTILINE)
    if found != [CERT_SHA] or 'Number of signers: 1\n' not in text:
        raise ValueError('Expected the one verified public AOSP development signer')
    return text


def dex_info(data):
    if len(data) < 112 or not re.fullmatch(b'dex\\n0(?:35|37|38|39|40)\\x00', data[:8]):
        raise ValueError('Unsupported DEX header')
    if struct.unpack_from('<III', data, 32) != (len(data), 112, 0x12345678):
        raise ValueError('Invalid DEX size/header/endianness')
    if hashlib.sha1(data[32:]).digest() != data[12:32] or zlib.adler32(data[12:]) & 0xffffffff != struct.unpack_from('<I', data, 8)[0]:
        raise ValueError('DEX checksum/signature mismatch')
    ns, so, nt, to = struct.unpack_from('<4I', data, 56)
    np, po, nf, fo, nm, mo, nc, co = struct.unpack_from('<8I', data, 72)
    for count, off, size in [(ns, so, 4), (nt, to, 4), (np, po, 12), (nf, fo, 8), (nm, mo, 8), (nc, co, 32)]:
        if count > len(data) // size or (count and (off < 112 or off + count * size > len(data))):
            raise ValueError('DEX table out of bounds')

    def uleb(pos):
        value = shift = 0
        for _ in range(5):
            if pos >= len(data): raise ValueError('Truncated DEX ULEB')
            byte = data[pos]; pos += 1; value |= (byte & 127) << shift
            if not byte & 128: return value, pos
            shift += 7
        raise ValueError('Oversized DEX ULEB')

    def string(index):
        if index >= ns: raise ValueError('Invalid DEX string index')
        off = struct.unpack_from('<I', data, so + index * 4)[0]
        _, pos = uleb(off)
        end = data.find(b'\0', pos)
        if end < 0: raise ValueError('Unterminated DEX string')
        return data[pos:end].decode('ascii')

    def type_name(index):
        if index >= nt: raise ValueError('Invalid DEX type index')
        return string(struct.unpack_from('<I', data, to + 4 * index)[0])

    def proto(index):
        if index >= np: raise ValueError('Invalid DEX prototype')
        _, ret, params = struct.unpack_from('<III', data, po + 12 * index)
        args = []
        if params:
            if params + 4 > len(data): raise ValueError('Invalid DEX parameter list')
            count = struct.unpack_from('<I', data, params)[0]
            if params + 4 + 2 * count > len(data): raise ValueError('DEX parameters out of bounds')
            args = [type_name(i) for i in struct.unpack_from('<' + 'H' * count, data, params + 4)]
        return '(' + ''.join(args) + ')' + type_name(ret)

    classes = set()
    xml_constructor = False
    for i in range(nc):
        ci, access, _, _, _, _, class_data, _ = struct.unpack_from('<8I', data, co + 32 * i)
        name = type_name(ci)
        if not re.fullmatch(r'L[A-Za-z0-9_/$.-]+;', name) or name in classes:
            raise ValueError('Invalid/duplicate DEX class definition')
        classes.add(name)
        if name == VIEW and access & 1 and class_data:
            counts = []
            pos = class_data
            for _ in range(4):
                n, pos = uleb(pos); counts.append(n)
            for _ in range(counts[0] + counts[1]):
                _, pos = uleb(pos); _, pos = uleb(pos)
            for group_size in counts[2:]:
                method = 0
                for _ in range(group_size):
                    delta, pos = uleb(pos); method += delta
                    flags, pos = uleb(pos); _, pos = uleb(pos)
                    if method >= nm: raise ValueError('Invalid DEX method index')
                    owner, pi, ni = struct.unpack_from('<HHI', data, mo + 8 * method)
                    if owner == ci and string(ni) == '<init>' and flags & 1:
                        xml_constructor |= proto(pi) == '(Landroid/content/Context;Landroid/util/AttributeSet;)V'
    return {'classes': classes, 'view_has_public_xml_constructor': xml_constructor}


def xml_attributes(raw):
    start, size, count = struct.unpack_from('<HHH', raw, 24)
    if size != 20 or 16 + start + count * size != len(raw):
        raise ValueError('Unsupported XML attributes')
    return [struct.unpack_from('<IIIHBBI', raw, 16 + start + i * size) for i in range(count)]


def verify_layout(original, candidate, target_id, legacy_layout_id):
    for data in (original, candidate):
        if struct.unpack_from('<HHI', data) != (3, 8, len(data)):
            raise ValueError('Invalid XML header')
    old = list(chunks(original)); new = list(chunks(candidate))
    old_pools = [raw for kind, raw in old if kind == 1]
    new_pools = [raw for kind, raw in new if kind == 1]
    if len(old_pools) != 1 or len(new_pools) != 1:
        raise ValueError('Expected unique XML string pools')
    names = strings(old_pools[0]); new_names = strings(new_pools[0])
    if new_names != names + ['dev.nx1.status.NxStatusView']:
        raise ValueError('Only the exact new View class string may be appended')
    class_index = len(names)
    new_nodes = [(i, kind, raw) for i, (kind, raw) in enumerate(new)
                 if kind in (0x102, 0x103) and struct.unpack_from('<I', raw, 20)[0] == class_index]
    if len(new_nodes) != 2 or [kind for _, kind, _ in new_nodes] != [0x102, 0x103] or new_nodes[1][0] != new_nodes[0][0] + 1:
        raise ValueError('Expected exactly one empty custom View node')
    if (len(new_nodes[0][2]) != 116 or len(new_nodes[1][2]) != 24
            or struct.unpack_from('<II6H', new_nodes[0][2], 16) != (0xffffffff, class_index, 20, 20, 4, 0, 0, 0)
            or struct.unpack_from('<II', new_nodes[1][2], 16) != (0xffffffff, class_index)):
        raise ValueError('Custom node namespace/attribute/style indices differ from audited profile')
    kept = [raw for i, (kind, raw) in enumerate(new) if kind != 1 and i not in [n[0] for n in new_nodes]]
    if kept != [raw for kind, raw in old if kind != 1]:
        raise ValueError('An original XML node/reference/resource map was changed')
    ns = names.index('http://schemas.android.com/apk/res/android')
    expected = {'layout_gravity': (0x11, 0x10), 'visibility': (0x10, 2),
                'layout_width': (0x05, 0x00002001), 'layout_height': (0x10, 0xffffffff)}
    attrs = xml_attributes(new_nodes[0][2])
    actual = {new_names[a[1]]: (a[-2], a[-1]) for a in attrs if a[0] == ns and a[2] == 0xffffffff and a[3] == 8 and a[4] == 0}
    if len(attrs) != 4 or actual != expected:
        raise ValueError('Custom View must be32dp wide/MATCH_PARENT height/centered/GONE')
    stack = []
    insertion_parent = None
    for i, (kind, raw) in enumerate(new):
        if kind == 0x102:
            name = new_names[struct.unpack_from('<I', raw, 20)[0]]
            if i == new_nodes[0][0]: insertion_parent = stack[-1] if stack else None
            stack.append((name, xml_attributes(raw)))
        elif kind == 0x103:
            name = new_names[struct.unpack_from('<I', raw, 20)[0]]
            if not stack or stack.pop()[0] != name: raise ValueError('Unbalanced candidate XML')
    if stack or not insertion_parent or insertion_parent[0] != 'com.android.keyguard.AlphaOptimizedLinearLayout':
        raise ValueError('Custom View is outside reviewed end-side container')
    if not any(a[0] == ns and new_names[a[1]] == 'id' and a[-2] == 1
               and a[-1] == target_id for a in insertion_parent[1]):
        raise ValueError('End-side container lacks its exact resource-resolved ID')
    pos = new_nodes[0][0]
    if pos < 2 or pos + 2 >= len(new):
        raise ValueError('Invalid insertion position')
    before_kind, before = new[pos - 2]
    before_end_kind, before_end = new[pos - 1]
    after_kind, after = new[pos + 2]
    if (before_kind != 0x102 or before_end_kind != 0x103 or after_kind != 0x103
            or new_names[struct.unpack_from('<I', before, 20)[0]] != 'include'
            or new_names[struct.unpack_from('<I', before_end, 20)[0]] != 'include'
            or new_names[struct.unpack_from('<I', after, 20)[0]] != insertion_parent[0]
            or not any(a[-2] == 1 and a[-1] == legacy_layout_id for a in xml_attributes(before))):
        raise ValueError('View must immediately follow the original system_icons include')


def build(a):
    base = a.base_apk.resolve(strict=True); layout_path = a.layout_binary.resolve(strict=True)
    dex_path = a.extra_dex.resolve(strict=True); out = a.output_apk.resolve()
    patched_path = a.patched_dex2.resolve(strict=True)
    retarget_audit_path = a.retarget_audit.resolve(strict=True)
    audit_path = out.with_suffix(out.suffix + '.audit.json')
    if out in (base, layout_path, dex_path, patched_path, retarget_audit_path) or out.exists() or audit_path.exists():
        raise ValueError('Output must be new and separate from every input')
    base_data = base.read_bytes(); layout = layout_path.read_bytes(); extra = dex_path.read_bytes()
    patched = patched_path.read_bytes(); retarget_audit_raw = retarget_audit_path.read_bytes()
    verify_audit_digest(retarget_audit_raw, a.expected_retarget_audit_sha256)
    measured_producer_sha = verify_producer_source()
    if not re.fullmatch('[0-9a-f]{64}', a.expected_sha256) or sha(base_data) != a.expected_sha256:
        raise ValueError('Explicit base APK hash mismatch')
    cert = KEYS / 'platform.x509.pem'; key = KEYS / 'platform.pk8'
    if sha(cert.read_bytes()) != CERT_FILE_SHA or sha(key.read_bytes()) != KEY_FILE_SHA:
        raise ValueError('Pinned public AOSP development signing material changed')
    base_signer = verify_signer(base)
    with zipfile.ZipFile(base) as z:
        infos = z.infolist(); names = [i.filename for i in infos]
        if len(names) != len(set(names)): raise ValueError('Duplicate base ZIP entries')
        dex_names = [n for n in names if re.fullmatch(r'classes(?:[2-9][0-9]*)?\.dex', n)]
        if set(dex_names) != {'classes.dex', 'classes2.dex', 'classes3.dex'}:
            raise ValueError('Reviewed base must have exactly the three original DEX entries')
        source_payloads = {i.filename: z.read(i) for i in infos}
    retarget_report = bind_retarget_audit(source_payloads['classes2.dex'], patched, extra, retarget_audit_raw)
    patched_info = dex_info(patched)
    if patched_info['classes'] != dex_info(source_payloads['classes2.dex'])['classes']:
        raise ValueError('Patched classes2 changed the original defined-class set')
    resources = run([SDK_TOOLS / 'aapt2', 'dump', 'resources', base])
    if 'Package name=com.android.systemui id=7f\n' not in resources:
        raise ValueError('Expected exact SystemUI resource package')
    def resource_id(name):
        found = re.findall(r'^\s*resource (0x[0-9a-fA-F]+) ' + re.escape(name) + r'\s*$', resources, re.MULTILINE)
        if len(found) != 1: raise ValueError('Resource must resolve uniquely: ' + name)
        return int(found[0], 16)
    target_id = resource_id('id/status_bar_end_side_content')
    legacy_layout_id = resource_id('layout/system_icons')
    verify_layout(source_payloads[ENTRY], layout, target_id, legacy_layout_id)
    all_classes = set()
    for name in sorted(dex_names):
        classes = dex_info(source_payloads[name])['classes']
        if all_classes & classes: raise ValueError('Duplicate original class definitions')
        all_classes.update(classes)
    extra_info = dex_info(extra)
    if not extra_info['classes'] or all_classes & extra_info['classes']:
        raise ValueError('Empty extra DEX or duplicate original class definition')
    if any(not n.startswith('Ldev/nx1/status/') for n in extra_info['classes']):
        raise ValueError('Extra DEX may define only the reviewed dev.nx1.status namespace')
    view_present = VIEW in extra_info['classes'] and extra_info['view_has_public_xml_constructor']
    if not view_present and not a.allow_placeholder:
        raise ValueError('Extra DEX needs public NxStatusView and its public XML constructor')
    out.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix='nx-package-', dir=out.parent) as td:
        td = Path(td); unsigned = td / 'unsigned.apk'; aligned = td / 'aligned.apk'; signed = td / 'signed.apk'
        removed = [n for n in names if old_signature(n)]
        with zipfile.ZipFile(unsigned, 'w') as dest:
            for info in infos:
                if old_signature(info.filename): continue
                # Preserve original compression, timestamps, attributes and all entry payloads.
                payload = layout if info.filename == ENTRY else patched if info.filename == 'classes2.dex' else source_payloads[info.filename]
                dest.writestr(info, payload)
            dest.writestr('classes4.dex', extra, compress_type=zipfile.ZIP_STORED)
        run([SDK_TOOLS / 'zipalign', '-P', '16', '-f', '4', unsigned, aligned])
        run([SDK_TOOLS / 'apksigner', 'sign', '--key', key, '--cert', cert,
             '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true',
             '--v3-signing-enabled', 'true', '--v4-signing-enabled', 'false', '--out', signed, aligned])
        signer = verify_signer(signed)
        alignment = run([SDK_TOOLS / 'zipalign', '-c', '-P', '16', '-v', '4', signed])
        xml = run([SDK_TOOLS / 'aapt2', 'dump', 'xmltree', signed, '--file', ENTRY])
        if 'E: dev.nx1.status.NxStatusView' not in xml:
            raise ValueError('Signed candidate XML did not parse to the expected View')
        base_permissions = run([SDK_TOOLS / 'aapt2', 'dump', 'permissions', base])
        permissions = run([SDK_TOOLS / 'aapt2', 'dump', 'permissions', signed])
        if base_permissions != permissions:
            raise ValueError('Parsed manifest permissions changed')
        with zipfile.ZipFile(signed) as z:
            final_names = z.namelist()
            if len(final_names) != len(set(final_names)):
                raise ValueError('Duplicate signed ZIP entries')
            expected_names = (set(names) - set(removed)) | {'classes4.dex'}
            if set(final_names) != expected_names: raise ValueError('Unexpected signed entry set')
            changed = []
            preserved = {}
            for name, before in source_payloads.items():
                if name in removed: continue
                after = z.read(name)
                if after != before: changed.append(name)
                else: preserved[name] = sha(after)
            if (set(changed) != {ENTRY, 'classes2.dex'} or len(changed) != 2
                    or z.read(ENTRY) != layout or z.read('classes2.dex') != patched or z.read('classes4.dex') != extra):
                raise ValueError('Entry changes exceed the reviewed allowlist')
            native = []
            archive = signed.read_bytes()
            for info in z.infolist():
                if info.filename.startswith('lib/') and info.filename.endswith('.so'):
                    fn, ex = struct.unpack_from('<HH', archive, info.header_offset + 26)
                    data_offset = info.header_offset + 30 + fn + ex
                    if info.compress_type == zipfile.ZIP_STORED and data_offset % 16384:
                        raise ValueError('Uncompressed native library is not16KiB ZIP-aligned')
                    native.append({'entry': info.filename, 'compressed': info.compress_type != 0,
                                   'data_offset': data_offset})
        report = {'base_apk': str(base), 'base_sha256': a.expected_sha256,
                  'output_apk': str(out), 'output_sha256': sha(signed.read_bytes()),
                  'output_bytes': signed.stat().st_size, 'signer_sha256': CERT_SHA,
                  'replaced_entries': {ENTRY: {'before_sha256': sha(source_payloads[ENTRY]), 'after_sha256': sha(layout)},
                                       'classes2.dex': {'before_sha256': sha(source_payloads['classes2.dex']), 'after_sha256': sha(patched)}},
                  'appended_entries': {'classes4.dex': {'sha256': sha(extra), 'defined_classes': sorted(extra_info['classes'])}},
                  'removed_old_signature_entries': removed,
                  'all_other_entry_payloads_byte_identical': True,
                  'preserved_entry_sha256': preserved,
                  'manifest_byte_identical': True, 'parsed_permissions_identical': True,
                  'original_classes1_and_classes3_byte_identical': True, 'resources_arsc_byte_identical': True,
                  'classes2_change': 'exactly_one_reviewed_root_battery_method_reference',
                  'retarget_producer_source_file': str(RETARGETER_SOURCE),
                  'retarget_producer_source_sha256': measured_producer_sha,
                  'expected_retarget_audit_sha256': a.expected_retarget_audit_sha256,
                  'retarget_success_audit': str(retarget_audit_path),
                  'retarget_success_audit_sha256': sha(retarget_audit_raw),
                  'retarget_binding': retarget_report,
                  'native_libraries': native, 'native_library_count': len(native),
                  'native_elf16k_compatibility': 'not_applicable_no_native_libraries' if not native else 'not_established_by_zip_alignment',
                  'zipalign_16k_check_passed': True, 'aapt2_xml_parse_passed': True,
                  'expected_view_class_and_xml_constructor_present': view_present,
                  'placeholder_mode': a.allow_placeholder,
                  'host_packaging_checks_passed': True, 'runtime_inflation_tested': False,
                  'runtime_ready': False, 'device_operations': False,
                  'builder_sha256': sha(Path(__file__).read_bytes()),
                  'layout_helper_sha256': sha((LAYOUT_TOOLS / 'prepare_layout_candidate.py').read_bytes())}
        if (sha(base.read_bytes()) != a.expected_sha256 or layout_path.read_bytes() != layout
                or dex_path.read_bytes() != extra or patched_path.read_bytes() != patched
                or retarget_audit_path.read_bytes() != retarget_audit_raw
                or verify_producer_source() != measured_producer_sha):
            raise ValueError('An input changed during host packaging')
        os.replace(signed, out)
        audit_path.write_text(json.dumps(report, indent=2) + '\n')
        for suffix, content in [('signer.txt', signer), ('alignment.txt', alignment), ('xmltree.txt', xml), ('permissions.txt', permissions), ('base-signer.txt', base_signer)]:
            out.with_suffix(out.suffix + '.' + suffix).write_text(content)
    return {'output_apk': str(out), 'output_sha256': report['output_sha256'],
            'audit': str(audit_path), 'view_class_present': view_present,
            'runtime_ready': False, 'device_operations': False}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--base-apk', type=Path, required=True)
    p.add_argument('--expected-sha256', required=True)
    p.add_argument('--layout-binary', type=Path, required=True)
    p.add_argument('--extra-dex', type=Path, required=True)
    p.add_argument('--patched-dex2', type=Path, required=True)
    p.add_argument('--retarget-audit', type=Path, required=True)
    p.add_argument('--expected-retarget-audit-sha256', required=True,
                   help='Exact success-audit digest reviewed independently before this packaging transaction')
    p.add_argument('--output-apk', type=Path, required=True)
    p.add_argument('--allow-placeholder', action='store_true', help='Host packaging test only; missing View is explicitly audited')
    a = p.parse_args()
    print(json.dumps(build(a), indent=2))


if __name__ == '__main__':
    main()

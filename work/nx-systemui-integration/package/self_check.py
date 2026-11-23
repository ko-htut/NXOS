#!/usr/bin/env python3
"""Focused host guards using the exact retained APK and the inert placeholder DEX."""
from argparse import Namespace
import json
from pathlib import Path
import struct
import tempfile
import zipfile
import patch_systemui as p

ROOT = Path(__file__).resolve().parent
BASE = ROOT.parents[1] / 'nx-systemui' / 'SystemUI-android17.apk'
LAYOUT = ROOT.parent / 'layout' / 'final-cp3a' / 'status_bar.nx.xml.bin'
EXTRA = ROOT / 'placeholder-dex' / 'classes.dex'
BASE_SHA = '8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789'
checks = []


def reject(name, action, text):
    try:
        action()
    except (ValueError, IndexError, struct.error) as exc:
        if text not in str(exc):
            raise AssertionError(name + ': wrong rejection: ' + str(exc)) from exc
        checks.append(name)
        return
    raise AssertionError(name + ': accepted invalid input')


def main():
    with zipfile.ZipFile(BASE) as z:
        original = z.read(p.ENTRY)
        original_dex = z.read('classes.dex')
    candidate = LAYOUT.read_bytes()
    verify = lambda data: p.verify_layout(original, data, 0x7f0a0835, 0x7f0d038a)
    verify(candidate)
    checks.append('exact_final_layout_accepts')
    wrong_height = (ROOT.parent / 'layout' / 'status_bar.nx.xml.bin').read_bytes()
    reject('fixed_height_prototype_rejected', lambda: verify(wrong_height), '32dp wide/MATCH_PARENT')
    reject('original_without_custom_view_rejected', lambda: verify(original), 'exact new View class')
    parts = list(p.chunks(candidate))
    pool = next(raw for kind, raw in parts if kind == 1)
    class_index = len(p.strings(pool)) - 1
    mutated = bytearray(candidate)
    offset = 8
    for kind, raw in parts:
        if kind == 0x102 and struct.unpack_from('<I', raw, 20)[0] == class_index:
            struct.pack_into('<H', mutated, offset + 34, 1)  # styleIndex must remain zero.
            break
        offset += len(raw)
    reject('hidden_style_index_rejected', lambda: verify(bytes(mutated)), 'style indices')
    for kind, raw in parts:
        if kind == 0x102 and struct.unpack_from('<I', raw, 20)[0] != class_index:
            changed = candidate.replace(raw, raw[:-1] + bytes((raw[-1] ^ 1,)), 1)
            reject('original_node_mutation_rejected', lambda: verify(changed), 'original XML')
            break
    extra = EXTRA.read_bytes()
    info = p.dex_info(extra)
    assert info['classes'] and not info['view_has_public_xml_constructor']
    checks.append('placeholder_detected_not_runtime_view')
    reject('dex_checksum_rejected', lambda: p.dex_info(extra[:-1] + bytes((extra[-1] ^ 1,))), 'checksum')
    reject('truncated_dex_rejected', lambda: p.dex_info(extra[:40]), 'DEX header')
    for name in ['META-INF/MANIFEST.MF', 'META-INF/CERT.SF', 'META-INF/CERT.RSA', 'META-INF/CERT.DSA', 'META-INF/CERT.EC']:
        assert p.old_signature(name)
    for name in ['META-INF/services/test.SF', 'META-INF/kotlin.kotlin_module', 'META-INF/androidx.test.version', 'assets/CERT.RSA']:
        assert not p.old_signature(name)
    checks.append('only_direct_signature_metadata_stripped')
    with tempfile.TemporaryDirectory(prefix='nx-package-negative-', dir=ROOT) as td:
        td = Path(td)
        def args(**changes):
            values = dict(base_apk=BASE, expected_sha256=BASE_SHA, layout_binary=LAYOUT,
                          extra_dex=EXTRA, output_apk=td/'never-created.apk', allow_placeholder=False)
            values.update(changes)
            return Namespace(**values)
        reject('wrong_base_hash_rejected', lambda: p.build(args(expected_sha256='0'*64)), 'base APK hash')
        reject('missing_xml_view_rejected_by_default', lambda: p.build(args()), 'public NxStatusView')
        duplicate = td/'duplicate.dex'; duplicate.write_bytes(original_dex)
        reject('original_class_collision_rejected', lambda: p.build(args(extra_dex=duplicate)), 'duplicate original class')
        reject('output_cannot_replace_base', lambda: p.build(args(output_apk=BASE)), 'Output must be new')
        assert not (td/'never-created.apk').exists()
        checks.append('negative_builds_publish_no_apk')
    report = {'checks_passed': len(checks), 'checks': checks, 'device_operations': False,
              'packager_sha256': p.sha((ROOT/'patch_systemui.py').read_bytes())}
    (ROOT/'self-check-result.json').write_text(json.dumps(report, indent=2)+'\n')
    print(json.dumps(report, indent=2))


if __name__ == '__main__':
    main()

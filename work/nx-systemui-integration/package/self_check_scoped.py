#!/usr/bin/env python3
"""In-memory v2 audit-binding fixtures only: never packages/signs an APK."""
import json
from pathlib import Path
import zipfile
import tempfile
import patch_systemui_scoped as m

ROOT = Path(__file__).resolve().parent
checks = []


def check(name, action):
    action()
    checks.append(name)


def rejects(name, action):
    try:
        action()
    except ValueError:
        checks.append(name)
        return
    raise AssertionError('Invalid fixture accepted: ' + name)


def fixture(**changes):
    # Synthetic strings/bytes used only to test parser/hash-binding mechanics. This is NOT
    # a successful semantic audit and is never written as one or supplied to build().
    r = dict(source_sha256=m.ORIGINAL_DEX2_SHA,
             output_sha256=m.sha(b'in-memory invalid-Dex fixture'),
             bridge_sha256=m.sha(b'in-memory bridge fixture'),
             counts='{' + ', '.join(k + '=' + str(v) for k, v in sorted(m.EXPECTED_COUNTS.items())) + '}',
             canonical_classes='17241',
             changed_classes='[com/android/systemui/statusbar/pipeline/shared/ui/composable/StatusBarRootKt.smali]',
             exact_one_reference_only='true', old=m.OLD_CALL, new=m.NEW_CALL,
             registers_opcodes_instruction_lengths_tries_debug_preserved='true',
             apk_modified='false', device_operations='false', runtime_tested='false')
    r.update(changes)
    return ('\n'.join(k + '=' + v for k, v in r.items()) + '\n').encode()


def main():
    good = fixture()
    check('exact_reviewed_audit_digest_matches', lambda: m.verify_audit_digest(good, m.sha(good)))
    rejects('arbitrary_audit_digest_rejected', lambda: m.verify_audit_digest(good, '0'*64))
    rejects('audit_tampering_rejected_by_digest', lambda: m.verify_audit_digest(good + b'x', m.sha(good)))
    rejects('malformed_expected_audit_digest_rejected', lambda: m.verify_audit_digest(good, 'not-a-sha'))
    check('actual_frozen_producer_source_measured', lambda: m.verify_producer_source())
    with tempfile.TemporaryDirectory(prefix='scoped-producer-negative-', dir=ROOT) as td:
        wrong = Path(td)/'not-the-producer.java'
        wrong.write_text('inert wrong source fixture')
        rejects('wrong_producer_source_rejected', lambda: m.verify_producer_source(wrong))
    check('producer_schema_parser_accepts_in_memory_shape', lambda: m.parse_retarget_audit(good))
    for name, raw in [
        ('duplicate_field', good + b'output_sha256=' + b'0'*64 + b'\n'),
        ('unknown_field', good + b'unreviewed_change=true\n'),
        ('missing_field', b'\n'.join(line for line in good.splitlines() if not line.startswith(b'old='))),
        ('not_exact_one_reference', fixture(exact_one_reference_only='false')),
        ('extra_changed_class', fixture(changed_classes='[Root.smali, Keyguard.smali]')),
        ('wrong_baseline_count', fixture(counts=fixture().decode().split('counts=')[1].splitlines()[0].replace('methods=45558', 'methods=45559'))),
        ('duplicate_count', fixture(counts='{classes=17241, classes=17241}')),
        ('malformed_count', fixture(counts='{classes}')),
        ('wrong_old_abi', fixture(old=m.OLD_CALL + 'I')),
        ('wrong_bridge_abi', fixture(new=m.NEW_CALL + 'I')),
        ('false_preservation', fixture(registers_opcodes_instruction_lengths_tries_debug_preserved='false')),
        ('malformed_hash', fixture(output_sha256='not-a-hash')),
        ('unexpected_device_operation', fixture(device_operations='true')),
        ('oversized_audit', good + b'x'*16384),
    ]:
        rejects(name, lambda raw=raw: m.parse_retarget_audit(raw))
    base = ROOT.parents[1] / 'nx-systemui' / 'SystemUI-android17.apk'
    with zipfile.ZipFile(base) as z:
        original = z.read('classes2.dex')
    parsed = m.parse_retarget_audit(good)
    # This validates bindings only; invalid-Dex fixture must still fail the builder's DEX gate.
    check('in_memory_hash_bindings_match', lambda: m.bind_retarget_audit(original,
          b'in-memory invalid-Dex fixture', b'in-memory bridge fixture', good))
    rejects('invalid_fixture_is_not_valid_dex', lambda: m.dex_info(b'in-memory invalid-Dex fixture'))
    rejects('wrong_original_hash', lambda: m.bind_retarget_audit(original + b'x',
            b'in-memory invalid-Dex fixture', b'in-memory bridge fixture', good))
    rejects('wrong_audit_source_hash', lambda: m.bind_retarget_audit(original,
            b'in-memory invalid-Dex fixture', b'in-memory bridge fixture', fixture(source_sha256='0'*64)))
    rejects('patched_dex_hash_mismatch', lambda: m.bind_retarget_audit(original,
            b'wrong patch', b'in-memory bridge fixture', good))
    rejects('bridge_hash_mismatch', lambda: m.bind_retarget_audit(original,
            b'in-memory invalid-Dex fixture', b'wrong bridge', good))
    rejects('unchanged_dex_cannot_claim_retarget', lambda: m.bind_retarget_audit(original,
            original, b'in-memory bridge fixture', fixture(output_sha256=m.sha(original))))
    assert m.sha((ROOT/'patch_systemui.py').read_bytes()) == '1719f9c70af29f7698b8167113e7a13b9ad8bc33f3e930d6040691143c9216e9'
    checks.append('v1_remains_frozen')
    report = {'checks_passed': len(checks), 'checks': checks,
              'synthetic_fixtures_in_memory_only': True, 'success_audit_produced': False,
              'apk_packaging_executed': False, 'device_operations': False,
              'scoped_packager_sha256': m.sha((ROOT/'patch_systemui_scoped.py').read_bytes())}
    (ROOT/'scoped-self-check-result.json').write_text(json.dumps(report, indent=2)+'\n')
    print(json.dumps(report, indent=2))


if __name__ == '__main__':
    main()

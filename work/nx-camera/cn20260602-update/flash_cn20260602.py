"""Guarded OS-only NX1 update. No erase, format, NV/firmware write, or auto-reboot.

Root prepares an immutable reviewed manifest, obtains a fresh native fastbootd
snapshot-none reading, returns to the bound OEM bootloader, and executes once.
Any failure leaves the mode unchanged for inspection; there are no retries.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import time

ROOT = Path(__file__).resolve().parent
FB = '/Users/minthanhtut/Library/Android/sdk/platform-tools/fastboot'
SERIAL = 'TLF2608A000083'
BOOTLOADER = 'yk313_k69v1_64-7a8d5229012-20260602155916-20260602161027'
PRODUCT = 'yk313_k69v1_64'
ORDER = ('super', 'boot_a', 'vendor_boot_a', 'init_boot_a', 'dtbo_a',
         'vbmeta_system_a', 'vbmeta_vendor_a', 'vbmeta_a')
SIZES = dict(zip(ORDER, (9663676416, 67108864, 67108864, 8388608,
                         8388608, 8388608, 8388608, 8388608)))


def need(condition, reason):
    if not condition:
        raise RuntimeError(reason)


def digest(path):
    result = hashlib.sha256()
    with path.open('rb') as stream:
        for data in iter(lambda: stream.read(8 * 1024**2), b''):
            result.update(data)
    return result.hexdigest()


def stamp(path):
    st = path.stat()
    return [st.st_dev, st.st_ino, st.st_size, st.st_mtime_ns, st.st_ctime_ns]


def command(args, timeout=12):
    p = subprocess.run([FB, '-s', SERIAL, *args], capture_output=True,
                       text=True, timeout=timeout)
    output = p.stdout + p.stderr
    need(p.returncode == 0 and not re.search(r'FAILED|(?:^|\n)(?:fastboot: )?error:', output, re.I),
         'Fastboot failed: ' + ' '.join(args) + '\n' + output)
    return output


def query(key):
    output = command(['getvar', key])
    match = re.search('^' + re.escape(key) + r':\s*(\S+)\s*$', output, re.M)
    need(match is not None, 'Missing exact Fastboot variable: ' + key)
    return match.group(1)


def bind_target():
    devices = subprocess.run([FB, 'devices'], capture_output=True, text=True, timeout=10)
    need(devices.returncode == 0 and devices.stdout.split() == [SERIAL, 'fastboot'],
         'Require exactly the bound NX1 in Fastboot')
    expected = {'serialno': SERIAL, 'product': PRODUCT, 'version-bootloader': BOOTLOADER,
                'unlocked': 'yes', 'secure': 'no', 'is-userspace': 'no',
                'current-slot': 'a', 'slot-count': '2'}
    actual = {key: query(key) for key in expected}
    need(actual == expected, 'Target identity or OEM mode differs')
    for name, size in SIZES.items():
        need(int(query('partition-size:' + name), 16) == size,
             'Target geometry differs: ' + name)
    need(int(query('max-download-size'), 0) >= 128 * 1024**2, 'Download buffer too small')
    return actual


def prepare():
    directory = ROOT / 'final-images'
    review_path = directory / 'independent-review.json'
    report = json.loads(review_path.read_text())
    need(report['all_checks_pass'] and report['offline_artifact_gate_pass'],
         'Independent artifact review did not pass')
    proof = json.loads((directory / 'derivation-proof.json').read_text())
    expected = {'super': report['derived_super_sha256']}
    expected.update({name: row['sha256'] for name, row in proof['static_images'].items()})
    need(set(expected) == set(ORDER), 'Artifact write allowlist differs')
    images = {}
    for name in ORDER:
        path = directory / (name + '.img')
        before = stamp(path)
        need(path.is_file() and not path.is_symlink() and before[2] == SIZES[name],
             'Invalid image size/path: ' + name)
        need(digest(path) == expected[name] and stamp(path) == before,
             'Reviewed image changed: ' + name)
        images[name] = {'path': str(path), 'bytes': SIZES[name],
                        'sha256': expected[name], 'stamp': before}
    manifest = {'schema': 'nx1-june-os-only-write-v1', 'created_unix': time.time(),
                'serial': SERIAL, 'product': PRODUCT, 'bootloader': BOOTLOADER,
                'review_sha256': digest(review_path), 'images': images,
                'write_order': list(ORDER), 'format_or_erase': False,
                'lowlevel_firmware_or_NV_written': False, 'auto_reboot': False,
                'writer_sha256': digest(Path(__file__))}
    target = ROOT / 'write-plan.json'
    need(not target.exists(), 'Existing write plan must not be replaced')
    target.write_text(json.dumps(manifest, indent=2) + '\n')
    print('Prepared plan SHA256 ' + digest(target), flush=True)


def execute(plan_sha):
    plan_path = ROOT / 'write-plan.json'
    need(digest(plan_path) == plan_sha, 'Write-plan digest differs')
    plan = json.loads(plan_path.read_text())
    need(plan['writer_sha256'] == digest(Path(__file__)), 'Reviewed writer changed')
    need(plan['write_order'] == list(ORDER) and set(plan['images']) == set(ORDER),
         'Write allowlist differs')
    receipt = ROOT / 'flash-result.json'
    need(not receipt.exists(), 'An execution receipt already exists; no implicit retry')
    proof = json.loads((ROOT / 'snapshot-none-proof.json').read_text())
    need(proof.get('serial') == SERIAL and proof.get('snapshot_update_status') == 'none'
         and proof.get('native_fastbootd_confirmed') is True
         and proof.get('returned_to_bound_OEM_fastboot') is True
         and 0 <= time.time() - proof['captured_unix'] <= 900,
         'Fresh native snapshot-none/return-to-OEM evidence required')
    need(digest(ROOT / 'final-images/independent-review.json') == plan['review_sha256'],
         'Artifact review changed')
    for name in ORDER:
        row = plan['images'][name]
        path = Path(row['path'])
        need(not path.is_symlink() and stamp(path) == row['stamp']
             and row['bytes'] == SIZES[name] and digest(path) == row['sha256'],
             'Prepared image no longer matches: ' + name)
    identity = bind_target()
    state = {'success': False, 'started_unix': time.time(), 'identity': identity,
             'manifest_sha256': plan_sha, 'snapshot_proof': proof, 'completed': [],
             'erase_or_format_sent': False, 'normal_boot_requested': False,
             'lowlevel_NV_GPT_FRP_written': False}

    def checkpoint():
        receipt.write_text(json.dumps(state, indent=2) + '\n')

    checkpoint()
    try:
        for name in ORDER:
            row = plan['images'][name]
            path = Path(row['path'])
            need(stamp(path) == row['stamp'], 'Image changed before write: ' + name)
            need(query('serialno') == SERIAL and query('is-userspace') == 'no',
                 'Target connection or mode changed')
            args = (['-S', '128M'] if name == 'super' else []) + ['flash', name, str(path)]
            log = ROOT / ('flash-' + name + '.log')
            need(not log.exists(), 'Existing command log; stop without retry')
            print('Writing ' + name, flush=True)
            with log.open('x') as output:
                process = subprocess.Popen([FB, '-s', SERIAL, *args], stdout=output,
                                           stderr=subprocess.STDOUT, text=True)
                try:
                    rc = process.wait(timeout=1800 if name == 'super' else 180)
                except BaseException:
                    process.kill()
                    process.wait()
                    raise
            text = log.read_text()
            need(rc == 0 and 'FAILED' not in text and not re.search(r'(?:^|\n)(?:fastboot: )?error:', text, re.I),
                 'Write failed; no retry or reboot: ' + name)
            need(stamp(path) == row['stamp'], 'Image changed during write: ' + name)
            state['completed'].append(name)
            checkpoint()
            print('Completed ' + name, flush=True)
        state.update(success=True, finished_unix=time.time(),
                     note='Eight OS images written; left in OEM Fastboot for root verification')
    except BaseException as error:
        state['error'] = str(error) or type(error).__name__
        raise
    finally:
        checkpoint()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument('--prepare', action='store_true')
    group.add_argument('--execute-plan-sha256')
    args = parser.parse_args()
    if args.prepare:
        prepare()
    else:
        execute(args.execute_plan_sha256)

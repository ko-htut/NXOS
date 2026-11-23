"""One reviewed recovery using a bounded super prefix; never reboot or erase.

The first attempt/receipt is retained. This uses a different, independently
validated sparse representation: all required bytes RAW, no unallocated tail.
"""
import argparse
import importlib.util
import json
from pathlib import Path
import re
import struct
import subprocess
import time

ROOT = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location('reviewed_writer', ROOT / 'flash_cn20260602.py')
w = importlib.util.module_from_spec(spec)
spec.loader.exec_module(w)
DIRECTORY = ROOT / 'prefix-recovery'
PREFIX = 2433130496
SPARSE_SHA = '6ad813ab05080eb88eeb1c0cbe07b768df18a4882b95961656ff60f17b84fdbf'
PLAN_SHA = '3c429d80925351f7ecb6d13857d154d47606673ed9d51bffaa6f85419044e2bb'


def validate_prefix(path, canonical):
    """Third parser: compare every RAW byte; reject all skipped/fill ranges."""
    pos = 0
    with path.open('rb') as sparse, canonical.open('rb') as raw:
        h = sparse.read(28)
        w.need(len(h) == 28, 'Sparse header truncated')
        magic, major, minor, hs, cs, bs, blocks, count, crc = struct.unpack('<IHHHHIIII', h)
        w.need((magic, major, minor, hs, cs, bs, crc) ==
               (0xed26ff3a, 1, 0, 28, 12, 4096, 0), 'Sparse header differs')
        w.need(blocks * bs == PREFIX and PREFIX < 2**32 and count == 77,
               'Encoded write span/count differs')
        for i in range(count):
            h = sparse.read(12)
            w.need(len(h) == 12, 'Chunk header truncated')
            kind, reserved, blocks, size = struct.unpack('<HHII', h)
            length = blocks * bs
            w.need(kind == 0xcac1 and reserved == 0 and 0 < length <= 32 * 1024**2
                   and size == length + 12 and pos + length <= PREFIX,
                   'Only bounded contiguous RAW chunks are allowed')
            left = length
            while left:
                data = sparse.read(min(8 * 1024**2, left))
                w.need(data and data == raw.read(len(data)), 'Sparse RAW data differs')
                pos += len(data)
                left -= len(data)
        w.need(pos == PREFIX and sparse.read(1) == b'', 'Sparse coverage/EOF differs')


def prepare():
    w.need(not DIRECTORY.exists(), 'Recovery directory already exists; no replacement')
    w.need(w.digest(ROOT / 'write-plan.json') == PLAN_SHA, 'Original plan changed')
    old = json.loads((ROOT / 'write-plan.json').read_text())
    w.need(old['writer_sha256'] == w.digest(ROOT / 'flash_cn20260602.py'), 'Old writer changed')
    failed = json.loads((ROOT / 'flash-result.json').read_text())
    w.need(not failed['success'] and failed['completed'] == []
           and failed.get('error', '').endswith('super') and not failed['normal_boot_requested'],
           'Failure state differs; requires a new review')
    report_path = ROOT / 'recovery-sparse/prefix-independent-validation.json'
    report = json.loads(report_path.read_text())
    w.need(report['validation_pass'] and report['no_allocated_holes']
           and report['all_7_allocated_LP_images_covered_RAW'], 'Prefix independent gate failed')
    sparse = ROOT / 'recovery-sparse/super-required-prefix-only.sparse.img'
    w.need(not sparse.is_symlink() and w.digest(sparse) == SPARSE_SHA
           and report['sparse_sha256'] == SPARSE_SHA, 'Sparse representation digest differs')
    canonical = Path(old['images']['super']['path'])
    w.need(w.digest(canonical) == old['images']['super']['sha256'], 'Canonical full super changed')
    validate_prefix(sparse, canonical)
    images = {}
    for name in w.ORDER:
        row = old['images'][name]
        path = sparse if name == 'super' else Path(row['path'])
        sha = SPARSE_SHA if name == 'super' else row['sha256']
        w.need(not path.is_symlink() and w.digest(path) == sha, 'Input changed: ' + name)
        images[name] = {'path': str(path), 'sha256': sha, 'stamp': w.stamp(path)}
    DIRECTORY.mkdir()
    plan = {'source_plan_sha256': PLAN_SHA, 'source_failure_receipt_sha256': w.digest(ROOT / 'flash-result.json'),
            'writer_sha256': w.digest(Path(__file__)), 'original_writer_sha256': old['writer_sha256'],
            'independent_prefix_report_sha256': w.digest(report_path),
            'physical_super_bytes': 9663676416, 'encoded_super_write_span': PREFIX,
            'super_file_is_android_sparse': True, 'allocated_OS_data_modified': False,
            'unallocated_tail_written': False, 'images': images, 'order': list(w.ORDER),
            'format_or_erase': False, 'automatic_retry_or_reboot': False}
    target = DIRECTORY / 'write-plan.json'
    target.write_text(json.dumps(plan, indent=2) + '\n')
    print('Recovery plan SHA256 ' + w.digest(target), flush=True)


def execute(expected_sha):
    path = DIRECTORY / 'write-plan.json'
    w.need(w.digest(path) == expected_sha, 'Recovery plan digest differs')
    plan = json.loads(path.read_text())
    w.need(plan['writer_sha256'] == w.digest(Path(__file__))
           and plan['original_writer_sha256'] == w.digest(ROOT / 'flash_cn20260602.py'),
           'Reviewed writer code changed')
    w.need(plan['order'] == list(w.ORDER) and set(plan['images']) == set(w.ORDER), 'Allowlist differs')
    w.need(w.digest(ROOT / 'flash-result.json') == plan['source_failure_receipt_sha256'],
           'First failure receipt changed')
    w.need(w.digest(ROOT / 'recovery-sparse/prefix-independent-validation.json') ==
           plan['independent_prefix_report_sha256'], 'Prefix review changed')
    proof = json.loads((ROOT / 'snapshot-none-proof.json').read_text())
    w.need(proof['serial'] == w.SERIAL and proof['snapshot_update_status'] == 'none'
           and proof['native_fastbootd_confirmed'] and proof['returned_to_bound_OEM_fastboot']
           and 0 <= time.time() - proof['captured_unix'] <= 1800,
           'Snapshot-none proof outside bound recovery session')
    receipt = DIRECTORY / 'receipt.json'
    w.need(not receipt.exists(), 'Recovery execution already attempted; no retry')
    for name, row in plan['images'].items():
        image = Path(row['path'])
        w.need(not image.is_symlink() and w.stamp(image) == row['stamp']
               and w.digest(image) == row['sha256'], 'Prepared recovery input changed: ' + name)
    state = {'success': False, 'started_unix': time.time(), 'identity': w.bind_target(),
             'plan_sha256': expected_sha, 'completed': [], 'erase_or_format_sent': False,
             'lowlevel_NV_GPT_FRP_written': False, 'normal_boot_requested': False}

    def checkpoint():
        receipt.write_text(json.dumps(state, indent=2) + '\n')

    checkpoint()
    try:
        for name in w.ORDER:
            row = plan['images'][name]
            image = Path(row['path'])
            w.need(w.stamp(image) == row['stamp'], 'Recovery image changed')
            w.need(w.query('serialno') == w.SERIAL and w.query('is-userspace') == 'no',
                   'Bound target changed')
            args = (['-S', '128M'] if name == 'super' else []) + ['flash', name, str(image)]
            log = DIRECTORY / ('flash-' + name + '.log')
            print('Writing ' + name + (' (verified required prefix only)' if name == 'super' else ''), flush=True)
            with log.open('x') as output:
                process = subprocess.Popen([w.FB, '-s', w.SERIAL, *args], stdout=output,
                                           stderr=subprocess.STDOUT, text=True)
                try:
                    rc = process.wait(timeout=900 if name == 'super' else 180)
                except BaseException:
                    process.kill()
                    process.wait()
                    raise
            text = log.read_text()
            w.need(rc == 0 and not re.search(r'FAILED|(?:^|\n)(?:fastboot: )?error:', text, re.I),
                   'Recovery write failed; no retry or reboot: ' + name)
            w.need(w.stamp(image) == row['stamp'], 'Image changed during recovery write')
            state['completed'].append(name)
            checkpoint()
            print('Completed ' + name, flush=True)
        state.update(success=True, finished_unix=time.time(), left_in_OEM_Fastboot=True)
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
    prepare() if args.prepare else execute(args.execute_plan_sha256)

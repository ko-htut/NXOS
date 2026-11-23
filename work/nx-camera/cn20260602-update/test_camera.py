"""Run the normal-permission Camera2 test on this updated NX1 only."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import time

ROOT = Path(__file__).resolve().parent
ADB = '/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'
APK = ROOT.parents[2] / 'outputs/nx-camera-repair/NX1-Camera-Diagnostic.apk'
APK_SHA = 'e41a332de445a469a100e46c459d76fa8120b1fa4b07e5e473733e4e79589918'
PACKAGE = 'dev.nx1.cameradiag'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', required=True)
    parser.add_argument('--scope', choices=['china', 'aosp'], required=True)
    args = parser.parse_args()

    def call(*command, timeout=30, check=True):
        result = subprocess.run([ADB, '-s', args.target, *command], capture_output=True, timeout=timeout)
        if check and result.returncode:
            raise RuntimeError(result.stderr.decode(errors='replace'))
        return result

    def text(*command):
        return call(*command).stdout.decode().strip()

    assert text('shell', 'getprop', 'ro.serialno') == 'TLF2608A000083'
    sdk = text('shell', 'getprop', 'ro.build.version.sdk')
    assert sdk == ('35' if args.scope == 'china' else '37')
    vendor = text('shell', 'getprop', 'ro.vendor.build.fingerprint')
    assert '2025_20260602:' in vendor, vendor
    assert hashlib.sha256(APK.read_bytes()).hexdigest() == APK_SHA
    out = ROOT / ('camera-' + args.scope)
    out.mkdir(exist_ok=True)
    identity = {'target': args.target, 'serial': 'TLF2608A000083', 'sdk': sdk,
                'fingerprint': text('shell', 'getprop', 'ro.build.fingerprint'),
                'vendor_fingerprint': vendor, 'captured_unix': time.time()}
    (out / 'identity.json').write_text(json.dumps(identity, indent=2) + '\n')
    (out / 'camera-before.txt').write_bytes(call('shell', 'dumpsys', 'media.camera').stdout)
    call('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
    call('shell', 'wm', 'dismiss-keyguard', check=False)
    install = call('install', '-r', '-g', str(APK), timeout=90)
    (out / 'install.txt').write_bytes(install.stdout + install.stderr)
    assert b'Success' in install.stdout
    call('shell', 'pm', 'grant', PACKAGE, 'android.permission.CAMERA')
    summary = {'identity': identity, 'tests': {}}
    try:
        for lens in ['back', 'front']:
            call('shell', 'am', 'force-stop', PACKAGE)
            launch = call('shell', 'am', 'start', '-W', '-n', PACKAGE + '/.MainActivity', '--es', 'lens', lens)
            (out / (lens + '-launch.txt')).write_bytes(launch.stdout + launch.stderr)
            result = None
            for _ in range(26):
                raw = call('exec-out', 'run-as', PACKAGE, 'cat', 'files/result.json', check=False)
                if raw.returncode == 0 and raw.stdout.strip():
                    try:
                        result = json.loads(raw.stdout)
                    except json.JSONDecodeError:
                        # exec-out can report local success while remote cat
                        # still reports a missing result. Poll for valid JSON.
                        pass
                    else:
                        break
                time.sleep(1)
            if result is None:
                raise RuntimeError('Camera test produced no result: ' + lens)
            (out / (lens + '.json')).write_text(json.dumps(result, indent=2) + '\n')
            summary['tests'][lens] = {key: result.get(key) for key in [
                'status', 'pass', 'error', 'requested_lens', 'selected_camera_id', 'selected_lens_facing',
                'camera_count', 'preview_completed_frames', 'preview_sensor_timestamps_strictly_increasing',
                'jpeg_bytes', 'decoded_width', 'decoded_height', 'sample_bitmap_decoded',
                'sample_min_luma', 'sample_max_luma', 'sample_nonuniform', 'duration_ms']}
            print(lens, json.dumps(summary['tests'][lens]), flush=True)
    finally:
        call('shell', 'am', 'force-stop', PACKAGE, check=False)
        call('shell', 'input', 'keyevent', 'KEYCODE_HOME', check=False)
        (out / 'camera-after.txt').write_bytes(call('shell', 'dumpsys', 'media.camera').stdout)
        (out / 'summary.json').write_text(json.dumps(summary, indent=2) + '\n')


if __name__ == '__main__':
    main()

"""Test copied OEM libraries in a normal, permission-free app on the bound NX1."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import time

ADB = '/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apk', required=True)
    parser.add_argument('--sha256', required=True)
    parser.add_argument('--target', default='192.168.1.82:35467')
    parser.add_argument('--mode', choices=['direct', 'owner-first'], default='direct')
    parser.add_argument('--name', required=True)
    parser.add_argument('--install', action='store_true')
    parser.add_argument('--libraries', nargs='+',
                        default=['bcr', 'bcgbsnap', 'crfaceV4', 'gmgl', 'bcco', 'glf'])
    args = parser.parse_args()

    def call(*command, timeout=20):
        result = subprocess.run([ADB, '-s', args.target, *command],
                                capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=timeout)
        return {'rc': result.returncode, 'out': result.stdout.strip(), 'err': result.stderr.strip()}

    assert call('shell', 'getprop', 'ro.serialno')['out'] == 'TLF2608A000083'
    assert call('shell', 'getprop', 'ro.build.version.sdk')['out'] == '37'
    apk = Path(args.apk).resolve()
    assert hashlib.sha256(apk.read_bytes()).hexdigest() == args.sha256
    directory = Path(__file__).resolve().parent / ('engine-probe-' + args.name)
    directory.mkdir(exist_ok=False)
    report = {'time': time.time(), 'target': args.target, 'mode': args.mode,
              'apk_sha256': args.sha256, 'libraries': {}}
    if args.install:
        report['install'] = call('install', '-r', str(apk), timeout=90)
        print('INSTALL', report['install'], flush=True)
        assert 'Success' in report['install']['out']
    for library in args.libraries:
        assert library in ['bcr', 'bcgbsnap', 'crfaceV4', 'gmgl', 'bcco', 'glf']
        call('shell', 'am', 'force-stop', 'dev.nx1.engineprobe')
        started_ms = int(time.time() * 1000)
        item = {'launch': call('shell', 'am', 'start', '-W', '-n',
                              'dev.nx1.engineprobe/.MainActivity',
                              '--es', 'library', library, '--es', 'mode', args.mode)}
        latest = None
        deadline = time.monotonic() + 10
        while time.monotonic() < deadline:
            output = call('exec-out', 'run-as', 'dev.nx1.engineprobe', 'cat', 'files/result.json')
            try:
                candidate = json.loads(output['out'])
                if (candidate.get('selection') == library and candidate.get('mode') == args.mode
                        and candidate.get('started_unix_ms', 0) >= started_ms - 1000):
                    latest = candidate
                    if candidate.get('completed') or candidate.get('fatal_java_error'):
                        break
            except (ValueError, TypeError):
                pass
            time.sleep(.25)
        item['probe_result'] = latest
        if latest and str(latest.get('pid', '')).isdigit():
            log = call('shell', 'logcat', '-d', '-b', 'main', '-b', 'system',
                       '--pid=' + str(latest['pid']))
            (directory / (library + '-log.txt')).write_text(log['out'] + '\n')
        item['pid_after'] = call('shell', 'pidof', 'dev.nx1.engineprobe')
        (directory / (library + '.json')).write_text(json.dumps(item, indent=2) + '\n')
        report['libraries'][library] = item
        attempts = latest.get('attempts', []) if latest else []
        print(library, json.dumps({
            'phase': latest.get('phase') if latest else 'no fresh result',
            'loaded': attempts[-1].get('load_succeeded') if attempts else None,
            'file_hash_match': attempts[-1].get('actual_file_matches_verified_source') if attempts else None,
            'error': attempts[-1].get('error_message') if attempts else None,
        }), flush=True)
        (directory / 'result.json').write_text(json.dumps(report, indent=2) + '\n')
    call('shell', 'am', 'force-stop', 'dev.nx1.engineprobe')
    call('shell', 'input', 'keyevent', 'KEYCODE_HOME')


if __name__ == '__main__':
    main()

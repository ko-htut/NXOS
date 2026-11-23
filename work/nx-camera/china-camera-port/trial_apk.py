"""Bounded normal-user-app trial on the updated NX1; no OS modifications."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent
ADB = '/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apk', type=Path, required=True)
    parser.add_argument('--sha256', required=True)
    parser.add_argument('--name', required=True)
    parser.add_argument('--target', default='192.168.1.82:35467')
    args = parser.parse_args()

    def call(*command, timeout=30):
        p = subprocess.run([ADB, '-s', args.target, *command], capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=timeout)
        return {'rc': p.returncode, 'out': p.stdout.strip(), 'err': p.stderr.strip()}

    assert call('shell', 'getprop', 'ro.serialno')['out'] == 'TLF2608A000083'
    assert call('shell', 'getprop', 'ro.build.version.sdk')['out'] == '37'
    assert hashlib.sha256(args.apk.read_bytes()).hexdigest() == args.sha256
    directory = ROOT / ('device-' + args.name)
    directory.mkdir(exist_ok=False)
    report = {'time': time.time(), 'target': args.target, 'APK_SHA256': args.sha256,
              'install': call('install', '-r', str(args.apk.resolve()), timeout=90)}
    print('Install', report['install'], flush=True)
    assert 'Success' in report['install']['out']
    call('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
    call('shell', 'wm', 'dismiss-keyguard')
    call('shell', 'am', 'force-stop', 'com.mediatek.camera')
    report['launch'] = call('shell', 'am', 'start', '-W', '-n', 'com.mediatek.camera/.CameraLauncher')
    time.sleep(3)
    report['pid'] = call('shell', 'pidof', 'com.mediatek.camera')
    pid = report['pid']['out']
    if pid.isdigit():
        full = call('shell', 'logcat', '-d', '-b', 'main', '-b', 'system', '--pid=' + pid, timeout=30)
        (directory / 'full-scoped-launch-log.txt').write_text(full['out'] + '\n')
        report['scoped_log_result'] = {'rc': full['rc'], 'err': full['err'], 'file': 'full-scoped-launch-log.txt'}
    report['camera'] = call('shell', 'dumpsys', 'media.camera')
    report['crash'] = call('shell', 'logcat', '-d', '-b', 'crash', '-t', '240')
    report['ui_dump'] = call('shell', 'uiautomator', 'dump', '/sdcard/nx-cn-oem-camera.xml')
    report['ui_xml'] = call('exec-out', 'cat', '/sdcard/nx-cn-oem-camera.xml')
    (directory / 'startup-ui.json').write_text(json.dumps(report, indent=2) + '\n')
    print('Launch', report['launch'], 'PID', report['pid'], flush=True)
    print('Active', report['camera']['out'].split('Active Camera Clients:', 1)[-1][:650], flush=True)
    try:
        for node in ET.fromstring(report['ui_xml']['out']).iter('node'):
            label = node.attrib.get('text') or node.attrib.get('content-desc')
            if label:
                print(node.attrib.get('package'), label, node.attrib.get('clickable'), node.attrib.get('bounds'), flush=True)
    except ET.ParseError:
        pass
    lines = report['crash']['out'].splitlines()
    starts = [i for i, line in enumerate(lines) if 'Process: com.mediatek.camera' in line]
    if starts:
        i = starts[-1]
        print('Latest OEM fatal (compare timestamps with this trial):\n' + '\n'.join(lines[max(0, i - 2):i + 38]), flush=True)


if __name__ == '__main__':
    main()

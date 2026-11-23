from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent
ADB = '/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'
TARGET = '192.168.1.82:35467'


def call(*args, timeout=20):
    p = subprocess.run([ADB, '-s', TARGET, *args], capture_output=True, timeout=timeout)
    if p.returncode:
        raise RuntimeError(p.stderr.decode(errors='replace'))
    return p.stdout


def verify():
    assert call('shell', 'getprop', 'ro.serialno').decode().strip() == 'TLF2608A000083'
    assert call('shell', 'getprop', 'ro.build.version.sdk').decode().strip() == '37'


def wake():
    call('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
    time.sleep(.3)
    call('shell', 'wm', 'dismiss-keyguard')


def ui(name):
    call('shell', 'uiautomator', 'dump', '/sdcard/nx-home-qa.xml', timeout=25)
    raw = call('exec-out', 'cat', '/sdcard/nx-home-qa.xml')
    (ROOT / (name + '.xml')).write_bytes(raw)
    return ET.fromstring(raw)


def label(node):
    return node.attrib.get('content-desc') or node.attrib.get('text', '')


def bounds_for(name, snapshot):
    candidates = {n.attrib['bounds'] for n in snapshot.iter('node')
                  if n.attrib.get('clickable') == 'true'
                  and label(n).splitlines()
                  and all(line == name for line in label(n).splitlines())}
    if len(candidates) != 1:
        raise RuntimeError(f'Expected one visible clickable {name!r}; got {candidates}')
    x1, y1, x2, y2 = map(int, re.findall(r'\d+', candidates.pop()))
    return str((x1 + x2) // 2), str((y1 + y2) // 2)


def tap(name, snapshot):
    call('shell', 'input', 'tap', *bounds_for(name, snapshot))
    time.sleep(.4)


def hold(name, snapshot):
    x, y = bounds_for(name, snapshot)
    call('shell', 'input', 'swipe', x, y, x, y, '700')
    time.sleep(.4)


def wait_for(name, artifact):
    for i in range(4):
        snapshot = ui(f'{artifact}-{i}')
        try:
            bounds_for(name, snapshot)
            return snapshot
        except RuntimeError:
            time.sleep(.3)
    raise RuntimeError(f'Visible control never appeared: {name}')


def screenshot(name):
    raw = call('exec-out', 'screencap', '-p')
    assert raw.startswith(b'\x89PNG')
    (ROOT / (name + '.png')).write_bytes(raw)

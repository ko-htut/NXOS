"""Bounded Bonjour discovery for this NX1; does not change phone state."""
import json
import re
import socket
import subprocess
from pathlib import Path

ADB = '/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'
SERIAL = 'TLF2608A000083'


def bounded(args, timeout):
    try:
        result = subprocess.run(args, capture_output=True, timeout=timeout)
        return (result.stdout + result.stderr).decode(errors='replace')
    except subprocess.TimeoutExpired as error:
        return ((error.stdout or b'') + (error.stderr or b'')).decode(errors='replace')


def main():
    devices = bounded([ADB, 'devices', '-l'], 5)
    candidates = []
    for line in devices.splitlines():
        parts = line.split()
        if len(parts) > 1 and parts[1] == 'device' and parts[0] == SERIAL:
            candidates.append(SERIAL)
    browse = bounded(['dns-sd', '-B', '_adb-tls-connect._tcp', 'local.'], 4)
    names = sorted(set(re.findall(r'\b(adb-' + re.escape(SERIAL) + r'-\S+)\s*$', browse, re.M)))
    for name in names[:4]:
        lookup = bounded(['dns-sd', '-L', name, '_adb-tls-connect._tcp', 'local.'], 4)
        match = re.search(r'can be reached at (\S+\.):([0-9]+)', lookup)
        if not match:
            continue
        host, port = match.groups()
        for answer in socket.getaddrinfo(host, int(port), socket.AF_INET, socket.SOCK_STREAM):
            endpoint = answer[4][0] + ':' + port
            if endpoint not in candidates:
                candidates.append(endpoint)
    verified = []
    for target in candidates:
        if target != SERIAL:
            bounded([ADB, 'connect', target], 5)
        identity = bounded([ADB, '-s', target, 'shell', 'getprop', 'ro.serialno'], 5).strip()
        if identity != SERIAL:
            continue
        fingerprint = bounded([ADB, '-s', target, 'shell', 'getprop', 'ro.build.fingerprint'], 5).strip()
        sdk = bounded([ADB, '-s', target, 'shell', 'getprop', 'ro.build.version.sdk'], 5).strip()
        verified.append({'target': target, 'serial': identity, 'sdk': sdk, 'fingerprint': fingerprint})
    (Path(__file__).parent / 'discovered-phone.json').write_text(json.dumps(verified, indent=2) + '\n')
    print(json.dumps(verified, indent=2))


if __name__ == '__main__':
    main()

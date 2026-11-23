from pathlib import Path
import json
import os
import socket
import subprocess

ROOT = Path(__file__).resolve().parent
SDK = Path('/Users/minthanhtut/Library/Android/sdk')
AVD = 'NX_SystemUI_Test'

for port in (5562, 5563):
    with socket.socket() as test:
        if test.connect_ex(('127.0.0.1', port)) == 0:
            raise SystemExit(f'Port {port} already in use; do not start another instance')

environment = os.environ.copy()
environment['ANDROID_AVD_HOME'] = str(ROOT / 'avd-home')
environment['ANDROID_USER_HOME'] = str(ROOT / 'android-home')
command = [str(SDK / 'emulator/emulator'), '-avd', AVD, '-port', '5562',
           '-no-window', '-no-audio', '-no-snapshot', '-no-boot-anim',
           '-memory', '2048', '-cores', '2', '-gpu', 'swiftshader_indirect']
with (ROOT / 'emulator.log').open('wb') as log:
    process = subprocess.Popen(command, env=environment, stdout=log,
                               stderr=subprocess.STDOUT, start_new_session=True)
(ROOT / 'process.json').write_text(json.dumps(
    {'pid': process.pid, 'serial': 'emulator-5562', 'avd': AVD, 'argv': command},
    indent=2) + '\n')
print(f'Started owned {AVD}, emulator-5562, PID {process.pid}')

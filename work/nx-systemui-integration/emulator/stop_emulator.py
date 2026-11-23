from pathlib import Path
import subprocess

SDK = Path('/Users/minthanhtut/Library/Android/sdk')
base = [str(SDK / 'platform-tools/adb'), '-s', 'emulator-5562']
result = subprocess.run(base + ['emu', 'avd', 'name'], check=True,
                        capture_output=True, text=True, timeout=10)
assert result.stdout.splitlines()[0].strip() == 'NX_SystemUI_Test', 'Unexpected AVD'
subprocess.run(base + ['emu', 'kill'], check=True, timeout=10)
print('Stopped owned NX_SystemUI_Test only')

"""Hot-disable the combined status component, then disable both NX resource RROs.

The inactive SystemUI APK update remains installed. NX Home is retained.
"""
import argparse
from pathlib import Path
import subprocess
import sys


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', required=True, help='Exact current target from adb devices; no cached IP default')
    args = parser.parse_args()
    if not args.target.strip():
        parser.error('--target must be nonempty')
    adb = Path.home() / 'Library/Android/sdk/platform-tools/adb'

    def run(*words):
        return subprocess.run([str(adb), '-s', args.target, *words], check=True,
                              capture_output=True, text=True, timeout=8).stdout.strip()

    if run('shell', 'getprop', 'ro.serialno') != 'TLF2608A000083':
        raise RuntimeError('Wrong phone')
    if run('shell', 'getprop', 'ro.build.id') != 'CP3A.260905.010':
        raise RuntimeError('Wrong OS build')
    if run('shell', 'am', 'get-current-user') != '0':
        raise RuntimeError('This rollback is reviewed for Android user 0 only')
    # Never remove overlays while our durable tuner ownership is still active.
    helper = Path(__file__).with_name('restore-native-status-icons.py')
    subprocess.run([sys.executable, str(helper), '--target', args.target], check=True, timeout=65)
    for key in ('nx_status_tuner_original', 'nx_status_tuner_owned'):
        if run('shell', 'settings', '--user', '0', 'get', 'secure', key) != 'null':
            raise RuntimeError('Tuner journal still present; overlays retained')
    for package in ('dev.nx1.overlay.systemui', 'dev.nx1.overlay.framework.cutout'):
        if package in run('shell', 'cmd', 'overlay', 'list', '--user', '0'):
            run('shell', 'cmd', 'overlay', 'disable', '--user', '0', package)
            if any(line.strip() == '[x] ' + package for line in
                   run('shell', 'cmd', 'overlay', 'list', '--user', '0').splitlines()):
                raise RuntimeError('Overlay disable was not confirmed: ' + package)
            print('Disabled', package)
    print('Combined status is inactive and original status-bar resources are selected.')
    print('NX Home and the inactive SystemUI APK update remain installed.')


if __name__ == '__main__':
    main()

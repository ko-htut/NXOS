"""Hot-disable NX status on the exact NX1 guest, verifying tuner release first.

Requires an explicit currently connected adb serial/service endpoint. A worker
poll may take up to 10 seconds; this helper waits at most 25 seconds plus transport.
It never clears journals or edits icon_blacklist itself.
"""
import argparse
from pathlib import Path
import subprocess
import time

ALLOWED = {'wifi', 'mobile', 'stacked_mobile'}


def verify_target(shell):
    expected = [('ro.serialno', 'TLF2608A000083'), ('ro.build.id', 'CP3A.260905.010')]
    for prop, value in expected:
        if shell('getprop', prop) != value:
            raise RuntimeError('Wrong phone or OS build: ' + prop)
    if shell('am', 'get-current-user') != '0':
        raise RuntimeError('This rollback is reviewed for Android user 0 only')


def get_secure(shell, key):
    value = shell('settings', '--user', '0', 'get', 'secure', key)
    return None if value == 'null' else value


def tokens(value):
    return set(value.split(',')) - {''} if value is not None else set()


def disable_combined(shell, now=time.monotonic, sleep=time.sleep):
    original = get_secure(shell, 'nx_status_tuner_original')
    owned = get_secure(shell, 'nx_status_tuner_owned')
    owned_slots = tokens(owned)
    if not owned_slots <= ALLOWED:
        raise RuntimeError('Unrecognized ownership journal; review before rollback')
    decoded_original = None if original == '@NX:null' else original
    if decoded_original is not None and decoded_original.startswith('@NX:raw:'):
        decoded_original = decoded_original[len('@NX:raw:'):]
    must_release = owned_slots - tokens(decoded_original)
    shell('settings', '--user', '0', 'put', 'secure', 'nx_combined_status_enabled', '0')
    started = now()
    # With no tuner journal, allow the host's 10 second worker to observe hot-disable.
    # A retry may see flag0 before the worker has consumed an earlier write.
    minimum_wait = 10.5 if original is None and owned is None else 0
    while now() - started <= 25:
        feature = get_secure(shell, 'nx_combined_status_enabled')
        original_after = get_secure(shell, 'nx_status_tuner_original')
        owned_after = get_secure(shell, 'nx_status_tuner_owned')
        blacklist = get_secure(shell, 'icon_blacklist')
        if (feature == '0' and original_after is None and owned_after is None
                and not (must_release & tokens(blacklist)) and now() - started >= minimum_wait):
            return
        sleep(0.5)
    raise RuntimeError('Hot-disable did not release its tuner state; no further rollback performed')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', required=True, help='Exact current target from adb devices; no cached IP default')
    parser.add_argument('--remove-update', action='store_true', help='Also remove the SystemUI APK update after verified tuner release')
    args = parser.parse_args()
    if not args.target.strip():
        parser.error('--target must be nonempty')
    adb = str(Path.home() / 'Library/Android/sdk/platform-tools/adb')

    def shell(*words):
        result = subprocess.run([adb, '-s', args.target, 'shell', *words],
                                capture_output=True, text=True, check=True, timeout=8)
        return result.stdout.strip()

    verify_target(shell)
    disable_combined(shell)
    print('Combined status disabled; native tuner ownership released and journals cleared.')
    if args.remove_update:
        path = shell('pm', 'path', 'com.android.systemui')
        if '/data/app/' in path:
            result = shell('pm', 'uninstall-system-updates', 'com.android.systemui')
            lines = [line.strip() for line in result.splitlines() if line.strip()]
            if not lines or lines[-1] != 'Success':
                raise RuntimeError('SystemUI update removal was not confirmed: ' + result)
            print(result)
        else:
            print('SystemUI already uses its original system APK.')
    print('NX1 cutout overlay and NX Home are retained.')


if __name__ == '__main__':
    main()

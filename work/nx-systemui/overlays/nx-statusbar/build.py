from pathlib import Path
import hashlib
import json
import subprocess
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
AUDIT = HERE.parents[1]
SDK = Path('/Users/minthanhtut/Library/Android/sdk')
BIN = SDK / 'build-tools/36.1.0'
BUILD = HERE / 'build'
KEYS = AUDIT / 'aosp-development-signing'
PLATFORM_CERT = 'c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8'


def run(*args):
    return subprocess.run([str(a) for a in args], check=True, capture_output=True, text=True).stdout


def main():
    # Match every target by name against this phone's exact SystemUI resource table.
    target_table = (AUDIT / 'SystemUI-resources.txt').read_text()
    targets = [item.attrib['target'] for item in ET.parse(HERE / 'res/xml/nx_resources.xml').getroot()]
    for target in targets:
        assert ' ' + target + '\n' in target_table, f'Missing actual target: {target}'
    BUILD.mkdir(exist_ok=True)
    run(BIN / 'aapt2', 'compile', '--dir', HERE / 'res', '-o', BUILD / 'resources.zip')
    run(BIN / 'aapt2', 'link', '-o', BUILD / 'unsigned.apk', '--manifest', HERE / 'AndroidManifest.xml',
        '-I', SDK / 'platforms/android-37.0/android.jar', '--auto-add-overlay',
        '--no-resource-deduping', '--no-resource-removal', BUILD / 'resources.zip')
    run(BIN / 'zipalign', '-f', '4', BUILD / 'unsigned.apk', BUILD / 'aligned.apk')
    version = ET.parse(HERE / 'AndroidManifest.xml').getroot().attrib['{http://schemas.android.com/apk/res/android}versionName']
    output = BUILD / f'NX-StatusBar-{version}.apk'
    run(BIN / 'apksigner', 'sign', '--key', KEYS / 'platform.pk8', '--cert', KEYS / 'platform.x509.pem',
        '--out', output, BUILD / 'aligned.apk')
    signature = run(BIN / 'apksigner', 'verify', '--print-certs', output)
    assert PLATFORM_CERT in signature
    manifest = run(BIN / 'aapt2', 'dump', 'badging', output)
    assert 'uses-permission:' not in manifest
    import zipfile
    with zipfile.ZipFile(output) as archive:
        assert not any(name.endswith('.dex') for name in archive.namelist())
    evidence = {'apk': str(output), 'bytes': output.stat().st_size,
                'sha256': hashlib.sha256(output.read_bytes()).hexdigest(),
                'signer_sha256': PLATFORM_CERT, 'resource_only': True,
                'targets': targets, 'target_apk_sha256': hashlib.sha256((AUDIT / 'SystemUI-android17.apk').read_bytes()).hexdigest()}
    (BUILD / 'build-evidence.json').write_text(json.dumps(evidence, indent=2) + '\n')
    print(json.dumps(evidence, indent=2))


if __name__ == '__main__':
    main()

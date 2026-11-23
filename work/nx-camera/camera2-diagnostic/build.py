#!/usr/bin/env python3
"""Build the normal native Camera2 probe using installed Android SDK tools only."""
from pathlib import Path
import hashlib
import json
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parent
WORKSPACE = ROOT.parents[2]
SDK = Path('/Users/minthanhtut/Library/Android/sdk')
TOOLS = SDK / 'build-tools' / '35.0.0'
ANDROID = SDK / 'platforms' / 'android-35' / 'android.jar'
BUILD = ROOT / 'build'
OUTPUT = WORKSPACE / 'outputs' / 'nx-camera-repair' / 'NX1-Camera-Diagnostic.apk'


def run(*command):
    subprocess.run([str(x) for x in command], check=True, cwd=ROOT)


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


BUILD.mkdir(exist_ok=True)
(BUILD / 'classes').mkdir(exist_ok=True)
(BUILD / 'dex').mkdir(exist_ok=True)
OUTPUT.parent.mkdir(parents=True, exist_ok=True)
run('javac', '-encoding', 'UTF-8', '-source', '8', '-target', '8',
    '-bootclasspath', ANDROID, '-d', BUILD / 'classes',
    ROOT / 'src/dev/nx1/cameradiag/MainActivity.java')
run('jar', 'cf', BUILD / 'classes.jar', '-C', BUILD / 'classes', '.')
run(TOOLS / 'd8', '--lib', ANDROID, '--min-api', '23',
    '--output', BUILD / 'dex', BUILD / 'classes.jar')
run(TOOLS / 'aapt2', 'link', '-I', ANDROID,
    '--manifest', ROOT / 'AndroidManifest.xml', '--min-sdk-version', '23',
    '--target-sdk-version', '35', '--version-code', '1', '--version-name', '1.0',
    '-o', BUILD / 'unsigned.apk')
with zipfile.ZipFile(BUILD / 'unsigned.apk', 'a', compression=zipfile.ZIP_DEFLATED) as archive:
    for dex in sorted((BUILD / 'dex').glob('classes*.dex')):
        archive.write(dex, dex.name)
run(TOOLS / 'zipalign', '-f', '4', BUILD / 'unsigned.apk', BUILD / 'aligned.apk')
keystore = ROOT / 'diagnostic-debug.keystore'
if not keystore.exists():
    run('keytool', '-genkeypair', '-noprompt', '-keystore', keystore,
        '-storepass', 'android', '-keypass', 'android', '-alias', 'nx-camera-diagnostic',
        '-keyalg', 'RSA', '-keysize', '2048', '-sigalg', 'SHA256withRSA',
        '-validity', '10000', '-dname', 'CN=NX Camera Diagnostic,O=Local Development,C=TH')
    keystore.chmod(0o600)
run(TOOLS / 'apksigner', 'sign', '--ks', keystore, '--ks-key-alias', 'nx-camera-diagnostic',
    '--ks-pass', 'pass:android', '--key-pass', 'pass:android', '--out', OUTPUT, BUILD / 'aligned.apk')
verification = subprocess.check_output(
    [str(TOOLS / 'apksigner'), 'verify', '--verbose', '--print-certs', str(OUTPUT)], text=True)
(BUILD / 'apksigner-verification.txt').write_text(verification)
permissions = subprocess.check_output(
    [str(TOOLS / 'aapt'), 'dump', 'permissions', str(OUTPUT)], text=True)
assert "android.permission.CAMERA" in permissions
assert "android.permission.INTERNET" not in permissions
assert "android.permission.WRITE_EXTERNAL_STORAGE" not in permissions
assert "android.permission.READ_EXTERNAL_STORAGE" not in permissions
assert "android.permission.READ_MEDIA" not in permissions
(BUILD / 'permissions.txt').write_text(permissions)
report = {
    'package': 'dev.nx1.cameradiag', 'version': '1.0', 'version_code': 1,
    'min_sdk': 23, 'target_sdk': 35, 'compile_sdk': 35,
    'apk': str(OUTPUT), 'apk_bytes': OUTPUT.stat().st_size, 'apk_sha256': sha(OUTPUT),
    'source_sha256': sha(ROOT / 'src/dev/nx1/cameradiag/MainActivity.java'),
    'manifest_sha256': sha(ROOT / 'AndroidManifest.xml'),
    'builder_sha256': sha(Path(__file__)),
    'permissions': permissions.splitlines(),
    'signing_verification': verification.splitlines(),
    'phone_IO': False, 'phone_tested': False,
    'jpeg_file_write': False, 'media_store_write': False, 'network_permission': False,
    'result_file': 'files/result.json (app-private diagnostic JSON only)',
}
(ROOT / 'build-audit.json').write_text(json.dumps(report, indent=2) + '\n')
print(json.dumps({'apk': str(OUTPUT), 'sha256': sha(OUTPUT), 'bytes': OUTPUT.stat().st_size}))

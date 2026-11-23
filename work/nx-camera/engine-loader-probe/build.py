#!/usr/bin/env python3
"""Build a permission-free, normal-app probe with exact OEM feature libraries."""
from pathlib import Path
import hashlib
import json
import shutil
import struct
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parent
WORKSPACE = ROOT.parents[2]
SDK = Path('/Users/minthanhtut/Library/Android/sdk')
TOOLS = SDK / 'build-tools/35.0.0'
ANDROID = SDK / 'platforms/android-35/android.jar'
DEPENDENCIES = WORKSPACE / 'work/nx-camera/china-camera-compatibility/native-dependencies'
ORIGINAL = WORKSPACE / 'outputs/nx-camera-repair/CN20260602-Camera-APK/CN20260602-Camera.apk'
APK_SHA = '578deb3d02a32e6a371da57094ffccbe1d621428623a96a758110719b272b92e'
DEX_SHA = '0822b7c01092d4e7f9e7a7c19eb380434b07dcee489244c28b77f456afa947ad'
IMAGE_SHA = '41ba2f0c10a5de5a874b4f8877704564254e77d0bea55c283151f969b9c58d62'
OWNERS = {
    'libbcr.so': 'com.bingcoo.BCR',
    'libbcgbsnap.so': 'com.bingcoo.GBSnap',
    'libcrfaceV4.so': 'com.colorreco.libface.CRFaceV4',
    'libgmgl.so': 'com.gm.Monkey',
    'libbcco.so': 'com.sc.util.BcCoder',
    'libglf.so': 'com.sc.util.GLFunc',
}
BUILD = ROOT / 'build'
OUTPUT = WORKSPACE / 'outputs/nx-camera-repair/NX1-OEM-Engine-Loader-Probe.apk'


def sha(data):
    return hashlib.sha256(data).hexdigest()


def run(*args):
    subprocess.run([str(x) for x in args], check=True, cwd=ROOT)


BUILD.mkdir(exist_ok=True)
(BUILD / 'classes').mkdir(exist_ok=True)
(BUILD / 'dex').mkdir(exist_ok=True)
(ROOT / 'lib/arm64-v8a').mkdir(parents=True, exist_ok=True)
OUTPUT.parent.mkdir(parents=True, exist_ok=True)
source = json.loads((DEPENDENCIES / 'native-dependencies.json').read_text())
assert source['source_image_sha256'] == IMAGE_SHA and source['source_matches_June_OTA_target']
assert set(x['name'] for x in source['libraries']) == set(OWNERS)
records = []
for entry in source['libraries']:
    name = entry['name']
    data = (DEPENDENCIES / name).read_bytes()
    assert sha(data) == entry['sha256'] and len(data) == entry['bytes']
    assert data[:6] == b'\x7fELF\x02\x01' and struct.unpack_from('<H', data, 18)[0] == 183
    target = ROOT / 'lib/arm64-v8a' / name
    target.write_bytes(data)
    records.append({
        'name': name, 'load_name': name[3:-3], 'java_owner': OWNERS[name],
        'source_path': entry['source_path'], 'bytes': len(data), 'sha256': sha(data),
        'ABI': 'arm64-v8a', 'ELF_class': 64, 'ELF_machine': 183,
        'DT_NEEDED': entry['DT_NEEDED'], 'native_bytes_modified': False,
    })
assert sha(ORIGINAL.read_bytes()) == APK_SHA
with zipfile.ZipFile(ORIGINAL) as original:
    dex = original.read('classes.dex')
assert sha(dex) == DEX_SHA
(BUILD / 'original-oem-classes2.dex').write_bytes(dex)
provenance = {
    'source_image': source['source_image'], 'source_image_sha256': IMAGE_SHA,
    'source_matches_June_OTA_target': True,
    'original_apk_sha256': APK_SHA, 'original_secondary_dex_sha256': DEX_SHA,
    'original_secondary_dex_modified': False,
    'owner_class_reason': 'Exact OEM Java classes/native signatures permit authentic JNI_OnLoad registration; no synthetic registration stubs.',
    'original_oem_application_startup': False,
    'libraries': records,
}
(ROOT / 'library-provenance.json').write_text(json.dumps(provenance, indent=2) + '\n')
run('javac', '-encoding', 'UTF-8', '-source', '8', '-target', '8',
    '-bootclasspath', ANDROID, '-d', BUILD / 'classes', ROOT / 'src/dev/nx1/engineprobe/MainActivity.java')
run('jar', 'cf', BUILD / 'classes.jar', '-C', BUILD / 'classes', '.')
run(TOOLS / 'd8', '--lib', ANDROID, '--min-api', '23', '--output', BUILD / 'dex', BUILD / 'classes.jar')
run(TOOLS / 'aapt2', 'link', '-I', ANDROID, '--manifest', ROOT / 'AndroidManifest.xml',
    '--min-sdk-version', '23', '--target-sdk-version', '34', '--version-code', '1',
    '--version-name', '1.0', '-o', BUILD / 'unsigned.apk')
with zipfile.ZipFile(BUILD / 'unsigned.apk', 'a', compression=zipfile.ZIP_DEFLATED) as archive:
    archive.write(BUILD / 'dex/classes.dex', 'classes.dex')
    archive.write(BUILD / 'original-oem-classes2.dex', 'classes2.dex')
    archive.writestr('assets/libraries.json', json.dumps(provenance).encode())
    for record in records:
        archive.write(ROOT / 'lib/arm64-v8a' / record['name'], 'lib/arm64-v8a/' + record['name'])
run(TOOLS / 'zipalign', '-f', '4', BUILD / 'unsigned.apk', BUILD / 'aligned.apk')
key = ROOT / 'engine-probe-developer.keystore'
if not key.exists():
    run('keytool', '-genkeypair', '-noprompt', '-keystore', key, '-storepass', 'android',
        '-keypass', 'android', '-alias', 'nx-engine-probe', '-keyalg', 'RSA', '-keysize', '2048',
        '-sigalg', 'SHA256withRSA', '-validity', '10000',
        '-dname', 'CN=NX Engine Loader Probe,O=Local Development,C=TH')
    key.chmod(0o600)
run(TOOLS / 'apksigner', 'sign', '--ks', key, '--ks-key-alias', 'nx-engine-probe',
    '--ks-pass', 'pass:android', '--key-pass', 'pass:android', '--out', OUTPUT, BUILD / 'aligned.apk')
verification = subprocess.check_output([str(TOOLS / 'apksigner'), 'verify', '--verbose', '--print-certs', str(OUTPUT)], text=True)
(BUILD / 'signing-verification.txt').write_text(verification)
assert 'CN=NX Engine Loader Probe' in verification
permissions = subprocess.check_output([str(TOOLS / 'aapt'), 'dump', 'permissions', str(OUTPUT)], text=True)
assert 'uses-permission' not in permissions
(BUILD / 'permissions.txt').write_text(permissions)
manifest = subprocess.check_output([str(TOOLS / 'aapt2'), 'dump', 'xmltree', str(OUTPUT), '--file', 'AndroidManifest.xml'], text=True)
assert 'com.mediatek.camera.CameraApplication' not in manifest
assert 'android:sharedUserId' not in manifest
(BUILD / 'manifest-tree.txt').write_text(manifest)
with zipfile.ZipFile(OUTPUT) as final:
    native = sorted(n for n in final.namelist() if n.startswith('lib/'))
    assert native == sorted('lib/arm64-v8a/' + n for n in OWNERS)
    assert sha(final.read('classes2.dex')) == DEX_SHA
    for record in records:
        assert sha(final.read('lib/arm64-v8a/' + record['name'])) == record['sha256']
audit = {
    'package': 'dev.nx1.engineprobe', 'activity': '.MainActivity',
    'apk': str(OUTPUT), 'apk_bytes': OUTPUT.stat().st_size, 'apk_sha256': sha(OUTPUT.read_bytes()),
    'compile_sdk': 35, 'target_sdk': 34, 'min_sdk': 23,
    'permissions': permissions.splitlines(), 'no_requested_permissions': True,
    'OEM_feature_library_count': 6, 'extra_private_platform_libraries_copied': False,
    'native_libraries': records, 'original_secondary_dex_sha256': DEX_SHA,
    'original_secondary_dex_bytes_unchanged': True, 'OEM_application_started': False,
    'own_activity_source_sha256': sha((ROOT / 'src/dev/nx1/engineprobe/MainActivity.java').read_bytes()),
    'own_manifest_sha256': sha((ROOT / 'AndroidManifest.xml').read_bytes()),
    'builder_sha256': sha(Path(__file__).read_bytes()),
    'apksigner_script_sha256': sha((TOOLS / 'apksigner').read_bytes()),
    'signing_verification': verification.splitlines(),
    'extract_native_libs': True, 'native_entry_compression': 'deflated (normal extraction on install)',
    'result_file': 'app-private files/result.json', 'native_abort_checkpoint': True,
    'phone_IO': False, 'installed': False, 'runtime_tested': False,
    'camera_calls': False, 'engine_processing_calls': False,
    'OS_or_linker_policy_changes': False, 'production_camera_APK_changed': False,
}
(ROOT / 'build-audit.json').write_text(json.dumps(audit, indent=2) + '\n')
print(json.dumps({'apk': str(OUTPUT), 'sha256': audit['apk_sha256'], 'bytes': audit['apk_bytes']}))

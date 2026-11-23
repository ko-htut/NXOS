#!/usr/bin/env python3
"""Pinned OEM camera APK packager. Host only; never calls ADB or installs an APK.

Retains original manifest/resources/native-library bytes and normal app privileges.
Accepts semantic changes only in explicitly named, reviewed classes. The only
whole-DEX comparison normalization is legal omitted static false/null defaults.
"""
from pathlib import Path
import argparse
import difflib
import hashlib
import json
import re
import struct
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parent
WORKSPACE = ROOT.parents[2]
ORIGINAL = WORKSPACE / 'outputs/nx-camera-repair/CN20260602-Camera-APK/CN20260602-Camera.apk'
ORIGINAL_SHA = '578deb3d02a32e6a371da57094ffccbe1d621428623a96a758110719b272b92e'
BASELINE = ROOT / 'roundtrip/classes.dex/original-smali'
TRUSTED_TOOLS = WORKSPACE / 'work/nx-systemui-integration/dex-tooling'
CP = str(ROOT / 'tools/*') + ':' + str(TRUSTED_TOOLS / 'lib/*')
ANDROID_TOOLS = Path('/Users/minthanhtut/Library/Android/sdk/build-tools/35.0.0')
OLD_SIGNATURE = re.compile(r'META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))', re.I)
OEM_IMAGE_SHA = '41ba2f0c10a5de5a874b4f8877704564254e77d0bea55c283151f969b9c58d62'
OEM_NATIVE_SHA = {
    'libbcr.so': '65fe704129fc46b9027c9d77d3c23e969b002725f258cdae494cd8e94364b396',
    'libbcgbsnap.so': '76c5a69dbef137938f481ef473a03dfe3331ef6b6cc282f3a3abd1495b9779e4',
    'libcrfaceV4.so': '941063d89575be0daf858bd9e6571e3be7a893659bfa9a51c31d93cc7ebccfef',
    'libgmgl.so': 'd195b610f440454604e69191f47c91b60c07011578fe88d9f795ed849515a0bf',
    'libbcco.so': '98f3a0771ff41cce3a1a9789e202a8552a9d11d7f543a61dc5ab190d541d4715',
    'libglf.so': 'b36452aed3ecd0a5d351c7979b2fc5b3815b31cdec70b5d92ac9c733cfe4fa5f',
}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def run(*args):
    subprocess.run([str(x) for x in args], check=True, cwd=ROOT)


def normalize_defaults(text):
    text = re.sub(r'(?m)^(\.field [^\n]*\bstatic\b[^\n]*:Z) = false$', r'\1', text)
    return re.sub(r'(?m)^(\.field [^\n]*\bstatic\b[^\n]*:(?:L[^\n;]+;|\[[^\n ]+)) = null$', r'\1', text)


def tree(path):
    return {str(p.relative_to(path)): p.read_text() for p in path.rglob('*.smali')}


def verify_tool_artifacts():
    artifacts = []
    sources = [(TRUSTED_TOOLS / 'tool-artifact-provenance.json', TRUSTED_TOOLS),
               (ROOT / 'tools/download-provenance.json', ROOT / 'tools')]
    for manifest, directory in sources:
        for item in json.loads(manifest.read_text()):
            path = directory / item['file']
            actual = sha(path.read_bytes())
            if actual != item['sha256']:
                raise ValueError('Pinned tool artifact changed: ' + str(path))
            artifacts.append({'file': str(path), 'sha256': actual, 'source': item['url']})
    return artifacts


def audited_native_additions(directory):
    if directory is None:
        return [], None
    directory = directory.resolve()
    source = directory / 'native-dependencies.json'
    document = json.loads(source.read_text())
    if document['source_image_sha256'] != OEM_IMAGE_SHA or not document['source_matches_June_OTA_target']:
        raise ValueError('Native libraries must come from the verified exact CN20260602 system image')
    entries = {entry['name']: entry for entry in document['libraries']}
    if set(entries) != set(OEM_NATIVE_SHA):
        raise ValueError('Only the six reviewed OEM feature libraries are allowed')
    additions = []
    for name, expected in OEM_NATIVE_SHA.items():
        data = (directory / name).read_bytes()
        entry = entries[name]
        if sha(data) != expected or entry['sha256'] != expected or len(data) != entry['bytes']:
            raise ValueError('Original native library hash/size mismatch: ' + name)
        if data[:6] != b'\x7fELF\x02\x01' or struct.unpack_from('<H', data, 18)[0] != 183:
            raise ValueError('Expected original little-endian ELF64 AArch64 library: ' + name)
        phoff = struct.unpack_from('<Q', data, 32)[0]
        phsize, phcount = struct.unpack_from('<HH', data, 54)
        alignments = [struct.unpack_from('<Q', data, phoff + i * phsize + 48)[0]
                      for i in range(phcount) if struct.unpack_from('<I', data, phoff + i * phsize)[0] == 1]
        additions.append({'name': name, 'APK_path': 'lib/arm64-v8a/' + name,
                          'source_file': str(directory / name), 'source_path': entry['source_path'],
                          'bytes': len(data), 'sha256': expected, 'ABI': 'arm64-v8a',
                          'ELF_machine': 183, 'ELF_PT_LOAD_alignments': alignments,
                          'DT_NEEDED': entry['DT_NEEDED'], 'bytes_modified': False,
                          'private_platform_library': False})
    manifest = subprocess.check_output([str(ANDROID_TOOLS / 'aapt2'), 'dump', 'xmltree', str(ORIGINAL), '--file', 'AndroidManifest.xml'], text=True)
    attr = [line.strip() for line in manifest.splitlines() if 'android:extractNativeLibs(' in line]
    if attr:
        # The pinned original has no explicit flag. Any other case needs an
        # explicit new review rather than silently rewriting native flags.
        raise ValueError('Unexpected explicit original extractNativeLibs attribute; review packaging policy')
    sdk_source = Path('/Users/minthanhtut/Library/Android/sdk/sources/android-36.1/com/android/internal/pm/pkg/parsing/ParsingPackageUtils.java')
    expected_source = '.setExtractNativeLibrariesRequested(bool(true, R.styleable.AndroidManifestApplication_extractNativeLibs, sa))'
    if expected_source not in sdk_source.read_text():
        raise ValueError('Missing retained official platform default-extraction evidence')
    policy = {'original_extractNativeLibs_attribute': 'absent; original manifest bytes preserved',
              'platform_default_extract_native_libraries': True,
              'official_SDK_source': str(sdk_source), 'official_SDK_source_sha256': sha(sdk_source.read_bytes()),
              'official_SDK_source_expression': expected_source,
              'native_ZIP_compression': 'deflated; package installer extracts exact ELF bytes normally',
              'ZIP_page_alignment_required_for_added_native_entries': False,
              'reason': 'APK direct-mmap native loading applies to uncompressed/extractNativeLibs=false entries; these are compressed extraction entries',
              'manifest_native_flags_changed': False,
              'source_metadata_sha256': sha(source.read_bytes()), 'source_image_sha256': OEM_IMAGE_SHA}
    return additions, policy


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--dex', type=Path, required=True)
    parser.add_argument('--stage', required=True, help='Fresh local work directory name')
    parser.add_argument('--allow-changed', action='append', default=[], help='Reviewed canonical class path, e.g. com/.../PermissionManager.smali')
    parser.add_argument('--extra-dex', type=Path, help='Reviewed SDK-only dev.nx1.cameraport helper DEX, packaged as classes2.dex')
    parser.add_argument('--oem-native-directory', type=Path, help='Explicit reviewed addition of all six exact CN20260602 arm64 feature libraries; no platform dependencies')
    args = parser.parse_args()
    if not re.fullmatch(r'[a-zA-Z0-9_-]+', args.stage):
        raise ValueError('Invalid stage name')
    if sha(ORIGINAL.read_bytes()) != ORIGINAL_SHA:
        raise ValueError('Pinned original APK changed')
    artifacts = verify_tool_artifacts()
    native_additions, native_policy = audited_native_additions(args.oem_native_directory)
    stage = ROOT / args.stage
    stage.mkdir(exist_ok=False)
    candidate = args.dex.resolve()
    if not candidate.is_file():
        raise ValueError('Candidate DEX missing')
    run('javac', '-cp', CP, '-d', ROOT / 'classes', ROOT / 'CanonicalDump.java')
    run('java', '-Xmx1g', '-cp', str(ROOT / 'classes') + ':' + CP,
        'CanonicalDump', candidate, stage / 'canonical')
    before, after = tree(BASELINE), tree(stage / 'canonical')
    if set(before) != set(after):
        raise ValueError('Original class set changed; extra helper DEX requires a separate explicit packaging review')
    raw_changed = sorted(k for k in before if before[k] != after[k])
    changed = sorted(k for k in before if normalize_defaults(before[k]) != normalize_defaults(after[k]))
    if set(changed) != set(args.allow_changed):
        raise ValueError(f'Expected exactly reviewed classes {args.allow_changed}; actual semantic changes {changed}')
    helper_classes = []
    if args.extra_dex:
        extra = args.extra_dex.resolve()
        if not extra.is_file():
            raise ValueError('Extra helper DEX missing')
        run('java', '-Xmx1g', '-cp', str(ROOT / 'classes') + ':' + CP,
            'CanonicalDump', extra, stage / 'helper-canonical')
        helper_classes = sorted(tree(stage / 'helper-canonical'))
        if not helper_classes or any(not p.startswith('dev/nx1/cameraport/') for p in helper_classes):
            raise ValueError('Extra DEX must contain only the reviewed dev.nx1.cameraport helper namespace')
        if any(p in before for p in helper_classes):
            raise ValueError('Helper class collides with original APK')
    diffs = []
    for name in raw_changed:
        diffs.extend(difflib.unified_diff(before[name].splitlines(True), after[name].splitlines(True), fromfile='original/' + name, tofile='candidate/' + name))
    (stage / 'canonical-diff.patch').write_text(''.join(diffs))
    unsigned = stage / 'unsigned.apk'
    kept = {}
    with zipfile.ZipFile(ORIGINAL) as source, zipfile.ZipFile(unsigned, 'w') as output:
        if len(source.namelist()) != len(set(source.namelist())):
            raise ValueError('Duplicate original APK ZIP names')
        for info in source.infolist():
            if OLD_SIGNATURE.fullmatch(info.filename):
                continue
            data = candidate.read_bytes() if info.filename == 'classes.dex' else source.read(info.filename)
            output.writestr(info, data)
            kept[info.filename] = sha(data)
        if args.extra_dex:
            data = extra.read_bytes()
            output.writestr('classes2.dex', data, compress_type=zipfile.ZIP_DEFLATED)
            kept['classes2.dex'] = sha(data)
        for entry in native_additions:
            if entry['APK_path'] in kept:
                raise ValueError('Native addition would replace an original APK entry')
            data = Path(entry['source_file']).read_bytes()
            if sha(data) != entry['sha256']:
                raise ValueError('Native library changed during packaging')
            output.writestr(entry['APK_path'], data, compress_type=zipfile.ZIP_DEFLATED)
            kept[entry['APK_path']] = entry['sha256']
    aligned = stage / 'aligned.apk'
    run(ANDROID_TOOLS / 'zipalign', '-f', '4', unsigned, aligned)
    run(ANDROID_TOOLS / 'zipalign', '-c', '4', aligned)
    key = ROOT / 'camera-port-developer.keystore'
    if not key.exists():
        run('keytool', '-genkeypair', '-noprompt', '-keystore', key,
            '-storepass', 'android', '-keypass', 'android', '-alias', 'nx-camera-port',
            '-keyalg', 'RSA', '-keysize', '2048', '-sigalg', 'SHA256withRSA',
            '-validity', '10000', '-dname', 'CN=NX Camera Port,O=Local Development,C=TH')
        key.chmod(0o600)
    name = 'CN20260602-Camera-AOSP17-compat.apk' if changed or args.extra_dex else 'CN20260602-Camera-unchanged-roundtrip.apk'
    signed = stage / name
    run(ANDROID_TOOLS / 'apksigner', 'sign', '--ks', key, '--ks-key-alias', 'nx-camera-port',
        '--ks-pass', 'pass:android', '--key-pass', 'pass:android', '--out', signed, aligned)
    verification = subprocess.check_output([str(ANDROID_TOOLS / 'apksigner'), 'verify', '--verbose', '--print-certs', str(signed)], text=True)
    if 'CN=NX Camera Port' not in verification:
        raise ValueError('Unexpected signing identity; only the dedicated normal developer identity is allowed')
    (stage / 'signing-verification.txt').write_text(verification)
    with zipfile.ZipFile(signed) as final:
        actual = {n: sha(final.read(n)) for n in final.namelist() if not OLD_SIGNATURE.fullmatch(n)}
        if kept != actual:
            raise ValueError('Unexpected non-signature APK entry changes during signing/alignment')
        with zipfile.ZipFile(ORIGINAL) as original:
            expected_unchanged = [n for n in original.namelist() if not re.fullmatch(r'classes(?:\d+)?\.dex', n) and not OLD_SIGNATURE.fullmatch(n)]
            unchanged = [n for n in expected_unchanged if original.read(n) == final.read(n)]
            if len(unchanged) != len(expected_unchanged):
                raise ValueError('Manifest/resources/native-library bytes changed')
        expected_new_native = {entry['APK_path'] for entry in native_additions}
        if {n for n in final.namelist() if n.startswith('lib/')} != expected_new_native:
            raise ValueError('Unexpected added native library or ABI')
        for entry in native_additions:
            if final.getinfo(entry['APK_path']).compress_type != zipfile.ZIP_DEFLATED or sha(final.read(entry['APK_path'])) != entry['sha256']:
                raise ValueError('Native library extraction mode/hash changed')
    permissions_before = subprocess.check_output([str(ANDROID_TOOLS / 'aapt'), 'dump', 'permissions', str(ORIGINAL)], text=True)
    permissions_after = subprocess.check_output([str(ANDROID_TOOLS / 'aapt'), 'dump', 'permissions', str(signed)], text=True)
    if permissions_before != permissions_after:
        raise ValueError('Manifest permission/package metadata changed')
    (stage / 'permissions.txt').write_text(permissions_after)
    audit = {
        'stage': args.stage, 'original_apk_sha256': ORIGINAL_SHA,
        'candidate_dex_sha256': sha(candidate.read_bytes()),
        'extra_helper_dex_sha256': sha(extra.read_bytes()) if args.extra_dex else None,
        'extra_helper_class_paths': helper_classes,
        'explicit_OEM_native_library_additions': native_additions,
        'native_extraction_and_alignment_policy': native_policy,
        'extra_private_platform_libraries_added': False,
        'signed_apk': str(signed), 'signed_apk_sha256': sha(signed.read_bytes()),
        'signed_apk_bytes': signed.stat().st_size,
        'canonical_classes': len(before), 'raw_changed_class_paths': raw_changed,
        'semantic_changed_class_paths': changed,
        'default_normalization': 'Only explicit static false/null versus legally omitted typed defaults; all other canonical text must match outside reviewed classes',
        'default_semantics_reference': 'https://source.android.com/docs/core/runtime/dex-format#class-def-item',
        'unchanged_non_dex_non_signature_entries': len(unchanged),
        'all_non_dex_non_signature_bytes_unchanged': True,
        'all_original_non_dex_non_signature_bytes_unchanged': True,
        'manifest_unchanged': True, 'permission_expansion': False,
        'sdk_downgraded': False, 'platform_signed': False,
        'signing_verification': verification.splitlines(),
        'tool_provenance': 'tools/download-provenance.json + existing dex-tooling/tool-artifact-provenance.json',
        'verified_tool_artifacts': artifacts,
        'packager_sha256': sha(Path(__file__).read_bytes()),
        'canonical_dump_source_sha256': sha((ROOT / 'CanonicalDump.java').read_bytes()),
        'apksigner_script_sha256': sha((ANDROID_TOOLS / 'apksigner').read_bytes()),
        'phone_IO': False, 'installed': False, 'runtime_tested': False,
    }
    (stage / 'build-audit.json').write_text(json.dumps(audit, indent=2) + '\n')
    if sha(ORIGINAL.read_bytes()) != ORIGINAL_SHA:
        raise ValueError('Original APK changed during packaging')
    print(json.dumps({'signed_apk': str(signed), 'sha256': audit['signed_apk_sha256'], 'semantic_changed_classes': changed}))


if __name__ == '__main__':
    main()

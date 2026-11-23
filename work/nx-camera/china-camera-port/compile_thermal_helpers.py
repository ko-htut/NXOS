#!/usr/bin/env python3
"""Host-only helper compilation; compile-only OEM interface is never packaged."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parent
SDK = Path('/Users/minthanhtut/Library/Android/sdk')
ANDROID_JAR = SDK / 'platforms/android-35/android.jar'
LAMBDA_STUBS = SDK / 'build-tools/35.0.0/core-lambda-stubs.jar'
BOOTCLASSPATH = str(ANDROID_JAR) + ':' + str(LAMBDA_STUBS)
FROZEN = {
    'root-helper/dev/nx1/cameraport/NxSdkCompat.java': '5488e93f073c73c35f443c59a32c283840568db9e0346546effd13cfd0003f18',
    'video-helper/dev/nx1/cameraport/NxVideoStore.java': '0e56566024de932249e3d1c6134eca5a0f658fdb217cf512e4a958a969e1b22e',
    'oem-engine-helper/dev/nx1/cameraport/NxOemEngines.java': 'cdc1f800de0fe8c1494945699f8689a47db24e3e02ab1bb902b83dcc8def7f6a',
}


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def run(*args):
    subprocess.run([str(a) for a in args], check=True, cwd=ROOT)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--source', type=Path, nargs='+', required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    for relative, expected in FROZEN.items():
        if sha(ROOT / relative) != expected:
            raise ValueError('Frozen helper changed: ' + relative)
    sources = [ROOT / relative for relative in FROZEN] + [p.resolve() for p in args.source]
    hashes = {str(p): sha(p) for p in sources}
    output = args.output.resolve()
    output.mkdir(exist_ok=False)
    stub_definitions = {
        'thermal/IThermalThrottle.java': 'package com.mediatek.camera.common.thermal;\n'
            'public interface IThermalThrottle { void destroy(); void pause(); void resume(); }\n',
        'app/IApp.java': 'package com.mediatek.camera.common.app;\n'
            'public interface IApp { android.app.Activity getActivity(); }\n',
        'thermal/WarningDialog.java': 'package com.mediatek.camera.common.thermal;\n'
            'import com.mediatek.camera.common.app.IApp;\n'
            'public class WarningDialog { public WarningDialog(IApp app) {} '
            'public void show() {} public void hide() {} public void uninitView() {} '
            'public void setCountDownTime(String value) {} public boolean isShowing() { return false; } }\n',
        'utils/CpuBoost.java': 'package com.mediatek.camera.common.utils;\n'
            'public class CpuBoost { public static CpuBoost getInstance() { return null; } '
            'public void canBoost(boolean enabled) {} }\n',
    }
    stub_sources = []
    for relative, definition in stub_definitions.items():
        source = output / 'compile-only-stub/com/mediatek/camera/common' / relative
        source.parent.mkdir(parents=True, exist_ok=True)
        source.write_text(definition)
        stub_sources.append(source)
    stubs, classes, dex = [output / n for n in ['compile-only-classes', 'classes', 'dex']]
    for directory in [stubs, classes, dex]:
        directory.mkdir()
    run('javac', '-source', '8', '-target', '8', '-bootclasspath', BOOTCLASSPATH,
        '-d', stubs, *stub_sources)
    run('javac', '-source', '8', '-target', '8', '-bootclasspath', BOOTCLASSPATH,
        '-classpath', stubs, '-d', classes, *sources)
    inputs = sorted(classes.rglob('*.class'))
    if not inputs or any(not p.is_relative_to(classes / 'dev/nx1/cameraport') for p in inputs):
        raise ValueError('Unexpected class outside the ordinary helper namespace')
    run(SDK / 'build-tools/35.0.0/d8', '--lib', ANDROID_JAR, '--classpath', stubs,
        '--min-api', '23', '--output', dex, *inputs)
    if hashes != {str(p): sha(p) for p in sources}:
        raise ValueError('Source changed during compilation')
    audit = {'sources_sha256': hashes, 'compile_sdk': 35, 'java_source_target': 8,
             'SDK_lambda_compile_only_stub_sha256': sha(LAMBDA_STUBS),
             'min_api': 23, 'dex': str(dex / 'classes.dex'),
             'dex_sha256': sha(dex / 'classes.dex'), 'dex_bytes': (dex / 'classes.dex').stat().st_size,
             'compile_only_stub_packaged': False, 'phone_IO': False, 'emulator_IO': False,
             'runtime_tested': False}
    (output / 'build-audit.json').write_text(json.dumps(audit, indent=2) + '\n')
    print(json.dumps(audit, indent=2))


if __name__ == '__main__':
    main()

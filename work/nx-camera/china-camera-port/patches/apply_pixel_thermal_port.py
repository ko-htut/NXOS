"""Clone frozen v9 and replace only its modern missing-proc thermal backend.

Host-only source preparation; never edits the v9 baseline, APKs or device state.
"""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-original-engines-v9'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
CLASS = 'com/mediatek/camera/common/CameraContext.smali'


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists():
        raise ValueError('Need frozen v9 and a new output tree')
    source = BASE / CLASS
    if source.read_bytes() != (ORIGINAL / CLASS).read_bytes():
        raise ValueError('v9 thermal selector differs from audited original')
    old = '''    :cond_0
    new-instance p2, Lcom/mediatek/camera/common/thermal/ThermalThrottleFromService;

    invoke-direct {p2, p1}, Lcom/mediatek/camera/common/thermal/ThermalThrottleFromService;-><init>(Lcom/mediatek/camera/common/app/IApp;)V

    iput-object p2, p0, Lcom/mediatek/camera/common/CameraContext;->mThermalThrottle:Lcom/mediatek/camera/common/thermal/IThermalThrottle;'''
    new = '''    :cond_0
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy_thermal_service

    new-instance p2, Ldev/nx1/cameraport/NxThermalThrottle;
    invoke-direct {p2, p1}, Ldev/nx1/cameraport/NxThermalThrottle;-><init>(Lcom/mediatek/camera/common/app/IApp;)V
    iput-object p2, p0, Lcom/mediatek/camera/common/CameraContext;->mThermalThrottle:Lcom/mediatek/camera/common/thermal/IThermalThrottle;
    goto :goto_0

    :nx_legacy_thermal_service
    new-instance p2, Lcom/mediatek/camera/common/thermal/ThermalThrottleFromService;

    invoke-direct {p2, p1}, Lcom/mediatek/camera/common/thermal/ThermalThrottleFromService;-><init>(Lcom/mediatek/camera/common/app/IApp;)V

    iput-object p2, p0, Lcom/mediatek/camera/common/CameraContext;->mThermalThrottle:Lcom/mediatek/camera/common/thermal/IThermalThrottle;'''
    text = source.read_text()
    if text.count(old) != 1:
        raise ValueError('Expected the exact single service fallback block')
    shutil.copytree(BASE, output)
    (output / CLASS).write_text(text.replace(old, new, 1))
    base_files = {p.relative_to(BASE).as_posix(): p for p in BASE.rglob('*.smali')}
    new_files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    if base_files.keys() != new_files.keys():
        raise ValueError('Original class inventory changed')
    incremental = sorted(k for k in base_files if digest(base_files[k]) != digest(new_files[k]))
    if incremental != [CLASS]:
        raise ValueError('Unexpected v9-to-candidate source change')
    total = sorted(k for k in new_files if digest(new_files[k]) != digest(ORIGINAL / k))
    if len(total) != 45:
        raise ValueError('Expected 44 frozen v9 classes plus the thermal selector')
    helpers = ROOT / 'thermal-helper/dev/nx1/cameraport'
    report = {
        'schema': 'nx1-pixel-public-thermal-port-v10',
        'host_only': True, 'phone_io': False, 'APK_built': False,
        'source_v9_tree': str(BASE), 'patched_smali': str(output),
        'changed_classes': total, 'v9_incremental_changed_classes': incremental,
        'thermal_helper_sources': {str(p): digest(p) for p in sorted(helpers.glob('*.java'))},
        'patch_script_sha256': digest(Path(__file__)),
        'minimum_new_API': 29,
        'unchanged': ['NX1 proc backend and selector', 'pre-29 private-service fallback',
                      'original engines, native bytes, assets, activation and Demo checks',
                      'manifest SDK, permissions, signer policy'],
        'policy': {
            'input': 'Real public PowerManager overall thermal status; not separate CPU/skin sensors',
            'resume_at_status_ge5': 'Original launch thermal toast and Activity.finish',
            'runtime_status_ge5': 'Original WarningDialog plus monotonic 30-second countdown',
            'runtime_status_1_to4': 'Preserve active countdown and warning continuity; explicit warning-button dismissal remains respected',
            'runtime_status_0': 'Cancel countdown and reset',
            'status_ge3': 'Existing CpuBoost.canBoost(false); no boost reenable',
            'pause_destroy': 'Unregister listener, invalidate queued callback generation, cancel ticks, hide/reset warning',
            'registration_failure': 'Continue real public-status polling once a second',
            'status_read_failure': 'Finish Camera with monitoring-unavailable message; no assumed safe status',
            'timing_difference': 'Exactly30seconds by elapsedRealtime instead of original approx31seconds tick off-by-one',
        },
        'runtime_validation': 'Root must install and test; this host transformation does not prove preview/capture compatibility',
    }
    target = ROOT / 'patches/pixel-thermal-v10-manifest.json'
    target.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(target), 'total_changed_classes': len(total)}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', type=Path, required=True)
    main(parser.parse_args().output_smali)

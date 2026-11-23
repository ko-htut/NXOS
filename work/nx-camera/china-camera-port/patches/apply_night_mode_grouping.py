"""Preserve OEM mode-family grouping while retaining the visible Night tab."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-pixel-night-binding-v14'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
CLASS = 'com/mediatek/camera/feature/mode/night/NightModeEntry.smali'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists():
        raise ValueError('Need frozen v14 and a new output tree')
    text = (BASE / CLASS).read_text()
    old = '''    const-string v1, "Night"
    iput-object v1, v0, Lcom/mediatek/camera/common/IAppUi$ModeItem;->mModeName:Ljava/lang/String;
'''
    if text.count(old) != 1:
        raise ValueError('Expected one v13 ModeItem grouping override')
    shutil.copytree(BASE, output)
    (output / CLASS).write_text(text.replace(old, '', 1))
    if (output / CLASS).read_text() != text.replace(old, '', 1):
        raise ValueError('Unexpected Night entry changes')
    files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    delta = sorted(k for k, p in files.items() if sha(p) != sha(BASE / k))
    if delta != [CLASS]:
        raise ValueError('Unexpected incremental classes')
    changed = sorted(k for k, p in files.items() if sha(p) != sha(ORIGINAL / k))
    if len(changed) != 50:
        raise ValueError('Expected unchanged50-class allowlist')
    report = {
        'schema': 'nx1-night-original-mode-family-grouping-v15',
        'host_only': True, 'phone_IO': False, 'APK_built': False,
        'base_tree': str(BASE), 'patched_smali': str(output),
        'changed_classes': changed, 'v14_incremental_changed_classes': delta,
        'script_sha256': sha(Path(__file__)),
        'exact_change': 'Remove only two-instruction override of ModeItem.mModeName; preserve original normal_mode_title family from legacy getModeItem',
        'cause': 'ModeProvider groups by ModeItem.mModeName; getModeSupportTypes queries only current family; updateModeSupportType hides absent types. Night was registered but in a separate Night family.',
        'visible_label': 'Existing v14 ShutterItem.mShutterName remains Night; real NightModeEntry class binding is unchanged',
        'filtering': 'Original family and per-camera support filtering preserved; no visibility force or blanket supported-type expansion',
        'unchanged': ['Actual rear0 mode2/scene5 capability gate and supported-camera IDs',
                      'Final Night still controls, actual result logging and original capture/save pipeline',
                      'v14 Night tab name, entry binding and index3',
                      'All helpers, native6, assets, manifest, permissions and signer policy'],
        'runtime_tested': False,
    }
    p = ROOT / 'patches/pixel-night-grouping-v15-manifest.json'
    p.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(p), 'changed_classes': len(changed)}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', required=True, type=Path)
    main(parser.parse_args().output_smali)

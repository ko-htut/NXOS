"""Clone v13 and bind the Night shutter item to its genuine mode entry."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-pixel-night-v13'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
CLASS = 'com/mediatek/camera/ui/shutter/ShutterButtonManager.smali'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists():
        raise ValueError('Need frozen v13 and a new output tree')
    text = (BASE / CLASS).read_text()
    old = '''    .line 337
    const-string v1, "Picture"'''
    new = '''    .line 337
    const-string v1, "Night"
    invoke-virtual {v1, p2}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v1
    if-eqz v1, :nx_original_shutter_type
    const-string p2, "Night"
    iput-object p2, v0, Lcom/mediatek/camera/ui/shutter/ShutterButtonManager$ShutterItem;->mShutterName:Ljava/lang/String;
    const-string p2, "com.mediatek.camera.feature.mode.night.NightModeEntry"
    iput-object p2, v0, Lcom/mediatek/camera/ui/shutter/ShutterButtonManager$ShutterItem;->mClassName:Ljava/lang/String;
    goto/16 :goto_0
    :nx_original_shutter_type
    const-string v1, "Picture"'''
    if text.count(old) != 1:
        raise ValueError('Expected one audited shutter-type dispatch')
    shutil.copytree(BASE, output)
    (output / CLASS).write_text(text.replace(old, new, 1))
    if (output / CLASS).read_text().replace(new, old, 1) != text:
        raise ValueError('Unexpected source changes')
    files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    delta = sorted(k for k, p in files.items() if sha(p) != sha(BASE / k))
    if delta != [CLASS]:
        raise ValueError('Unexpected incremental classes')
    changed = sorted(k for k, p in files.items() if sha(p) != sha(ORIGINAL / k))
    if len(changed) != 50:
        raise ValueError('Expected unchanged50-class allowlist')
    report = {
        'schema': 'nx1-public-night-shutter-entry-binding-v14',
        'host_only': True, 'phone_IO': False, 'APK_built': False,
        'base_tree': str(BASE), 'patched_smali': str(output),
        'changed_classes': changed, 'v13_incremental_changed_classes': delta,
        'script_sha256': sha(Path(__file__)),
        'mechanism': 'v13 registered Night type/index3 but original ShutterButtonManager lacked Night name/class binding; both fields stayed null',
        'fix': 'Populate Night shutter name and exact genuine NightModeEntry class, then use existing common insertion/capability-filter/click route',
        'map_collision_review': 'Index3 is also reserved for Depthoffocus in original Bingcoo dispatch, but DepthoffocusModeEntry remains disabled in this exact baseline; Photo1/Video0/Beauty2 remain distinct',
        'unchanged': ['v13 actual Night capability and final still2/5 controls/result logging',
                      'All existing shutter names/classes/indices and all other mode behavior',
                      'Helpers, native6, assets, manifest and signer policy',
                      'Thermal/mirror/Beauty/clean-overlay behavior'],
        'runtime_tested': False,
    }
    p = ROOT / 'patches/pixel-night-binding-v14-manifest.json'
    p.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(p), 'changed_classes': len(changed)}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', required=True, type=Path)
    main(parser.parse_args().output_smali)

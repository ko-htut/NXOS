"""Clone tested Pixel v11 and omit only its dedicated Demo texture assignment.

The original activation/status calls and asset loading are kept byte-for-byte in
smali source. No native code, validator, identity, licensing or OS change occurs.
"""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-pixel-mirror-v11-fixed'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
CLASS = 'com/ft/CameraRender.smali'
DRAW = 'com/ft/PMcommon$3.smali'
FIELD = 'Lcom/ft/PreviewMng;->dmt:Lcom/sc/obj/oTexture;'
ASSIGNMENT = '    iput-object v0, p1, ' + FIELD


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def field_references(tree):
    return [(p.relative_to(tree).as_posix(), line.strip())
            for p in tree.rglob('*.smali')
            for line in p.read_text().splitlines() if FIELD in line]


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists():
        raise ValueError('Need frozen tested v11 and a new output directory')
    references = field_references(BASE)
    if sorted(references) != sorted([
            (CLASS, ASSIGNMENT.strip()),
            (DRAW, 'iget-object v2, v2, ' + FIELD)]):
        raise ValueError('Dedicated visual texture has unexpected consumers or writers')
    text = (BASE / CLASS).read_text()
    if text.count(ASSIGNMENT) != 1:
        raise ValueError('Expected exactly one dedicated visual texture assignment')
    taste = text[text.index('.method taste(Landroid/content/Context;)V'):]
    if taste.count('BCR;->Smell(') != 1 or taste.count('BCR;->ExistD(') != 1:
        raise ValueError('Original status calls differ from audited baseline')
    if taste.index('const-string v2, "dm.dat"') > taste.index(ASSIGNMENT):
        raise ValueError('Unexpected visual asset assignment order')
    shutil.copytree(BASE, output)
    replacement = '    # The dedicated Demo texture remains unassigned; use the existing null-overlay draw path.'
    (output / CLASS).write_text(text.replace(ASSIGNMENT, replacement, 1))
    if (output / CLASS).read_text().replace(replacement, ASSIGNMENT, 1) != text:
        raise ValueError('Changes extend beyond one visual texture assignment')
    if field_references(output) != [(DRAW, 'iget-object v2, v2, ' + FIELD)]:
        raise ValueError('Unexpected remaining dedicated visual texture reference')
    files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    incremental = sorted(k for k, p in files.items() if sha(p) != sha(BASE / k))
    if incremental != [CLASS]:
        raise ValueError('Unexpected v11-to-v12 class delta')
    changed = sorted(k for k, p in files.items() if sha(p) != sha(ORIGINAL / k))
    if len(changed) != 47:
        raise ValueError('Expected unchanged47-class original allowlist')
    report = {
        'schema': 'nx1-pixel-visual-demo-overlay-port-v12',
        'host_only': True, 'phone_IO': False, 'APK_built': False,
        'base_tree': str(BASE), 'patched_smali': str(output),
        'changed_classes': changed, 'v11_incremental_changed_classes': incremental,
        'script_sha256': sha(Path(__file__)),
        'exact_change': 'Omit only one iput-object of dedicated dm.dat texture to PreviewMng.dmt',
        'original_field_references': references,
        'remaining_field_reference': 'PMcommon$3 dedicated null-guarded visual overlay draw',
        'visual_only_evidence': [
            'This texture has one assignment and one reader in all3790 OEM classes.',
            'The reader binds the texture, sets a small viewport and draws a blended Quad.',
            'It then continues the original camera render/readback pipeline without using this texture elsewhere.',
            'CameraRender.GLInit always creates a fresh PreviewMng before taste; its unassigned dmt field defaults to null.',
        ],
        'preserved_exactly': [
            'Original BCR.Smell and BCR.ExistD calls and their complete branch/status logic',
            'Original dm.dat asset loading and asset bytes',
            'All original activation/license/identity checks and native library bytes',
            'All helper DEX bytes, processing shaders/algorithms, Photo/Beauty/Video capture logic',
            'Manifest SDK/permissions/signing policy, thermal and mirror fixes',
        ],
        'activation_status_changed': False,
        'production_activation_claimed': False,
        'render_scope': 'Any preview or capture output passing through the dedicated dmt Quad skips only that visual asset. Other processing remains unchanged.',
        'runtime_tested': False,
        'runtime_checks_for_parent': ['Preview has no dedicated text overlay',
                                      'Real Beauty capture publishes and decodes normally',
                                      'Saved image visually checked for the same overlay',
                                      'Native initialization and original status calls still run'],
    }
    path = ROOT / 'patches/pixel-visual-overlay-v12-manifest.json'
    path.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(path),
                      'changed_classes': len(changed), 'incremental_classes': incremental}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', required=True, type=Path)
    main(parser.parse_args().output_smali)

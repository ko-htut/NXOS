"""Prepare a still-only public Night request with explicit intent and no ZSL."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-pixel-night-grouping-v15'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
SOURCE = ROOT / 'night-helper/dev/nx1/cameraport/NxNightScene.java'
SOURCE_SHA = 'a0af3a4336c0e044bc80022bfdf9f1f2439e1bc0989ecd491d55a82bccd32b22'
HELPER = ROOT / 'night-helper-v16/dev/nx1/cameraport/NxNightScene.java'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def once(text, old, new):
    if text.count(old) != 1:
        raise ValueError('Expected one audited helper sequence')
    return text.replace(old, new, 1)


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists() or HELPER.exists() or sha(SOURCE) != SOURCE_SHA:
        raise ValueError('Need frozen v15/old helper and new output paths')
    text = SOURCE.read_text()
    text = once(text,
        '        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE);',
        '''        builder.set(CaptureRequest.CONTROL_CAPTURE_INTENT,
                CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE);
        java.util.List<CaptureRequest.Key<?>> requestKeys =
                characteristics.getAvailableCaptureRequestKeys();
        boolean zslKeyAvailable = requestKeys != null
                && requestKeys.contains(CaptureRequest.CONTROL_ENABLE_ZSL);
        if (zslKeyAvailable) builder.set(CaptureRequest.CONTROL_ENABLE_ZSL, false);
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE);''')
    text = once(text,
        '                + " scene=" + builder.get(CaptureRequest.CONTROL_SCENE_MODE));',
        '''                + " scene=" + builder.get(CaptureRequest.CONTROL_SCENE_MODE)
                + " intent=" + builder.get(CaptureRequest.CONTROL_CAPTURE_INTENT)
                + " zsl_key_available=" + zslKeyAvailable
                + " zsl=" + builder.get(CaptureRequest.CONTROL_ENABLE_ZSL));''')
    text = once(text,
        '            data.put("request_scene", value(request.get(CaptureRequest.CONTROL_SCENE_MODE)));',
        '''            data.put("request_scene", value(request.get(CaptureRequest.CONTROL_SCENE_MODE)));
            data.put("request_intent", value(request.get(CaptureRequest.CONTROL_CAPTURE_INTENT)));
            data.put("request_zsl", value(request.get(CaptureRequest.CONTROL_ENABLE_ZSL)));''')
    text = once(text,
        '            data.put("result_intent", value(result.get(CaptureResult.CONTROL_CAPTURE_INTENT)));',
        '''            data.put("result_intent", value(result.get(CaptureResult.CONTROL_CAPTURE_INTENT)));
            data.put("result_zsl", value(result.get(CaptureResult.CONTROL_ENABLE_ZSL)));''')
    HELPER.parent.mkdir(parents=True, exist_ok=False)
    HELPER.write_text(text)
    shutil.copytree(BASE, output)
    files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    delta = sorted(k for k, p in files.items() if sha(p) != sha(BASE / k))
    if delta:
        raise ValueError('OEM smali must be identical to v15')
    changed = sorted(k for k, p in files.items() if sha(p) != sha(ORIGINAL / k))
    if len(changed) != 50:
        raise ValueError('Expected unchanged50-class OEM allowlist')
    report = {
        'schema': 'nx1-rear-night-still-explicit-intent-no-zsl-v16',
        'host_only': True, 'phone_IO': False, 'APK_built': False,
        'base_tree': str(BASE), 'patched_smali': str(output),
        'changed_classes': changed, 'v15_incremental_changed_classes': delta,
        'previous_night_helper': str(SOURCE), 'previous_night_helper_sha256': SOURCE_SHA,
        'night_helper_source': str(HELPER), 'night_helper_sha256': sha(HELPER),
        'script_sha256': sha(Path(__file__)),
        'functional_delta': ['For an already-capability-gated rear Night still request only, explicitly set capture intent STILL_CAPTURE2',
                             'Set CONTROL_ENABLE_ZSL=false only if that exact request key is advertised',
                             'Keep final CONTROL_MODE2/SCENE_MODE5 and all preview requests unchanged'],
        'diagnostics': 'Add actual request/result intent and ZSL values; preserve actual result control/scene/exposure/ISO logging',
        'hypothesis': 'A ZSL still may reuse an older preview frame and metadata; this causal test disables that path without assuming HAL acceptance',
        'unchanged': ['All OEM class bytes relative to v15', 'Other11 helper classes',
                      'Original scene capability gate, rear-only workflow, UI tab/binding/grouping',
                      'Native6, assets, manifest, permissions and signing policy',
                      'All capture result metadata and native license/status checks'],
        'runtime_tested': False,
    }
    path = ROOT / 'patches/pixel-night-nozsl-v16-manifest.json'
    path.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(path),
                      'helper': str(HELPER), 'helper_sha256': sha(HELPER)}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', required=True, type=Path)
    main(parser.parse_args().output_smali)

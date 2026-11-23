"""Apply public Night controls to both actual repeating-preview submissions."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-pixel-night-nozsl-v16'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
SOURCE = ROOT / 'night-helper-v16/dev/nx1/cameraport/NxNightScene.java'
SOURCE_SHA = 'd2e573cec613383cfa9755490ab30222afc0892a3b789959eb5cdbc8c4ff0196'
HELPER = ROOT / 'night-helper-v17/dev/nx1/cameraport/NxNightScene.java'
CLASS = 'com/mediatek/camera/feature/mode/night/NightDevice2Controller.smali'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def once(text, old, new):
    if text.count(old) != 1:
        raise ValueError('Expected one audited source sequence')
    return text.replace(old, new, 1)


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists() or HELPER.exists() or sha(SOURCE) != SOURCE_SHA:
        raise ValueError('Need frozen v16 and new output paths')
    old_helper = SOURCE.read_text()
    text = once(old_helper, 'import android.content.Context;',
                'import android.content.Context;\nimport android.os.SystemClock;\nimport java.util.WeakHashMap;')
    text = once(text, '    private static final String REAR_ID = "0";',
                '''    private static final String REAR_ID = "0";
    // Weak session identities keep diagnostics once per actual session, without retaining it.
    private static final WeakHashMap<CameraCaptureSession, Long> PREVIEW_SESSIONS =
            new WeakHashMap<>();''')
    text = once(text, '    /** Observe actual HAL results; never changes or synthesizes result metadata. */',
                '''    /** Called at both repeating-preview submission sites, after existing setup. */
    public static void applyPreview(CameraCharacteristics characteristics,
            CaptureRequest.Builder builder, String cameraId) {
        if (builder == null) return;
        if (!REAR_ID.equals(cameraId) || !supports(characteristics)) {
            throw new IllegalArgumentException("Night preview is unavailable for this camera");
        }
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE);
        builder.set(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_NIGHT);
        java.util.List<CaptureRequest.Key<?>> keys = characteristics.getAvailableCaptureRequestKeys();
        boolean zslAvailable = keys != null && keys.contains(CaptureRequest.CONTROL_ENABLE_ZSL);
        if (zslAvailable) builder.set(CaptureRequest.CONTROL_ENABLE_ZSL, false);
        Log.i(TAG, "NIGHT_PREVIEW_REQUEST camera=" + cameraId
                + " control=" + builder.get(CaptureRequest.CONTROL_MODE)
                + " scene=" + builder.get(CaptureRequest.CONTROL_SCENE_MODE)
                + " intent=" + builder.get(CaptureRequest.CONTROL_CAPTURE_INTENT)
                + " zsl_key_available=" + zslAvailable
                + " zsl=" + builder.get(CaptureRequest.CONTROL_ENABLE_ZSL));
    }

    private static boolean shouldLogPreview(CameraCaptureSession session, boolean matching) {
        if (session == null) return false;
        long now = SystemClock.elapsedRealtime();
        synchronized (PREVIEW_SESSIONS) {
            Long first = PREVIEW_SESSIONS.get(session);
            if (first != null && first == Long.MIN_VALUE) return false;
            if (matching || (first != null && now - first >= 2000L)) {
                PREVIEW_SESSIONS.put(session, Long.MIN_VALUE);
                return true;
            }
            if (first == null) PREVIEW_SESSIONS.put(session, now);
            return false;
        }
    }

    /** Observe actual HAL results; never changes or synthesizes result metadata. */''')
    old_filter = '''        if (!Integer.valueOf(CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE).equals(intent)
                && !Integer.valueOf(CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE).equals(
                        result.get(CaptureResult.CONTROL_CAPTURE_INTENT))) {
            return;
        }'''
    new_filter = '''        boolean still = Integer.valueOf(CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE).equals(intent)
                || Integer.valueOf(CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE).equals(
                        result.get(CaptureResult.CONTROL_CAPTURE_INTENT));
        boolean matching = Integer.valueOf(CaptureRequest.CONTROL_MODE_USE_SCENE_MODE).equals(
                result.get(CaptureResult.CONTROL_MODE))
                && Integer.valueOf(CaptureRequest.CONTROL_SCENE_MODE_NIGHT).equals(
                        result.get(CaptureResult.CONTROL_SCENE_MODE));
        if (!still && !shouldLogPreview(session, matching)) return;'''
    text = once(text, old_filter, new_filter)
    text = once(text, '            Log.i(TAG, "NIGHT_RESULT " + data.toString());',
                '''            if (!still) data.put("ae_state", value(result.get(CaptureResult.CONTROL_AE_STATE)));
            Log.i(TAG, (still ? "NIGHT_RESULT " : "NIGHT_PREVIEW_RESULT ") + data.toString());''')
    original_still_body = old_helper[old_helper.index('    public static void apply('):old_helper.index('    /** Observe actual HAL results;')]
    if original_still_body not in text:
        raise ValueError('The exact v16 still apply method changed')
    HELPER.parent.mkdir(parents=True, exist_ok=False)
    HELPER.write_text(text)
    shutil.copytree(BASE, output)
    p = output / CLASS
    source = p.read_text()
    regex = re.compile(r'^\.method private repeatingPreview\(Z\)V\n.*?^\.end method', re.M | re.S)
    match = regex.search(source)
    if not match:
        raise ValueError('Missing original repeatingPreview')
    old = match.group()
    hook = '''    iget-object v0, p0, Lcom/mediatek/camera/feature/mode/night/NightDevice2Controller;->mCameraCharacteristics:Landroid/hardware/camera2/CameraCharacteristics;
    iget-object v1, p0, Lcom/mediatek/camera/feature/mode/night/NightDevice2Controller;->mCurrentCameraId:Ljava/lang/String;
    invoke-static {v0, p1, v1}, Ldev/nx1/cameraport/NxNightScene;->applyPreview(Landroid/hardware/camera2/CameraCharacteristics;Landroid/hardware/camera2/CaptureRequest$Builder;Ljava/lang/String;)V

'''
    modified = once(old, '    .line 740\n', hook + '    .line 740\n')
    modified = once(modified, '    .line 746\n', hook + '    .line 746\n')
    if modified.replace(hook, '') != old or modified.count('->applyPreview(') != 2:
        raise ValueError('Unexpected preview builder changes')
    p.write_text(source[:match.start()] + modified + source[match.end():])
    files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    delta = sorted(k for k, p in files.items() if sha(p) != sha(BASE / k))
    if delta != [CLASS]:
        raise ValueError('Unexpected OEM delta')
    changed = sorted(k for k, p in files.items() if sha(p) != sha(ORIGINAL / k))
    if len(changed) != 50:
        raise ValueError('Expected unchanged50-class allowlist')
    report = {
        'schema': 'nx1-night-final-preview-controls-v17', 'host_only': True,
        'phone_IO': False, 'APK_built': False, 'base_tree': str(BASE),
        'patched_smali': str(output), 'changed_classes': changed,
        'v16_incremental_changed_classes': delta,
        'night_helper_source': str(HELPER), 'night_helper_sha256': sha(HELPER),
        'previous_night_helper_sha256': SOURCE_SHA, 'script_sha256': sha(Path(__file__)),
        'preview_hooks': ['repeatingPreview(true): local builder after create/configure returns, immediately before build',
                          'repeatingPreview(false): existing mBuilder after addTarget/setSpecialVendorTag, immediately before build'],
        'controls': 'Actual rear-supported preview CONTROL_MODE2/SCENE_MODE5 plus ZSLfalse only if advertised; capture intent unchanged',
        'preview_diagnostics': 'One actual result per weak CameraCaptureSession identity: first2/5 match or after2seconds if not matching, with actual request/result intent/ZSL/control/scene/AE state',
        'preserved': ['Exact v16 still apply method', 'All existing Night UI grouping/binding/capabilities and capture/save path',
                      'Other11 helper classes, native6, assets, manifest and signing policy'],
        'runtime_tested': False,
    }
    target = ROOT / 'patches/pixel-night-preview-v17-manifest.json'
    target.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(target),
                      'helper': str(HELPER), 'helper_sha256': sha(HELPER)}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', required=True, type=Path)
    main(parser.parse_args().output_smali)

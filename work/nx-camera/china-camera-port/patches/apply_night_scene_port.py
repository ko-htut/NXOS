"""Restore the OEM rear Night workflow using an advertised public NIGHT scene."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-pixel-visual-overlay-v12'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
PREFIX = 'com/mediatek/camera/feature/mode/night/'
ENTRY = PREFIX + 'NightModeEntry.smali'
DEVICE = PREFIX + 'NightDevice2Controller.smali'
CALLBACK = PREFIX + 'NightDevice2Controller$2.smali'
UI = 'com/mediatek/camera/ui/CameraAppUI.smali'
HELPER = 'Ldev/nx1/cameraport/NxNightScene;'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError('Expected one audited source sequence')
    return text.replace(old, new, 1)


def replace_method(text, signature, body, keep_legacy=False):
    regex = re.compile(r'^\.method [^\n]*\b' + re.escape(signature) + r'\n.*?^\.end method', re.M | re.S)
    match = regex.search(text)
    if not match or len(regex.findall(text)) != 1:
        raise ValueError('Expected one audited method: ' + signature)
    old = match.group()
    new = old.splitlines()[0] + '\n' + body + '\n.end method'
    if keep_legacy:
        name, rest = signature.split('(', 1)
        new += '\n\n' + old.replace(name + '(' + rest, name + 'NxNightLegacy(' + rest, 1)
    return text[:match.start()] + new + text[match.end():]


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists():
        raise ValueError('Need tested v12 and a new output directory')
    for relative in [DEVICE, CALLBACK, UI]:
        if (BASE / relative).read_bytes() != (ORIGINAL / relative).read_bytes():
            raise ValueError('Night integration source differs from audited original')
    shutil.copytree(BASE, output)
    p = output / ENTRY
    text = p.read_text()
    text = replace_method(text, 'isSupport(Lcom/mediatek/camera/common/device/CameraDeviceManagerFactory$CameraApi;Landroid/app/Activity;)Z', f'''    .locals 1
    invoke-virtual {{p0, p2}}, Lcom/mediatek/camera/common/loader/FeatureEntryBase;->isThirdPartyIntent(Landroid/app/Activity;)Z
    move-result v0
    if-eqz v0, :nx_night_capability
    const/4 v0, 0x0
    return v0
    :nx_night_capability
    iget-object v0, p0, Lcom/mediatek/camera/common/loader/FeatureEntryBase;->mContext:Landroid/content/Context;
    invoke-static {{v0}}, {HELPER}->isSupported(Landroid/content/Context;)Z
    move-result v0
    return v0''')
    text = replace_method(text, 'getModeItem()Lcom/mediatek/camera/common/IAppUi$ModeItem;', f'''    .locals 2
    invoke-virtual {{p0}}, Lcom/mediatek/camera/feature/mode/night/NightModeEntry;->getModeItemNxNightLegacy()Lcom/mediatek/camera/common/IAppUi$ModeItem;
    move-result-object v0
    const-string v1, "Night"
    iput-object v1, v0, Lcom/mediatek/camera/common/IAppUi$ModeItem;->mModeName:Ljava/lang/String;
    iget-object v1, p0, Lcom/mediatek/camera/common/loader/FeatureEntryBase;->mContext:Landroid/content/Context;
    invoke-static {{v1}}, {HELPER}->supportedCameraIds(Landroid/content/Context;)[Ljava/lang/String;
    move-result-object v1
    iput-object v1, v0, Lcom/mediatek/camera/common/IAppUi$ModeItem;->mSupportedCameraIds:[Ljava/lang/String;
    return-object v0''', keep_legacy=True)
    p.write_text(text)

    p = output / DEVICE
    text = replace_method(p.read_text(), 'doCreateAndConfigRequest(I)Landroid/hardware/camera2/CaptureRequest$Builder;', f'''    .locals 3
    invoke-direct {{p0, p1}}, Lcom/mediatek/camera/feature/mode/night/NightDevice2Controller;->doCreateAndConfigRequestNxNightLegacy(I)Landroid/hardware/camera2/CaptureRequest$Builder;
    move-result-object v0
    iget-object v1, p0, Lcom/mediatek/camera/feature/mode/night/NightDevice2Controller;->mCameraCharacteristics:Landroid/hardware/camera2/CameraCharacteristics;
    iget-object v2, p0, Lcom/mediatek/camera/feature/mode/night/NightDevice2Controller;->mCurrentCameraId:Ljava/lang/String;
    invoke-static {{v1, v0, p1, v2}}, {HELPER}->apply(Landroid/hardware/camera2/CameraCharacteristics;Landroid/hardware/camera2/CaptureRequest$Builder;ILjava/lang/String;)V
    return-object v0''', keep_legacy=True)
    p.write_text(text)

    p = output / CALLBACK
    text = replace_once(p.read_text(), '''.method public onCaptureCompleted(Landroid/hardware/camera2/CameraCaptureSession;Landroid/hardware/camera2/CaptureRequest;Landroid/hardware/camera2/TotalCaptureResult;)V
    .registers 8''', f'''.method public onCaptureCompleted(Landroid/hardware/camera2/CameraCaptureSession;Landroid/hardware/camera2/CaptureRequest;Landroid/hardware/camera2/TotalCaptureResult;)V
    .registers 8
    invoke-static {{p1, p2, p3}}, {HELPER}->record(Landroid/hardware/camera2/CameraCaptureSession;Landroid/hardware/camera2/CaptureRequest;Landroid/hardware/camera2/TotalCaptureResult;)V''')
    p.write_text(text)

    p = output / UI
    old = '''    invoke-virtual {v5, v4}, Lcom/mediatek/camera/ui/modepicker/ModeProvider;->registerMode(Lcom/mediatek/camera/common/IAppUi$ModeItem;)V

    .line 523'''
    new = '''    invoke-virtual {v5, v4}, Lcom/mediatek/camera/ui/modepicker/ModeProvider;->registerMode(Lcom/mediatek/camera/common/IAppUi$ModeItem;)V

    iget-object v5, v4, Lcom/mediatek/camera/common/IAppUi$ModeItem;->mType:Ljava/lang/String;
    const-string v6, "Night"
    invoke-virtual {v6, v5}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v5
    if-eqz v5, :nx_original_mode_registration
    iget-object v5, v0, Lcom/mediatek/camera/ui/CameraAppUI;->mShutterManager:Lcom/mediatek/camera/ui/shutter/ShutterButtonManager;
    iget-object v6, v4, Lcom/mediatek/camera/common/IAppUi$ModeItem;->mModeSelectedIcon:Landroid/graphics/drawable/Drawable;
    const-string v7, "Night"
    const/4 v8, 0x3
    invoke-virtual {v5, v6, v7, v8}, Lcom/mediatek/camera/ui/shutter/ShutterButtonManager;->registerShutterButton(Landroid/graphics/drawable/Drawable;Ljava/lang/String;I)V
    goto/16 :goto_1
    :nx_original_mode_registration
    .line 523'''
    p.write_text(replace_once(p.read_text(), old, new))

    files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    incremental = sorted(k for k, p in files.items() if sha(p) != sha(BASE / k))
    if incremental != sorted([ENTRY, DEVICE, CALLBACK, UI]):
        raise ValueError('Unexpected Night source changes')
    changed = sorted(k for k, p in files.items() if sha(p) != sha(ORIGINAL / k))
    if len(changed) != 50:
        raise ValueError('Expected47 baseline classes plus3 newly changed classes')
    helper = ROOT / 'night-helper/dev/nx1/cameraport/NxNightScene.java'
    report = {
        'schema': 'nx1-rear-public-camera2-night-scene-v13',
        'host_only': True, 'phone_IO': False, 'APK_built': False,
        'base_tree': str(BASE), 'patched_smali': str(output),
        'changed_classes': changed, 'v12_incremental_changed_classes': incremental,
        'script_sha256': sha(Path(__file__)), 'night_helper_source': str(helper),
        'night_helper_sha256': sha(helper),
        'capability_gate': 'Original rear numeric camera0 must actually be LENS_FACING_BACK and advertise CONTROL_MODE2 plus SCENE_MODE5',
        'scope': 'Original rear-only Night mode. Standard Camera2 NIGHT scene; not Google Night Sight or a new multi-frame algorithm.',
        'request': 'Only TEMPLATE_STILL_CAPTURE gets CONTROL_MODE_USE_SCENE_MODE2 and CONTROL_SCENE_MODE_NIGHT5 after all original builder setup returns',
        'vendor_xapi': 'Existing original optional OEM xapi key path remains null-checked and unchanged; no invented key or force-support',
        'capture_results': 'Actual still request/result control/scene, frame, exposure and ISO logged under NXNightScene; metadata never rewritten',
        'UI': 'Dedicated Night label and clickable shutter tab registered without More, using original Night icon',
        'preserved': ['Original Night concrete preview/JPEG session and central scoped MediaSaver',
                      'Original rear camera restriction and all other modes',
                      'All v12 fixes and six exact native engine libraries',
                      'Manifest, permissions, activation/status/license checks'],
        'runtime_tested': False,
    }
    path = ROOT / 'patches/pixel-night-v13-manifest.json'
    path.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(path), 'changed_classes': len(changed)}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', required=True, type=Path)
    main(parser.parse_args().output_smali)

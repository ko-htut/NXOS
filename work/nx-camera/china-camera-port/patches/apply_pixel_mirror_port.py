"""Clone frozen v10; require a real per-camera key for OEM capture mirror."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'patched-smali-pixel-thermal-v10'
ORIGINAL = ROOT / 'roundtrip/classes.dex/original-smali'
PREFIX = 'com/mediatek/camera/feature/setting/mirror/'
CONFIG = PREFIX + 'MirrorCaptureRequestConfig.smali'
SETTING = PREFIX + 'Mirror.smali'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError('Expected a single audited source sequence')
    return text.replace(old, new, 1)


def main(output):
    output = output.resolve()
    if not BASE.is_dir() or output.exists():
        raise ValueError('Need frozen v10 and a new output directory')
    for relative in [CONFIG, SETTING]:
        if (BASE / relative).read_bytes() != (ORIGINAL / relative).read_bytes():
            raise ValueError('Mirror source differs from audited original')
    shutil.copytree(BASE, output)
    path = output / CONFIG
    text = path.read_text()
    begin = text.index('    .line 99\n', text.index('.method public configCaptureRequest('))
    end = text.index('    .line 102\n', begin)
    text = text[:begin] + '''    :cond_0
    # Use only the key advertised by this camera's actual characteristics.
    iget-object v0, p0, Lcom/mediatek/camera/feature/setting/mirror/MirrorCaptureRequestConfig;->mCaptureFlipMirrorKey:Landroid/hardware/camera2/CaptureRequest$Key;
    if-nez v0, :nx_mirror_available
    return-void
    :nx_mirror_available

''' + text[end:]
    old = '''.method public setCameraCharacteristics(Landroid/hardware/camera2/CameraCharacteristics;)V
    .registers 2

    .line 0
    return-void
.end method'''
    new = '''.method public setCameraCharacteristics(Landroid/hardware/camera2/CameraCharacteristics;)V
    .locals 4
    const/4 v0, 0x0
    iput-object v0, p0, Lcom/mediatek/camera/feature/setting/mirror/MirrorCaptureRequestConfig;->mCaptureFlipMirrorKey:Landroid/hardware/camera2/CaptureRequest$Key;
    if-eqz p1, :nx_mirror_done
    invoke-virtual {p1}, Landroid/hardware/camera2/CameraCharacteristics;->getAvailableCaptureRequestKeys()Ljava/util/List;
    move-result-object v0
    if-eqz v0, :nx_mirror_done
    invoke-interface {v0}, Ljava/util/List;->iterator()Ljava/util/Iterator;
    move-result-object v0
    :nx_mirror_next
    invoke-interface {v0}, Ljava/util/Iterator;->hasNext()Z
    move-result v1
    if-eqz v1, :nx_mirror_done
    invoke-interface {v0}, Ljava/util/Iterator;->next()Ljava/lang/Object;
    move-result-object v1
    check-cast v1, Landroid/hardware/camera2/CaptureRequest$Key;
    if-eqz v1, :nx_mirror_next
    invoke-virtual {v1}, Landroid/hardware/camera2/CaptureRequest$Key;->getName()Ljava/lang/String;
    move-result-object v2
    const-string v3, "com.mediatek.control.capture.flipmode"
    invoke-virtual {v3, v2}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
    move-result v2
    if-eqz v2, :nx_mirror_next
    iput-object v1, p0, Lcom/mediatek/camera/feature/setting/mirror/MirrorCaptureRequestConfig;->mCaptureFlipMirrorKey:Landroid/hardware/camera2/CaptureRequest$Key;
    :nx_mirror_done
    const/4 v1, 0x0
    iget-object v0, p0, Lcom/mediatek/camera/feature/setting/mirror/MirrorCaptureRequestConfig;->mCaptureFlipMirrorKey:Landroid/hardware/camera2/CaptureRequest$Key;
    if-eqz v0, :nx_mirror_flag
    const/4 v1, 0x1
    :nx_mirror_flag
    iget-object v0, p0, Lcom/mediatek/camera/feature/setting/mirror/MirrorCaptureRequestConfig;->mMirror:Lcom/mediatek/camera/feature/setting/mirror/Mirror;
    invoke-virtual {v0, v1}, Lcom/mediatek/camera/feature/setting/mirror/Mirror;->setNxMirrorSupported(Z)V
    return-void
.end method'''
    text = replace_once(text, old, new)
    # All three original supported on/off request writes remain intact.
    request_method = re.search(r'^\.method public configCaptureRequest\(.*?^\.end method', text, re.M | re.S).group()
    if request_method.count('CaptureRequest$Builder;->set(') != 3:
        raise ValueError('Expected all three original mirror writes')
    if 'getKeyCaptureFlipMirror' in request_method or request_method.count('->mCaptureFlipMirrorKey:') != 4:
        raise ValueError('Expected one validated key guard plus three supported writes')
    for method in re.findall(r'^\.method .*?^\.end method', text, re.M | re.S):
        labels = set(re.findall(r'^\s*(:[\w$]+)\s*$', method, re.M))
        targets = set(re.findall(r'^\s*(?:if-\S+|goto\S*)\s+[^\n]*?(:[\w$]+)\s*$', method, re.M))
        if not targets <= labels:
            raise ValueError('Undefined mirror branch labels: ' + str(targets - labels))
    path.write_text(text)

    path = output / SETTING
    text = path.read_text()
    text = replace_once(text, '.field private mCameraId:I', '.field private mCameraId:I\n\n.field private mNxMirrorSupported:Z')
    text = replace_once(text, '''.method public addViewEntry()V
    .registers 3''', '''.method public addViewEntry()V
    .registers 3
    iget-boolean v0, p0, Lcom/mediatek/camera/feature/setting/mirror/Mirror;->mNxMirrorSupported:Z
    if-nez v0, :nx_mirror_view_supported
    return-void
    :nx_mirror_view_supported''')
    text = replace_once(text, '''.method public refreshViewEntry()V
    .registers 4''', '''.method public refreshViewEntry()V
    .registers 4
    iget-boolean v0, p0, Lcom/mediatek/camera/feature/setting/mirror/Mirror;->mNxMirrorSupported:Z
    if-nez v0, :nx_mirror_refresh_supported
    iget-object v0, p0, Lcom/mediatek/camera/feature/setting/mirror/Mirror;->mSettingView:Lcom/mediatek/camera/feature/setting/mirror/MirrorSettingView;
    if-eqz v0, :nx_mirror_refresh_done
    const/4 v1, 0x0
    invoke-virtual {v0, v1}, Lcom/mediatek/camera/feature/setting/mirror/MirrorSettingView;->setEnabled(Z)V
    :nx_mirror_refresh_done
    return-void
    :nx_mirror_refresh_supported''')
    text += '''
.method public setNxMirrorSupported(Z)V
    .locals 0
    iput-boolean p1, p0, Lcom/mediatek/camera/feature/setting/mirror/Mirror;->mNxMirrorSupported:Z
    return-void
.end method
'''
    path.write_text(text)
    files = {p.relative_to(output).as_posix(): p for p in output.rglob('*.smali')}
    incremental = sorted(k for k, p in files.items() if sha(p) != sha(BASE / k))
    if incremental != sorted([CONFIG, SETTING]):
        raise ValueError('Unexpected incremental classes')
    changed = sorted(k for k, p in files.items() if sha(p) != sha(ORIGINAL / k))
    if len(changed) != 47:
        raise ValueError('Expected45 frozen classes plus2 mirror classes')
    audit = {'schema': 'nx1-pixel-advertised-mirror-key-port-v11', 'host_only': True,
             'phone_IO': False, 'APK_built': False, 'base_tree': str(BASE),
             'patched_smali': str(output), 'changed_classes': changed,
             'v10_incremental_changed_classes': incremental,
             'script_sha256': sha(Path(__file__)),
             'new_helper_classes': False, 'helper_DEX_changed': False,
             'key': 'com.mediatek.control.capture.flipmode',
             'capability_source': 'Per-camera public CameraCharacteristics.getAvailableCaptureRequestKeys',
             'supported_behavior': 'All3 original rear/nonmirror and front on/off request writes unchanged',
             'unsupported_behavior': 'No request write; mirror view not added and refresh disabled',
             'unchanged': ['Thermal policy/backend', 'Engine, Demo and licensing checks',
                           'Native bytes and APK assets', 'Manifest SDK/permissions/signing policy'],
             'runtime_tested': False}
    out = ROOT / 'patches/pixel-mirror-v11-manifest.json'
    out.write_text(json.dumps(audit, indent=2) + '\n')
    print(json.dumps({'tree': str(output), 'manifest': str(out), 'changed_classes': len(changed)}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-smali', required=True, type=Path)
    main(parser.parse_args().output_smali)

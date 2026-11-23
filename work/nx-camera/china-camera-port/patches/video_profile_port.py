"""Ordinary SDK CamcorderProfile lookup and validated normal Video qualities.

Mutates only the explicitly supplied fresh build tree. No phone/build/install IO.
"""
from pathlib import Path
import hashlib
import re

CP = 'Lcom/mediatek/camera/portability/CamcorderProfileEx;'
CONFIG = 'Lcom/mediatek/camera/feature/setting/videoquality/VideoQualityCaptureRequestConfig;'
QUALITY = 'Lcom/mediatek/camera/feature/setting/videoquality/VideoQuality;'
BASE = 'Lcom/mediatek/camera/common/setting/SettingBase;'


def apply_video_profile_port(target: Path) -> dict:
    target = Path(target).resolve()
    if not target.is_dir() or target.name == 'original-smali':
        raise ValueError('Need a fresh caller-owned output smali directory')
    changed, methods = [], []

    def wrap(relative, signature, owner, arguments, body):
        path = target / relative
        text = path.read_text()
        name, proto = signature.split('(', 1)
        if name + 'NxProfileLegacy(' + proto in text:
            raise ValueError('Profile port already applied: ' + relative)
        pattern = re.compile(r'^\.method ([^\n]*\b' + re.escape(signature)
                             + r')\n.*?^\.end method', re.M | re.S)
        found = list(pattern.finditer(text))
        if len(found) != 1:
            raise ValueError('Expected one original method: ' + relative + ' ' + signature)
        old = found[0].group()
        declaration = old.splitlines()[0]
        kind = 'static' if ' static ' in declaration else (
            'direct' if ' private ' in declaration else 'virtual')
        ret = signature.split(')', 1)[1]
        invoke = f'    invoke-{kind} {{{arguments}}}, {owner}->{name}NxProfileLegacy({proto}\n'
        if ret == 'V':
            invoke += '    return-void\n'
        elif ret.startswith('L') or ret.startswith('['):
            invoke += '    move-result-object v0\n    return-object v0\n'
        else:
            invoke += '    move-result v0\n    return v0\n'
        first, rest = body.split('\n', 1)
        modern = f'''{declaration}
{first}
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-ge v0, v1, :nx_profile_modern
{invoke}    :nx_profile_modern
{rest}
.end method'''
        renamed = old.replace(name + '(' + proto, name + 'NxProfileLegacy(' + proto, 1)
        path.write_text(text[:found[0].start()] + modern + '\n\n' + renamed
                        + text[found[0].end():])
        if relative not in changed:
            changed.append(relative)
        methods.append(relative + ' :: ' + signature)

    wrap('com/mediatek/camera/portability/CamcorderProfileEx.smali',
         'getProfile(II)Landroid/media/CamcorderProfile;', CP, 'p0, p1', '''    .locals 3
    if-ltz p1, :nx_profile_unsupported
    const/16 v0, 0xd
    if-gt p1, v0, :nx_profile_unsupported
    :nx_profile_lookup_start
    invoke-static {p0, p1}, Landroid/media/CamcorderProfile;->hasProfile(II)Z
    move-result v0
    if-eqz v0, :nx_profile_unsupported
    invoke-static {p0, p1}, Landroid/media/CamcorderProfile;->get(II)Landroid/media/CamcorderProfile;
    move-result-object v0
    :nx_profile_lookup_end
    .catch Ljava/lang/RuntimeException; {:nx_profile_lookup_start .. :nx_profile_lookup_end} :nx_profile_error
    return-object v0
    :nx_profile_error
    move-exception v2
    const-string v0, "NXVideoProfile"
    const-string v1, "Public exact CamcorderProfile lookup failed"
    invoke-static {v0, v1, v2}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I
    :nx_profile_unsupported
    const/4 v0, 0x0
    return-object v0''')

    config = 'com/mediatek/camera/feature/setting/videoquality/VideoQualityCaptureRequestConfig.smali'
    wrap(config, 'featureCharacteristics(II)Z', CONFIG, 'p0, p1, p2', f'''    .locals 3
    invoke-static {{p1, p2}}, {CP}->getProfile(II)Landroid/media/CamcorderProfile;
    move-result-object v0
    if-eqz v0, :nx_feature_unavailable
    iget v1, v0, Landroid/media/CamcorderProfile;->videoFrameWidth:I
    iget v2, v0, Landroid/media/CamcorderProfile;->videoFrameHeight:I
    if-lez v1, :nx_feature_unavailable
    if-lez v2, :nx_feature_unavailable
    new-instance v0, Landroid/util/Size;
    invoke-direct {{v0, v1, v2}}, Landroid/util/Size;-><init>(II)V
    iget-object v1, p0, {CONFIG}->mSupportedSizes:Ljava/util/List;
    if-eqz v1, :nx_feature_unavailable
    invoke-interface {{v1, v0}}, Ljava/util/List;->contains(Ljava/lang/Object;)Z
    move-result v0
    return v0
    :nx_feature_unavailable
    const/4 v0, 0x0
    return v0''')

    # Do not probe OEM numeric aliases through a public API, or relabel unsupported
    # aliases with an unrelated high-quality profile. Keep real standard values.
    wrap(config, 'getSupportedListQuality(I)Ljava/util/List;', CONFIG, 'p0, p1', f'''    .locals 4
    new-instance v0, Ljava/util/ArrayList;
    invoke-direct {{v0}}, Ljava/util/ArrayList;-><init>()V
    const/4 v1, 0x6
    const/4 v2, 0x5
    const/4 v3, 0x4
    filled-new-array {{v1, v2, v3}}, [I
    move-result-object v1
    invoke-direct {{p0, p1, v0, v1}}, {CONFIG}->generateSupportedList(ILjava/util/ArrayList;[I)V
    return-object v0''')

    wrap(config, 'getDefaultQuality()Ljava/lang/String;', CONFIG, 'p0', f'''    .locals 2
    iget-object v0, p0, {CONFIG}->mVideoQuality:{QUALITY}
    invoke-virtual {{v0}}, {BASE}->getSupportedPlatformValues()Ljava/util/List;
    move-result-object v0
    if-eqz v0, :nx_default_unavailable
    invoke-interface {{v0}}, Ljava/util/List;->isEmpty()Z
    move-result v1
    if-nez v1, :nx_default_unavailable
    const/4 v1, 0x0
    invoke-interface {{v0, v1}}, Ljava/util/List;->get(I)Ljava/lang/Object;
    move-result-object v0
    check-cast v0, Ljava/lang/String;
    return-object v0
    :nx_default_unavailable
    new-instance v0, Ljava/lang/IllegalStateException;
    const-string v1, "Camera exposes no supported normal video profile"
    invoke-direct {{v0, v1}}, Ljava/lang/IllegalStateException;-><init>(Ljava/lang/String;)V
    throw v0''')

    wrap('com/mediatek/camera/feature/setting/videoquality/VideoQuality.smali',
         'updateValue(Ljava/lang/String;)V', QUALITY, 'p0, p1', f'''    .locals 3
    invoke-virtual {{p0, p1}}, {QUALITY}->updateValueNxProfileLegacy(Ljava/lang/String;)V
    invoke-virtual {{p0}}, {BASE}->getSupportedPlatformValues()Ljava/util/List;
    move-result-object v0
    if-eqz v0, :nx_selection_unavailable
    invoke-interface {{v0}}, Ljava/util/List;->isEmpty()Z
    move-result v1
    if-nez v1, :nx_selection_unavailable
    invoke-virtual {{p0}}, {BASE}->getValue()Ljava/lang/String;
    move-result-object v1
    invoke-interface {{v0, v1}}, Ljava/util/List;->contains(Ljava/lang/Object;)Z
    move-result v1
    if-nez v1, :nx_selection_ready
    invoke-interface {{v0, p1}}, Ljava/util/List;->contains(Ljava/lang/Object;)Z
    move-result v1
    if-nez v1, :nx_selection_apply_default
    const/4 v1, 0x0
    invoke-interface {{v0, v1}}, Ljava/util/List;->get(I)Ljava/lang/Object;
    move-result-object p1
    check-cast p1, Ljava/lang/String;
    :nx_selection_apply_default
    invoke-virtual {{p0, p1}}, {BASE}->setValue(Ljava/lang/String;)V
    :nx_selection_ready
    return-void
    :nx_selection_unavailable
    new-instance v0, Ljava/lang/IllegalStateException;
    const-string v1, "Camera exposes no supported normal video profile"
    invoke-direct {{v0, v1}}, Ljava/lang/IllegalStateException;-><init>(Ljava/lang/String;)V
    throw v0''')

    return {
        'schema': 'nx-public-sdk-video-profile-port-v1',
        'changed_classes': sorted(changed),
        'changed_existing_methods': methods,
        'disabled_mode_or_setting_classes': [],
        'supported_normal_quality_candidates': [6, 5, 4],
        'profile_lookup':'Exact public hasProfile/get; unsupported/vendor requests return null, never HIGH substitution.',
        'default_and_stored_selection':'Default first supported standard; stale stored selection normalized to supported default.',
        'script_sha256': hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        'phone_io': False,
    }

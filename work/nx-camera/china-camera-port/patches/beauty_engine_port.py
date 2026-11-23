"""Enable the original Beauty renderer only when its original engines load.

Only edits a caller-owned fresh smali tree; no phone, policy or platform IO.
The real DealPhoto/readpixel/beauty algorithm remains unchanged.
"""
from pathlib import Path
import hashlib
import re

ENGINES = 'Ldev/nx1/cameraport/NxOemEngines;'
FLAG = 'Lcom/ft/IBingcooUtil;'
ENTRY = 'Lcom/bingcoo/camera/cutefacemode/CuteFaceModeEntry;'
PHOTO = 'Lcom/ft/TakePhoto;'


def apply_beauty_engine_port(target: Path) -> dict:
    target = Path(target).resolve()
    if not target.is_dir() or target.name == 'original-smali':
        raise ValueError('Need a fresh caller-owned smali tree')
    changed = []

    def replace(relative, signature, body, legacy=True):
        path = target / relative
        text = path.read_text()
        name, proto = signature.split('(', 1)
        if name + 'NxBeautyLegacy(' + proto in text:
            raise ValueError('Beauty engine port already applied: ' + relative)
        pattern = re.compile(r'^\.method ([^\n]*\b' + re.escape(signature)
                             + r')\n.*?^\.end method', re.M | re.S)
        matches = list(pattern.finditer(text))
        if len(matches) != 1:
            raise ValueError('Expected one method: ' + relative + ' ' + signature)
        old = matches[0].group()
        replacement = old.splitlines()[0] + '\n' + body + '\n.end method'
        if legacy:
            replacement += '\n\n' + old.replace(name + '(' + proto,
                                                name + 'NxBeautyLegacy(' + proto, 1)
        path.write_text(text[:matches[0].start()] + replacement + text[matches[0].end():])
        if relative not in changed:
            changed.append(relative)

    # The caller deliberately leaves this original method intact for this module.
    replace('com/ft/IBingcooUtil.smali', 'bingcooCameraEnable()Z', f'''    .locals 3
    invoke-static {{}}, {ENGINES}->isReady()Z
    move-result v0
    if-eqz v0, :nx_beauty_unavailable
    :nx_beauty_flag_start
    invoke-static {{}}, {FLAG}->bingcooCameraEnableNxBeautyLegacy()Z
    move-result v0
    :nx_beauty_flag_end
    .catch Ljava/lang/RuntimeException; {{:nx_beauty_flag_start .. :nx_beauty_flag_end}} :nx_beauty_flag_error
    .catch Ljava/lang/LinkageError; {{:nx_beauty_flag_start .. :nx_beauty_flag_end}} :nx_beauty_flag_error
    return v0
    :nx_beauty_flag_error
    move-exception v2
    const-string v0, "NXOemEngines"
    const-string v1, "Original optional engine flag unavailable"
    invoke-static {{v0, v1, v2}}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I
    :nx_beauty_unavailable
    const/4 v0, 0x0
    return v0''')

    replace('com/bingcoo/camera/cutefacemode/CuteFaceModeEntry.smali',
            'isSupport(Lcom/mediatek/camera/common/device/CameraDeviceManagerFactory$CameraApi;Landroid/app/Activity;)Z',
            f'''    .locals 1
    invoke-static {{}}, {FLAG}->bingcooCameraEnable()Z
    move-result v0
    if-eqz v0, :nx_beauty_entry_unavailable
    invoke-virtual {{p0, p1, p2}}, {ENTRY}->isSupportNxBeautyLegacy(Lcom/mediatek/camera/common/device/CameraDeviceManagerFactory$CameraApi;Landroid/app/Activity;)Z
    move-result v0
    return v0
    :nx_beauty_entry_unavailable
    const/4 v0, 0x0
    return v0''')

    # Original CameraHolder.setStatics selects SnapMethod0. Its actual capture
    # uses the original GL readpixel/JPEG route; this dummy warm-up is optional.
    replace('com/ft/TakePhoto.smali', 'RunEmpty(Lcom/ft/TakePhoto$PhotoPack;)V', f'''    .locals 2
    sget v0, Lcom/ft/CameraParam$ConfigBag;->SnapMethod:I
    const/4 v1, 0x2
    if-eq v0, v1, :nx_graphicbuffer_warmup
    return-void
    :nx_graphicbuffer_warmup
    invoke-virtual {{p0, p1}}, {PHOTO}->RunEmptyNxBeautyLegacy(Lcom/ft/TakePhoto$PhotoPack;)V
    return-void''')

    activity = target / 'com/mediatek/camera/CameraActivity.smali'
    text = activity.read_text()
    old_project = '''    const-string p1, "ro.custom.project.code"

    invoke-static {p1, v0}, Landroid/os/SystemProperties;->get(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;

    move-result-object p1'''
    old_display = '''    const-string p1, "ro.build.display.id"

    invoke-static {p1, v0}, Landroid/os/SystemProperties;->get(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;

    move-result-object p1'''
    if text.count(old_project) != 1 or text.count(old_display) != 1:
        raise ValueError('Expected two audited optional CameraActivity logging reads')
    text = text.replace(old_project, '    const-string p1, "(not queried)"', 1)
    text = text.replace(old_display,
                        '    sget-object p1, Landroid/os/Build;->DISPLAY:Ljava/lang/String;', 1)
    activity.write_text(text)
    changed.append(activity.relative_to(target).as_posix())

    # Record the actual ignored Monkey init result. p2 is immediately replaced
    # by new PreviewMng in the original code, so no register expansion is needed.
    render = target / 'com/ft/CameraRender.smali'
    text = render.read_text()
    monkey_call = '    invoke-static {p2, v0}, Lcom/gm/Monkey;->InitGM(Landroid/content/res/AssetManager;Landroid/content/Context;)I'
    if text.count(monkey_call) != 1:
        raise ValueError('Expected one original Monkey.InitGM call')
    text = text.replace(monkey_call, monkey_call + f'''
    move-result p2
    invoke-static {{p2}}, {ENGINES}->recordMonkeyInitStatus(I)V''', 1)
    render.write_text(text)
    changed.append(render.relative_to(target).as_posix())

    # Observe the real asynchronous face initialization after its original worker
    # returns. Do not rely on the immediate InitSDK/LibReady boolean or alter it.
    face = target / 'com/bingcoo/face/FindFace2.smali'
    text = face.read_text()
    face_call = '    invoke-static {p1}, Lcom/bingcoo/face/FindFace2;->do_init(Landroid/content/Context;)Z'
    if text.count(face_call) != 1:
        raise ValueError('Expected one face worker initialization call')
    text = text.replace(face_call, face_call + f'''
    invoke-static {{}}, Lcom/colorreco/libface/CRFaceV4;->getInstance()Lcom/colorreco/libface/CRFaceV4;
    move-result-object v0
    invoke-virtual {{v0}}, Lcom/colorreco/libface/CRFaceV4;->getInitState()I
    move-result v0
    invoke-static {{v0}}, {ENGINES}->recordFaceInitState(I)V''', 1)
    face.write_text(text)
    changed.append(face.relative_to(target).as_posix())

    return {
        'schema': 'nx-original-factory-beauty-engine-port-v2',
        'changed_classes': sorted(changed),
        'disabled_mode_or_setting_classes': [],
        'restored_factory_mode_entry': 'com/bingcoo/camera/cutefacemode/CuteFaceModeEntry.smali',
        'real_engine_class_gate': [
            'com.bingcoo.BCR', 'com.colorreco.libface.CRFaceV4', 'com.gm.Monkey',
            'com.sc.util.GLFunc', 'com.sc.util.BcCoder'],
        'copied_original_libraries': ['libbcr.so', 'libcrfaceV4.so', 'libgmgl.so',
                                      'libglf.so', 'libbcco.so', 'libbcgbsnap.so'],
        'snapshot_route': 'Original CameraHolder selects SnapMethod0; actual DealPhoto, GL readpixels, original Beauty algorithms and JPEG codec are unchanged.',
        'warmup_guard': 'Skip dummy GBSnap warm-up for existing SnapMethod0/1; preserve original2 path, which is not selected by CameraHolder.',
        'optional_debug_reads': 'Omit private project-code logging read; use public Build.DISPLAY for build logging.',
        'init_observability': 'Log actual Monkey.InitGM result and CRFaceV4 native state after delayed worker init; all original checks, FakeContext and return values remain unchanged.',
        'global_effect': 'Original native preview also applies to normal Photo/Video; real-device regression required before acceptance.',
        'night_substitution': False,
        'security_policy_changes': False,
        'private_platform_libraries_copied': False,
        'script_sha256': hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        'phone_io': False,
    }

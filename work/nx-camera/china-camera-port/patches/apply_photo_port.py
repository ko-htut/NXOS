"""Apply a reviewed ordinary-app Photo port to a NEW smali tree only.

Original APK/canonical smali are immutable inputs. No phone or system changes.
This does not assert runtime compatibility; root owns installation and tests.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'roundtrip/classes.dex/original-smali'
TARGET = ROOT / 'patched-smali'
HELPER = 'Ldev/nx1/cameraport/NxSdkCompat;'
changed = []


def need(value, reason):
    if not value:
        raise ValueError(reason)


def method(path, signature, modern_body, legacy=True):
    target = TARGET / path
    text = target.read_text()
    regex = re.compile(r'^\.method ([^\n]*\b' + re.escape(signature) + r')\n.*?^\.end method', re.M | re.S)
    matches = list(regex.finditer(text))
    need(len(matches) == 1, 'Expected one original method: ' + path + ' ' + signature)
    old = matches[0].group()
    declaration = old.splitlines()[0]
    if legacy:
        name, proto = signature.split('(', 1)
        renamed = old.replace(name + '(' + proto, name + 'NxLegacy(' + proto, 1)
        replacement = declaration + '\n' + modern_body + '\n.end method\n\n' + renamed
    else:
        replacement = declaration + '\n' + modern_body + '\n.end method'
    target.write_text(text[:matches[0].start()] + replacement + text[matches[0].end():])
    if path not in changed:
        changed.append(path)


def list_body(field, permissions, legacy_name):
    rows = ['    .locals 2', '    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I',
            '    const/16 v1, 0x1d', '    if-lt v0, v1, :nx_legacy']
    for permission in permissions:
        rows += [f'    iget-object v0, p0, Lcom/mediatek/camera/common/permission/PermissionManager;->{field}:Ljava/util/List;',
                 f'    const-string v1, "android.permission.{permission}"',
                 '    invoke-interface {v0, v1}, Ljava/util/List;->add(Ljava/lang/Object;)Z']
    rows += ['    return-void', '    :nx_legacy',
             f'    invoke-direct {{p0}}, Lcom/mediatek/camera/common/permission/PermissionManager;->{legacy_name}NxLegacy()V',
             '    return-void']
    return '\n'.join(rows)


def main(include_video=False, include_beauty_engine=False, output_smali=None):
    global TARGET
    if output_smali is not None:
        TARGET = Path(output_smali).resolve()
    need(not include_beauty_engine or include_video,
         'The Beauty engine candidate requires the validated Photo+Video baseline')
    need(SOURCE.is_dir() and not TARGET.exists(), 'Need immutable originals and a new output directory')
    shutil.copytree(SOURCE, TARGET)
    method('com/mediatek/camera/CameraApplication.smali', 'onCreate()V', f'''    .locals 0
    invoke-static {{p0}}, {HELPER}->initialize(Landroid/content/Context;)V
    invoke-virtual {{p0}}, Lcom/mediatek/camera/CameraApplication;->onCreateNxLegacy()V
    return-void''')
    permission = 'com/mediatek/camera/common/permission/PermissionManager.smali'
    method(permission, 'initCameraLaunchPermissionList()V', list_body('mLaunchPermissionList', ['CAMERA', 'RECORD_AUDIO'], 'initCameraLaunchPermissionList'))
    method(permission, 'initCameraAllPermissionList()V', list_body('mAllPermissionList', ['CAMERA', 'RECORD_AUDIO', 'ACCESS_COARSE_LOCATION', 'ACCESS_FINE_LOCATION'], 'initCameraAllPermissionList'))
    method(permission, 'checkCameraLaunchPermissions()Z', f'''    .locals 2
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    invoke-static {{}}, {HELPER}->cameraPermissionsReady()Z
    move-result v0
    return v0
    :nx_legacy
    invoke-virtual {{p0}}, Lcom/mediatek/camera/common/permission/PermissionManager;->checkCameraLaunchPermissionsNxLegacy()Z
    move-result v0
    return v0''')
    method(permission, 'isCameraLaunchPermissionsResultReady([Ljava/lang/String;[I)Z', f'''    .locals 2
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    invoke-static {{}}, {HELPER}->cameraPermissionsReady()Z
    move-result v0
    return v0
    :nx_legacy
    invoke-virtual {{p0, p1, p2}}, Lcom/mediatek/camera/common/permission/PermissionManager;->isCameraLaunchPermissionsResultReadyNxLegacy([Ljava/lang/String;[I)Z
    move-result v0
    return v0''')

    storage = 'com/mediatek/camera/common/storage/Storage.smali'
    method(storage, 'getAvailableSpace(Ljava/lang/String;)J', f'''    .locals 2
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    invoke-static {{}}, {HELPER}->availableSpace()J
    move-result-wide v0
    return-wide v0
    :nx_legacy
    invoke-direct {{p0, p1}}, Lcom/mediatek/camera/common/storage/Storage;->getAvailableSpaceNxLegacy(Ljava/lang/String;)J
    move-result-wide v0
    return-wide v0''')
    method(storage, 'isDefaultPathCanUsed()Z', f'''    .locals 4
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    invoke-static {{}}, {HELPER}->availableSpace()J
    move-result-wide v0
    const-wide/16 v2, 0x0
    cmp-long v0, v0, v2
    if-lez v0, :nx_unavailable
    const/4 v0, 0x1
    return v0
    :nx_unavailable
    const/4 v0, 0x0
    return v0
    :nx_legacy
    invoke-direct {{p0}}, Lcom/mediatek/camera/common/storage/Storage;->isDefaultPathCanUsedNxLegacy()Z
    move-result v0
    return v0''')
    method(storage, 'isExtendStorageCanUsed()Z', '''    .locals 2
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    const/4 v0, 0x0
    return v0
    :nx_legacy
    invoke-direct {p0}, Lcom/mediatek/camera/common/storage/Storage;->isExtendStorageCanUsedNxLegacy()Z
    move-result v0
    return v0''')
    method(storage, 'mkFileDir(Ljava/lang/String;)V', '''    .locals 2
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    return-void
    :nx_legacy
    invoke-static {p0}, Lcom/mediatek/camera/common/storage/Storage;->mkFileDirNxLegacy(Ljava/lang/String;)V
    return-void''')

    request = 'com/mediatek/camera/common/storage/MediaSaver$Request.smali'
    method(request, 'savePhotoRequest()V', f'''    .locals 3
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    iget-object v0, p0, Lcom/mediatek/camera/common/storage/MediaSaver$Request;->this$0:Lcom/mediatek/camera/common/storage/MediaSaver;
    invoke-static {{v0}}, Lcom/mediatek/camera/common/storage/MediaSaver;->-$$Nest$fgetmContentResolver(Lcom/mediatek/camera/common/storage/MediaSaver;)Landroid/content/ContentResolver;
    move-result-object v0
    iget-object v1, p0, Lcom/mediatek/camera/common/storage/MediaSaver$Request;->mData:[B
    iget-object v2, p0, Lcom/mediatek/camera/common/storage/MediaSaver$Request;->mValues:Landroid/content/ContentValues;
    invoke-static {{v0, v1, v2}}, {HELPER}->savePhoto(Landroid/content/ContentResolver;[BLandroid/content/ContentValues;)Landroid/net/Uri;
    move-result-object v0
    iput-object v0, p0, Lcom/mediatek/camera/common/storage/MediaSaver$Request;->mUri:Landroid/net/Uri;
    return-void
    :nx_legacy
    invoke-direct {{p0}}, Lcom/mediatek/camera/common/storage/MediaSaver$Request;->savePhotoRequestNxLegacy()V
    return-void''')

    boost = 'com/mediatek/camera/common/utils/CpuBoost.smali'
    method(boost, 'boostSysRes(Ljava/lang/String;)V', '''    .locals 1
    :nx_try_start
    const-string v0, "com.mediatek.powerhalmgr.PowerHalMgrFactory"
    invoke-static {v0}, Ljava/lang/Class;->forName(Ljava/lang/String;)Ljava/lang/Class;
    invoke-virtual {p0, p1}, Lcom/mediatek/camera/common/utils/CpuBoost;->boostSysResNxLegacy(Ljava/lang/String;)V
    :nx_try_end
    .catch Ljava/lang/ClassNotFoundException; {:nx_try_start .. :nx_try_end} :nx_optional_missing
    .catch Ljava/lang/RuntimeException; {:nx_try_start .. :nx_try_end} :nx_optional_missing
    .catch Ljava/lang/LinkageError; {:nx_try_start .. :nx_try_end} :nx_optional_missing
    goto :nx_done
    :nx_optional_missing
    move-exception v0
    :nx_done
    return-void''')
    if not include_beauty_engine:
        method('com/ft/IBingcooUtil.smali', 'bingcooCameraEnable()Z', '''    .locals 1
    const/4 v0, 0x0
    return v0''', legacy=False)

    # The stock fast-start path finalizes a deferred preview OutputConfiguration.
    # On the guest framework it fails after onConfigured with "Deferred config
    # is not part of this session". Reuse the existing concrete-surface path:
    # wait for TextureView readiness, then create the complete normal session.
    method('com/mediatek/camera/common/mode/photo/DeviceInfo.smali', 'getNeedFastStartPreview()Z', '''    .locals 2
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-lt v0, v1, :nx_legacy
    const/4 v0, 0x0
    return v0
    :nx_legacy
    invoke-virtual {p0}, Lcom/mediatek/camera/common/mode/photo/DeviceInfo;->getNeedFastStartPreviewNxLegacy()Z
    move-result v0
    return v0''')

    # Activity.getDisplayId is hidden. Route its sole OEM call through ordinary
    # Context.getDisplay/WindowManager + public Display.getDisplayId instead.
    display_call_count = 0
    display_pattern = re.compile(
        r'invoke-virtual(?P<range>/range)? \{(?P<registers>[^}]+)\}, '
        r'Landroid/(?:app/Activity|content/Context|content/ContextWrapper);->getDisplayId\(\)I')
    for target in TARGET.rglob('*.smali'):
        text = target.read_text()
        updated, count = display_pattern.subn(
            lambda match: 'invoke-static' + (match.group('range') or '') +
            ' {' + match.group('registers') + '}, ' + HELPER +
            '->displayId(Landroid/content/Context;)I', text)
        if count:
            target.write_text(updated)
            relative = target.relative_to(TARGET).as_posix()
            if relative not in changed:
                changed.append(relative)
            display_call_count += count
    need(display_call_count == 1, 'Expected the audited single hidden getDisplayId invocation')

    # Restrict the prototype to ordinary Photo/Video paths. Vendor modes and
    # raw/HEIF/burst/removable-storage paths are not represented as supported.
    core = {'PhotoModeEntry.smali', 'IntentPhotoModeEntry.smali', 'VideoModeEntry.smali', 'IntentVideoModeEntry.smali'}
    disabled = []
    for target in TARGET.rglob('*Entry.smali'):
        relative = target.relative_to(TARGET).as_posix()
        is_vendor_mode = '/feature/mode/' in relative or '/com/bingcoo/camera/' in '/' + relative
        is_unported_setting = target.name in {'DngEntry.smali', 'FormatEntry.smali', 'VssFormatEntry.smali', 'StoragePathEntry.smali', 'ContinuousShotEntry.smali', 'SlowMotionQualityEntry.smali', 'DisplayP3Entry.smali'}
        if include_beauty_engine and relative == 'com/bingcoo/camera/cutefacemode/CuteFaceModeEntry.smali':
            continue
        if (is_vendor_mode and target.name not in core) or is_unported_setting:
            text = target.read_text()
            signatures = re.findall(r'^\.method [^\n]*\b(isSupport\([^\n]*\)Z)\s*$', text, re.M)
            need(len(signatures) == 1, 'Unsupported mode must have one capability method: ' + relative)
            method(relative, signatures[0], '    .locals 1\n    const/4 v0, 0x0\n    return v0', legacy=False)
            disabled.append(relative)
    video_report = None
    if include_video:
        from video_port import apply_video_port
        video_report = apply_video_port(TARGET)
        need(isinstance(video_report, dict), 'Video module must provide its audit')
        from video_profile_port import apply_video_profile_port
        profile_report = apply_video_profile_port(TARGET)
        need(isinstance(profile_report, dict), 'Video profile module must provide its audit')
        video_report['profile_port'] = profile_report
        for relative in profile_report['changed_classes']:
            if relative not in video_report['changed_classes']:
                video_report['changed_classes'].append(relative)
        for relative in video_report['changed_classes']:
            if relative not in changed:
                changed.append(relative)
        for relative in video_report.get('disabled_mode_or_setting_classes', []):
            if relative not in disabled:
                disabled.append(relative)
    beauty_report = None
    if include_beauty_engine:
        from beauty_engine_port import apply_beauty_engine_port
        beauty_report = apply_beauty_engine_port(TARGET)
        for relative in beauty_report['changed_classes']:
            if relative not in changed:
                changed.append(relative)
    schema = ('nx1-original-factory-engine-camera-port-patches-v9' if include_beauty_engine else
              'nx1-normal-camera-photo-video-port-patches-v7' if include_video else
              'nx1-normal-camera-photo-port-patches-v7')
    report = {'schema': schema, 'phone_io': False,
              'APK_modified': False, 'canonical_smali_modified': False,
              'source_smali': str(SOURCE), 'patched_smali': str(TARGET),
              'changed_classes': sorted(changed), 'disabled_mode_or_setting_classes': sorted(disabled),
              'helper_namespace': 'dev.nx1.cameraport', 'minimum_migrated_API': 29,
              'scoped_storage_volume': 'external_primary', 'target_SDK_changed': False,
              'permissions_faked_or_granted': False, 'OS_or_security_policy_modified': False,
              'patch_script_sha256': hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
              'helper_source_sha256': hashlib.sha256((ROOT / 'root-helper/dev/nx1/cameraport/NxSdkCompat.java').read_bytes()).hexdigest(),
              'limits': ['Normal Photo first; Video retains existing public-PFD path and requires root runtime validation.',
                         'Bingcoo/advanced vendor, RAW/DNG/HEIF, burst and secondary-SD modes are unavailable in this prototype.',
                         'No platform signing, permission grants, hidden API exemption or linker-policy changes.']}
    if include_video:
        report['video_port'] = video_report
        report['video_helper_source_sha256'] = hashlib.sha256((ROOT / 'video-helper/dev/nx1/cameraport/NxVideoStore.java').read_bytes()).hexdigest()
        report['limits'][0] = 'Normal Photo and Video use standard SDK storage lifecycles; both still require real-device capture and playback validation.'
    if include_beauty_engine:
        report['beauty_engine_port'] = beauty_report
        report['engine_helper_source_sha256'] = hashlib.sha256((ROOT / 'oem-engine-helper/dev/nx1/cameraport/NxOemEngines.java').read_bytes()).hexdigest()
        report['limits'][1] = 'Only original Beauty is conditionally restored for testing. Night and other advanced modes remain unavailable; no substitute Night processing is introduced.'
        report['limits'].append('Global original engine preview and Beauty processing require actual native initialization and Photo/Video/Beauty regression validation.')
    (ROOT / 'patches/patch-manifest.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'changed_class_count': len(changed), 'disabled_entries': len(disabled), 'manifest': str(ROOT / 'patches/patch-manifest.json')}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--include-video', action='store_true')
    parser.add_argument('--include-beauty-engine', action='store_true')
    parser.add_argument('--output-smali', type=Path, help='A new output tree; immutable original smali is always the input.')
    args = parser.parse_args()
    main(include_video=args.include_video, include_beauty_engine=args.include_beauty_engine,
         output_smali=args.output_smali)

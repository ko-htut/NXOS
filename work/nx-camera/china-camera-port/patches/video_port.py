"""Apply the ordinary-SDK normal Video port to a caller-owned fresh smali tree.

This module never finds a phone, edits the canonical input, builds, signs, or
installs an APK. The parent build calls apply_video_port(fresh_tree).
"""
from pathlib import Path
import hashlib
import re

STORE = 'Ldev/nx1/cameraport/NxVideoStore;'
OUTPUT = 'Ldev/nx1/cameraport/NxVideoStore$Output;'
VH = 'Lcom/mediatek/camera/common/mode/video/VideoHelper;'
VM = 'Lcom/mediatek/camera/common/mode/video/VideoMode;'
SPEC = 'Lcom/mediatek/camera/common/mode/video/recorder/IRecorder$RecorderSpec;'
REC = 'Lcom/mediatek/camera/common/mode/video/recorder/IRecorder;'
VS = 'Lcom/mediatek/camera/common/mode/video/VideoMode$VideoState;'
REQ = 'Lcom/mediatek/camera/common/storage/MediaSaver$Request;'
SAVER = 'Lcom/mediatek/camera/common/storage/MediaSaver;'
CTX = 'Lcom/mediatek/camera/common/ICameraContext;'
LISTENER = 'Lcom/mediatek/camera/common/storage/MediaSaver$MediaSaverListener;'
UI = 'Lcom/mediatek/camera/common/IAppUi;'


def apply_video_port(target: Path) -> dict:
    target = Path(target).resolve()
    if not target.is_dir() or target.name == 'original-smali':
        raise ValueError('Need a fresh caller-owned output smali directory')
    changed = []
    methods = []
    disabled = []

    def edit(relative, signature, body, keep_legacy=True):
        path = target / relative
        text = path.read_text()
        name, proto = signature.split('(', 1)
        if name + 'NxVideoLegacy(' + proto in text:
            raise ValueError('Video patch already applied: ' + relative + ' ' + signature)
        pattern = re.compile(r'^\.method ([^\n]*\b' + re.escape(signature)
                             + r')\n.*?^\.end method', re.M | re.S)
        found = list(pattern.finditer(text))
        if len(found) != 1:
            raise ValueError('Expected one method: ' + relative + ' ' + signature)
        old = found[0].group()
        declaration = old.splitlines()[0]
        replacement = declaration + '\n' + body + '\n.end method'
        if keep_legacy:
            renamed = old.replace(name + '(' + proto, name + 'NxVideoLegacy(' + proto, 1)
            replacement += '\n\n' + renamed
        path.write_text(text[:found[0].start()] + replacement + text[found[0].end():])
        if relative not in changed:
            changed.append(relative)
        methods.append(relative + ' :: ' + signature)

    def gated(relative, signature, body, owner, registers='p0', private=False):
        # The public-SDK migration applies from scoped-storage Android onward.
        # The canonical legacy implementation remains available below API29.
        name, proto = signature.split('(', 1)
        ret = signature.split(')', 1)[1]
        kind = 'direct' if private else 'virtual'
        legacy = (f'    invoke-{kind} {{{registers}}}, {owner}->{name}NxVideoLegacy({proto}\n')
        if ret == 'V':
            legacy += '    return-void\n'
        elif ret.startswith('L') or ret.startswith('['):
            legacy += '    move-result-object v0\n    return-object v0\n'
        else:
            legacy += '    move-result v0\n    return v0\n'
        first, rest = body.split('\n', 1)
        probe = f'''{first}
    sget v0, Landroid/os/Build$VERSION;->SDK_INT:I
    const/16 v1, 0x1d
    if-ge v0, v1, :nx_video_modern
{legacy}    :nx_video_modern
{rest}'''
        edit(relative, signature, probe)

    helper = 'com/mediatek/camera/common/mode/video/VideoHelper.smali'
    mode = 'com/mediatek/camera/common/mode/video/VideoMode.smali'
    request = 'com/mediatek/camera/common/storage/MediaSaver$Request.smali'
    callback = 'com/mediatek/camera/common/mode/video/VideoMode$3.smali'

    path = target / helper
    text = path.read_text()
    if 'mNxVideoOutput:' in text:
        raise ValueError('Video owner field already exists')
    text = text.replace('# instance fields',
                        '# instance fields\n.field private mNxVideoOutput:' + OUTPUT + '\n', 1)
    if 'mNxVideoOutput:' not in text:
        raise ValueError('Cannot add video owner field')
    path.write_text(text)

    gated(helper, 'getVideoTempPath()Ljava/lang/String;', f'''    .locals 2
    iget-object v0, p0, {VH}->mTempPath:Ljava/lang/String;
    invoke-static {{v0}}, {STORE}->previewPath(Ljava/lang/String;)Ljava/lang/String;
    move-result-object v0
    iput-object v0, p0, {VH}->mTempPath:Ljava/lang/String;
    return-object v0''', VH)

    gated(helper, 'getVideoFD()Ljava/io/FileDescriptor;', f'''    .locals 4
    iget-object v0, p0, {VH}->mNxVideoOutput:{OUTPUT}
    if-nez v0, :nx_have_video_output
    new-instance v0, Landroid/content/ContentValues;
    invoke-direct {{v0}}, Landroid/content/ContentValues;-><init>()V
    invoke-direct {{p0}}, {VH}->createVideoName()Ljava/lang/String;
    move-result-object v1
    const-string v2, "_display_name"
    invoke-virtual {{v0, v2, v1}}, Landroid/content/ContentValues;->put(Ljava/lang/String;Ljava/lang/String;)V
    sget-object v1, {VH}->sProfile:Landroid/media/CamcorderProfile;
    iget v2, v1, Landroid/media/CamcorderProfile;->videoFrameWidth:I
    invoke-static {{v2}}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
    move-result-object v2
    const-string v3, "width"
    invoke-virtual {{v0, v3, v2}}, Landroid/content/ContentValues;->put(Ljava/lang/String;Ljava/lang/Integer;)V
    iget v2, v1, Landroid/media/CamcorderProfile;->videoFrameHeight:I
    invoke-static {{v2}}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
    move-result-object v2
    const-string v3, "height"
    invoke-virtual {{v0, v3, v2}}, Landroid/content/ContentValues;->put(Ljava/lang/String;Ljava/lang/Integer;)V
    invoke-static {{v0}}, {STORE}->begin(Landroid/content/ContentValues;){OUTPUT}
    move-result-object v0
    iput-object v0, p0, {VH}->mNxVideoOutput:{OUTPUT}
    invoke-static {{v0}}, {STORE}->uri({OUTPUT})Landroid/net/Uri;
    move-result-object v1
    iput-object v1, p0, {VH}->mUri:Landroid/net/Uri;
    :nx_have_video_output
    invoke-static {{v0}}, {STORE}->descriptor({OUTPUT})Ljava/io/FileDescriptor;
    move-result-object v0
    return-object v0''', VH)

    # Three adapters keep OEM field access out of the independently SDK-compiled helper.
    adapters = f'''
.method public nxCloseVideoWriter()V
    .locals 2
    iget-object v0, p0, {VH}->mNxVideoOutput:{OUTPUT}
    invoke-static {{v0}}, {STORE}->closeWriter({OUTPUT})Z
    iget-object v0, p0, {VH}->mTempPath:Ljava/lang/String;
    invoke-static {{v0}}, {STORE}->deletePreview(Ljava/lang/String;)V
    const/4 v0, 0x0
    iput-object v0, p0, {VH}->mTempPath:Ljava/lang/String;
    return-void
.end method

.method public nxVideoRecorderFailed()V
    .locals 1
    iget-object v0, p0, {VH}->mNxVideoOutput:{OUTPUT}
    invoke-static {{v0}}, {STORE}->recorderFailed({OUTPUT})V
    return-void
.end method

.method public nxAbortVideo()V
    .locals 2
    iget-object v0, p0, {VH}->mNxVideoOutput:{OUTPUT}
    if-eqz v0, :nx_abort_done
    invoke-static {{v0}}, {STORE}->abort({OUTPUT})V
    const/4 v1, 0x0
    iput-object v1, p0, {VH}->mNxVideoOutput:{OUTPUT}
    iput-object v1, p0, {VH}->mUri:Landroid/net/Uri;
    :nx_abort_done
    return-void
.end method

.method public nxDetachStoppedVideo()Landroid/net/Uri;
    .locals 2
    iget-object v0, p0, {VH}->mNxVideoOutput:{OUTPUT}
    invoke-static {{v0}}, {STORE}->detachStopped({OUTPUT})Landroid/net/Uri;
    move-result-object v0
    const/4 v1, 0x0
    iput-object v1, p0, {VH}->mNxVideoOutput:{OUTPUT}
    return-object v0
.end method
'''
    with path.open('a') as output_file:
        output_file.write(adapters)

    # This method is invoked before both preview preparation and actual recording.
    # Preserve guards, but place configuration/output creation inside the error handler.
    gated(mode, 'initRecorder(Z)Z', f'''    .locals 5
    invoke-virtual {{p0}}, {VM}->getVideoState(){VS}
    move-result-object v0
    sget-object v1, {VS}->STATE_RECORDING:{VS}
    if-eq v0, v1, :nx_init_guarded
    if-nez p1, :nx_init_begin
    sget-object v1, {VS}->STATE_PRE_RECORDING:{VS}
    if-eq v0, v1, :nx_init_guarded
    :nx_init_begin
    invoke-direct {{p0}}, {VM}->releaseRecorder()V
    iget-object v0, p0, {VM}->mVideoHelper:{VH}
    if-eqz v0, :nx_init_no_old_owner
    invoke-virtual {{v0}}, {VH}->nxAbortVideo()V
    :nx_init_no_old_owner
    :nx_init_try_start
    new-instance v0, Lcom/mediatek/camera/common/mode/video/recorder/NormalRecorder;
    invoke-direct {{v0}}, Lcom/mediatek/camera/common/mode/video/recorder/NormalRecorder;-><init>()V
    iput-object v0, p0, {VM}->mRecorder:{REC}
    invoke-direct {{p0, p1}}, {VM}->configRecorderSpec(Z){SPEC}
    move-result-object v1
    invoke-interface {{v0, v1}}, {REC}->init({SPEC})V
    invoke-direct {{p0, p1}}, {VM}->initForHal3(Z)V
    :nx_init_try_end
    .catch Ljava/lang/RuntimeException; {{:nx_init_try_start .. :nx_init_try_end}} :nx_init_failure
    const/4 v0, 0x1
    return v0
    :nx_init_failure
    move-exception v4
    invoke-direct {{p0}}, {VM}->releaseRecorder()V
    iget-object v0, p0, {VM}->mVideoHelper:{VH}
    if-eqz v0, :nx_init_log_failure
    invoke-virtual {{v0}}, {VH}->nxAbortVideo()V
    :nx_init_log_failure
    const-string v0, "NXVideoStore"
    const-string v1, "Normal video recorder initialization failed"
    invoke-static {{v0, v1, v4}}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I
    :nx_init_guarded
    const/4 v0, 0x0
    return v0''', VM, 'p0, p1')

    gated(mode, 'releaseRecorder()V', f'''    .locals 4
    iget-object v0, p0, {VM}->mRecorder:{REC}
    const/4 v1, 0x0
    iput-object v1, p0, {VM}->mRecorder:{REC}
    if-eqz v0, :nx_release_writer
    :nx_reset_start
    invoke-interface {{v0}}, {REC}->reset()V
    :nx_reset_end
    .catch Ljava/lang/RuntimeException; {{:nx_reset_start .. :nx_reset_end}} :nx_reset_error
    goto :nx_native_release
    :nx_reset_error
    move-exception v1
    iget-object v2, p0, {VM}->mVideoHelper:{VH}
    if-eqz v2, :nx_native_release
    invoke-virtual {{v2}}, {VH}->nxVideoRecorderFailed()V
    :nx_native_release
    :nx_release_start
    invoke-interface {{v0}}, {REC}->release()V
    :nx_release_end
    .catch Ljava/lang/RuntimeException; {{:nx_release_start .. :nx_release_end}} :nx_release_error
    goto :nx_release_writer
    :nx_release_error
    move-exception v1
    iget-object v2, p0, {VM}->mVideoHelper:{VH}
    if-eqz v2, :nx_release_writer
    invoke-virtual {{v2}}, {VH}->nxVideoRecorderFailed()V
    :nx_release_writer
    iget-object v0, p0, {VM}->mVideoHelper:{VH}
    if-eqz v0, :nx_release_done
    invoke-virtual {{v0}}, {VH}->nxCloseVideoWriter()V
    :nx_release_done
    return-void''', VM, private=True)

    gated(mode, 'deleteCurrentFile()V', f'''    .locals 2
    invoke-direct {{p0}}, {VM}->releaseRecorder()V
    iget-object v0, p0, {VM}->mVideoHelper:{VH}
    if-eqz v0, :nx_delete_done
    invoke-virtual {{v0}}, {VH}->nxAbortVideo()V
    :nx_delete_done
    return-void''', VM)

    gated(mode, 'addFileToMediaStore()V', f'''    .locals 5
    const/4 v4, 0x0
    :nx_queue_try_start
    invoke-direct {{p0}}, {VM}->releaseRecorder()V
    iget-object v0, p0, {VM}->mVideoHelper:{VH}
    invoke-virtual {{v0}}, {VH}->nxDetachStoppedVideo()Landroid/net/Uri;
    move-result-object v4
    iget-object v0, p0, {VM}->mCameraContext:{CTX}
    invoke-interface {{v0}}, {CTX}->getMediaSaver(){SAVER}
    move-result-object v0
    const/4 v1, 0x0
    iget-object v2, p0, {VM}->mFileSavedListener:{LISTENER}
    invoke-virtual {{v0, v1, v4, v2}}, {SAVER}->addSaveRequest(Ljava/lang/String;Landroid/net/Uri;{LISTENER})V
    :nx_queue_try_end
    .catch Ljava/lang/RuntimeException; {{:nx_queue_try_start .. :nx_queue_try_end}} :nx_queue_failure
    return-void
    :nx_queue_failure
    move-exception v3
    if-eqz v4, :nx_queue_attached_abort
    invoke-static {{v4}}, {STORE}->abortQueued(Landroid/net/Uri;)V
    :nx_queue_attached_abort
    iget-object v0, p0, {VM}->mVideoHelper:{VH}
    if-eqz v0, :nx_queue_restore_ui
    invoke-virtual {{v0}}, {VH}->nxAbortVideo()V
    :nx_queue_restore_ui
    const-string v0, "NXVideoStore"
    const-string v1, "Normal video could not enter save queue"
    invoke-static {{v0, v1, v3}}, Landroid/util/Log;->w(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)I
    const/4 v0, 0x0
    invoke-direct {{p0, v0}}, {VM}->doAfterRecorderStoped(Z)V
    return-void''', VM)

    for signature, private in [('startRecordingFail()V', True), ('pauseForRecorder()V', True), ('release()V', False)]:
        name = signature.split('(')[0]
        invocation = 'direct' if private else 'virtual'
        gated(mode, signature, f'''    .locals 2
    invoke-{invocation} {{p0}}, {VM}->{name}NxVideoLegacy()V
    invoke-direct {{p0}}, {VM}->releaseRecorder()V
    iget-object v0, p0, {VM}->mVideoHelper:{VH}
    if-eqz v0, :nx_after_done
    invoke-virtual {{v0}}, {VH}->nxAbortVideo()V
    :nx_after_done
    return-void''', VM, private=private)

    gated(mode, 'updateThumbnail(Landroid/net/Uri;)V', f'''    .locals 2
    iget-object v0, p0, {VM}->mAppUi:{UI}
    invoke-interface {{v0}}, {UI}->getThumbnailViewWidth()I
    move-result v0
    invoke-static {{p1, v0}}, {STORE}->thumbnail(Landroid/net/Uri;I)Landroid/graphics/Bitmap;
    move-result-object v1
    if-eqz v1, :nx_thumbnail_done
    iget-object v0, p0, {VM}->mAppUi:{UI}
    invoke-interface {{v0, v1}}, {UI}->updateThumbnail(Landroid/graphics/Bitmap;)V
    :nx_thumbnail_done
    return-void''', VM, 'p0, p1', private=True)

    gated(request, 'updateVideoContentValues(' + REQ + ')V', f'''    .locals 3
    iget-object v0, p0, {REQ}->this$0:{SAVER}
    invoke-static {{v0}}, {SAVER}->-$$Nest$fgetmContentResolver({SAVER})Landroid/content/ContentResolver;
    move-result-object v0
    iget-object v1, p1, {REQ}->mUri:Landroid/net/Uri;
    invoke-static {{v0, v1}}, {STORE}->publish(Landroid/content/ContentResolver;Landroid/net/Uri;)Landroid/net/Uri;
    move-result-object v2
    iput-object v2, p0, {REQ}->mUri:Landroid/net/Uri;
    iput-object v2, p1, {REQ}->mUri:Landroid/net/Uri;
    return-void''', REQ, 'p0, p1', private=True)

    # Existing SaveTask remains asynchronous. A real failed save returns null;
    # keep the state recovery while skipping success-only media/thumbnail work.
    CB = 'Lcom/mediatek/camera/common/mode/video/VideoMode$3;'
    gated(callback, 'onFileSaved(Landroid/net/Uri;)V', f'''    .locals 2
    if-eqz p1, :nx_callback_failure
    invoke-virtual {{p0, p1}}, {CB}->onFileSavedNxVideoLegacy(Landroid/net/Uri;)V
    return-void
    :nx_callback_failure
    iget-object v0, p0, {CB}->this$0:{VM}
    sget-object v1, {VS}->STATE_SAVING:{VS}
    invoke-virtual {{v0}}, {VM}->getVideoState(){VS}
    move-result-object p1
    if-ne p1, v1, :nx_callback_done
    sget-object v1, {VS}->STATE_PREVIEW:{VS}
    invoke-virtual {{v0, v1}}, {VM}->updateVideoState({VS})V
    :nx_callback_done
    return-void''', CB, 'p0, p1')

    # Existing profile choice is reused; this prototype exposes SDR H264/MPEG4.
    # Clear conditional OEM MediaRecorder.setHdr10 and HEVC/profile-level paths.
    gated(mode, 'modifyRecorderSpec(' + SPEC + 'Z)' + SPEC, f'''    .locals 3
    invoke-virtual {{p0, p1, p2}}, {VM}->modifyRecorderSpecNxVideoLegacy({SPEC}Z){SPEC}
    move-result-object v0
    const/4 v1, 0x0
    iput-boolean v1, v0, {SPEC}->hdr10Support:Z
    iput-boolean v1, v0, {SPEC}->isHEVC:Z
    iput v1, v0, {SPEC}->captureRate:I
    iput v1, v0, {SPEC}->videoFrameRate:I
    iput-object v1, v0, {SPEC}->standarhdr10value:Ljava/lang/String;
    iget-object v1, v0, {SPEC}->profile:Landroid/media/CamcorderProfile;
    const/4 v2, 0x2
    iput v2, v1, Landroid/media/CamcorderProfile;->fileFormat:I
    iput v2, v1, Landroid/media/CamcorderProfile;->videoCodec:I
    const/16 v2, 0x1e
    iput v2, v1, Landroid/media/CamcorderProfile;->videoFrameRate:I
    return-object v0''', VM, 'p0, p1, p2')

    unsupported_entries = {
        'IntentVideoModeEntry.smali', 'Hdr10Entry.smali', 'StandardHDR10Entry.smali',
        'PcStandardHDR10Entry.smali', 'VideoFormatEntry.smali', 'Fps60Entry.smali'
    }
    for entry in target.rglob('*Entry.smali'):
        if entry.name not in unsupported_entries:
            continue
        relative = entry.relative_to(target).as_posix()
        signatures = re.findall(r'^\.method [^\n]*\b(isSupport\([^\n]*\)Z)\s*$',
                                entry.read_text(), re.M)
        if len(signatures) != 1:
            raise ValueError('Expected one entry capability: ' + relative)
        edit(relative, signatures[0], '    .locals 1\n    const/4 v0, 0x0\n    return v0',
             keep_legacy=False)
        disabled.append(relative)

    return {
        'schema': 'nx-normal-sdk-video-port-v1',
        'target_smali': str(target),
        'changed_classes': sorted(changed),
        'changed_existing_methods': methods,
        'new_owner_fields': [helper + ' :: mNxVideoOutput:' + OUTPUT],
        'new_owner_adapters': ['nxCloseVideoWriter()V', 'nxVideoRecorderFailed()V',
                               'nxAbortVideo()V', 'nxDetachStoppedVideo()Landroid/net/Uri;'],
        'disabled_entries': sorted(disabled),
        'disabled_mode_or_setting_classes': sorted(disabled),
        'script_sha256': hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        'limits': ['Normal internal Video only; caller-output video intents are unavailable.',
                   'SDR H264 MPEG4 30fps only; selected normal resolution retained.',
                   'No phone IO, OS changes, permission grants, hidden API/linker exemptions.'],
    }

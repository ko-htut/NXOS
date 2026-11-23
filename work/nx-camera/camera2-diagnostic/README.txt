NX1 normal Camera2 diagnostic — native Java, SDK35, min API23

Package: dev.nx1.cameradiag
Activity: dev.nx1.cameradiag/.MainActivity
APK: outputs/nx-camera-repair/NX1-Camera-Diagnostic.apk
Build audit: work/nx-camera/camera2-diagnostic/build-audit.json

This app uses the normal CAMERA permission and no other requested permissions.
No Internet permission, root, hidden APIs, MediaStore writes, external storage,
networking, video, audio, or background camera service.
It enumerates all public camera IDs with actual LENS_FACING, sensor dimensions,
supported JPEG and SurfaceTexture sizes. It never substitutes front for back.

Test: requested lens defaults to back. Selects 1920x1080 JPEG when supported,
otherwise the largest supported JPEG at or below 5,000,000 pixels. Preview is
a supported SurfaceTexture size at or below normalized 1280x720, with matching
aspect preferred. Opens one normal foreground Camera2 session with preview and
JPEG surfaces. After at least20 completed preview capture callbacks it requests
exactly one still JPEG. AUTO controls and continuous-pictureAF are used only
when supported. Test deadline is20 seconds after activity creation.

Success requires the requested lens, at least20 completed preview frames with
positive strictly increasing SENSOR_TIMESTAMP values, an in-memory JPEG with
valid SOI/header and positive decode bounds, and an actual sampled Bitmap decode.
JPEG size, SHA256, bounds, timestamps, preview counters, and small sampled luma
statistics go into app-private files/result.json. Uniform/dark samples do not
fail a test because the lens might be covered. No JPEG/photo bytes are written,
logged, exported, or sent to another app. Preview rendering update count is also
recorded. The preview/session/device/ImageReader close on completion, timeout,
error, or loss of foreground. The result remains visible as plain UI text.

Build uses installed trusted javac, jar, AndroidSDK35 aapt2/d8/zipalign/apksigner,
and a dedicated local developer signing key. No Maven/Gradle/plugin downloads.
Rebuild: python3 work/nx-camera/camera2-diagnostic/build.py
Build passes javac/d8/aapt2 and apksigner verification; device execution is ROOT's
separate step. This agent performed no ADB or phone I/O.

ROOT commands — replace NX_CAMERA_TARGET with the freshly verified phone endpoint.
Always verify serial TLF2608A000083 first; never use emulator-5554.

NX_CAMERA_ADB='/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'
NX_CAMERA_TARGET='<fresh verified NX1 endpoint>'
NX_CAMERA_APK='/Users/minthanhtut/Documents/ChatGPT/New AI Room AOSP/outputs/nx-camera-repair/NX1-Camera-Diagnostic.apk'

"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" shell getprop ro.serialno
"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" install -r -g "$NX_CAMERA_APK"
"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" shell pm grant dev.nx1.cameradiag android.permission.CAMERA
"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" shell am force-stop dev.nx1.cameradiag
"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" shell am start -W -n dev.nx1.cameradiag/.MainActivity --es lens back

Poll app-private JSON up to20 seconds; activity creation removes any old result.
This reads diagnostics only, no photographs:

"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" exec-out run-as dev.nx1.cameradiag cat files/result.json

Keep the back result as a separate host JSON before testing front. Front control:

"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" shell am force-stop dev.nx1.cameradiag
"$NX_CAMERA_ADB" -s "$NX_CAMERA_TARGET" shell am start -W -n dev.nx1.cameradiag/.MainActivity --es lens front

Read files/result.json again. Finalize by returning Home or force-stopping this
diagnostic package, and inspect dumpsys media.camera to confirm no active client.
status=requested_lens_unavailable is a failure to expose that lens, never PASS.
Separate host China and DSU guest results using verified build fingerprints.

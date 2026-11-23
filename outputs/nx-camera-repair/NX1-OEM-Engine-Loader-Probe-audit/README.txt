NX OEM Engine Loader Probe — host-built normal Android app

APK: outputs/nx-camera-repair/NX1-OEM-Engine-Loader-Probe.apk
Package: dev.nx1.engineprobe
Activity: dev.nx1.engineprobe/.MainActivity
Min SDK23 / target SDK34 (matching the normal OEM camera port), compiled SDK35.
Dedicated normal debug signer; no shared UID, platform key, requested permission,
camera call, engine-processing native call, OS write, linker-policy modification,
hidden-API exemption, or production camera APK change.

The APK contains exactly these verified original arm64-v8a feature libraries:
libbcr.so, libbcgbsnap.so, libcrfaceV4.so, libgmgl.so, libbcco.so, libglf.so.
Every packaged library matches its original verified CN20260602 /system/lib64
bytes, SHA256, size and ELF64/AArch64 metadata. No private platform dependency
libraries are copied. libbcgbsnap's existing private DT_NEEDED dependencies stay
unaltered and are intentionally subject to ordinary app linker restrictions.

Exact original OEM classes.dex is included UNMODIFIED as classes2.dex, SHA256:
0822b7c01092d4e7f9e7a7c19eb380434b07dcee489244c28b77f456afa947ad.
Its real BCR/GBSnap/CRFaceV4/Monkey/BcCoder/GLFunc Java owners and native method
signatures are needed by JNI_OnLoad registration. There are no synthetic owner
stubs. The manifest uses the normal default android.app.Application and this
probe's own Activity. It does not start the OEM CameraApplication or Camera UI.

Probe behavior:
- library extra accepts bcr, bcgbsnap, crfaceV4, gmgl, bcco, glf, or all (default).
- mode extra accepts direct (default) or owner-first.
- Direct: resolves the exact owner class without explicit initialization, then
  calls System.loadLibrary for the selected native library.
- Owner-first: explicitly initializes the real original Java owner (including
  its original loadLibrary initializer), then calls System.loadLibrary itself.
- Loading runs on the normal Activity main thread, matching JNI owners that
  create a Handler. No engine-native processing functions are invoked.
- The app verifies each extracted own-package library's SHA256 and size BEFORE
  loading. A mismatch is refused, not executed.
- files/result.json is atomically checkpointed at startup, before preflight,
  before each load and after success/failure. Java failures retain their exact
  exception class/message/stack. An uncatchable native abort can leave the last
  checkpoint at the attempted library instead of producing a false PASS.
- Success proves loading only. It does not prove rendering, face detection,
  camera integration, licensing behavior, still capture or video processing.

ROOT phone commands only — none were executed by the build agent:

NX_ENGINE_ADB='/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'
NX_ENGINE_TARGET='<fresh verified NX1 endpoint>'
NX_ENGINE_APK='/Users/minthanhtut/Documents/ChatGPT/New AI Room AOSP/outputs/nx-camera-repair/NX1-OEM-Engine-Loader-Probe.apk'

"$NX_ENGINE_ADB" -s "$NX_ENGINE_TARGET" shell getprop ro.serialno
# Verify TLF2608A000083 and the intended build; never use emulator-5554.
"$NX_ENGINE_ADB" -s "$NX_ENGINE_TARGET" install -r "$NX_ENGINE_APK"
"$NX_ENGINE_ADB" -s "$NX_ENGINE_TARGET" shell am force-stop dev.nx1.engineprobe
"$NX_ENGINE_ADB" -s "$NX_ENGINE_TARGET" shell am start -W -n dev.nx1.engineprobe/.MainActivity --es library bcr --es mode direct
"$NX_ENGINE_ADB" -s "$NX_ENGINE_TARGET" exec-out run-as dev.nx1.engineprobe cat files/result.json

Repeat each selected library in its own force-stopped process and preserve each
JSON separately on the host before the next launch. This isolates a possible
native abort or failed class initializer from other library results. Optional
owner-first uses the same command with --es mode owner-first. All-mode exists
for convenience but a native abort can stop the sequence; it cannot substitute
for the six isolated runs. Probe activity creation replaces only its own old
diagnostic JSON, never a camera photo or another app's data.

Build: python3 work/nx-camera/engine-loader-probe/build.py
Audit: build-audit.json, library-provenance.json, build/permissions.txt,
build/manifest-tree.txt, build/signing-verification.txt.
Build and signature/permission/native-byte audits passed. Device runtime tests
are a separate ROOT-owned step. Production camera v7 remains unchanged.

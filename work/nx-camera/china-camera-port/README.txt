BLUEFOX CN20260602 OEM Camera compatibility port — host tooling

Original APK is immutable:
outputs/nx-camera-repair/CN20260602-Camera-APK/CN20260602-Camera.apk
SHA256 578deb3d02a32e6a371da57094ffccbe1d621428623a96a758110719b272b92e
One classes.dex, DEX035, SHA256
0822b7c01092d4e7f9e7a7c19eb380434b07dcee489244c28b77f456afa947ad.

Decoded original classes for reviewed patch scripts:
work/nx-camera/china-camera-port/roundtrip/classes.dex/original-smali

Unchanged proof:
- DexPool rewrite and a separate baksmali->smali->baksmali roundtrip completed.
- 3,790 classes, 24,990 methods, 23,500 method implementations, 364,208
  instructions; structural counts preserved by DexPool.
- 14 raw text differences only remove explicit static false/null initializers
  when the DEX writer emits legally implicit default values. Every instruction,
  annotation, debug directive, type/member descriptor and all other canonical
  text match. The narrow normalizer does not remove code or general values.
- See roundtrip/classes.dex/semantic-roundtrip-audit.json and raw text trees.
- Initial strict CameraDexRoundTrip reports raw14 and intentionally rejects;
  the subsequent semantic audit explains and verifies the exact default-only
  differences under the official DEX static_values_off definition:
  https://source.android.com/docs/core/runtime/dex-format#class-def-item

The unchanged baseline was normally signed with a dedicated developer key:
unchanged-signed/CN20260602-Camera-normal-developer-signed.apk
SHA256 2628a3382b11aaae9e84ca1e782f274bd63c88758312041c248b7aae94eb8240.
All1,130 original non-DEX, non-signature ZIP entries (including manifest,
resources and native libraries) are byte-identical. APK signing verification
and manifest permission comparison pass. This baseline is NOT a functional
compatibility fix and was not installed. Newer packager output basenames use
unchanged-roundtrip or AOSP17-compat to distinguish artifacts.

Toolchain:
Existing audited Google smali-baksmali/dexlib/util3.0.10, Guava, JCommander,
JSR305 from work/nx-systemui-integration/dex-tooling/lib.
Added Google Maven smali3.0.10 assembler and its declared ANTLR3.5.2 and
StringTemplate3.2.1 artifacts from publisher repositories, with exact URLs,
lengths and SHA256s retained in tools/download-provenance.json.
The packager rechecks all pinned tool hashes before execution.
Trusted AndroidSDK35 zipalign/apksigner and JDK17 perform packaging/signing.
No phone I/O, ADB, installation, system service change, root, platform signing,
SELinux changes, hidden-API exemptions, SDK downgrade or permission expansion.
The assembly '-a 23' selects the original DEX035 opcode dialect only; it does
not change the original AndroidManifest SDK/permissions, which remain byte-exact.

Reviewed functional changes belong to the compatibility agent's patch script.
That script must copy original-smali to a fresh patched-smali directory.
Do not modify original-smali, rewritten-smali, source.dex or the original APK.
No functional patch was applied while preparing this pipeline.

Assemble the reviewed tree from workspace root:

java -Xmx1g -cp 'work/nx-camera/china-camera-port/tools/*:work/nx-systemui-integration/dex-tooling/lib/*' \
  com.android.tools.smali.smali.Main assemble -a 23 -j 4 \
  -o work/nx-camera/china-camera-port/patched-classes.dex \
  work/nx-camera/china-camera-port/patched-smali

Repack with every intentionally changed canonical class explicitly allowlisted:

python3 work/nx-camera/china-camera-port/repack_camera.py \
  --dex work/nx-camera/china-camera-port/patched-classes.dex \
  --stage photo-compat-v1 \
  --allow-changed relative/path/ReviewedClass.smali \
  --extra-dex work/nx-camera/china-camera-port/patches/helper/classes.dex

Repeat --allow-changed for each reviewed class. The stage must be a fresh
directory. --extra-dex is optional and only accepts new helper classes in the
reviewed dev.nx1.cameraport namespace, without collisions with original classes.
It is packaged as classes2.dex. No other class set changes are accepted.

The packager canonicalizes the entire candidate DEX, rejects any semantic
change outside the exact supplied allowlist, records complete raw canonical
diffs, preserves every other original APK entry, aligns and normally signs
using its own dedicated CN=NX Camera Port developer identity, then verifies
signatures, entry hashes and manifest permissions. It never installs anything.
Each stage contains its signed APK, canonical dumps/diff, signing verification
and build-audit.json. Runtime verification is a separate ROOT-owned phone step.


Explicit OEM native-library addition mode (separate ROOT-reviewed scope):
  --oem-native-directory work/nx-camera/china-camera-compatibility/native-dependencies

This permits exactly six new lib/arm64-v8a entries (bcr,bcgbsnap,crfaceV4,gmgl,
bcco,glf). Hardcoded original SHA256s, ELF64/AArch64 identity, sizes, and exact
verified CN20260602 system-image provenance are checked. Original manifest,
permissions, target SDK, resources and all1,130 other original entries remain
byte-identical. No private Android platform dependency libraries are accepted.
No dynamic linker settings or OS policy changes are made.

The pinned original manifest has no extractNativeLibs attribute. The official
installed AndroidSDK source ParsingPackageUtils uses bool(true) as its omitted
attribute default. Its exact source/hash are recorded in the native audit.
Added feature libraries are compressed ZIP entries, extracted normally by the
package installer; the manifest remains byte-identical. ZIP direct-mmap native
page alignment therefore does not apply to these compressed extraction entries.
Existing ELF load-segment alignments are retained and reported. zipalign4 and
its verification check run before normal signing. The runtime engine probe
separately verifies the device-extracted library hashes before load attempts.

Native-additions mode is host packaging only. A successful loader probe proves
loading/registration, not processing correctness. ROOT owns actual engine init,
preview and front/back Photo/Video regression tests before accepting a build.

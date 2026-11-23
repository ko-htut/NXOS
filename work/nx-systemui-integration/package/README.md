# Host-only SystemUI package builder

`patch_systemui.py` creates a separate signed candidate. It never edits its input APK and contains no installer or device command. The source is frozen at SHA256 `1719f9c70af29f7698b8167113e7a13b9ad8bc33f3e930d6040691143c9216e9`.

Required arguments:

```sh
python3 work/nx-systemui-integration/package/patch_systemui.py \
  --base-apk work/nx-systemui/SystemUI-android17.apk \
  --expected-sha256 8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789 \
  --layout-binary work/nx-systemui-integration/layout/final-cp3a/status_bar.nx.xml.bin \
  --extra-dex /absolute/path/to/reviewed-extra/classes.dex \
  --output-apk work/nx-systemui-integration/package/outputs/SystemUI-nx-status.apk
```

The output must not already exist or overwrite any input. By default the extra DEX must define public `dev.nx1.status.NxStatusView` with its public `(Context, AttributeSet)` XML constructor. It must define only the `dev.nx1.status` namespace and must not duplicate any original class. The exact DEX header, size, endianness, SHA1 signature, Adler32 checksum and relevant table bounds are checked.

The builder verifies the explicit base SHA and the one known AOSP public development signer. It accepts the audited layout profile only: every original XML node and resource-map chunk unchanged, original string indices preserved, one new empty View appended immediately after the resource-resolved system-icons include in the exact end-side container. Width is32dp, height MATCH_PARENT, center-vertical, initially GONE. Hidden namespace/style/index alterations and other original-node changes are rejected.

All original ZIP entry payloads remain byte-identical except `res/layout/status_bar.xml`. The sole appended entry is `classes4.dex`; the three original DEX files and `resources.arsc` stay exact. Only direct old `META-INF/MANIFEST.MF` and `*.SF/RSA/DSA/EC` signature entries may be removed. Kotlin metadata, AndroidX versions, services and all other META-INF payloads are preserved. The separate APK signing block is necessarily rebuilt.

Alignment uses SDK36.1 `zipalign -P 16 -f 4` before signing, then `zipalign -c -P 16 -v 4`. Signing uses the previously verified intentionally public AOSP development certificate/key, with their exact file hashes pinned, and v2/v3 signing. Final signer must be exactly `c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8`. The final APK is independently parsed by AAPT2; manifest bytes and parsed permissions must remain unchanged. All entry payloads and input bytes are rechecked before publication. The audit records the allowed diff and each preserved payload's SHA256.

The exact CP3A base has **zero native libraries**. The16KiB ZIP alignment check passes, while native ELF16KiB compatibility is explicitly not applicable rather than inferred. For a different base with native libraries, ZIP alignment alone does not establish its ELF page-size compatibility; the audit states that limitation.

Validation:14 focused checks pass in `self-check-result.json`. A complete align/sign/verify/payload-diff run of the frozen builder passed using only the existing drawable/state DEX. That artifact is named `HOST-FINAL-PACKAGER-PLACEHOLDER-NOT-FOR-INSTALL.apk`, SHA256 `28191b535d41b0c2778ce3055daf61894a191c6efbfefb8e2bde90ce6bf12c3f`; it intentionally lacks NxStatusView and must **never be installed**. Its audit records `placeholder_mode=true`, expected View false, and `runtime_ready=false`. Placeholder mode requires the explicit `--allow-placeholder` flag; omit that flag for the real adapter build.

Even a package containing NxStatusView remains a host candidate: the builder always records runtime readiness and runtime inflation as false. Source/adapter review, package-update policy and controlled runtime validation remain separate responsibilities. No device action was performed here.

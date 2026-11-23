# Scoped SystemUI packager v2

`patch_systemui_scoped.py` is a separate inert extension; frozen v1 `patch_systemui.py` remains SHA256 `1719f9c70af29f7698b8167113e7a13b9ad8bc33f3e930d6040691143c9216e9`. Current v2 source SHA256 is `716362481418001b4fc06023f009ff77882c4fcb17f641101ecff4c7f7ff2924`.

V2 accepts exactly the earlier layout replacement, an appended `classes4.dex`, and one explicitly audited `classes2.dex` replacement. It preserves original `classes.dex`, `classes3.dex`, manifest, resources.arsc and every other retained entry payload byte-for-byte. The earlier base/signing-material/signer, namespace/class-collision, XML-profile, permissions, output and alignment guards remain in place. V2 does not relax v1 or change its file.

Required additional arguments are `--patched-dex2` and `--retarget-audit`:

```sh
python3 work/nx-systemui-integration/package/patch_systemui_scoped.py \
  --base-apk work/nx-systemui/SystemUI-android17.apk \
  --expected-sha256 8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789 \
  --layout-binary work/nx-systemui-integration/layout/final-cp3a/status_bar.nx.xml.bin \
  --extra-dex /absolute/path/to/final-reviewed-bridge/classes.dex \
  --patched-dex2 /absolute/path/to/successful-retarget/classes2.candidate.dex \
  --retarget-audit /absolute/path/to/successful-retarget/retarget-audit.txt \
  --output-apk work/nx-systemui-integration/package/outputs/SystemUI-nx-scoped.apk
```

Use the **same exact extra DEX** whose SHA was supplied to the reviewed retargeter. The success audit must come from the reviewed `ExactBatteryInvokeRetarget.java` (source SHA256 `6242043a6d19e96c978f5561d7f1c038e2fa133abf195c6e90bce98bf52f3a8b`). That producer writes the audit only after its full canonical validation succeeds. Its candidate DEX can remain after a failed validation, so candidate-file presence alone is insufficient.

V2 rejects missing, duplicate, unknown or malformed audit fields. It requires exactly the producer's successful schema: source classes2 SHA `ac9ae2cc6498ad362afa74adfce374e1287c1005b7b28f39e90352cd7476f006`, unchanged baseline structural counts, exactly the `StatusBarRootKt.smali` changed class, `exact_one_reference_only=true`, exact old/new battery method descriptors, and the original register/instruction-length/try/debug preservation flag true. The patched DEX's actual SHA must match the audit output SHA, while the actual extra DEX must match its bridge SHA. Patched DEX checksum/header and the unchanged original class-definition set are independently checked. All inputs are rechecked before publication.

The audit is a reviewed local producer artifact, not a cryptographic proof by itself. The packager verifies its schema and byte bindings; the reviewed producer performs the complete canonical comparison. Retain the producer log, canonical evidence and successful audit together for review. No caller-supplied claim can replace the real successful producer run.

The emitted package audit records both replaced entries, appended DEX, every preserved payload SHA, the success-audit path/hash/bindings, unchanged manifest/permissions and exact signer/alignment checks. Runtime readiness remains false; packaging does not constitute runtime verification.

Validation so far:23 in-memory schema/hash-binding checks pass (`scoped-self-check-result.json`). Synthetic fixtures exist only in test memory and are explicitly invalid DEX bytes; no semantic success audit is generated, no APK is packaged, and no phone operation occurs in these checks. A complete v2 package build remains pending the real reviewed bridge and successful retarget audit. Do not use the v1 placeholder APK as a runtime candidate.

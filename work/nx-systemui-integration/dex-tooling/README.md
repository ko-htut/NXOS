# CP3A DEX tooling: host evidence and conditional battery seam

This work uses the official Google-maintained smali fork and Google Maven artifacts, version **3.0.10**. Google Maven's retained metadata identifies that release; the POMs identify the official coordinates and dependencies. Download URLs, lengths and SHA256s are in `tool-artifact-provenance.json`. The dexlib source JAR is retained as primary implementation evidence. No APK was patched and no phone operation was performed here.

Primary references:

- [Official Google fork README](https://github.com/google/smali/blob/3.0.9/README.md)
- [Official Google Maven metadata](https://dl.google.com/dl/android/maven2/com/android/tools/smali/smali-dexlib2/maven-metadata.xml)
- [Exact dexlib3.0.10 POM](https://dl.google.com/dl/android/maven2/com/android/tools/smali/smali-dexlib2/3.0.10/smali-dexlib2-3.0.10.pom)
- [Exact dexlib3.0.10 sources](https://dl.google.com/dl/android/maven2/com/android/tools/smali/smali-dexlib2/3.0.10/smali-dexlib2-3.0.10-sources.jar)

## Unchanged rewrite proof

`DexRoundTrip.java` loads the pinned CP3A APK, copies the selected DEX into a separate proof directory, rewrites it unchanged through `DexPool.writeTo`, reloads it, compares structural counts and disassembles both copies canonically with debug information enabled. It hashes every generated class file and rejects any changed file or class set.

Actual `classes2.dex` proof passed:

| Measure | Both copies |
| --- | ---: |
| DEX version |039 |
| Defined classes |17,241 |
| Defined fields |60,377 |
| Defined methods |45,558 |
| Implementations |44,167 |
| Instructions |1,053,421 |
| Code units |2,073,560 |
| Try blocks / handlers |2,841 /3,042 |
| Debug items |1,560 |
| Canonical smali files changed |**0** |

Source DEX SHA256 is `ac9ae2cc6498ad362afa74adfce374e1287c1005b7b28f39e90352cd7476f006`; rewritten SHA256 is `2e651c42a54f77a81946db7083d9d303c91cace8cbffe090a1a68dbfdf044e48`. Binary layout may change during serialization; all17,241 canonical class files were byte-identical, including method bodies, annotations and debug/try directives. See `roundtrip-classes2/classes2.dex/roundtrip-result.txt`. This establishes host rewrite feasibility for this actual file, not Android runtime verification of a future feature edit.

The actual original method-ID table counts are60,012 /55,770 /19,022 for classes1/2/3 respectively. Thus the targeted classes2 file has headroom for a new method reference. It also has66,047 strings; any future rewrite that changes instruction widths or introduces unrelated canonical changes is rejected by the exact-diff guard rather than assumed harmless.

## Conditional exact-call tool

`ExactBatteryInvokeRetarget.java` is compiled and its **inspection-only** invocation passed. Its source SHA256 is `6242043a6d19e96c978f5561d7f1c038e2fa133abf195c6e90bce98bf52f3a8b`. No apply invocation has been run.

It pins the original classes2 SHA and the exact `StatusBarRootKt.SystemStatusIconsContainer` descriptor. Within that caller it requires exactly one `invoke-static`/35c to the original `UnifiedBatteryKt.UnifiedBattery(BatteryViewModel,Function0,Modifier,Composer,int):void`, at code-unit offset `0x168`, with exactly registers `{v8,v4,v2,v5,v3}` and instruction width3. Inspection does not create or rewrite a feature DEX.

The conditional apply path changes only the method-reference owner to `dev.nx1.status.NxComposeBridge`, preserving the exact method name, parameters and return type. It requires an explicitly SHA-bound bridge DEX that defines the exact public concrete static method. It copies the original register count, all other instructions, try blocks, exception handlers, debug items, annotations and method/class metadata. No instruction insertion or register allocation is used.

After writing, the tool requires identical structural counts and canonicalizes the **whole DEX**. Exactly one class may differ: `StatusBarRootKt.smali`; its complete text must equal the original after exactly one full old-reference-to-new-reference substitution. Therefore keyguard, QS and every other caller must remain canonically identical. A failure leaves only a host candidate for inspection, without a success audit. It does not assemble or install an APK.

Default inspection command (run from the workspace root):

```sh
java -Xmx2g -cp 'work/nx-systemui-integration/dex-tooling/classes:work/nx-systemui-integration/dex-tooling/lib/*' \
  ExactBatteryInvokeRetarget \
  work/nx-systemui-integration/dex-tooling/roundtrip-classes2/classes2.dex/source.dex
```

Conditional apply syntax, reserved for the root agent **after bridge review**:

```text
ExactBatteryInvokeRetarget INPUT_DEX --apply REVIEWED_BRIDGE_DEX BRIDGE_SHA256 NEW_OUTPUT_DIR
```

The existing general packager deliberately forbids changes to original DEX payloads. Packaging this future feature therefore needs a separately reviewed explicit classes2-only semantic allowance; it must not silently relax the earlier packager's invariants. Runtime safety still depends on the reviewed bridge's Compose state handling, native fallback, battery warning policy and rollback plan.

No list-filter hook is implemented here. Root's `SystemStatusIcons-cf5BqRc` call takes a provider and blocklist rather than a slot list; hiding that complete composition would suppress unrelated icons. Any Wi-Fi/mobile ownership change needs its own separately reviewed per-slot seam.

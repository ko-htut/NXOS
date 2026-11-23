# Exact CP3A Compose runtime ABI gate

This ordinary application, `dev.nx1.status.composetest`, runs on the owned
`emulator-5562`. It packages the three **unchanged** DEX files from the exact
phone CP3A SystemUI APK, an independent reflection-only Activity DEX, and the
frozen NX extra DEX:

`bbe138ed9c6a54d7140f8197848d3c711883a37abb544e27fad4ed5325bd9f54`

The original SystemUI manifest, resources, Application and component factory
are not used. No SystemUI package or phone is modified by this application.
Compile-only bridge stubs are absent; the real original CP3A classes resolve
the helper's Compose references.

All 13 runtime checks passed:

- `ParcelableSnapshotMutableState(Integer, SnapshotMutationPolicy)` construction,
  reading zero, writing/reading seven and restoring zero.
- Public `SizeKt.requiredSize-3ABfNKs(Modifier,float)` using real
  `Modifier.Companion`; returned min/max width/height are zero and
  `enforceIncoming` is false.
- Actual `NxComposeState.ensure()` succeeds, stores a real mutable snapshot
  containing zero, and leaves the original modifier intact without ownership.
- The typed `NxComposeBridge.UnifiedBattery` five-argument entry resolves with
  actual CP3A BatteryViewModel, Function0, Modifier and Composer classes.

See `runtime-result.json`, `runtime.log`, `runtime-screen.png`, and
`build/build-evidence.json` for results and exact DEX/APK hashes.

This proves the exercised CP3A core ABI and helper runtime reflection on API37.
It does not invoke a full native battery composition, create native SystemUI
view models, or prove live phone integration.

# SDK runtime component test

This ordinary `dev.nx1.status.test` application was built from the copied native
sources in `src/` and installed only on the task-owned `emulator-5562` /
`NX_SystemUI_Test`. The emulator is Android 17 API37, CE2A, and is not the phone's
CP3A SystemUI environment.

The application renders six states on light and dark surfaces, each at 32dp and
24dp: full, low battery, no SIM, unknown Wi-Fi/cellular strength, unknown battery,
and charging. All 24 Canvas renders were captured and visually inspected.

It also inflates `NxStatusView` through XML to exercise the Context/AttributeSet
constructor, attaches it, removes/re-attaches it after one second, and checks its
state after sixteen seconds. Because this ordinary application has no SystemUI
Dependency classes, the expected result is **GONE**, with native-tint binding
failing open rather than throwing an uncaught exception. That result passed.

`runtime-result.json` records exact source hashes and confirms none changed
during the build/test. `runtime.log` contains lifecycle/fallback assertions;
`runtime-screen.png` is the captured render. `build/build-evidence.json` records
the APK and source hashes.

This test establishes SDK rendering, constructor/lifecycle behavior and the
missing-dependency fallback. It does **not** establish live SystemUI model
binding, package-update compatibility or phone behavior. No SystemUI package,
phone, or unrelated emulator was changed.

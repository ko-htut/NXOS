# NX Calculator

Calculator with + − × ÷ %, brackets, a live result line and history. Myanmar digits are supported.

| | |
|---|---|
| Package | `dev.nx1.calculator` |
| Version | 1.1.5 (versionCode 8) |
| SDK | min 34, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXCalculator`. The stock Calculator was uninstalled on the owner's phone.

## Components

| Type | Class |
|---|---|
| Activity | `.CalculatorActivity` |

## Permissions

`VIBRATE`

## Build and install

```bash
cd nx_calculator
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

# NX Browser

A light WebView browser that replaces the AOSP WebView test shell as the default browser.

| | |
|---|---|
| Package | `dev.nx1.browser` |
| Version | 1.0.1 (versionCode 2) |
| SDK | min 33, target 36 |
| Language | Kotlin, Android Views built in code, no third-party libraries |
| Strings | English + Myanmar (`values`, `values-my`) |

## Place in NX OS

Installed in `/system/app/NXBrowser`. NXIdentity sets `config_defaultBrowser` = `dev.nx1.browser`; the WebView shell's activity is turned off through `nx-component-overrides.xml`. Handles `http`/`https` `VIEW` intents (BROWSABLE).

## Components

| Type | Class |
|---|---|
| Activity | `.BrowserActivity` |

## Permissions

`INTERNET`, `ACCESS_NETWORK_STATE`

## Build and install

```bash
cd nx_browser
./gradlew --offline :app:assembleRelease
./sign.sh                 # zipalign + AOSP platform key → ../outputs/, prints SHA-256
adb install -r ../outputs/<APK printed by sign.sh>
```

- Raise `versionCode` in `app/build.gradle.kts` for every build that goes to the phone.
- The data update works over the `/system` copy because both use the same platform key.
- To bake a new build into the OS, point the `INPUTS` entry in `work/nx-system/build_nx_system.py` at the new APK and rebuild the super (see the top-level `README.md`).

## Notes

- 1.0.1 turns off the contrast scrim so the nav-bar band matches the page.

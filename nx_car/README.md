# NX Drive (Android Auto)

NX Drive View on the car screen through Android Auto. The app runs on the phone (NX1 with the GApps dev build) and needs no ADB on the car.

- **Category:** navigation (`androidx.car.app.category.NAVIGATION`). The `NavigationTemplate` gives the app the whole map **surface**, which `DriveRenderer` draws with GLES 3 on its own thread at about 30 fps, inside the visible area Android Auto leaves free.
- **v0 scene:**
  - The Atto 3 low-poly model (`Atto3Mesh`, ported from `work/nx-car/bowl-renderer` ego v2) with the same shading.
  - A neutral NX grid ground. **No invented roads**: roads and buildings come later from OSM + GPS, using measured data only.
  - Three eased camera views (Game high / Chase / Top), switched with the action-strip button.
- **Not possible over Android Auto:** the car's 360° cameras, because no API exposes them to the phone. Gear is not available either. Speed and battery may be available through `CarInfo`; this depends on what the car reports.

## Build
```bash
JAVA_HOME=~/Library/Java/JavaVirtualMachines/jdk-17.0.20.1+1/Contents/Home ./gradlew assembleDebug
```
The output is `app/build/outputs/apk/debug/app-debug.apk`. The debug build accepts any Android Auto host (DHU or sideloaded).

## Test (needs a phone with Google Play services + Android Auto)
1. Install the APK. In Android Auto settings, tap *Version* 10× to open developer settings, then enable **Unknown sources**.
2. Mac DHU: in Android Auto developer settings, choose *Start head unit server*, then on the Mac run
   `adb forward tcp:5277 tcp:5277 && ~/Library/Android/sdk/extras/google/auto/desktop-head-unit`.
3. Or in the car: plug in with USB (wired Android Auto).

Status 2026-11-26: it builds (debug, 7.0 MB). It has not run yet, because NX1 has no GApps until the dev super is flashed.

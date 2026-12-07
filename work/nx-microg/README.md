# NX OS + microG

NX OS releases ship **microG** as their Google-services layer.

- microG is open source (Apache-2.0), so it can be bundled with the system.
- Users who need **Android Auto** (and NX Drive) install real GApps with the one-tap installer instead (see `../nx-gapps/RESEARCH.md`). microG cannot host Android Auto, for two reasons:
  - Its `org.microg.gms.car.CarService` is an empty `// TODO` (checked in v0.3.18).
  - Head units verify a Google-signed phone certificate.

## Build

```
cd work/nx-system
python3 build_nx_system.py --out out-microg --microg ../../firmware/microg
```

`--microg` and `--gapps` cannot be used together, because both provide `com.google.android.gms`.

## What goes into the system image

| Path | What |
|---|---|
| `/system/priv-app/GmsCore/` | microG Services `com.google.android.gms` 0.3.18.252432, plus its arm64 libs in `lib/arm64` |
| `/system/priv-app/MicroGCompanion/` | microG Companion `com.android.vending` 0.3.18.40226 |
| `/system/framework/services.jar` | Patched with restricted signature spoofing (see below) |
| `/system/etc/permissions/privapp-permissions-microg.xml` | Generated: exactly the privileged permissions each APK requests |
| `/system/etc/sysconfig/microg.xml` | Doze and Data Saver allowlist for push |
| `/system/etc/default-permissions/default-permissions-microg.xml` | Only POST_NOTIFICATIONS; location and phone are left to the user |

The build also removes `services.{odex,vdex,art}` and their `.fsv_meta` files. They belong to the unpatched jar. On first boot, odrefresh recompiles system_server into /data.

## Restricted signature spoofing (`patch_services.py`)

The patch adds `pi = NxSigSpoof.apply(pi, flags)` before both non-null returns of `ComputerEngine.generatePackageInfo()`.

The Google certificate is reported **only if all of these hold**:

1. The package name is `com.google.android.gms`, `com.android.vending` or `com.google.android.gsf`.
2. The package is part of the system image (FLAG_SYSTEM). An update to it must carry the same key as the system copy.
3. The real signer is microG's release key `9bd06727…d14165` (O=NOGAPPS Project).
4. The caller asked for signatures (GET_SIGNATURES or GET_SIGNING_CERTIFICATES).

Because of this, a user-installed app can never claim Google's signature. That is stricter than the classic `FAKE_PACKAGE_SIGNATURE` permission patch. Internal checks (permissions, updates, shared UIDs) still use the real SigningDetails.

The spoofed certificate is read from microG's own `fake_signature` resource. The build checks that it is Google's GMS release certificate (SHA-1 `38:91:8A:…:57:88`).

### Checks

- Every anchor in the smali must match exactly once.
- The patched dex is disassembled again, and every class is compared with the original, canonically: labels are renumbered per method, and default static initial values are dropped.
  - Only `ComputerEngine` may differ, and only by the 6 inserted instructions.
  - A negative test (an empty expectation) confirms the guard catches the change.
- The helper is a separate `classes4.dex`. The dex is stored uncompressed and zipaligned, like the original.

The receipt is written to `out/receipt.json`, including the exact smali diff.

## Inputs

- `firmware/microg/`: the APKs, `.asc` files and `SHA256SUMS.txt`, from github.com/microg/GmsCore release v0.3.18.252432.
  - Both APKs are signed by `9bd06727…`.
  - `.asc` signatures are not verified yet, because gpg is not installed.
- Smali 3.0.10 (Google): `../nx-systemui-integration/dex-tooling/lib` and `../nx-camera/china-camera-port/tools`. The provenance JSONs are kept there.

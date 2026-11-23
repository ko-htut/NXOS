# Exact SystemUI manifest and staged-update policy

Read-only review for the proposed NX combined status component. No installation, session creation, reboot, APK modification, or signing was performed by this reviewer. Root will validate the route on an owned emulator before phone use.

## Evidence boundary

The APK facts below come from aapt2 and apksigner against the retained CP3A SystemUI APK. Package-manager behavior comes from public Android17 reference commit **94b4c163b7dfe5ce3607f7bb8456f9573f7de57d**. This is not an independently verified source match for the phone's exact services.jar; emulator/runtime confirmation remains necessary.

- APK: work/nx-systemui/SystemUI-android17.apk; 43,590,967 bytes.
- SHA256: **8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789**.
- Package **com.android.systemui**; shared UID **android.uid.systemui**; coreApp true.
- Version code **37**, version name **17**; minimum, target, and compile SDK **37**.
- Application **com.android.systemui.application.impl.SystemUIApplicationImpl**; component factory **.PhoneSystemUIAppComponentFactory**; process **com.android.systemui**.
- Persistent true; usesNonSdkApi true; directBootAware true; defaultToDeviceProtectedStorage true; allowClearUserData false; extractNativeLibs true. No debuggable attribute was declared.
- SystemUIService is exported. SystemUISecondaryUserService is not exported and requires the SELF permission. KeyguardService is exported and requires CONTROL_KEYGUARD.
- Three DEX files, no native-library entries, and no manifest split declaration were observed.
- apksigner verification succeeded using v3 with one signer. Certificate SHA256 **c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8** matches the locally verified public AOSP development signing record. Candidate APK verification is a separate obligation.

## Ordinary replacement is blocked by persistent-app policy

[InstallPackageHelper lines 1800–1805](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/InstallPackageHelper.java#1800) rejects updating an existing persistent package when the internal INSTALL_STAGED flag is absent. The result is INSTALL_FAILED_INVALID_APK. The decision uses the existing package setting; changing the candidate's persistent declaration is not a reviewed substitute. Preserve the manifest identity and persistent behavior.

## Legitimate staged admission

- The shell parser recognizes --staged and calls SessionParams.setStaged; APK sessions otherwise default to non-staged. Replacement remains a distinct option. [Shell parser 3697–3701 and 3778–3793](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageManagerShellCommand.java#3697).
- A staged APK caller must hold INSTALL_PACKAGES. The staged-installer allowlist check exempts system, root, and shell callers. This is the ordinary authorized shell route; no bypass API or installer-name impersonation is required. [PackageInstallerService 914–924 and 974–979](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageInstallerService.java#914).
- PackageInstallerSession propagates staged-session state into the internal INSTALL_STAGED install flag. [Session 4345–4347](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageInstallerSession.java#4345).
- These inspected admission blocks contain no userdebug-only requirement. The reference Shell manifest requests INSTALL_PACKAGES, MANAGE_ROLLBACKS, and TEST_MANAGE_ROLLBACKS. Their actual grant state on the tested runtime must still be observed. [Shell manifest 190–207](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/packages/Shell/AndroidManifest.xml#190).
- Matching certificate plus --staged removes neither normal APK verification nor later activation failure. Normal APK verification runs before staged-session checks. Shared UID, signing, version/SDK compatibility, complete APK contents, and startup correctness must remain independently validated. [Verifier 166–200](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageSessionVerifier.java#166).

## Commit, readiness, and activation are distinct

- Staged verification checks other active sessions, rollback conflicts, and overlapping package sessions. Without filesystem checkpoint support it rejects more than one active staged session. [Verifier 231–244 and 535–640](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageSessionVerifier.java#231).
- Committing a staged session is **not a read-only dry run**. It writes session/staging state and, when supported, starts a filesystem checkpoint with a count of two before marking the session ready. Checkpoint failure can fail verification. [Verifier 341–369](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageSessionVerifier.java#341).
- READY means pre-reboot verification completed; it does not mean APPLIED. The shell's readiness-wait success explicitly requires a reboot for activation. With readiness waiting disabled, a generic commit success is weaker evidence. A timeout can leave verification running asynchronously: query the original session instead of creating a duplicate. [Shell 1662–1721](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageManagerShellCommand.java#1662).
- Application/SystemUI process restart is not staged activation. StagingManager restores sessions during early boot, returns after boot completion, and fails sessions when it detects a build-fingerprint upgrade. [StagingManager 626–658](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/StagingManager.java#626).

## Rollback request and eligibility

- The shell's --enable-rollback processing defaults the installer identity to com.android.shell when none was supplied, specifically because that package has the test rollback permission. Its default data policy is RESTORE; an optional explicit numeric policy changes that behavior and needs separate review. [Shell 3706–3729](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageManagerShellCommand.java#3706).
- RollbackManager permits module/allowlisted packages with MANAGE_ROLLBACKS, or testing callers with TEST_MANAGE_ROLLBACKS. Thus ordinary SystemUI need not be incorrectly assumed to be a module for the legitimate shell test route. This is distinct from the package's signing certificate. [RollbackManagerServiceImpl 1076–1101](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/rollback/RollbackManagerServiceImpl.java#1076).
- Enabling rollback can still fail: the request flag, supported install type, resolved/parseable new APK, permitted installer, already installed old package, and successful backup/state creation are required. Do not infer an available rollback merely from the option or READY. Treat requested, enabled/associated, and actually available matching rollback records as separate observations. [Rollback eligibility 892–955](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/rollback/RollbackManagerServiceImpl.java#892).
- This review does not establish automatic rescue from an arbitrary SystemUI failure. The owned-emulator test must demonstrate the actual rollback lifecycle and restoration, not just successful session submission.

## Abandon before activation

The session owner, root, or system may abandon a nonterminal staged session, including a committed one. The implementation marks it destroyed and schedules cleanup; verification in progress defers that cleanup. A committed staged session then goes through StagingManager's abort path. Terminal sessions are not reverted by abandoning them. [Session 5771–5807](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/PackageInstallerSession.java#5771), [StagingManager 526–563](https://android.googlesource.com/platform/frameworks/base/+/94b4c163b7dfe5ce3607f7bb8456f9573f7de57d/services/core/java/com/android/server/pm/StagingManager.java#526).

Before a subsequent reboot, observe that the exact session is destroyed/aborted and no longer an eligible ready session; do not equate the abandon command returning with all deferred work completed. These source paths do not establish synchronous checkpoint teardown, so no such promise is made here.

## One-shot DSU boundary

The current guest is an already consumed one-shot DSU boot. A plain full reboot is expected to return to CN rather than apply a guest-data SystemUI update in the same running environment. Staged activation therefore needs root's separately reviewed **single-boot** re-entry plan for the unchanged guest build. No sticky mode, erase, physical-slot switch, or new DSU action is proposed by this artifact. Parent owns the pinned gsi_tool review; it is not duplicated here.

## Source hashes

All source hashes refer to the pinned reference commit above, fetched read-only:

| File | SHA256 |
| --- | --- |
| InstallPackageHelper.java | 00a61a16e9a209f8c8be39bb997f63e3a7235c1214faab9a56157e619f1104ee |
| PackageInstallerService.java | d05607f28f03db91b31d75bdf44ea4726c78389a814b529e93191e4ffb2fbba4 |
| PackageInstallerSession.java | 747ef277d743c3a875df9891e3facaed39b7276faa4a63bbdcfade607c3ae4f0 |
| PackageManagerShellCommand.java | 5b4b1376a83a7916609d09ca2d86b2715a18c751fa4ea140a5d13fb1bd408fc3 |
| PackageSessionVerifier.java | ceb30d862682d93d2ec15161d2f7dab38c7d921aca78fecd9fe257ac85d44a92 |
| StagingManager.java | 17145542bd820c48c3aa1757f126034a3950c6f3c744fd017d0d2f55f1d4547b |
| RollbackManagerServiceImpl.java | de61660579d2b44ce2706bd4aab14daa1906a72f54abed1d46ba26f0a52b8161 |

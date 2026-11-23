# Isolated SystemUI test emulator

Created specifically for this task. The AVD files, writable data and emulator
preferences are all in this directory. No existing AVD or phone was operated.

- AVD: `NX_SystemUI_Test`
- ADB target: **`emulator-5562`**
- Console/ADB ports: 5562/5563
- Shape: 540×1168 pixels at 240dpi, matching the NX1's logical dimensions
- Image: installed `system-images;android-37.0;google_apis_ps16k;arm64-v8a`, revision 7
- Mode: headless, software graphics, no snapshot loading/saving

The emulator booted successfully in approximately 14 seconds. Its build is
`CE2A.260420.050`, Android 17/API 37, `userdebug`, `ro.debuggable=1`.
Only the normal shell identity was queried; `adb root` was not called.

The running SystemUI is Google SystemUI at
`/system_ext/priv-app/SystemUIGoogle/SystemUIGoogle.apk`, not the phone's CP3A AOSP
SystemUI. Its certificate SHA256 is
`301aa3cb081134501c45f1422abc66c24224fd5ded5fdc8f17e697176fd866aa`,
which **does not match** the phone's known AOSP platform certificate.

Consequently, this is an API37 component-testing environment, not proof that a
CP3A SystemUI package can directly replace its Google SystemUI. A normal update
install of the phone's package would fail the signature check. No SystemUI package has been installed or patched here. An ordinary component
render/fallback harness was later installed; see `component-test/README.md`.

Local emulator system images use GPT disks containing vbmeta and super
partitions. The phone's retained GSI is a raw ext4 system partition; passing it
as a drop-in emulator `-system` image is not equivalent to this AVD's disk layout.

Evidence: `boot-properties.json`, `SystemUI-certificate.txt`, `process.json`.

```sh
python3 work/nx-systemui-integration/emulator/start_emulator.py
python3 work/nx-systemui-integration/emulator/stop_emulator.py
```

Both helpers are restricted to the owned AVD. Every test ADB command must
explicitly target `-s emulator-5562`; never use an unqualified command or the
unrelated `emulator-5554`.

## Exact CP3A GSI attempt

At the parent's request, a second owned AVD `NX_CP3A_Test` on `emulator-5564`
was created with fresh writable data and an APFS clone of the local CP3A GSI.
The original GSI file's size and mtime were checked unchanged afterward.

Two bounded launch attempts were made. The first lacked an encryption-key init
image due to the custom system path. Explicit SDK kernel, ramdisk, vendor and
encryption inputs corrected that initialization issue. The second reached the
kernel but failed first-stage mount with:

- `Failed to read vbmeta partitions.`
- `realpath failed: /dev/block/by-name/super: No such file or directory`
- `Failed to create devices required for first stage mount`
- `Kernel panic - not syncing: Attempted to kill init!`

The failed owned process was stopped; no APK was installed. The original
`NX_SystemUI_Test` API37 testbed was then restarted on `emulator-5562`.
See `cp3a-exact-boot-result.json` and `cp3a-emulator-attempt2.log` for evidence.
A compatible dynamic-partition disk and boot metadata are required to make the
CP3A guest an exact emulator environment; a raw `-system` override is insufficient.

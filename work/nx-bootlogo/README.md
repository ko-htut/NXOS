# NX boot logo for the BLUEFOX NX1 (MTK `logo` partition)

The white "BLUEFOX" text at power-on comes from the MTK `logo` partition (by-name `logo`, mmcblk0p34, size
0x900000). It is not the boot animation. The partition holds 60 zlib-compressed 540×1168 BGRA images:

| Image | What it is | NX change |
|---|---|---|
| 0 | LK boot logo (BLUEFOX) | Cute NX mascot + "NX" (from the boot animation's part1 frame, caption and dots cleared) |
| 38 | Kernel logo (BLUEFOX) | same as 0 |
| 1–37, 39–59 | Charging animation, battery digits, low-battery screens | unchanged, byte-identical to stock |

- `stock/logo.bin`: extracted from the CN firmware archive `bluefox_nx1_cn.7z` (CRC EDB5D1D5).
  SHA-256 `fc541379bff4a398363e412e9cd28e2eccc7fa035a51fbd9f495ab667d2853d9`.
- `out/logo-nx.bin`: built by `build_logo.py`, 9,437,184 bytes (exact partition size).
  SHA-256 `ec6651451abd69b5099cfcb3f5a6ba59970feda05a4c59a9a60e5bfcb089e2b7`.
  Only the header's payload-size field changed; there is no checksum. The logo is not covered by vbmeta.
- `out/logo0-preview.png`: what the new image 0 looks like.

The "Orange State" unlocked-bootloader warning is drawn by the LK bootloader code itself. It is not in this
partition and cannot be removed without modifying the signed bootloader.

## Flash (OEM bootloader fastboot)

```
adb reboot bootloader
fastboot flash logo out/logo-nx.bin
fastboot reboot
```

Restore stock: `fastboot flash logo stock/logo.bin`.

# NX1 AOSP 17 system image with Cute NX boot animation

Built 2026-11-23 on host only. Nothing was flashed or sent to the phone.

## Output

| File | SHA-256 |
|---|---|
| `system-nx.img` (2,029,133,824 bytes, raw ext4) | `ecc01c8a940226b8b16088e96d6012a7fac43f5a414626d1407efb592dca0ca4` |
| source `../dsu-android17/system.img` (aosp_arm64-exp CP3A.260905.010, user build) | `e5db44e3365f9e542ee3f6d4caf88ece554a460e2987086b8bf21f6c440a25ec` |
| `bootanimation.zip` (copy of `outputs/nx-cute-startup/bootanimation.zip`) | `c8cf4a66e1bd27b7b8fe729e7b6cd13c5411cc9d85e20228a12940105706db55` |

Added inside the image (root:root, 0644, `u:object_r:system_file:s0`):

- `/system/media/bootanimation.zip` (new `/system/media` dir, 0755)
- `/system/product/media/bootanimation.zip` — used when no separate product partition is mounted, because GSI `/product` is a symlink to `/system/product`

Both copies were dumped back out and match the source ZIP hash. `e2fsck -fn` is clean (exit 0).

## How it was built (e2fsprogs 1.47.4, Homebrew)

1. Copied the GSI image, grew it 512 MiB, `resize2fs`.
2. `e2fsck -fy -E unshare_blocks` — removes the read-only `shared_blocks` dedupe feature so the image can be written.
3. `debugfs -w -f edit.debugfs` — mkdir, write, owner/mode, SELinux xattr (`selinux.label`).
4. `resize2fs -M` and truncate to the minimum size. About 1 MiB free; it mounts read-only, so that is fine.

## Important: China product partition wins

The China `product.img` (CN20260602, EROFS) contains a `bootanimation.zip` entry. Android's bootanimation checks
`/product/media/` before `/system/media/`. So if the China product partition stays mounted, the BLUEFOX animation is
still shown. Choose one:

- **A (simple):** delete the product logical partition so `/product` falls back to `/system/product` from this image.
  This also removes China product apps/overlays. This is common practice for GSI flashing.
- **B:** keep China product and rebuild it with our ZIP (needs erofs-utils, plus re-signing or disabled verification).

## What was actually flashed (2026-11-23, Option A) — WORKED

fastbootd never enumerated on USB (same as the Nov 16 history), so the flash went through OEM bootloader fastboot:

1. `fastboot --disable-verity --disable-verification flash vbmeta_a <CN20260602 vbmeta.img>`
2. `build_super.py` → `super-nx-prefix.sparse.img` (4,462,267,540 bytes, 266 RAW chunks, expanded SHA-256
   `5293a87fc9612876a46d2bddebd5fc43b628a14681334739ca7b90e0e170e5c0`). This is the canonical CN20260602 super with LP
   metadata rewritten in all 3 slots (primary + backup): `product_a` removed, `system_a` moved to sector 4752208
   (right after the last China extent) and filled with `system-nx.img`. The China vendor/system_ext/*_dlkm bytes are unchanged.
   `validate_super.py` re-checks this independently. Prefix-only shape = the Nov 16 prefix flash that succeeded.
3. `fastboot flash super super-nx-prefix.sparse.img` — 38/38 OKAY (`flash-super.log`)
4. `fastboot -w` — userdata f2fs formatted, metadata erased (`wipe.log`)
5. `fastboot reboot` → USB showed "AOSP on ARM64"; the owner saw the Cute NX boot animation and then the setup screen.

Restore China OS: flash `../nx-camera/cn20260602-update/recovery-sparse/super-required-prefix-only.sparse.img` as super
plus the CN vbmeta (verification enabled) from the bootloader, then wipe.

## Original flash outline (fastbootd route, not usable on this phone)

Back up first. The restore source is the CN20260602 Reference OS ZIP / `../nx-camera/cn20260602-rebuild/`.

```
adb reboot bootloader
fastboot --disable-verity --disable-verification flash vbmeta ../nx-camera/cn20260602-rebuild/CN_20260325_to_20260602/vbmeta.img
fastboot reboot fastboot            # fastbootd, for logical partitions in super
fastboot getvar current-slot
fastboot flash system system-nx.img
fastboot delete-logical-partition product_<slot>   # option A only
fastboot -w
fastboot reboot
```

The China `vbmeta_system` chains `system`, so verification must be disabled in the top-level vbmeta.
Afterwards reinstall NX Home 0.8.1, SystemUI Combined 0.2.0, both RROs, and Camera v17 from `outputs/`.
The Orange State warning and bootloader logo live in the MTK `logo` partition and are not changed by this.

# NX1 LK patch: no "Orange State" screen

Flashed to `lk_a` on 2026-11-23. The phone booted, and boot to `sys.boot_completed` went from about 35 s to 30 s.

## How it was built

1. `stock-20250728/lk_b.img` comes from the CN archive `bluefox_nx1_cn.7z`. Its first 1,191,936 bytes match the
   first official OTA's lk source hash (`c13fbe44…`).
2. `rebuild_lk.py` runs it through all six official CN OTAs with the verified OTA engine in
   `../nx-camera/cn20260602-rebuild/rebuild_os.py`.
   Result: `lk-june-stock.img` (`542493036c781ce1eea19081bcf107c12d198d0cd9024d40df770f45805f6d1c`). Its version is
   `yk313_k69v1_64-7a8d5229012-20260602155916-20260602161027`, exactly what the phone's LK reports.
3. Load address 0x4C400000, found by voting with string references; the code is Thumb-2. The orange-state routine is
   at `0x4C44F6E0`. It clears the screen, prints "Orange State" plus two lines, calls `mdelay(5000)` and returns 0.
   It is reached only by a tail call from the boot-state check at `0x4C44F800`.
4. Patch (`lk-nx-no-orange.img`, `e8db6a23…`): file offset `0x4F8E0`, `08 b5 eb f7` → `00 20 70 47`
   (`movs r0,#0; bx lr`). The routine returns 0 immediately, as it did before. Nothing else changed.
   `androidboot.verifiedbootstate=orange` is still passed to Android.

This is only safe because the preloader does not check LK's signature on this phone: preloader inspections
recorded `sbc=false, sla=false, daa=false`. LK fastboot also reports `secure: no`.

## Restore / recovery

- Normal: `fastboot flash lk_a lk-june-stock.img`
- If LK ever fails to start (no logo, no fastboot): power off, connect in preloader/BROM mode and write the stock image
  with mtkclient (`/Users/minthanhtut/Documents/Codex/2026-10-10/t/work/mtkclient`):
  `python3 mtk.py w lk_a lk-june-stock.img`

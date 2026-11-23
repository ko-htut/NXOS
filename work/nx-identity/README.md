# NX OS identity

- `wallpaper/nx-home-wallpaper.svg` → `.png` (1080×2336, rendered with headless Chrome): the NX default home wallpaper.
  Monet derives the system accent from it, so the shade, Settings and NX Home all land on the NX green.
- `overlay/`: RRO `dev.nx1.overlay.framework.identity` on `android`, platform-signed (public AOSP test key):
  `config_icon_mask` → NX squircle, `drawable/default_wallpaper` → the NX wallpaper. Build with `overlay/build.sh`.
- Baked in and enabled by `../nx-system/build_nx_system.py`, which also rewrites the identity props.

The icon mask is read once per process at startup, so it shows only after a reboot. The default wallpaper applies to a
fresh/reset device; an existing device keeps its current wallpaper until one is chosen.

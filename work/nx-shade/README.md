# NX shade

`overlay/`: RRO `dev.nx1.overlay.systemui.shade` on SystemUI, platform-signed. One soft NX corner for every quick
settings tile (22dp; stock 24dp active / 50dp pill inactive), tile icons 14dp, notifications 22dp and the shade scrim
26dp. Build with `overlay/build.sh`; baked in by `../nx-system/build_nx_system.py`.

System color: `theme-before.json` holds the old Monet setting (EXPRESSIVE from wallpaper, which shifted to blue/lavender).
NX uses `{"android.theme.customization.color_source":"preset","android.theme.customization.system_palette":"FF216B48",
"android.theme.customization.accent_color":"FF216B48","android.theme.customization.theme_style":"TONAL_SPOT"}`.

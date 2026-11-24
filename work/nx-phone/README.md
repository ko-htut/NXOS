# NX phone apps (C3)

These are RROs that give the stock phone apps the NX look. Every colour points at Monet
(`@android:color/system_accent1_*`), so the apps follow the theme picked in NX Themes.

| Overlay | Target | Changes |
|---|---|---|
| `dev.nx1.overlay.dialer` | Dialer 23.0 | Theme colour, links, dial FAB (was pink), in-call gradient, NX answer green / hang-up red |
| `dev.nx1.overlay.messaging` | Messaging | `primary_color`, which also colours the action bar, FAB and incoming bubbles. Also the dark bar and selection |
| `dev.nx1.overlay.contacts` | Contacts 1.7.34 | Bars and theme colour. The add-contact FAB `fab_pink` is a PNG, so the oval goes in `drawable-anydpi`; a default-config XML would lose to xhdpi |

`sh build.sh` builds `out/NX{Dialer,Messaging,Contacts}Overlay.apk` with the platform key.
`work/nx-system/build_nx_system.py` puts them in `/system/product/overlay` and enables them by default.

## Notes

- **Signing:** Dialer and Contacts are signed with a key other than the platform key. An RRO installed from /data
  is refused unless it is the update of a preinstalled one. So the first test of those two needs the super.
- **Incoming-call screen:** It uses the SIM's colour, the PhoneAccount highlight colour, in place of the theme
  colour (`ThemeColorManager`). The SIM colour can be changed in Settings › SIMs.
- **Calls tested on 2026-11-24** with a dtac SIM (roaming): an incoming call rings, the full-screen answer UI shows,
  and the text is readable. The active-call screen after answering has not been checked yet.
- `colors.py` lists the colour names and values from an `aapt2 dump resources` text file.

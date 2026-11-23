NX1 UI restore artifacts — not a full phone backup

Contains the four exact installed APKs (NX Home, CP3A-specific SystemUI update, status-bar RRO and framework-cutout RRO), matching lock wallpaper and recorded theme settings. Each APK hash was compared with the live device. Private app preferences and personal photos/contacts/messages were not exported. The layout notes are observations, not a private-preference backup.

These APKs target the current Android17 CP3A.260905.010 guest. Do not install the SystemUI update into China Android15 or another build. Persistent SystemUI requires its supported staged-update route, not a generic APK installer. Existing SystemUI integration documentation and original backup remain in the workspace.

Do not restore transient icon_blacklist or NX ownership journals; the running component manages their acquisition/release. The native clock seed is a separate secure setting, not a new app privilege. The LOCK wallpaper uses NX Home's normal supported method.

This kit does not supply the missing S5K2T7SP kernel/vendor driver and does not repair the rear camera. No device firmware operation is included.

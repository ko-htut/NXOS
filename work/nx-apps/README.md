# NX core-app colours (C6)

These RROs move the stock apps' fixed colours to Monet, so they follow NX Themes.

| Overlay | Target | Changes |
|---|---|---|
| `dev.nx1.overlay.deskclock` | Clock | `default_background` (was indigo) → accent1_800. `Theme.DeskClock` is restated with the accent (was #DA4336 red) → accent1_300 |
| `dev.nx1.overlay.documentsui` | Files | `primary` and the selected-row colour. DocumentsUI declares the `DocumentsUICustomization` overlayable (product/system policy), so it needs `android:targetName` and must be preinstalled |
| `dev.nx1.overlay.calendar` | Calendar | The holo-blue selection and "now" highlights |

`sh build.sh` links each overlay against `targets/<package>.apk`, pulled from the phone and not in git. This lets styles
name the app's private attributes (`*pkg:attr`). Theme references (`?*pkg:attr/…`) are refused as private, so
literals are used instead.

Clock and Calendar are signed with a non-platform key, and Files' overlayable needs a system partition. All three are
therefore only testable from the super. Checked on 2026-11-24: Clock and Files follow the theme.

# Exact CP3A layout insertion audit

Input is the retained, live-matching Android 17 SystemUI APK, SHA256 `8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789`. The original APK has not been edited. These scripts create individual binary-XML candidates and incomplete **inspection-only ZIPs**, not an installable SystemUI update.

## Current candidate (supersedes the prototypes below)

Use `build_layout.py` and `final-cp3a/status_bar.nx.xml.bin`, SHA256 `887181a5ad75a299e7ce7ddd8420ffcde11c4efe6629368ee0b491379740f88f`. It is 32dp **wide** with **MATCH_PARENT height**, centered vertically and initially GONE. The host can scale the square drawable into the available height instead of forcing a 32dp child into a shorter landscape bar. All original non-string-pool chunks, resource map, IDs and resource-table bytes remain exact. This generic builder resolves the end-side container and legacy include IDs from each explicit SHA-bound SystemUI APK rather than assuming CP3A values; unsupported profiles fail closed. Its SDK AAPT2 parse passed with exit 0. The actual candidate and complete audit are under `final-cp3a/`.

```sh
python3 work/nx-systemui-integration/layout/build_layout.py \
  --source-apk work/nx-systemui/SystemUI-android17.apk \
  --expected-sha256 8bd6490cb42e3de628805cfdf17854f24ef150dc1e5cb193fc4e98af4901a789 \
  --output-dir work/nx-systemui-integration/layout/final-cp3a
```

The remaining descriptions retain the host investigation history. Do not package the earlier fixed-height or inner-container prototypes.

## Earlier outer-container prototype

`prepare_status_bar_candidate.py` produces `status_bar.nx.xml.bin` for the existing entry `res/layout/status_bar.xml`. It appends `dev.nx1.status.NxStatusView` as a sibling after the `system_icons` include, inside `com.android.keyguard.AlphaOptimizedLinearLayout` / `status_bar_end_side_content` (`0x7f0a0835`). The new View is 32dp square, centered vertically, and initially GONE. XML visibility's enum is **2**, whereas the runtime `View.GONE` flag is 8; these are not interchangeable.

No ID is allocated. All original string indices remain stable. Every original XML chunk other than the enlarged string pool is byte-identical, including the original resource map and every existing node/attribute/reference. The original `resources.arsc` is neither recompiled nor changed. AAPT2 independently parses the candidate with exit 0; see `status-bar-candidate-aapt2-xmltree.txt` and `status-bar-candidate-audit.json`. AAPT's missing-file warnings are expected because the inspection ZIP intentionally omits all other resources and code. Never install that ZIP.

The view's Java constructor must support ordinary XML inflation `(Context, AttributeSet)`, remain harmless/GONE until inputs are resolved, and avoid blocking inflation or throwing when a service is unavailable. The View class must exist in the eventually reviewed package's DEX. Host parsing does not prove runtime inflation or a successful package update.

The first `prepare_layout_candidate.py` / `system_icons.nx.xml.bin` prototype puts the View inside `system_icons`; **do not prefer it**. The status-bar include fixes that host's height to `status_bar_icon_container_height` (`0x7f070c35`), resolving to framework `status_bar_icon_size_sp` (`0x0105036b`) = 22sp. A 32dp child there can clip. The preferred outer insertion preserves this legacy include unchanged. The overall portrait bar is currently 60dp due to the enabled cutout overlay, but landscape remains a separate fit check; a 32dp fixed child does not automatically fit a 24dp landscape bar. The adapter must constrain/deactivate appropriately rather than drawing over other indicators.

## Existing containers and selective slots

The exact compiled `system_icons.xml` root is `system_icons` (`0x7f0a08bc`) and has only a `StatusIconContainer` child, `statusIcons` (`0x7f0a082e`). Battery/Wi-Fi/mobile views are inserted dynamically; there are no three fixed XML nodes to remove. `system_icons` layout ID is `0x7f0d038a`. The new View belongs **outside** `StatusIconContainer`: its actual DEX `onMeasure`/`onLayout` casts each child to `StatusIconDisplayable`, which an ordinary SDK View does not implement.

Direct DEX disassembly of the exact APK confirms public final `StatusIconContainer.addIgnoredSlot(String)` and `removeIgnoredSlot(String)`. Both update the set and request layout; both measurement and layout skip children whose `StatusIconDisplayable.getSlot()` matches. This provides a selective, reversible potential adapter hook while leaving all other children intact. It is not proof of which host/pipeline feature flags are active on the phone; confirm actual runtime children before transferring ownership. Restore only slots owned by the adapter on failure/detach; do not overwrite another owner's ignored set.

The exact retained framework resources resolve:

| Slot | Framework string ID | Value |
| --- | --- | --- |
| Battery | `0x01040ab2` | `battery` |
| Wi-Fi | `0x01040ad5` | `wifi` |
| Mobile | `0x01040ac3` | `mobile` |
| Stacked mobile | `0x01040acf` | `stacked_mobile` |

The adapter must preserve other slots, including airplane, VPN, no-calling, call-strength, camera, microphone, location, Bluetooth and alarms. It must not hide the entire `statusIcons`/`system_icons` container, set a global icon blacklist, or remove privacy arbitration. Mobile slot replacement is conditional: a single selected-subscription dot row cannot silently replace dual-SIM, satellite, roaming or error states it does not represent. Retain the native representation for unsupported states.

DEX evidence slices are in `dex-slices/`, especially `classes2.dex.StatusIconContainer.txt`; exact framework names come from `work/nx1-cutout/GSI17Framework-resources.txt`. Class/reference presence does not by itself establish the active Compose/legacy architecture. The public source-reference commit used elsewhere is not an exact CP3A ABI guarantee; this insertion proof deliberately uses the actual APK's binary nodes and IDs.

No phone commands, installation, process crash, resource-table rewrite, original APK modification, or firmware operation was performed for this audit.

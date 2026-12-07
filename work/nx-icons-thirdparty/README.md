# NX icon packs: third-party apps

The goal: every NX icon pack draws its own icon for common third-party apps (not Google apps) in NX Home. Today it
draws the pack's `generic_0..5` tile for all of them.

**Status (2026-11-28):**
- NX Home 0.19.3+53 (also not committed) added the Google apps as a second kinds table
  (`google_apps.py` / `google_art.py`), giving 78 kinds × 10 packs. Start any further NX Home change from that version.
- Integrated in NX Home 0.19.2+52 (not committed):
  - `nx_home/lib/nx_thirdparty_icons.dart` (generated);
  - the four `nx_icons.dart` edits;
  - `test/nx_thirdparty_icons_test.dart`.
- Checks:
  - `flutter analyze` is clean, and all 67 tests pass.
  - Signed with `tool/sign_release.sh` to `outputs/NX-Home-0.19.2-release-arm64.apk` (sha256 `49321e6b…ca267`).
  - Installed on the NX1 over Wi-Fi adb.
- **Not checked on the phone yet:**
  - the other nine packs, because switching packs means applying a theme in NX Themes;
  - the other 40 apps, because they are not installed. The owner decides how to check them.

## Files

| File | What it is |
|---|---|
| `INVENTORY.md` | 41 apps / 49 packages, categories, what is on the NX1, notes on unconfirmed ids |
| `PROPOSAL.md` | the plan for the owner (Burmese) |
| `apps.py` | inventory data: package → kind, plus the `com.shopee.` prefix |
| `thirdparty.py` | NX art per kind, drawn with the `nxicons` Canvas API and the NX palette only |
| `preview.py` | contact sheets with every pack: `out/sheet-*.png` |
| `gen_dart.py` | writes `nx_thirdparty_icons.dart` (draft in `out/`, `--install` to `nx_home/lib/`, `--check`) |
| `nx_icons.dart.patch` | the four `nx_icons.dart` changes, against `nx_icons.dart` at cd55cf81 (applied in 0.19.2) |
| `phone/` | NX1 screenshots |

## How the packs get the art

`thirdparty.register()` adds the kinds to `nxicons.KINDS`, in this process only. Each pack module's `draw(kind)` then
handles them the same way it handles any built-in kind that has no bespoke art: `BESPOKE.get(kind, nx.KINDS[kind])`
with the pack's canvas. That canvas maps the palette and turns `face()` into the pack seal. `mowmow.draw` adds ears,
a tail and the cat face using its automatic layout.

Rules for new art:
- Use only the NX palette tokens, so every pack can recolour the drawing.
- Call `face()` once, so every pack gets its seal.
- Never start a kind name with a pack prefix (`bagan_`, `luffy_`, …). `nxicons.draw` would read it as a pack. An
  assert in `thirdparty.py` checks this.

## Why op strings instead of Dart functions

As one Dart function per icon (the `icon_pack_codegen.py` style), the 410 icons come to 1.7 MB and about 40k lines.
`gen_dart.py` stores each icon as one op string instead (470 KB) and parses it once into a cached `Picture`. A scratch
`flutter test` drew all 410 through `paintThirdPartyIcon`, and the result matched the Python sheets.

## Adding a second kinds table (for example Google apps)

`gen_dart.py` builds one Dart file from every `(apps module, art module)` pair in `SOURCES`:
- An **apps module** has `APPS`, `PREFIXES` and `package_kinds()`, like `apps.py`.
- An **art module** has `KINDS` and `register()`, like `thirdparty.py`.

Kinds, packages and prefixes must not overlap between tables; the generator asserts this. After adding a table, run
`gen_dart.py --install` and `preview.py`, then rebuild NX Home. No change is needed in `nx_icons.dart`, because
`nxThirdPartyKind` and `paintThirdPartyIcon` already cover every table.

## Google apps (second kinds table, NX Home 0.19.3+53)

`google_apps.py` (37 apps / 48 packages) and `google_art.py` (37 kinds) are the second pair in `gen_dart.py` SOURCES.
They give every Google app that used to get a generic tile its own NX object in all 10 packs: Play Store (bag with a
play triangle), Google (a "G" open at the upper right), Gemini (sparkle), Chrome (three-band ball), Gmail (envelope),
Maps (pin), YouTube (play screen), Drive (three-band triangle), Docs / Sheets / Slides (pages), Photos (pinwheel), and
so on. Google's colours map to the NX family: blue → SKY, red → PINK, yellow → BUTTER, green → MINT.

Left to the built-in kinds on purpose (the pack's own art for that job): Google Phone, Messages, Contacts, Calendar,
Clock, Calculator, Camera, Recorder. Google Photos and the Google app get their own kinds, so they do not look like
NX Gallery or the NX search icon.

Checks (2026-11-28): every kind calls `face()` once; no kind, package or prefix overlaps the third-party table or the
nxicons kinds; previews in `out/google/` (all 10 packs, the G shapes corrected once); `flutter analyze` clean; all 67
NX Home tests pass, including `nx_thirdparty_icons_test.dart`, which now renders the Google kinds too and checks that
no icon matches another or a generic tile. NX Home 0.19.3+53 signed with `sign_release.sh` to
`outputs/NX-Home-0.19.3-release-arm64.apk`.

| Kind | App | Category | Package(s) | On the NX1 (2026-11-28) |
|---|---|---|---|---|
| `play_store` | Play Store | store | `com.android.vending` | yes: `com.android.vending/.AssetBrowserActivity` |
| `google` | Google | search | `com.google.android.googlequicksearchbox`, `com.google.android.apps.searchlite` | yes: `com.google.android.googlequicksearchbox/.SearchActivity` |
| `gemini` | Gemini | assistant | `com.google.android.apps.bard` | no |
| `assistant` | Assistant | assistant | `com.google.android.apps.googleassistant` | no |
| `lens` | Lens | search | `com.google.ar.lens` | no |
| `chrome` | Chrome | web | `com.android.chrome`, `com.chrome.beta`, `com.chrome.dev`, `com.chrome.canary` | no |
| `gmail` | Gmail | mail | `com.google.android.gm`, `com.google.android.gm.lite` | no |
| `maps` | Maps | maps | `com.google.android.apps.maps`, `com.google.android.apps.mapslite` | no |
| `earth` | Earth | maps | `com.google.earth` | no |
| `translate` | Translate | tools | `com.google.android.apps.translate` | no |
| `youtube` | YouTube | video | `com.google.android.youtube`, `com.google.android.apps.youtube.mango` | yes: `com.google.android.youtube/.app.honeycomb.Shell$HomeActivity` |
| `youtube_music` | YouTube Music | music | `com.google.android.apps.youtube.music` | no |
| `youtube_kids` | YouTube Kids | video | `com.google.android.apps.youtube.kids` | no |
| `google_tv` | Google TV | video | `com.google.android.videos` | no |
| `play_games` | Play Games | games | `com.google.android.play.games` | no |
| `play_books` | Play Books | reading | `com.google.android.apps.books` | no |
| `news` | Google News | reading | `com.google.android.apps.magazines` | no |
| `drive` | Drive | files | `com.google.android.apps.docs` | no |
| `docs` | Docs | work | `com.google.android.apps.docs.editors.docs` | no |
| `sheets` | Sheets | work | `com.google.android.apps.docs.editors.sheets` | no |
| `slides` | Slides | work | `com.google.android.apps.docs.editors.slides` | no |
| `keep` | Keep Notes | work | `com.google.android.keep` | no |
| `files_go` | Files by Google | files | `com.google.android.apps.nbu.files` | no |
| `google_photos` | Photos | photos | `com.google.android.apps.photos` | no |
| `snapseed` | Snapseed | photos | `com.niksoftware.snapseed` | no |
| `classroom` | Classroom | work | `com.google.android.apps.classroom` | no |
| `meet` | Meet | messaging | `com.google.android.apps.tachyon`, `com.google.android.apps.meetings` | no |
| `google_chat` | Google Chat | messaging | `com.google.android.apps.dynamite` | no |
| `google_one` | Google One | account | `com.google.android.apps.subscriptions.red` | no |
| `wallet` | Wallet | money | `com.google.android.apps.walletnfcrel` | no |
| `authenticator` | Authenticator | account | `com.google.android.apps.authenticator2` | no |
| `find_hub` | Find Hub | account | `com.google.android.apps.adm` | no |
| `family_link` | Family Link | account | `com.google.android.apps.kids.familylink` | no |
| `google_home` | Google Home | home | `com.google.android.apps.chromecast.app` | no |
| `fit` | Fit | health | `com.google.android.apps.fitness` | no |
| `android_auto` | Android Auto | car | `com.google.android.projection.gearhead` | no |
| `gboard` | Gboard | tools | `com.google.android.inputmethod.latin` | no |

## Integration (done in 0.19.2; the steps for redoing it)

```bash
python3 -I work/nx-icons-thirdparty/gen_dart.py --install
```

```bash
git apply work/nx-icons-thirdparty/nx_icons.dart.patch
```

If `nx_icons.dart` changed in the meantime, make the same four edits by hand:
- the import;
- the early return in `nxIconForApp`;
- `?? nxThirdPartyKind(...)` on the override in `NxAppIcon`;
- the `paintThirdPartyIcon` call at the top of `NxIconPainter.paint`.

Then bump NX Home's version, build, sign with `nx_home/tool/sign_release.sh`, and install over Wi-Fi adb.

Data packs need no change. A kind missing from a `.nxtheme`'s `icons/` falls back to its library pack painter, and
that painter now knows these kinds.

## Phone check

**Done (2026-11-28):**
- Read the launcher activities over Wi-Fi adb. TrueMoney is the only third-party app on the phone.
- Installed NX Home 0.19.2+52. The phone had been idle for 14 min, with no call in progress.
- In the app drawer under the Erosensi pack, TrueMoney now draws its own coin-stack icon instead of the generic book
  tile (`phone/2026-11-28-erosensi-drawer-0.19.2.png`). Play Store and YouTube still share the generic book. They
  are Google apps, which are left to the Google icon work.
- No NX Home errors in logcat.

**Covered by tests instead of the phone:** `test/nx_thirdparty_icons_test.dart` renders every kind in all 10 packs at
48 px. It checks that no third-party icon matches another one or any generic tile, pixel for pixel.

**Still to do:**
- Check the other nine packs on the phone. There is no adb route to switch packs, so it means applying each theme in
  NX Themes. That also changes the owner's wallpaper and sounds, so it needs the owner's go-ahead. Restore
  Erosensi afterwards.
- Check the other 40 apps: install the real apps, or install throwaway test APKs that use the same package names and
  remove them afterwards. The owner decides which.

## Pre-existing findings (not changed here)

- **Cypher pack:** `generic_0` and `generic_4` draw the same pixels, so two of its six fallback tiles are identical.
- **Google apps:** Play Store and YouTube fall back to `generic_*`, and Google and Search share the search icon.

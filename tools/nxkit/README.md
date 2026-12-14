# nxkit

`nxkit.py` puts NX OS on a BLUEFOX NX1 from this repository plus its private GitHub release. Python 3.9 or newer,
standard library only. The full step-by-step guide (Burmese) is [docs/INSTALL-NEW-NX1.md](../../docs/INSTALL-NEW-NX1.md).

| Command | What it does |
|---|---|
| `doctor` | Checks Python, e2fsprogs, adb/fastboot, the GitHub CLI login, disk space, the fetched files and the build. Prints the next step. |
| `fetch [--from-dir DIR] [--cache DIR] [--skip-gsi]` | Downloads the release's inputs bundle and CN20260602 firmware kit (`gh release download`, or files you downloaded in a browser with `--from-dir`) and Google's AOSP GSI, checks every SHA-256 against `release.json`, and puts each file where the build expects it. |
| `build [--out DIR]` | Runs `work/nx-system/build_nx_system.py` with the release epoch, then `validate_super.py`, then compares the expanded super with the release hash. Default output: `work/nx-system/out-nxkit/` (ignored by git). |
| `flash --new-phone` | First install on a stock CN20260602 phone on slot a. Writes the six slot-a OS images, `vbmeta_a` with verification off, the NX super (resumable, from 0) and wipes userdata. Typed confirmation: `ERASE`. |
| `flash --update` | A newer NX build on a phone that already runs NX OS. Writes the LP metadata and everything from 2320 MiB on. Keeps data. Typed confirmation: `FLASH`. |
| `flash --restore-china` | Back to stock China OS: slot-a images, `vbmeta_a` with verification on, the China super prefix rebuilt from the kit (SHA-256 checked against the image that restored the owner's phone in 2026-11), wipe. |
| `keys` | Downloads AOSP's public platform key (pinned SHA-256) to `work/nx-systemui/aosp-development-signing/`. Only needed to build the apps from source. |
| `pack --tag TAG [--title T] [--epoch N]` | Maintainer only. Builds with a new epoch, writes the inputs bundle, the firmware kit (Android sparse super + slot-a images, `tar.xz`, split under 2 GiB), `SHA256SUMS.txt`, `RELEASE-NOTES.md` and `release.json`. The bundle holds every file the build copies in from this repository (the receipt's `sources`: APKs, boot animation, sound pack). An unchanged kit is reused, not rebuilt. |

Every `flash` mode accepts `--dry-run` (prints the fastboot commands, touches nothing), `--force` (continue past
warnings, or flash a build whose hash differs from the release) and `--yes` (skip the typed confirmation).

## Safety checks before anything is written

`flash` reads `fastboot getvar` and stops when:

- `product` is not `yk313_k69v1_64`, or the bootloader is locked;
- a partition size differs from `release.json` (`super`, the six slot-a images, `vbmeta_a`);
- for `--new-phone` and `--restore-china`: the bootloader is not the CN20260602 one, or the phone runs slot b.

A different modem version is a warning (needs `--force`). The slot-b stop cannot be overridden: every official OTA
writes `lk`, `tee`, the modem and the other firmware only to the slot it installs, and the NX super has slot-a
partitions only, so a slot-b phone would boot NX OS on older firmware. That combination has never been tested.

## Files

| File | Meaning |
|---|---|
| `release.json` | The release manifest (`nxkit-release-v1`): tag, epoch, device facts, the GSI, every input file's SHA-256, the kit assets and files, and the expected build hashes. `pack` writes it. |
| `nxkit.py` | The tool. |

Downloads are cached in `~/.cache/nxkit/<tag>/` (or `$NXKIT_CACHE/<tag>/`). The build tools are found through
`$NX_E2FS` (e2fsprogs sbin directory) and `$NX_FASTBOOT` when they are not in the usual places.

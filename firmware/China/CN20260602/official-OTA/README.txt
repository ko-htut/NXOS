BLUEFOX NX1 exact official CN20260602 OTA chain

Found and downloaded on 2026-11-16 from the stock updater's OEM metadata service.
Target: T69_S39_BLUEFOX_NX1_20260602_20260602-1937; Android incremental 2025_20260602.

Contents: six original incremental virtual A/B OTA ZIP files, total 316,657,504 bytes.
These are incremental updates, not a full factory/fastboot/SP Flash Tool archive.

Order and required source builds:
1. 2025_20250728 -> 2025_20250829  CN_20250728_to_20250829_official.zip
2. 2025_20250829 -> 2025_20250919  CN_20250829_to_20250919_official.zip
3. 2025_20250919 -> 2025_20251105  CN_20250919_to_20251105_official.zip
4. 2025_20251105 -> 2025_20260114  CN_20251105_to_20260114_official.zip
5. 2025_20260114 -> 2025_20260325  CN_20260114_to_20260325_official.zip
6. 2025_20260325 -> 2025_20260602  CN_20260325_to_20260602_official.zip

Verification: each full ZIP matches the SHA-256 supplied by the OEM metadata service; all ZIP entry CRCs pass. Each ZIP's metadata states the expected pre-build and post-build, and the six pre/post build fingerprints form one continuous chain. Cryptographic OTA signing verification is not claimed here.

Provenance: manifest.json records the public OEM CDN URLs with query strings removed. Exact service-issued download URLs are retained separately in private local research files and are omitted from this deliverable. SHA256SUMS.txt records the original ZIP hashes. The ZIPs are hardlinks to verified research downloads; their bytes were not modified.

No phone operations, installation, device registration, or private device identifier submission were performed for this research. An installation decision needs validation against the current device partitions and the payload source-hash requirements. Selecting a ZIP based on its date alone is insufficient.

The June OTA explicitly requires the March build: pre-build-incremental=2025_20260325. Its post-build-incremental is exactly 2025_20260602, matching the original phone inspection. It must not be treated as a standalone full restore package.

Offline source-hash audit: the seven available restored July images (boot, dtbo, init_boot, vendor_boot, vbmeta, vbmeta_system, vbmeta_vendor) match the first OTA source hashes over the specified sizes. This is a check of existing files, not a readback of live phone partitions. Consecutive OS partition hashes match across the chain. Eight low-level partition groups (gz, lk, modem, preloader, scp, spmfw, sspm, tee) do NOT have matching previous-new / next-old hashes; the cause and installation handling have not been verified. Do not treat build-name continuity as validation of every payload operation.

Current phone is running an Android17 DSU guest. These China Android15 OTAs are not direct updates for that guest. No install, reboot, camera-driver reconstruction, or camera repair result is claimed. A newer complete factory archive was not located.

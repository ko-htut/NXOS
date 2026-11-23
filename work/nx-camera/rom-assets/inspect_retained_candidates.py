#!/usr/bin/env python3
"""Read-only inventory of already retained NX1 camera firmware candidates."""
import gzip
import hashlib
import json
from pathlib import Path
import re
import struct
import zlib

OUT = Path(__file__).resolve().parent
OCT = Path('/Users/minthanhtut/Documents/Codex/2026-10-10/t/work/firmware')
NOV = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom')
ORIGINAL = '6.6.50-android15-8-g30b37f0490f0-ab12693001-4k'


def digest(data):
    return hashlib.sha256(data).hexdigest()


def boot(path):
    data = path.read_bytes()
    assert data[:8] == b'ANDROID!' and struct.unpack_from('<I', data, 40)[0] == 4
    size = struct.unpack_from('<I', data, 8)[0]
    kernel = data[4096:4096 + size]
    raw = gzip.decompress(kernel)
    banners = sorted({s.decode() for s in re.findall(rb'Linux version [^\0\n]+', raw)})
    return dict(path=str(path), bytes=len(data), sha256=digest(data),
                crc32=f'{zlib.crc32(data):08X}', kernel_bytes=size,
                kernel_gzip_sha256=digest(kernel), kernel_banners=banners,
                matches_original_reported_release=all(ORIGINAL in x for x in banners)), kernel, raw


def config(path):
    data = path.read_bytes()
    lines = [dict(line=i, text=line) for i, line in enumerate(data.decode().splitlines(), 1)
             if line.startswith(('CUSTOM_HAL_IMGSENSOR =', 'CUSTOM_HAL_MAIN_IMGSENSOR =',
                                 'CUSTOM_KERNEL_IMGSENSOR =', 'CUSTOM_KERNEL_MAIN_IMGSENSOR ='))]
    return dict(path=str(path), bytes=len(data), sha256=digest(data), selected_lines=lines,
                source_scope='Build configuration text; not verification of compiled driver binaries.')


def main():
    cn, cn_kernel, cn_raw = boot(NOV / 'author-cn/clean-a-profile/boot_a.img')
    may, may_kernel, may_raw = boot(OCT / 'eea20260506/boot.img')
    usdir = NOV / 'author-us/early-layout/PROVISIONAL-extracted'
    us, us_kernel, us_raw = boot(usdir / 'boot.img')
    us_record = json.loads((usdir.parent / 'PROVISIONAL-kernel-build.json').read_text())
    assert us['sha256'] == us_record['boot_sha256'] and us['crc32'] == us_record['boot_crc32']
    us.update(full_archive_authenticated=False, matches_prior_recorded_boot_sha_crc=True,
              kernel_byte_identical_to_may_eea=us_kernel == may_kernel,
              local_vendor_or_super_image_available=False,
              camera_config=config(usdir / 'SystemConfig.mk'))
    older = OCT / 'firmwarefile-eea251104-metadata'
    checksums = json.loads((older / 'selected-entry-checksums.json').read_text())
    checked = []
    for name in ['SystemConfig.mk', 'ProjectConfig.mk', 'build.prop', 'dtbo.img']:
        path = older / name
        data = path.read_bytes()
        expected = next(x for x in checksums if x['file'] == name)
        assert len(data) == expected['bytes'] and digest(data) == expected['sha256']
        checked.append(dict(path=str(path), bytes=len(data), sha256=digest(data),
                            matches_existing_crc_verified_member_record=True))
    prefix_path = OCT / 'firmwarefile-eea251104-boot-review-z2ljlt97/boot.img.deflate'
    prefix = prefix_path.read_bytes()
    prefix_manifest = json.loads((prefix_path.parent / 'range-manifest.json').read_text())
    expected = next(x for x in prefix_manifest['fetched_ranges'] if x['bytes'] == len(prefix))
    assert digest(prefix) == expected['sha256']
    inflater = zlib.decompressobj(-15)
    boot_prefix = inflater.decompress(prefix)
    assert boot_prefix[:8] == b'ANDROID!'
    kernel_prefix = boot_prefix[4096:]
    gzinflater = zlib.decompressobj(31)
    raw_prefix = gzinflater.decompress(kernel_prefix)
    assert not inflater.eof and not gzinflater.eof
    prefix_evidence = dict(path=str(prefix_path), compressed_bytes=len(prefix),
        compressed_sha256=digest(prefix), matches_existing_range_manifest=True,
        incomplete_zip_member=True, incomplete_gzip_kernel=True,
        inflated_boot_bytes=len(boot_prefix), advertised_kernel_bytes=struct.unpack_from('<I', boot_prefix, 8)[0],
        kernel_gzip_prefix_bytes=len(kernel_prefix), kernel_gzip_prefix_sha256=digest(kernel_prefix),
        kernel_gzip_prefix_identical_to_may_eea=kernel_prefix == may_kernel[:len(kernel_prefix)],
        kernel_gzip_prefix_identical_to_restored_cn=kernel_prefix == cn_kernel[:len(kernel_prefix)],
        kernel_raw_prefix_bytes=len(raw_prefix), kernel_raw_prefix_sha256=digest(raw_prefix),
        kernel_raw_prefix_identical_to_may_eea=raw_prefix == may_raw[:len(raw_prefix)],
        linux_banner_present_in_prefix=b'Linux version' in raw_prefix,
        may_kernel_linux_banner_offset=may_raw.find(b'Linux version'),
        exact_older_kernel_release_established=False)
    report = dict(offline_only=True, device_access=False, network_access=False,
        original_kernel_release_from_historical_device_report=ORIGINAL,
        restored_cn_20250728=cn, eea_20260506=may, usa_20251029=us,
        eea_20251104=dict(complete_boot_available=False, complete_vendor_or_super_available=False,
            compiled_sensor_driver_verified=False, camera_config=config(older / 'SystemConfig.mk'),
            retained_metadata_files_checked=checked, boot_prefix=prefix_evidence),
        extracted_camera_module_vermagic=[])
    for path in [OUT / 'imgsensor_isp4_t.ko', OUT / 'eea20260506/imgsensor_isp4_t.ko']:
        data = path.read_bytes()
        report['extracted_camera_module_vermagic'].append(dict(path=str(path), sha256=digest(data),
            vermagic=[x.decode() for x in re.findall(rb'vermagic=[^\0]+', data)]))
    report['conclusion'] = 'No retained candidate establishes a complete coherent original-release 6.6.50 kernel+vendor package with compiled S5K2T7SP support.'
    report['limits'] = [
        'A matching kernel release or module vermagic alone does not prove full module ABI or hardware compatibility.',
        'US kernel is complete and matches the earlier CRC/SHA record, but its complete publisher archive is not authenticated.',
        'November EEA configuration declares S5K2T7SP; its compiled module and complete kernel have not been acquired.',
        'November EEA first 4,195,570 gzip kernel bytes match May EEA exactly, suggesting the same stack; no Linux banner or complete kernel identity is established.',
        'Downloaded May EEA package previously failed to boot on the phone.',
        'No firmware downloads, device calls or source image changes were performed by this inspection.']
    target = OUT / 'retained-firmware-candidate-matrix.json'
    target.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps(dict(report=str(target), conclusion=report['conclusion'],
        usa_kernel_identical_to_may=us['kernel_byte_identical_to_may_eea'],
        eea_november_prefix=prefix_evidence), indent=2))


if __name__ == '__main__':
    main()

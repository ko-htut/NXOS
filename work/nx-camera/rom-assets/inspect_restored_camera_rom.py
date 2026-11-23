#!/usr/bin/env python3
"""Read-only camera inventory of the previously restored CN firmware image.

Writes only derived inspection artifacts beside this script. No device access.
Uses the existing LP parser and erofs-utils compiled in the restore workspace.
"""
import hashlib
import importlib.util
import json
from pathlib import Path
import re
import struct
import subprocess


OUT = Path(__file__).resolve().parent
BASE = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom')
SOURCE = BASE / 'author-cn/clean-a-profile/super.img'
MANIFEST = SOURCE.parent / 'extraction-manifest.json'
DUMP = BASE / 'ota-local/erofs-utils/dump/dump.erofs'
OLD = Path('/Users/minthanhtut/Documents/Codex/2026-10-10/t/outputs')


def sha(data):
    return hashlib.sha256(data).hexdigest()


def file_sha(path):
    h = hashlib.sha256()
    before = path.stat()
    with path.open('rb') as stream:
        for data in iter(lambda: stream.read(8 * 1024**2), b''):
            h.update(data)
    after = path.stat()
    assert (before.st_dev, before.st_ino, before.st_size, before.st_mtime_ns) == (
        after.st_dev, after.st_ino, after.st_size, after.st_mtime_ns)
    return h.hexdigest()


def strings(data, pattern):
    return [dict(file_offset=m.start(), text=m.group().decode('ascii'))
            for m in re.finditer(rb'[\x20-\x7e]{5,}', data)
            if re.search(pattern, m.group(), re.I)]


def elf(data):
    assert data[:6] == b'\x7fELF\x02\x01'
    header = struct.unpack_from('<16sHHIQQQIHHHHHH', data)
    sections = [struct.unpack_from('<IIQQQQIIQQ', data, header[6] + i * header[11])
                for i in range(header[12])]
    names_section = sections[header[13]]
    names = data[names_section[4]:names_section[4] + names_section[5]]
    section_names = [names[s[0]:].split(b'\0')[0].decode() for s in sections]
    symbols = []
    for section in sections:
        if section[1] != 2:
            continue
        st = sections[section[6]]
        names = data[st[4]:st[4] + st[5]]
        for pos in range(section[4], section[4] + section[5], section[9]):
            name, info, other, index, value, size = struct.unpack_from('<IBBHQQ', data, pos)
            symbols.append(dict(name=names[name:].split(b'\0')[0].decode(),
                                section_index=index, value=value, size=size))
    return sections, section_names, symbols


def main():
    manifest_data = json.loads(MANIFEST.read_text())
    expected = next(x for x in manifest_data['files'] if x['file'] == 'super.img')
    source_hash = file_sha(SOURCE)
    assert source_hash == expected['sha256'] and SOURCE.stat().st_size == expected['bytes']
    spec = importlib.util.spec_from_file_location('existing_nx1_lp', BASE / 'inspect_cn_super_offline.py')
    helper = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(helper)
    super_image = helper.Super(SOURCE, helper.load_reference(), 0)
    report = dict(offline_only=True, device_access=False, source_image=str(SOURCE),
                  source_bytes=SOURCE.stat().st_size, source_sha256=source_hash,
                  source_matches_existing_manifest=True,
                  source_manifest=str(MANIFEST), source_manifest_sha256=sha(MANIFEST.read_bytes()),
                  lp_metadata=super_image.metadata, extracted_files=[])
    contents = {}
    paths = {
        'vendor_a': ['/build.prop', '/lib64/libcameracustom.so', '/lib64/libcam.halsensor.so',
                     '/lib64/libcam.utils.sensorprovider.so', '/lib64/imx230_mipi_raw_IdxMgr.so'],
        'vendor_dlkm_a': ['/lib/modules/imgsensor_isp4_t.ko', '/lib/modules/camera_eeprom_isp4_t.ko'],
    }
    for partition, names in paths.items():
        extents = super_image.parts[partition]['extents']
        assert len(extents) == 1 and extents[0][0] == 0 and extents[0][2] == 0
        physical_offset = extents[0][3]
        for name in names:
            raw = subprocess.run([str(DUMP), '--offset=' + str(physical_offset), '--cat',
                                  '--path=' + name, str(SOURCE)], capture_output=True, check=True).stdout
            target = OUT / Path(name).name
            target.write_bytes(raw)
            contents[Path(name).name] = raw
            report['extracted_files'].append(dict(partition=partition, source_path=name,
                source_partition_offset=physical_offset, derived_path=str(target), bytes=len(raw), sha256=sha(raw)))
    prop = contents['build.prop'].decode()
    report['vendor_build_properties'] = [line for line in prop.splitlines()
        if line.startswith(('ro.vendor.build.date=', 'ro.vendor.build.fingerprint=',
                            'ro.vendor.build.version.incremental='))]
    module = contents['imgsensor_isp4_t.ko']
    sections, names, symbols = elf(module)
    table = next(x for x in symbols if x['name'] == 'kdSensorList')
    section = sections[table['section_index']]
    offset = section[4] + table['value']
    rows = []
    for row in range(table['size'] // 48):
        at = offset + row * 48
        sensor_id = struct.unpack_from('<I', module, at)[0]
        if not sensor_id:
            break
        driver_name = module[at + 4:at + 36].split(b'\0')[0].decode()
        relocation_target = table['value'] + row * 48 + 40
        function_name = None
        for reloc in sections:
            if reloc[1] != 4 or reloc[7] != table['section_index']:
                continue
            for pos in range(reloc[4], reloc[4] + reloc[5], reloc[9]):
                reloc_offset, info, addend = struct.unpack_from('<QQq', module, pos)
                if reloc_offset == relocation_target:
                    function_name = symbols[info >> 32]['name']
        assert function_name is not None
        rows.append(dict(row=row, file_offset=at, sensor_id=sensor_id,
                         sensor_id_hex=hex(sensor_id), driver_name=driver_name,
                         sensor_init_function=function_name))
    report['compiled_kernel_sensor_table'] = dict(symbol=table,
        section=names[table['section_index']], table_file_offset=offset, record_bytes=48, rows=rows)
    report['compiled_driver_strings'] = strings(module, rb'(enable list|ov5670_mipi_raw gc5025|IMX230.*(Read sensor id fail|21M|4LANE))')
    custom = contents['libcameracustom.so']
    report['vendor_custom_driver_names'] = strings(custom, rb'^SENSOR_DRVNAME_(?:GC5025|OV5670|IMX230)_MIPI_RAW$')
    original = OLD / 'nx1-device-check.txt'
    status = OLD / 'nx1-original-rom-status.txt'
    report['historical_original_camera_metadata'] = dict(path=str(original),
        sha256=sha(original.read_bytes()), evidence=[dict(line=i, text=line)
            for i, line in enumerate(original.read_text().splitlines(), 1)
            if line.startswith(('Rear pixel array:', 'Front pixel array:', 'ro.vendor.build.fingerprint='))])
    report['historical_original_backup_status'] = dict(path=str(status),
        sha256=sha(status.read_bytes()), evidence=[dict(line=i, text=line)
            for i, line in enumerate(status.read_text().splitlines(), 1)
            if 'FULL ORIGINAL ROM BACKUP:' in line or 'NO ORIGINAL IMAGE CREATED' in line])
    report['limits'] = [
        'Restored ROM compile support does not prove the physical rear sensor responds or is IMX230.',
        'No original June 2026 vendor or kernel image was located; original rear chip ID is unknown.',
        'The original 5200x3880 pixel array alone does not establish a different rear sensor.',
        'No phone partitions, firmware images, calibration, or device settings were modified.',
    ]
    (OUT / 'restored-rom-camera-evidence.json').write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({k: report[k] for k in ['source_sha256', 'source_matches_existing_manifest',
        'vendor_build_properties', 'compiled_kernel_sensor_table', 'historical_original_camera_metadata']}, indent=2))


if __name__ == '__main__':
    main()

#!/usr/bin/env python3
"""Compare previously extracted CN/EEA camera modules using ELF relocations."""
import importlib.util
import json
from pathlib import Path
import struct

BASE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location('camera_inspector', BASE / 'inspect_restored_camera_rom.py')
m = importlib.util.module_from_spec(spec)
spec.loader.exec_module(m)


def inspect(path):
    data = path.read_bytes()
    sections, names, symbols = m.elf(data)
    relocations = []
    for section in sections:
        if section[1] != 4:
            continue
        for pos in range(section[4], section[4] + section[5], section[9]):
            offset, info, addend = struct.unpack_from('<QQq', data, pos)
            target = symbols[info >> 32]
            relocations.append(dict(source_section=section[7], offset=offset,
                target_section=target['section_index'], target_value=target['value'] + addend,
                target_symbol=target['name']))

    def refs(symbol):
        return [x for x in relocations if x['source_section'] == symbol['section_index']
                and symbol['value'] <= x['offset'] < symbol['value'] + symbol['size']]

    def containing(section, address, name):
        return [x for x in symbols if x['section_index'] == section and x['name'] == name
                and x['value'] <= address < x['value'] + x['size']]

    table = next(x for x in symbols if x['name'] == 'kdSensorList')
    table_offset = sections[table['section_index']][4] + table['value']
    rows = []
    for i in range(table['size'] // 48):
        offset = table_offset + i * 48
        sensor_id = struct.unpack_from('<I', data, offset)[0]
        if sensor_id == 0:
            break
        driver = data[offset + 4:offset + 36].split(b'\0')[0].decode()
        init_ref = next(x for x in refs(table) if x['offset'] == table['value'] + i * 48 + 40)
        init = next(x for x in symbols if x['name'] == init_ref['target_symbol'])
        function_tables = {x['value']: x for r in refs(init)
            for x in containing(r['target_section'], r['target_value'], 'sensor_func')}
        assert len(function_tables) == 1
        functions = next(iter(function_tables.values()))
        feature_ref = next(x for x in refs(functions) if x['offset'] == functions['value'] + 24)
        feature = next(x for x in symbols if x['name'] == 'feature_control'
            and x['section_index'] == feature_ref['target_section'] and x['value'] == feature_ref['target_value'])
        crops = {x['value']: x for r in refs(feature)
            for x in containing(r['target_section'], r['target_value'], 'imgsensor_winsize_info')}
        assert len(crops) == 1
        crop = next(iter(crops.values()))
        crop_offset = sections[crop['section_index']][4] + crop['value']
        records = [list(struct.unpack_from('<16H', data, at))
                   for at in range(crop_offset, crop_offset + crop['size'], 32)]
        rows.append(dict(driver_name=driver, sensor_id_hex=hex(sensor_id),
            kernel_table_record_file_offset=offset, sensor_init_function=init,
            sensor_function_table=functions, feature_control=feature,
            crop_table=crop, crop_table_file_offset=crop_offset,
            crop_records_uint16=records, full_pixel_array=[records[0][0], records[0][1]],
            association='ELF relocation chain: kdSensorList -> named SensorInit -> sensor_func -> feature_control -> imgsensor_winsize_info'))
    return dict(path=str(path), bytes=len(data), sha256=m.sha(data), sensors=rows)


def main():
    cn = inspect(BASE / 'imgsensor_isp4_t.ko')
    eea = inspect(BASE / 'eea20260506/imgsensor_isp4_t.ko')
    eea_source = Path('/Users/minthanhtut/Documents/Codex/2026-10-10/t/work/firmware/eea20260506/super.img')
    eea_manifest = eea_source.parent / 'inspection-manifest.json'
    expected = next(x for x in json.loads(eea_manifest.read_text())['members'] if x['name'].endswith('/super.img'))
    source_hash = m.file_sha(eea_source)
    assert source_hash == expected['sha256'] and eea_source.stat().st_size == expected['bytes']
    exact_scan = []
    for path in [BASE / 'imgsensor_isp4_t.ko', *BASE.glob('*.so')]:
        data = path.read_bytes()
        exact_scan.append(dict(path=str(path), sha256=m.sha(data),
            pair_5200_3880_uint16_first_offset=data.find(struct.pack('<HH', 5200, 3880)),
            pair_5200_3880_uint32_first_offset=data.find(struct.pack('<II', 5200, 3880))))
    report = dict(offline_only=True, device_access=False,
        restored_cn_evidence=str(BASE / 'restored-rom-camera-evidence.json'),
        eea_source=dict(path=str(eea_source), bytes=eea_source.stat().st_size, sha256=source_hash,
            existing_manifest=str(eea_manifest), matches_existing_manifest=True,
            scope='Downloaded EEA 20260506 firmware, not the original CN 20260602 firmware.'),
        restored_cn_kernel=cn, eea_kernel=eea, restored_cn_exact_pair_scan=exact_scan,
        interpretation=dict(
            established='CN July 2025 kernel lacks the S5K2T7SP 0x2147 driver that is compiled in EEA May 2026. Its 5200x3880 full array exactly matches original CN June 2026 Android metadata. Both kernels associate IMX230 with 5344x4016.',
            inference='The original rear camera is likely the S5K2T7SP hardware variant, making missing driver support in the restored older ROM a strong explanation for front-only enumeration.',
            limits=['Original physical chip ID and original kernel/vendor binary are unavailable.',
                'Original vendor driver filenames are mentioned only in a historical report, not a preserved raw listing.',
                'A generic metadata constructor mentioning S5K2T7SP exists even in the older HAL library; this does not supply its absent kernel driver.',
                'The EEA package previously failed to boot on this phone. The comparison is diagnostic evidence, not a validated flash or individual-module swap plan.']))
    target = BASE / 'camera-firmware-comparison.json'
    target.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({'report':str(target), 'cn':[(x['driver_name'],x['full_pixel_array']) for x in cn['sensors']],
        'eea':[(x['driver_name'],x['full_pixel_array']) for x in eea['sensors']]},indent=2))


if __name__ == '__main__':
    main()

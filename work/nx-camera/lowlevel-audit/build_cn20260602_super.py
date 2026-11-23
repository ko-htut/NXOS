"""Create an offline OS-only June profile from verified OTA target images.

Writes only a NEW host directory. No USB/ADB/fastboot/phone access.
The derived super uses the known NX1 geometry and fresh active-A LP mappings.
"""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import zipfile

HERE = Path(__file__).resolve().parent
WORK = HERE.parent
OLD = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom')
BASE_SUPER = OLD / 'author-cn/clean-a-profile/super.img'
BASE_SHA = '888b1e981314f88e971979ea1d578bd83238d0fe59ded19c396130e8fe030ed9'
FROZEN = OLD / 'inspect_cn_super_offline.py'
FROZEN_SHA = '066175647ca3854a7d53ab5632e2569ec7e14326cbe12d9428154124be06bc73'
OTA = WORK / 'online-cn20260602/CN_20260325_to_20260602_official.zip'
OTA_SHA = '93438792bae1f9ef6550ae28214ead0043518636b1540d7eef238192eb20ee07'
FS_ORDER = ('system', 'vendor', 'product', 'system_ext', 'odm_dlkm', 'system_dlkm', 'vendor_dlkm')
STATIC = ('boot', 'vendor_boot', 'init_boot', 'dtbo', 'vbmeta_system', 'vbmeta_vendor', 'vbmeta')
SIZE = 9663676416
GROUP_MAX = 9661579264


def need(value, reason):
    if not value:
        raise ValueError(reason)


def sha(path):
    before = path.stat()
    h = hashlib.sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda: f.read(8 * 1024**2), b''):
            h.update(chunk)
    after = path.stat()
    need((before.st_ino, before.st_size, before.st_mtime_ns, before.st_ctime_ns) ==
         (after.st_ino, after.st_size, after.st_mtime_ns, after.st_ctime_ns), 'File changed: ' + str(path))
    return h.hexdigest()


def load(path, name):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def lp_name(raw):
    return raw.split(b'\0', 1)[0].decode('ascii')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--images', type=Path, default=WORK / 'cn20260602-rebuild/CN_20260325_to_20260602')
    parser.add_argument('--destination', type=Path, default=WORK / 'cn20260602-update/final-images')
    args = parser.parse_args()
    final = args.destination.resolve()
    staging = final.with_name(final.name + '.building')
    need(not final.exists() and not staging.exists(), 'No existing output directory may be overwritten')
    need(sha(FROZEN) == FROZEN_SHA, 'Frozen LP validator changed')
    need(sha(BASE_SUPER) == BASE_SHA, 'Trusted July geometry source changed')
    need(sha(OTA) == OTA_SHA, 'June OTA bytes changed')
    frozen = load(FROZEN, 'frozen_nx1_super')
    avb = frozen.load_reference()
    source = frozen.Super(BASE_SUPER, avb, 0)
    need(source.size == SIZE and source.metadata['slots'] == 3 and source.metadata['flags'] == 1,
         'Source geometry differs')
    payload = load(WORK / 'online-cn20260602/payload_inspect.py', 'ota_manifest')
    with zipfile.ZipFile(OTA) as z:
        manifest, _ = payload.read_manifest(z)
    expected = {}
    for raw in manifest[13]:
        part = payload.fields(raw)
        expected[payload.first(part, 1).decode()] = payload.partition_info(payload.first(part, 7))
    inputs = {}
    for name in FS_ORDER + STATIC:
        f = args.images / (name + '.img')
        need(f.is_file() and not f.is_symlink() and f.stat().st_size == expected[name]['size'],
             'Missing/incomplete final OTA image: ' + name)
        need(sha(f) == expected[name]['sha256'], 'Final OTA hash mismatch: ' + name)
        inputs[name] = {'path': str(f.resolve()), **expected[name]}
    total = sum(expected[name]['size'] for name in FS_ORDER)
    need(total == 2432081920 and total <= GROUP_MAX and 1048576 + total <= SIZE,
         'Unexpected June logical allocation or super overflow')
    geometry = source.read_at(4096, 4096)
    maximum, slots, block = struct.unpack_from('<III', geometry, 40)
    need((maximum, slots, block) == (65536, 3, 4096), 'Geometry dimensions differ')
    template = source.read_at(12288, maximum)
    hs = struct.unpack_from('<I', template, 8)[0]
    need(hs == 256 and struct.unpack_from('<I', template, 128)[0] == 1, 'LP header format differs')
    ts = struct.unpack_from('<I', template, 44)[0]
    old_tables = template[hs:hs + ts]

    def table(offset, width):
        at, count, size = struct.unpack_from('<III', template, offset)
        need(size == width and at + count * size <= len(old_tables), 'Template table bounds differ')
        return [old_tables[at + i * size:at + (i + 1) * size] for i in range(count)]

    groups, devices = table(104, 48), table(116, 64)
    group_names = [lp_name(g[:36]) for g in groups]
    need(set(group_names) == {'default', 'main_a', 'main_b'} and len(devices) == 1, 'Template groups differ')
    for g in groups:
        flags, limit = struct.unpack_from('<IQ', g, 36)
        need(flags == 0 and limit == (0 if lp_name(g[:36]) == 'default' else GROUP_MAX), 'Group limits differ')
    first_sector, alignment, alignment_offset, physical_size = struct.unpack_from('<QIIQ', devices[0])
    need((first_sector, alignment, alignment_offset, physical_size) == (2048, 4096, 0, SIZE),
         'Template physical device alignment/bounds differ')
    parts, extents, maps = [], [], {}
    physical = first_sector * 512
    for name in FS_ORDER:
        size = expected[name]['size']
        need(size > 0 and size % block == 0 and physical % block == 0, 'Logical image alignment differs')
        index = len(extents)
        extents.append(struct.pack('<QIQI', size // 512, 0, physical // 512, 0))
        parts.append((name + '_a').encode().ljust(36, b'\0') +
                     struct.pack('<IIII', 1, index, 1, group_names.index('main_a')))
        maps[name + '_a'] = {'bytes': size, 'physical_offset': physical, 'group': 'main_a', 'attributes': 1}
        physical += size
    for name in FS_ORDER:
        parts.append((name + '_b').encode().ljust(36, b'\0') +
                     struct.pack('<IIII', 1, len(extents), 0, group_names.index('main_b')))
        maps[name + '_b'] = {'bytes': 0, 'group': 'main_b', 'attributes': 1}
    header, tables = bytearray(template[:hs]), bytearray()
    for at, width, rows in ((80, 52, parts), (92, 24, extents), (104, 48, groups), (116, 64, devices)):
        struct.pack_into('<III', header, at, len(tables), len(rows), width)
        tables.extend(b''.join(rows))
    need(hs + len(tables) <= maximum, 'LP metadata capacity exceeded')
    struct.pack_into('<I', header, 44, len(tables))
    header[48:80] = hashlib.sha256(tables).digest()
    header[12:44] = b'\0' * 32
    header[12:44] = hashlib.sha256(header).digest()
    metadata = bytes(header) + bytes(tables) + b'\0' * (maximum - hs - len(tables))
    final.parent.mkdir(parents=True, exist_ok=True)
    need(shutil.disk_usage(final.parent).free > total + 1024**3, 'Insufficient host space for sparse profile')
    staging.mkdir(mode=0o700)
    out = staging / 'super.img'
    with out.open('w+b') as f:
        f.truncate(SIZE)  # New sparse zero-filled host file; no donor unused bytes copied.
        f.seek(4096)
        f.write(geometry)
        f.seek(8192)
        f.write(geometry)
        for index in range(slots * 2):
            f.seek(12288 + index * maximum)
            f.write(metadata)
        for name in FS_ORDER:
            f.seek(maps[name + '_a']['physical_offset'])
            with Path(inputs[name]['path']).open('rb') as src:
                shutil.copyfileobj(src, f, 8 * 1024**2)
        f.flush()
        os.fsync(f.fileno())
    static_rows = {}
    for name in STATIC:
        target = staging / (name + '_a.img')
        target_size = (64 if name in {'boot', 'vendor_boot'} else 8) * 1024**2
        need(expected[name]['size'] <= target_size, 'Static image exceeds physical partition')
        shutil.copyfile(Path(inputs[name]['path']), target)
        with target.open('r+b') as f:
            f.truncate(target_size)  # Appends zero bytes for the three short vbmeta files only.
            f.flush()
            os.fsync(f.fileno())
        static_rows[name + '_a'] = {'file': target.name, 'bytes': target_size,
                                   'unpadded_OTA_bytes': expected[name]['size'],
                                   'unpadded_OTA_sha256': expected[name]['sha256'], 'sha256': sha(target)}
    proof = {'schema': 'nx1-cn20260602-derived-active-a-super-v1', 'phone_IO': False,
             'artifact_kind': 'June official OTA-derived OS-only profile; not a factory archive',
             'builder_sha256': sha(Path(__file__)), 'geometry_source_sha256': BASE_SHA,
             'geometry_preserved_bytes_sha256': hashlib.sha256(geometry).hexdigest(),
             'OTA_sha256': OTA_SHA, 'input_target_images': inputs, 'maps': maps,
             'all_six_LP_metadata_blocks_identical': True,
             'metadata_sha256': hashlib.sha256(metadata).hexdigest(),
             'super_bytes': SIZE, 'active_logical_bytes': total,
             'unused_physical_space_initialized_to_zero': True,
             'static_images': static_rows, 'no_donor_unused_super_payload_copied': True,
             'source_images_modified': False, 'no_lowlevel_or_user_partitions_in_artifact': True}
    (staging / 'derivation-proof.json').write_text(json.dumps(proof, indent=2) + '\n')
    review = subprocess.run([sys.executable, str(HERE / 'review_cn20260602.py'),
                             '--images', str(args.images.resolve()), '--super', str(out),
                             '--flash-directory', str(staging),
                             '--output', str(staging / 'independent-review.json')], check=False)
    need(review.returncode == 0, 'Independent derived profile review failed; staging retained for inspection')
    result = json.loads((staging / 'independent-review.json').read_text())
    need(result.get('offline_artifact_gate_pass') is True, 'Independent offline artifact gate not positive')
    proof['independent_review_sha256'] = sha(staging / 'independent-review.json')
    proof['derived_super_sha256'] = result['derived_super_sha256']
    proof['offline_artifact_gate_pass'] = True
    (staging / 'derivation-proof.json').write_text(json.dumps(proof, indent=2) + '\n')
    staging.replace(final)
    print(json.dumps({'profile_directory': str(final), 'offline_artifact_gate_pass': True,
                      'phone_IO': False, 'flash_ready': False, 'requires_fresh_live_preflight': True}))


if __name__ == '__main__':
    main()

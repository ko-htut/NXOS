"""Independent, read-only June OTA OS and derived-super review.

No ADB, fastboot, USB, flashing, filesystem mounts, or source image writes.
"""
import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
import sys
import zipfile

HERE = Path(__file__).resolve().parent
WORK = HERE.parent
OLD = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom')
FROZEN = OLD / 'inspect_cn_super_offline.py'
FROZEN_SHA = '066175647ca3854a7d53ab5632e2569ec7e14326cbe12d9428154124be06bc73'
OTA = WORK / 'online-cn20260602/CN_20260325_to_20260602_official.zip'
OTA_SHA = '93438792bae1f9ef6550ae28214ead0043518636b1540d7eef238192eb20ee07'
STATIC = {'boot', 'dtbo', 'init_boot', 'vendor_boot', 'vbmeta', 'vbmeta_system', 'vbmeta_vendor'}
FS = {'system', 'system_ext', 'product', 'vendor', 'odm_dlkm', 'system_dlkm', 'vendor_dlkm'}
PHYSICAL = {'super': 9663676416, 'boot_a': 67108864, 'vendor_boot_a': 67108864,
            'init_boot_a': 8388608, 'dtbo_a': 8388608,
            'vbmeta_a': 8388608, 'vbmeta_system_a': 8388608, 'vbmeta_vendor_a': 8388608}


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
         (after.st_ino, after.st_size, after.st_mtime_ns, after.st_ctime_ns),
         'File changed during hash: ' + str(path))
    return h.hexdigest()


def load(path, name):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


class FileView:
    def __init__(self, path):
        self.path = path
        self.position = 0
        self.size = path.stat().st_size
        self.source = path.open('rb')

    def __del__(self):
        self.source.close()

    def seek(self, offset):
        need(0 <= offset <= self.size, 'Seek bounds')
        self.position = offset

    def read(self, length):
        self.source.seek(self.position)
        data = self.source.read(length)
        self.position += len(data)
        return data

    def read_at(self, offset, length):
        need(0 <= offset <= self.size and offset + length <= self.size, 'Read bounds')
        self.source.seek(offset)
        result = self.source.read(length)
        need(len(result) == length, 'Short read')
        return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--images', type=Path, default=WORK / 'cn20260602-rebuild/CN_20260325_to_20260602')
    parser.add_argument('--super', type=Path)
    parser.add_argument('--flash-directory', type=Path)
    parser.add_argument('--output', type=Path, default=HERE / 'CN20260602-independent-review.json')
    args = parser.parse_args()
    report = {'phone_IO': False, 'all_checks_pass': False, 'flash_ready': False,
              'live_identity_and_snapshot_gate_checked': False,
              'scope': 'Offline artifact coherence; no claim of live device state or camera success'}
    try:
        need(sha(FROZEN) == FROZEN_SHA, 'Frozen validator changed')
        need(sha(OTA) == OTA_SHA, 'June official OTA bytes changed')
        frozen = load(FROZEN, 'frozen_july_validator')
        avb = frozen.load_reference()
        payload = load(WORK / 'online-cn20260602/payload_inspect.py', 'ota_manifest_reader')
        with zipfile.ZipFile(OTA) as z:
            manifest, _ = payload.read_manifest(z)
        expected = {}
        for raw in manifest[13]:
            part = payload.fields(raw)
            expected[payload.first(part, 1).decode()] = payload.partition_info(payload.first(part, 7))
        verified = {}
        for name in sorted(STATIC | FS):
            f = args.images / (name + '.img')
            need(f.is_file() and not f.is_symlink(), 'Missing final image: ' + name)
            need(f.stat().st_size == expected[name]['size'], 'OTA target size differs: ' + name)
            h = sha(f)
            need(h == expected[name]['sha256'], 'OTA target hash differs: ' + name)
            verified[name] = {'path': str(f.resolve()), **expected[name]}
        report['all14_OTA_target_images'] = verified
        parsed = {}
        for name in ('vbmeta', 'vbmeta_system', 'vbmeta_vendor'):
            parsed[name] = frozen.vbmeta((args.images / (name + '.img')).read_bytes(), avb)
        for name in sorted(frozen.BOOT_TARGETS):
            f = args.images / (name + '.img')
            with f.open('rb') as src:
                src.seek(-64, 2)
                footer = avb.AvbFooter(src.read(64))
                need(footer.version_major == 1 and footer.version_minor == 0 and
                     256 <= footer.vbmeta_size <= 1024**2 and
                     0 < footer.original_image_size <= footer.vbmeta_offset and
                     footer.vbmeta_offset % 4096 == 0 and
                     footer.vbmeta_offset + footer.vbmeta_size <= f.stat().st_size - 64,
                     'Invalid AVB footer: ' + name)
                src.seek(footer.vbmeta_offset)
                parsed[name] = frozen.vbmeta(src.read(footer.vbmeta_size), avb)
        report['coverage'] = frozen.coverage(parsed, avb)
        static_checks, trees = [], []
        for owner, (_, descs, _) in parsed.items():
            for d in descs:
                if isinstance(d, avb.AvbHashDescriptor):
                    view = FileView(args.images / (d.partition_name + '.img'))
                    h = hashlib.new(d.hash_algorithm, d.salt)
                    left = d.image_size
                    while left:
                        data = view.read(min(left, 8 * 1024**2))
                        need(data, 'Short static AVB data')
                        h.update(data)
                        left -= len(data)
                    need(h.digest() == d.digest, 'Static AVB descriptor hash differs: ' + d.partition_name)
                    static_checks.append({'owner': owner, 'name': d.partition_name, 'matches': True})
                elif isinstance(d, avb.AvbHashtreeDescriptor):
                    view = FileView(args.images / (d.partition_name + '.img'))
                    need(d.image_size <= view.size and d.tree_offset + d.tree_size <= view.size,
                         'AVB tree exceeds image: ' + d.partition_name)
                    need(d.fec_size == 0 or d.fec_offset >= d.tree_offset + d.tree_size and
                         d.fec_offset + d.fec_size <= view.size, 'AVB FEC exceeds image: ' + d.partition_name)
                    digest_size = d._hashtree_digest_size()
                    padding = avb.round_to_pow2(digest_size) - digest_size
                    offsets, tree_size = avb.calc_hash_level_offsets(d.image_size, d.data_block_size, digest_size + padding)
                    need(tree_size == d.tree_size, 'Tree dimensions differ: ' + d.partition_name)
                    root, tree = avb.generate_hash_tree(view, d.image_size, d.data_block_size,
                                                       d.hash_algorithm, d.salt, padding, offsets, tree_size)
                    stored = view.read_at(d.tree_offset, d.tree_size)
                    need(root == d.root_digest and tree == stored, 'AVB root/stored tree differs: ' + d.partition_name)
                    trees.append({'name': d.partition_name, 'root_matches': True, 'stored_tree_matches': True,
                                  'fec_bounds_valid': True, 'fec_in_exact_OTA_target_hash': True,
                                  'fec_mathematical_parity_recomputed_here': False})
        need(len(static_checks) == 7 and len(trees) == 7, 'Descriptor coverage count differs')
        report['static_checks'], report['trees'] = static_checks, trees
        if args.super:
            maps = []
            for slot in range(3):
                image = frozen.Super(args.super, avb, slot)
                need(image.metadata['slots'] == 3 and image.metadata['flags'] == 1 and
                     image.metadata['logical_block_size'] == 4096, 'Super geometry/VAB flags differ')
                for name in sorted(FS):
                    active, inactive = image.parts[name + '_a'], image.parts[name + '_b']
                    need(active['bytes'] == expected[name]['size'] and active['attributes'] == 1 and
                         active['group'] == 'main_a' and inactive['bytes'] == 0 and
                         inactive['attributes'] == 1 and inactive['group'] == 'main_b',
                         'Active/empty LP map differs: ' + name)
                    view = frozen.Partition(image, name + '_a')
                    h = hashlib.sha256()
                    left = view.size
                    while left:
                        data = view.read(min(left, 8 * 1024**2))
                        h.update(data)
                        left -= len(data)
                    need(h.hexdigest() == expected[name]['sha256'], 'Super mapped payload hash differs: ' + name)
                maps.append(image.metadata)
            report['super_all_three_metadata_slots'] = maps
            report['derived_super_sha256'] = sha(args.super)
        if args.flash_directory:
            need(args.super is not None, 'Flash image audit requires derived super audit')
            flash = {}
            for name, size in PHYSICAL.items():
                f = args.flash_directory / (name + '.img')
                need(f.is_file() and not f.is_symlink() and f.stat().st_size == size,
                     'Flash file physical size differs: ' + name)
                if name == 'super':
                    need(sha(f) == report['derived_super_sha256'], 'Flash super bytes differ')
                else:
                    stem = name[:-2]
                    source_size = expected[stem]['size']
                    with f.open('rb') as src:
                        need(hashlib.sha256(src.read(source_size)).hexdigest() == expected[stem]['sha256'],
                             'Flash prefix differs from OTA target: ' + stem)
                        for data in iter(lambda: src.read(8 * 1024**2), b''):
                            need(not any(data), 'Flash padding nonzero: ' + stem)
                flash[name] = {'bytes': size, 'sha256': sha(f)}
            report['eight_flash_images'] = flash
        report['all_checks_pass'] = True
        report['offline_artifact_gate_pass'] = bool(args.super and args.flash_directory)
    except Exception as error:
        report['error'] = str(error)
    args.output.write_text(json.dumps(report, indent=2) + '\n')
    print(json.dumps({k: report[k] for k in ('all_checks_pass', 'flash_ready')}, indent=2))
    if 'error' in report:
        print(report['error'])
    return 0 if report['all_checks_pass'] else 1


if __name__ == '__main__':
    raise SystemExit(main())

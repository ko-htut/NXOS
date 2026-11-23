#!/usr/bin/env python3
"""Rebuild NX1 OS images OFFLINE from source-hash-verified OEM incremental OTAs.

Never opens a device or writes an existing source image. All data/source blobs,
base image hashes, destination coverage, and complete target hashes are checked.
Primary patch format reference: downloaded AOSP external/bsdiff/patch_reader.cc.
Dynamic image verity/FEC restoration is a separate required hash-verified step.
"""
import argparse
import bz2
import ctypes
from collections import Counter
import hashlib
import importlib.util
import json
import lzma
from pathlib import Path
import struct
import subprocess
import sys
import time
import zipfile

OUT = Path(__file__).resolve().parent
OTA = OUT.parent / 'online-cn20260602'
BASE = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom')
IMAGES = BASE / 'author-cn/clean-a-profile'
sys.path.insert(0, str(OTA))
from payload_inspect import fields, first, read_manifest, partition_info, OP_NAMES

STATIC = ['boot', 'dtbo', 'init_boot', 'vendor_boot', 'vbmeta', 'vbmeta_system', 'vbmeta_vendor']
DYNAMIC = ['system', 'system_ext', 'product', 'vendor', 'odm_dlkm', 'system_dlkm', 'vendor_dlkm']


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha(data):
    return hashlib.sha256(data).digest()


def sha_file(path, limit=None):
    h = hashlib.sha256()
    with path.open('rb') as f:
        remaining = path.stat().st_size if limit is None else limit
        while remaining:
            data = f.read(min(8 << 20, remaining))
            require(data, f'truncated source {path}')
            h.update(data)
            remaining -= len(data)
    return h.hexdigest()


def module(path, name):
    spec = importlib.util.spec_from_file_location(name, path)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


HELPER = module(BASE / 'inspect_cn_super_offline.py', 'nx_super_reader')
AVB = HELPER.load_reference()


def source_image(name, expected):
    if name in STATIC:
        path = IMAGES / (name + '_a.img')
    else:
        path = OUT / 'source' / (name + '.img')
        if not path.exists():
            path.parent.mkdir(exist_ok=True)
            super_image = HELPER.Super(IMAGES / 'super.img', AVB, 0)
            logical = HELPER.Partition(super_image, name + '_a')
            require(logical.size >= expected['size'], 'logical source too small')
            temp = path.with_suffix('.partial')
            with temp.open('xb') as f:
                remain = expected['size']
                while remain:
                    block = logical.read(min(8 << 20, remain))
                    require(block, 'logical source truncated')
                    f.write(block)
                    remain -= len(block)
            require(sha_file(temp) == expected['sha256'], f'{name} base logical hash mismatch')
            temp.rename(path)
    require(path.stat().st_size >= expected['size'], f'{name} source size mismatch')
    require(sha_file(path, expected['size']) == expected['sha256'], f'{name} base source hash mismatch')
    return path


def extent(raw, block_size):
    e = fields(raw)
    start, count = first(e, 1), first(e, 2)
    require(type(start) is int and type(count) is int and start >= 0 and count > 0, 'bad extent')
    return start * block_size, count * block_size


def extents(message, field, block_size):
    return [extent(e, block_size) for e in message.get(field, [])]


def read_extents(stream, ranges, maximum):
    output = []
    for offset, length in ranges:
        require(0 <= offset and offset + length <= maximum, 'source extent outside image')
        stream.seek(offset)
        data = stream.read(length)
        require(len(data) == length, 'truncated source extent')
        output.append(data)
    return b''.join(output)


def offtin(raw):
    require(len(raw) == 8, 'truncated bspatch integer')
    value = int.from_bytes(raw, 'little')
    return -(value & ((1 << 63) - 1)) if value >> 63 else value


BROTLI = ctypes.CDLL('/opt/homebrew/lib/libbrotlidec.1.dylib')
BROTLI.BrotliDecoderDecompress.argtypes = [ctypes.c_size_t, ctypes.c_void_p,
    ctypes.POINTER(ctypes.c_size_t), ctypes.c_void_p]
BROTLI.BrotliDecoderDecompress.restype = ctypes.c_int
ADDER = ctypes.CDLL(str(OUT / 'add_bytes.dylib'))
ADDER.nx_add_bytes.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_size_t]


def decompress(raw, kind, maximum):
    require(maximum >= 0, 'invalid decompression limit')
    if kind == 1:
        result = bz2.decompress(raw)
        require(len(result) <= maximum, 'decompressed bz2 exceeds limit')
        return result
    require(kind == 2, f'unsupported BSDIFF compressor {kind}')
    capacity = min(maximum + 1, max(1024, len(raw) * 8))
    source = ctypes.create_string_buffer(raw)
    while True:
        dest = ctypes.create_string_buffer(capacity)
        size = ctypes.c_size_t(capacity)
        code = BROTLI.BrotliDecoderDecompress(len(raw), source, ctypes.byref(size), dest)
        if code == 1:
            require(size.value <= maximum, 'decompressed brotli exceeds limit')
            return dest.raw[:size.value]
        require(capacity < maximum + 1, 'invalid or oversized brotli stream')
        capacity = min(maximum + 1, capacity * 2)


def bspatch(old, patch, expected_size):
    require(len(patch) >= 32, 'truncated bspatch header')
    if patch[:8] == b'BSDIFF40':
        kinds = [1, 1, 1]
    else:
        require(patch[:5] == b'BSDF2', 'unsupported bspatch magic')
        kinds = patch[5:8]
    ctrl_length, diff_length, new_size = [offtin(patch[i:i + 8]) for i in (8, 16, 24)]
    require(ctrl_length >= 0 and diff_length >= 0 and new_size == expected_size,
            'bspatch lengths/expected output mismatch')
    require(32 + ctrl_length + diff_length <= len(patch), 'bspatch streams out of bounds')
    blobs = [patch[32:32 + ctrl_length],
             patch[32 + ctrl_length:32 + ctrl_length + diff_length],
             patch[32 + ctrl_length + diff_length:]]
    # A single output byte can require at most one control entry (24 bytes).
    control, diff, extra = [decompress(b, k, cap) for b, k, cap in
        zip(blobs, kinds, [max(24, new_size * 24), new_size, new_size])]
    require(len(control) % 24 == 0, 'bad bspatch control length')
    output = bytearray(new_size)
    old_pos = new_pos = diff_pos = extra_pos = 0
    for at in range(0, len(control), 24):
        x, y, z = [offtin(control[i:i + 8]) for i in (at, at + 8, at + 16)]
        require(x >= 0 and y >= 0 and new_pos + x + y <= new_size,
                'bad bspatch control entry')
        require(diff_pos + x <= len(diff) and extra_pos + y <= len(extra), 'bspatch stream exhausted')
        added = bytearray(diff[diff_pos:diff_pos + x])
        lo, hi = max(0, -old_pos), min(x, len(old) - old_pos)
        if hi > lo:
            pointer = (ctypes.c_ubyte * len(added)).from_buffer(added)
            old_bytes = ctypes.create_string_buffer(old[old_pos + lo:old_pos + hi])
            ADDER.nx_add_bytes(ctypes.byref(pointer, lo), old_bytes, hi - lo)
        output[new_pos:new_pos + x] = added
        output[new_pos + x:new_pos + x + y] = extra[extra_pos:extra_pos + y]
        old_pos += x + z
        new_pos += x + y
        diff_pos += x
        extra_pos += y
    require(new_pos == new_size and diff_pos == len(diff) and extra_pos == len(extra),
            'bspatch trailing/incomplete data')
    return output


def regenerate_tree(path, part, block_size):
    if 10 not in part:
        return None
    data_start, data_length = extent(first(part, 10), block_size)
    tree_start, tree_length = extent(first(part, 11), block_size)
    require(data_start == 0, 'nonzero verity data start unsupported')
    alg = first(part, 12).decode()
    salt = first(part, 13, b'')
    digest_size = hashlib.new(alg).digest_size
    padded_digest = 1 << (digest_size - 1).bit_length()
    offsets, size = AVB.calc_hash_level_offsets(data_length, block_size, padded_digest)
    require(size == tree_length, 'manifest/tree dimensions mismatch')
    with path.open('r+b') as f:
        root, tree = AVB.generate_hash_tree(f, data_length, block_size, alg, salt,
                                            padded_digest - digest_size, offsets, size)
        f.seek(tree_start)
        f.write(tree)
    return {'data_bytes': data_length, 'tree_offset': tree_start, 'tree_bytes': tree_length,
            'algorithm': alg, 'salt': salt.hex(), 'root_digest': root.hex()}


def rebuild(zip_path, name, source, fec_tool=None):
    with zipfile.ZipFile(zip_path) as archive:
        manifest, blobs_at = read_manifest(archive)
        block_size = first(manifest, 3, 4096)
        parts = [fields(raw) for raw in manifest[13]]
        part = next(p for p in parts if first(p, 1).decode() == name)
        old_info = partition_info(first(part, 6))
        new_info = partition_info(first(part, 7))
        require(sha_file(source, old_info['size']) == old_info['sha256'], 'whole source mismatch')
        target_dir = OUT / zip_path.stem.removesuffix('_official')
        target_dir.mkdir(exist_ok=True)
        target = target_dir / (name + '.img')
        report_path = target.with_suffix('.json')
        if target.exists() and report_path.exists():
            existing = json.loads(report_path.read_text())
            require(existing.get('target_hash_verified') is True and
                    sha_file(target) == new_info['sha256'], 'existing output cannot be reused')
            return target
        temp = target.with_suffix('.pending')
        if temp.exists():
            temp.unlink()
        op_counts, written, source_checks, blob_checks = Counter(), [], 0, 0
        with source.open('rb') as src, temp.open('xb') as dst, archive.open('payload.bin') as payload:
            dst.truncate(new_info['size'])
            for number, raw in enumerate(part[8]):
                op = fields(raw)
                kind = first(op, 1)
                ranges = extents(op, 6, block_size)
                length = sum(n for _, n in ranges)
                require(length <= 512 << 20, 'operation too large')
                for start, count in ranges:
                    require(start + count <= new_info['size'], 'target extent outside image')
                old = read_extents(src, extents(op, 4, block_size), old_info['size'])
                if 9 in op:
                    require(sha(old) == first(op, 9), f'{name} operation {number} source hash mismatch')
                    source_checks += 1
                data = b''
                if 3 in op:
                    payload.seek(blobs_at + first(op, 2, 0))
                    data = payload.read(first(op, 3))
                    require(len(data) == first(op, 3), 'payload blob truncated')
                    require(8 in op and sha(data) == first(op, 8), f'{name} blob hash mismatch')
                    blob_checks += 1
                if kind == 4:
                    result = old
                elif kind == 6:
                    result = None
                elif kind == 10:
                    result = bspatch(old, data, length)
                elif kind in (0, 1, 8):
                    result = data if kind == 0 else (bz2.decompress(data) if kind == 1 else lzma.decompress(data))
                    require(len(result) <= length, 'replacement too large')
                    result += b'\0' * (length - len(result))
                else:
                    raise ValueError(f'unsupported operation {kind}')
                require(result is None or len(result) == length, 'operation output size mismatch')
                pos = 0
                for start, count in ranges:
                    dst.seek(start)
                    if result is not None:
                        dst.write(result[pos:pos + count])
                    # Truncate already supplied zeroes; these extents cannot overlap.
                    written.append((start, start + count))
                    pos += count
                op_counts[OP_NAMES[kind]] += 1
        tree = regenerate_tree(temp, part, block_size)
        if tree:
            written.append((tree['tree_offset'], tree['tree_offset'] + tree['tree_bytes']))
        fec = None
        if 14 in part:
            fec_start, fec_input_length = extent(first(part, 14), block_size)
            fec_output_at, fec_length = extent(first(part, 15), block_size)
            fec = {'input_offset': fec_start, 'input_bytes': fec_input_length,
                   'output_offset': fec_output_at, 'output_bytes': fec_length, 'roots': first(part, 16)}
            require(fec_start == 0 and fec_input_length == fec_output_at, 'unexpected FEC ranges')
            if fec_tool:
                fec_file = target.with_suffix('.fec')
                if fec_file.exists():
                    fec_file.unlink()
                subprocess.run([str(fec_tool), str(temp), str(fec_start), str(fec_input_length),
                                str(block_size), str(fec['roots']), str(fec_file)],
                               check=True, capture_output=True)
                require(fec_file.stat().st_size == fec_length, 'FEC output size mismatch')
                fec['generated_file'] = str(fec_file)
                fec['generated_sha256'] = sha_file(fec_file)
                with temp.open('r+b') as dst, fec_file.open('rb') as src:
                    dst.seek(fec_output_at)
                    while data := src.read(8 << 20):
                        dst.write(data)
                written.append((fec_output_at, fec_output_at + fec_length))
            else:
                report_path.write_text(json.dumps({'name': name, 'stage': zip_path.name,
                    'pending_image': str(temp), 'source_info': old_info, 'expected_target_info': new_info,
                    'operations': dict(op_counts), 'source_extent_hash_checks': source_checks,
                    'data_blob_hash_checks': blob_checks, 'verity': tree, 'fec_pending': fec,
                    'target_hash_verified': False}, indent=2) + '\n')
                print(f'{zip_path.stem}: {name}: operations+tree verified; FEC pending', flush=True)
                return None
        ordered = sorted(written)
        require(ordered[0][0] == 0 and ordered[-1][1] == new_info['size'] and
                all(a[1] == b[0] for a, b in zip(ordered, ordered[1:])),
                'destination extents overlap or coverage has gaps')
        digest = sha_file(temp)
        require(digest == new_info['sha256'], f'{name} final target hash mismatch')
        temp.rename(target)
        report = {'name': name, 'stage': zip_path.name, 'source_image': str(source),
                  'source_info': old_info, 'target_image': str(target), 'target_info': new_info,
                  'target_hash_verified': True, 'operations': dict(op_counts),
                  'source_extent_hash_checks': source_checks, 'data_blob_hash_checks': blob_checks,
                  'verity': tree, 'fec': fec, 'phone_io': False}
        report_path.write_text(json.dumps(report, indent=2) + '\n')
        print(f'{zip_path.stem}: {name}: complete hash {digest}', flush=True)
        return target


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--partitions', nargs='+', choices=STATIC + DYNAMIC, default=STATIC)
    ap.add_argument('--fec-tool', type=Path)
    args = ap.parse_args()
    zips = sorted(OTA.glob('*_official.zip'))
    for name in args.partitions:
        with zipfile.ZipFile(zips[0]) as z:
            m, _ = read_manifest(z)
            p = next(fields(x) for x in m[13] if first(fields(x), 1).decode() == name)
            source = source_image(name, partition_info(first(p, 6)))
        for package in zips:
            output = rebuild(package, name, source, args.fec_tool)
            if output is None:
                break
            source = output


if __name__ == '__main__':
    main()

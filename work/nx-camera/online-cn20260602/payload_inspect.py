"""Read-only Android OTA manifest inspection, using official update_metadata.proto fields.

No phone access, no payload execution, and no partition writes.
"""
from __future__ import annotations

import collections
import hashlib
import json
from pathlib import Path
import struct
import zipfile

OP_NAMES = dict(enumerate([
    'REPLACE', 'REPLACE_BZ', 'MOVE', 'BSDIFF', 'SOURCE_COPY',
    'SOURCE_BSDIFF', 'ZERO', 'DISCARD', 'REPLACE_XZ', 'PUFFDIFF',
    'BROTLI_BSDIFF', 'ZUCCHINI', 'LZ4DIFF_BSDIFF', 'LZ4DIFF_PUFFDIFF',
]))


def varint(data, pos):
    value = shift = 0
    while True:
        if pos >= len(data) or shift > 63:
            raise ValueError('invalid/truncated varint')
        byte = data[pos]
        pos += 1
        value |= (byte & 127) << shift
        if byte < 128:
            return value, pos
        shift += 7


def fields(data):
    result = collections.defaultdict(list)
    pos = 0
    while pos < len(data):
        tag, pos = varint(data, pos)
        number, wire = tag >> 3, tag & 7
        if not number:
            raise ValueError('invalid protobuf tag')
        if wire == 0:
            value, pos = varint(data, pos)
        elif wire == 2:
            size, pos = varint(data, pos)
            value, pos = data[pos:pos + size], pos + size
            if len(value) != size:
                raise ValueError('truncated protobuf field')
        elif wire in (1, 5):
            size = 8 if wire == 1 else 4
            value, pos = data[pos:pos + size], pos + size
            if len(value) != size:
                raise ValueError('truncated fixed field')
        else:
            raise ValueError(f'unsupported wire type {wire}')
        result[number].append(value)
    return result


def first(message, number, default=None):
    return message.get(number, [default])[0]


def partition_info(data):
    if data is None:
        return None
    message = fields(data)
    return {'size': first(message, 1), 'sha256': first(message, 2, b'').hex()}


def read_manifest(archive):
    stream = archive.open('payload.bin')
    header = stream.read(24)
    magic, major, size, signature_size = struct.unpack('>4sQQI', header)
    if magic != b'CrAU' or major != 2:
        raise ValueError('expected Android major version 2 payload')
    raw = stream.read(size)
    if len(raw) != size:
        raise ValueError('truncated manifest')
    return fields(raw), 24 + size + signature_size


def inspect(path):
    with zipfile.ZipFile(path) as archive:
        metadata = dict(line.split('=', 1) for line in
                        archive.read('META-INF/com/android/metadata').decode().splitlines()
                        if '=' in line)
        manifest, blob_offset = read_manifest(archive)
        partitions = []
        for raw in manifest[13]:
            part = fields(raw)
            counts = collections.Counter(OP_NAMES.get(first(fields(op), 1), 'UNKNOWN')
                                         for op in part[8])
            partitions.append({
                'name': first(part, 1).decode(),
                'old': partition_info(first(part, 6)),
                'new': partition_info(first(part, 7)),
                'operations': dict(counts),
            })
        return {
            'filename': path.name,
            'bytes': path.stat().st_size,
            'metadata': metadata,
            'block_size': first(manifest, 3, 4096),
            'minor_version': first(manifest, 12, 0),
            'payload_blob_offset': blob_offset,
            'partitions': partitions,
        }


if __name__ == '__main__':
    directory = Path(__file__).resolve().parent
    reports = [inspect(p) for p in sorted(directory.glob('*_official.zip'))]
    output = directory / 'payload-manifests.json'
    output.write_text(json.dumps(reports, indent=2) + '\n')
    for report in reports:
        print(report['filename'])
        for part in report['partitions']:
            print(' ', part['name'], part['operations'])

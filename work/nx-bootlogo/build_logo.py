"""Builds an NX logo.bin for the BLUEFOX NX1 (MT6768 LK logo partition, 0x900000).

The stock logo.bin (from the CN firmware, `stock/logo.bin`) holds 60 zlib-compressed BGRA images.
Image 0 is the LK boot logo and image 38 the kernel logo; both show "BLUEFOX". They are replaced with
the Cute NX boot-animation mascot frame (part1/00000.png, 540x1168). The "starting up" caption and
progress dots are cleared. Every other image (charging animation and so on) is kept byte for byte,
and the file stays exactly the partition size.

usage: python3 -I build_logo.py stock/logo.bin frames/part1/00000.png out/logo-nx.bin
"""
import struct
import sys
import zlib

W, H = 540, 1168
REPLACE = (0, 38)
CLEAR_ROWS = range(685, 780)  # "starting up" caption and progress dots


def read_png_rgba(path):
    data = open(path, "rb").read()
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    pos, idat, w = 8, b"", None
    while pos < len(data):
        size, kind = struct.unpack_from(">I4s", data, pos)
        body = data[pos + 8 : pos + 8 + size]
        if kind == b"IHDR":
            w, h, depth, color, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert (depth, color, interlace) == (8, 6, 0), "need 8-bit RGBA non-interlaced"
        elif kind == b"IDAT":
            idat += body
        pos += 12 + size
    raw, bpp, stride = zlib.decompress(idat), 4, w * 4
    out, prev, i = bytearray(), bytearray(stride), 0
    for _ in range(h):
        ftype, line = raw[i], bytearray(raw[i + 1 : i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - bpp] if x >= bpp else 0
            b = prev[x]
            c = prev[x - bpp] if x >= bpp else 0
            if ftype == 1:
                line[x] = (line[x] + a) & 255
            elif ftype == 2:
                line[x] = (line[x] + b) & 255
            elif ftype == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif ftype == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pred = a if pa <= pb and pa <= pc else (b if pb <= pc else c)
                line[x] = (line[x] + pred) & 255
        out += line
        prev = line
    return w, h, bytes(out)


def to_bgra(rgba):
    out = bytearray(rgba)
    out[0::4], out[2::4] = rgba[2::4], rgba[0::4]
    out[3::4] = b"\xff" * (len(rgba) // 4)
    return bytes(out)


def main():
    stock_path, frame_path, out_path = sys.argv[1:4]
    stock = open(stock_path, "rb").read()
    magic, payload_size = struct.unpack_from("<II", stock, 0)
    assert magic == 0x58881688
    base = 0x200
    count, total = struct.unpack_from("<II", stock, base)
    offsets = list(struct.unpack_from(f"<{count}I", stock, base + 8)) + [total]
    blobs = [stock[base + offsets[i] : base + offsets[i + 1]] for i in range(count)]

    w, h, rgba = read_png_rgba(frame_path)
    assert (w, h) == (W, H)
    px = bytearray(rgba)
    bg = px[(730 * W + 10) * 4 : (730 * W + 10) * 4 + 4]
    for y in CLEAR_ROWS:
        px[y * W * 4 : (y + 1) * W * 4] = bytes(bg) * W
    nx = zlib.compress(to_bgra(bytes(px)), 9)
    for i in REPLACE:
        assert len(zlib.decompress(blobs[i])) == W * H * 4
        blobs[i] = nx

    table = 8 + 4 * count
    offs, pos = [], table
    for blob in blobs:
        offs.append(pos)
        pos += len(blob)
    payload = struct.pack("<II", count, pos) + struct.pack(f"<{count}I", *offs) + b"".join(blobs)
    header = bytearray(stock[:base])
    struct.pack_into("<I", header, 4, len(payload))
    image = bytes(header) + payload
    assert len(image) <= len(stock), "logo does not fit the partition"
    image += stock[len(image) :] if len(stock) > len(image) and stock[len(image):] .strip(b"\x00") == b"" else b"\x00" * (len(stock) - len(image))
    open(out_path, "wb").write(image)
    print(f"payload {payload_size} -> {len(payload)} bytes, file {len(image)} bytes")

    # Self-check: decode every image of the new file.
    count2, total2 = struct.unpack_from("<II", image, base)
    offs2 = list(struct.unpack_from(f"<{count2}I", image, base + 8)) + [total2]
    for i in range(count2):
        got = zlib.decompress(image[base + offs2[i] : base + offs2[i + 1]])
        want = zlib.decompress(stock[base + offsets[i] : base + offsets[i + 1]])
        assert len(got) == len(want), i
        if i not in REPLACE:
            assert got == want, i
    print("all 60 images decode; untouched images identical to stock")


if __name__ == "__main__":
    main()

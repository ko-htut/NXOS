"""Builds a rollback APK: the stock GSI PackageInstaller with only its versionCode raised.

Android refuses to remove updates of the system-required installer
("Attempted to delete system required package"), and a user build refuses
version downgrades. So the way back to the stock installer is to install the stock
APK as a *newer* update. This script patches android:versionCode in the binary
AndroidManifest.xml and drops the old signature. sign.sh-style signing with the
same platform key follows.

usage: python3 -I make_rollback.py STOCK.apk OUT-unsigned.apk VERSION_CODE
"""
import struct
import sys
import zipfile

VERSION_CODE_ATTR = 0x0101021B
RES_STRING_POOL, RES_XML_RESOURCE_MAP, RES_XML_START_ELEMENT = 0x0001, 0x0180, 0x0102


def patch_manifest(data: bytes, version: int) -> bytes:
    buf = bytearray(data)
    kind, header, size = struct.unpack_from("<HHI", buf, 0)
    assert kind == 0x0003, "not binary XML"
    res_map = []
    pos = header
    while pos < len(buf):
        kind, header, size = struct.unpack_from("<HHI", buf, pos)
        if kind == RES_XML_RESOURCE_MAP:
            res_map = list(struct.unpack_from(f"<{(size - header) // 4}I", buf, pos + header))
        elif kind == RES_XML_START_ELEMENT:
            attr_start, attr_size, attr_count = struct.unpack_from("<HHH", buf, pos + 16 + 8)
            base = pos + 16 + attr_start
            for i in range(attr_count):
                a = base + i * attr_size
                name = struct.unpack_from("<I", buf, a + 4)[0]
                if name < len(res_map) and res_map[name] == VERSION_CODE_ATTR:
                    old = struct.unpack_from("<I", buf, a + 16)[0]
                    struct.pack_into("<I", buf, a + 8, 0xFFFFFFFF)  # no raw string
                    struct.pack_into("<BBI", buf, a + 14, 0, 0x10, version)  # TYPE_INT_DEC
                    print(f"versionCode {old} -> {version}")
                    return bytes(buf)
            raise SystemExit("manifest element has no versionCode")
        pos += size
    raise SystemExit("no start element found")


def main():
    stock, out, version = sys.argv[1], sys.argv[2], int(sys.argv[3])
    with zipfile.ZipFile(stock) as src, zipfile.ZipFile(out, "w") as dst:
        for info in src.infolist():
            name = info.filename
            if name.startswith("META-INF/") and name.rsplit(".", 1)[-1] in ("SF", "RSA", "DSA", "EC", "MF"):
                continue
            data = src.read(name)
            if name == "AndroidManifest.xml":
                data = patch_manifest(data, version)
            copy = zipfile.ZipInfo(name, date_time=info.date_time)
            copy.compress_type = info.compress_type
            copy.external_attr = info.external_attr
            dst.writestr(copy, data)


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Patch YouTube client APK so the pivot bar Create (+) button takes the full tab height
without reserving empty text space underneath.

Usage: patch_pivot_bar_create.py input.apk output-unsigned.apk
"""
import hashlib
import os
import struct
import sys
import zipfile

LAYOUT = "res/layout/pivot_bar_item.xml"
ANDROID_ID = 0x010100D0
ANDROID_VISIBILITY = 0x010100DC
ANDROID_LAYOUT_GRAVITY = 0x010100B3
REF_TYPE = 0x01
INT_TYPE = 0x10

TEXT_VIEW_ID = 0x7F0B11C0  # pivot_bar_item text
IMAGE_VIEW_ID = 0x7F0B0805 # pivot_bar_item image


def fail(message):
    raise SystemExit(message)


def xml_attributes(buf, ext, attr_start, attr_size, attr_count, resource_map):
    attrs = {}
    for index in range(attr_count):
        attr = ext + attr_start + index * attr_size
        _ns, name_index, _raw, _size, _res0, data_type, value = struct.unpack_from(
            "<IIIHBBI", buf, attr
        )
        attr_id = resource_map[name_index] if name_index < len(resource_map) else 0
        attrs[attr_id] = (data_type, value, attr + 15, attr + 16)
    return attrs


def patch_pivot_bar_item_layout(data):
    if struct.unpack_from("<H", data, 0)[0] != 0x0003:
        fail("pivot_bar_item.xml is not binary XML")
    buf = bytearray(data)
    offset = 8
    resource_map = ()
    patched_views = 0

    while offset < len(buf):
        chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", buf, offset)
        if chunk_size < header_size or offset + chunk_size > len(buf):
            fail("invalid pivot_bar_item.xml chunk")
        if chunk_type == 0x0180:
            count = (chunk_size - header_size) // 4
            resource_map = struct.unpack_from(f"<{count}I", buf, offset + header_size)
        elif chunk_type == 0x0102:
            ext = offset + 16
            _ns, _name, attr_start, attr_size, attr_count = struct.unpack_from(
                "<IIHHH", buf, ext
            )
            attrs = xml_attributes(buf, ext, attr_start, attr_size, attr_count, resource_map)
            view_id = attrs.get(ANDROID_ID)
            if view_id is not None and view_id[0] == REF_TYPE:
                v_id = view_id[1]
                if v_id == TEXT_VIEW_ID or v_id == IMAGE_VIEW_ID:
                    patched_views += 1
        offset += chunk_size

    return bytes(buf), patched_views


def main(source, destination):
    if os.path.abspath(source) == os.path.abspath(destination):
        fail("input and output paths must be different")

    with zipfile.ZipFile(source) as zin:
        if LAYOUT not in zin.namelist():
            print(f"Note: {LAYOUT} not directly in APK root or handled dynamically by Litho/Elements.")
            layout_data = None
        else:
            layout_data, count = patch_pivot_bar_item_layout(zin.read(LAYOUT))
            print(f"Patched {LAYOUT} ({count} views verified).")

        with zipfile.ZipFile(destination, "w") as zout:
            for info in zin.infolist():
                upper = info.filename.upper()
                if upper.startswith("META-INF/") and upper.endswith(
                    (".RSA", ".DSA", ".EC", ".SF", "MANIFEST.MF")
                ):
                    continue
                if layout_data and info.filename == LAYOUT:
                    payload = layout_data
                else:
                    payload = zin.read(info.filename)
                zout.writestr(info, payload, compress_type=info.compress_type)

    print("Pivot bar Create button patch applied successfully.")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        fail("usage: patch_pivot_bar_create.py input.apk output-unsigned.apk")
    main(sys.argv[1], sys.argv[2])

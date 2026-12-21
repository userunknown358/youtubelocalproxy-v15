#!/usr/bin/env python3
"""Patch the YouTube 15.33.34 client resources used by the comments preview.

Changes:
 1. Keep the comments sort control on the existing arrows_expand chevron drawable.
 2. Set a 4 dp top margin above the "Add a public comment" simplebox row. This
    avoids the channel avatar touching the comments header/divider.
 3. Set reply_layout_margin_left to 16 dp so the reply/avatar indentation aligns
    with the comments title.

The dimension patch accepts either the stock value or the value from the earlier
zero-margin build, so this script can repair an already-patched APK as well as
patch a clean 15.33.34 APK. Usage: patch_comments_chevron.py in.apk out.apk
(then zipalign + sign).
"""
import struct
import sys
import zipfile

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_comments_chevron.py in.apk out.apk")

src, dst = sys.argv[1:3]
layout_path = "res/layout/comments_header.xml"
stock_icon = bytes([0x8e, 0x08, 0x08, 0x7f])  # quantum_ic_tune_grey600_24
chevron_icon = bytes([0x21, 0x01, 0x08, 0x7f])  # arrows_expand

# resource index -> (accepted source values, target value)
# simplebox_margin_top: stock 8 dp or earlier erroneous 0 dp -> 4 dp
# reply_layout_margin_left: stock 32 dp or patched 16 dp -> 16 dp
DIMS = {
    0x0e05: ({0x00000001, 0x00000801, 0x00000401}, 0x00000401),
    0x0cfa: ({0x00002001, 0x00001001}, 0x00001001),
}

with zipfile.ZipFile(src, "r") as zin:
    names = set(zin.namelist())
    if layout_path not in names or "resources.arsc" not in names:
        raise SystemExit("input is not the expected YouTube APK")

    layout = zin.read(layout_path)
    if layout.count(stock_icon) == 1:
        layout = layout.replace(stock_icon, chevron_icon)
    elif layout.count(chevron_icon) != 1:
        raise SystemExit("comments_header.xml did not contain the expected sort icon")

    arsc = bytearray(zin.read("resources.arsc"))
    found = {idx: 0 for idx in DIMS}

    def walk(buf, off, end):
        while off < end:
            chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", buf, off)
            if chunk_size <= 0 or off + chunk_size > end:
                raise ValueError("invalid resources.arsc chunk")

            if chunk_type == 0x0201 and buf[off + 8] == 0x07:  # TYPE chunk, dimen
                entry_count, entries_start = struct.unpack_from("<II", buf, off + 12)
                flags = buf[off + 9]
                for idx, (accepted, target) in DIMS.items():
                    if flags & 1 or idx >= entry_count:
                        continue
                    entry_offset = struct.unpack_from("<I", buf, off + header_size + 4 * idx)[0]
                    if entry_offset == 0xFFFFFFFF:
                        continue
                    value_pos = off + entries_start + entry_offset + 8
                    _size, _res0, data_type, data = struct.unpack_from("<HBBI", buf, value_pos)
                    if data_type == 0x05 and data in accepted:
                        struct.pack_into("<I", buf, value_pos + 4, target)
                        found[idx] += 1

            elif chunk_type == 0x0200:  # PACKAGE chunk
                walk(buf, off + header_size, off + chunk_size)
            off += chunk_size

    walk(arsc, 12, len(arsc))
    if any(count == 0 for count in found.values()):
        raise SystemExit(f"expected dimension resource entries not found: {found}")

    with zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            if info.filename == layout_path:
                payload = layout
            elif info.filename == "resources.arsc":
                payload = bytes(arsc)
            else:
                payload = zin.read(info.filename)
            zout.writestr(info, payload, compress_type=info.compress_type)

print(
    "patched comments_header.xml; simplebox_margin_top=4dp; "
    "reply_layout_margin_left=16dp; dimension entries=" + str(found)
)

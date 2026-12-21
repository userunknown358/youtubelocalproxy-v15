#!/usr/bin/env python3
"""Compact the native YouTube 15.33.34 comments header.

- Move the simplebox/avatar + 'Add a public comment' group 4dp closer to the
  comments header by reducing simplebox_margin_top from 4dp to 0dp.
- Reduce only the 'Comments' title's text appearance from Subhead to Body2.
- Preserve the count text appearance, chevron sort icon and reply indentation.

Usage: python3 patch_comments_header_compact.py input.apk output-unsigned.apk
Then zipalign and sign with the same key as the source APK.
"""
import struct
import sys
import zipfile

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_comments_header_compact.py input.apk output-unsigned.apk")

src, dst = sys.argv[1:3]
layout_path = "res/layout/comments_header.xml"
subhead = bytes.fromhex("c0 05 04 7f")  # ?attr/textAppearanceSubhead
body2 = bytes.fromhex("a6 05 04 7f")     # ?attr/textAppearanceBody2
chevron = bytes.fromhex("21 01 08 7f")  # @drawable/arrows_expand

with zipfile.ZipFile(src, "r") as zin:
    names = set(zin.namelist())
    if layout_path not in names or "resources.arsc" not in names:
        raise SystemExit("input is not the expected YouTube APK")

    layout = zin.read(layout_path)
    subhead_count = layout.count(subhead)
    if subhead_count not in (0, 2):
        raise SystemExit(f"expected zero or two Subhead references, found {subhead_count}")
    if layout.count(chevron) != 1:
        raise SystemExit("expected existing arrows_expand comments sort icon")
    if subhead_count == 2:
        # The first Subhead is title_text ('Comments'); the second is comments_count.
        layout = layout.replace(subhead, body2, 1)

    arsc = bytearray(zin.read("resources.arsc"))
    target_idx = 0x0e05  # simplebox_margin_top
    accepted = {0x00000801, 0x00000401, 0x00000001}  # stock 8dp, prior 4dp, or target 0dp
    target = 0x00000001                  # 0dp
    found = 0

    def walk(buf, off, end):
        global found
        while off < end:
            chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", buf, off)
            if chunk_size <= 0 or off + chunk_size > end:
                raise ValueError("invalid resources.arsc chunk")
            if chunk_type == 0x0201 and buf[off + 8] == 0x07:  # TYPE, dimen
                entry_count, entries_start = struct.unpack_from("<II", buf, off + 12)
                flags = buf[off + 9]
                if not (flags & 1) and target_idx < entry_count:
                    entry_offset = struct.unpack_from("<I", buf, off + header_size + 4 * target_idx)[0]
                    if entry_offset != 0xFFFFFFFF:
                        value_pos = off + entries_start + entry_offset + 8
                        _size, _res0, data_type, data = struct.unpack_from("<HBBI", buf, value_pos)
                        if data_type == 0x05 and data in accepted:
                            struct.pack_into("<I", buf, value_pos + 4, target)
                            found += 1
            elif chunk_type == 0x0200:  # PACKAGE
                walk(buf, off + header_size, off + chunk_size)
            off += chunk_size

    walk(arsc, 12, len(arsc))
    if found == 0:
        raise SystemExit("simplebox_margin_top resource entry was not found")

    # Confirm the existing reply indentation is present and leave it untouched.
    reply_idx = 0x0cfa
    reply_margin_found = False
    def verify_reply(buf, off, end):
        global reply_margin_found
        while off < end:
            chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", buf, off)
            if chunk_size <= 0 or off + chunk_size > end:
                raise ValueError("invalid resources.arsc chunk")
            if chunk_type == 0x0201 and buf[off + 8] == 0x07:
                entry_count, entries_start = struct.unpack_from("<II", buf, off + 12)
                flags = buf[off + 9]
                if not (flags & 1) and reply_idx < entry_count:
                    entry_offset = struct.unpack_from("<I", buf, off + header_size + 4 * reply_idx)[0]
                    if entry_offset != 0xFFFFFFFF:
                        value_pos = off + entries_start + entry_offset + 8
                        _s, _r, typ, val = struct.unpack_from("<HBBI", buf, value_pos)
                        if typ == 0x05 and val in (0x00001001, 0x00002001):
                            reply_margin_found = True
            elif chunk_type == 0x0200:
                verify_reply(buf, off + header_size, off + chunk_size)
            off += chunk_size
    verify_reply(arsc, 12, len(arsc))
    if not reply_margin_found:
        raise SystemExit("existing reply indentation was not found; refusing to change unrelated layout")

    with zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            if info.filename == layout_path:
                payload = layout
            elif info.filename == "resources.arsc":
                payload = bytes(arsc)
            else:
                payload = zin.read(info.filename)
            zout.writestr(info, payload, compress_type=info.compress_type)

print(f"Comments title styling preserved or compacted; simplebox_margin_top=0dp ({found} config entries); reply indentation untouched; chevron preserved.")

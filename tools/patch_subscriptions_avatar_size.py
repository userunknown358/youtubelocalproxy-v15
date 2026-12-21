#!/usr/bin/env python3
"""Set YouTube Vanced 15.33.34 subscription avatars to 60dp.

Usage: patch_subscriptions_avatar_size.py input.apk output.apk
"""
import struct
import sys
import zipfile

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_subscriptions_avatar_size.py input.apk output.apk")

src, dst = sys.argv[1:3]
DIMEN_TYPE_ID = 7
TARGET_DP = 0x00003C01
DIMENSIONS = {
    0x0215: {"name": "channel_list_sub_menu_larger_avatar_size", "values": {0x00002401, TARGET_DP}},
    0x0219: {"name": "channel_list_sub_menu_small_avatar_size", "values": {0x00002401, TARGET_DP}},
}

with zipfile.ZipFile(src, "r") as zin:
    if "resources.arsc" not in zin.namelist():
        raise SystemExit("input APK has no resources.arsc")

    arsc = bytearray(zin.read("resources.arsc"))
    counts = {entry: {"changed": 0, "already": 0} for entry in DIMENSIONS}

    def walk(off, end):
        while off < end:
            chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", arsc, off)
            if chunk_size <= 0 or off + chunk_size > end:
                raise ValueError("invalid resources.arsc chunk")

            if chunk_type == 0x0201 and arsc[off + 8] == DIMEN_TYPE_ID:
                entry_count, entries_start = struct.unpack_from("<II", arsc, off + 12)
                for entry, config in DIMENSIONS.items():
                    if entry >= entry_count:
                        continue
                    entry_offset = struct.unpack_from("<I", arsc, off + header_size + 4 * entry)[0]
                    if entry_offset != 0xFFFFFFFF:
                        value_pos = off + entries_start + entry_offset + 8
                        _size, flags, data_type, data = struct.unpack_from(
                            "<HBBI", arsc, value_pos
                        )
                        if flags & 1:
                            raise SystemExit("%s is a complex entry" % config["name"])
                        if data_type != 0x05:
                            raise SystemExit("%s is not a dimension" % config["name"])
                        if data == TARGET_DP:
                            counts[entry]["already"] += 1
                        elif data in config["values"]:
                            struct.pack_into("<I", arsc, value_pos + 4, TARGET_DP)
                            counts[entry]["changed"] += 1
                        else:
                            raise SystemExit(
                                "unexpected %s value: 0x%08x" % (config["name"], data)
                            )
            elif chunk_type == 0x0200:
                walk(off + header_size, off + chunk_size)
            off += chunk_size

    walk(12, len(arsc))
    for entry, config in DIMENSIONS.items():
        if counts[entry]["changed"] + counts[entry]["already"] == 0:
            raise SystemExit("%s was not found" % config["name"])

    with zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            payload = bytes(arsc) if info.filename == "resources.arsc" else zin.read(info.filename)
            zout.writestr(info, payload, compress_type=info.compress_type)

for entry, config in DIMENSIONS.items():
    print(
        "%s = 60dp (%d changed, %d already)"
        % (config["name"], counts[entry]["changed"], counts[entry]["already"])
    )

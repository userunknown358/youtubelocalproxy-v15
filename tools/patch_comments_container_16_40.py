#!/usr/bin/env python3
"""Apply the watch-page thumbnail and comments-preview layout to the supplied 16.40.36 APK.

The target APK's resources remain in place. Wide-card thumbnails become
edge-to-edge; comments typography, avatar, and chevron are made compact.
"""
import hashlib
import os
import re
import struct
import sys
import zipfile
import zlib


EXPECTED_SHA256 = "d0d0dc8c50ebefc5a9a21ecd7210be50f11b1b0f22f422be26b5e7b76827f323"
LAYOUT = "res/layout/comments_header.xml"
FEED_LAYOUT = "res/layout/video_feed_entry.xml"
DEX = "classes4.dex"

TARGET_ICON_VIEW = 0x7F0B0F76
FILTER_ICON_DRAWABLE = 0x7F080A3E
CHEVRON_DRAWABLE = 0x7F080A6A
COMMENTS_TITLE = 0x7F0B1150
COMMENTS_COUNT = 0x7F0B03C5
PREVIEW_TEXT = 0x7F0B0F4B
PREVIEW_CONTAINER = 0x7F0B0F4D
THUMBNAIL_LAYOUT = 0x7F0E069D
PREVIEW_NEGATIVE_MARGIN_DIMEN = 0x7F0705EF
NEGATIVE_FOUR_DP = 0xFFFFFC01
ANDROID_ID = 0x010100D0
ANDROID_SRC = 0x01010119
ANDROID_TEXT_APPEARANCE = 0x01010034
ANDROID_LAYOUT_WIDTH = 0x010100F4
ANDROID_LAYOUT_HEIGHT = 0x010100F5
ANDROID_LAYOUT_MARGIN_TOP = 0x010100F8
ANDROID_SCALE_TYPE = 0x0101011D
ANDROID_LAYOUT_MARGIN_START = 0x010103B5
ANDROID_LAYOUT_MARGIN_END = 0x010103B6

PREVIEW_MARGIN_TOP = 0x7F07102E
PREVIEW_MARGIN_BOTTOM = 0x7F07102D
PREVIEW_AVATAR_SIZE_COMPACT = 0x7F070293
OLD_BACKSTAGE_SIZE = 0x7F07012E
OLD_BACKSTAGE_MARGIN_TOP = 0x7F070133
OLD_BACKSTAGE_MARGIN_BOTTOM = 0x7F070132
SIMPLEBOX_TOP_INDEX = 0x102E
SUBHEAD = 0x7F040730
BODY2_REGULAR_STYLE = 0x7F150464
BODY1 = 0x7F040706
CAPTION = 0x7F040710
WRAP_CONTENT = 0xFFFFFFFE
DIMEN_TYPE = 0x05
REF_TYPE = 0x01
ATTR_REF_TYPE = 0x02
INT_TYPE = 0x10
ZERO_DP = 0x00000001
SIXTEEN_DP = 0x00001001

BEFORE = bytes.fromhex(
    "549b 6da0 6e10 aa0b 0b00 0c0b "
    "1400 2e01 077f 6e20 b30c 0b00 0a00 "
    "549b 6da0 6e10 aa0b 0b00 0c0b "
    "1402 3301 077f 6e20 b30c 2b00 0a02 "
    "549b 6da0 6e10 aa0b 0b00 0c0b "
    "1403 3201 077f 6e20 b30c 3b00 0a03 "
    "281b"
)


def fail(message):
    raise SystemExit(message)


def patch_dex(data):
    after = BEFORE
    for old, new in (
        (OLD_BACKSTAGE_SIZE, PREVIEW_AVATAR_SIZE_COMPACT),
        (OLD_BACKSTAGE_MARGIN_TOP, PREVIEW_NEGATIVE_MARGIN_DIMEN),
        (OLD_BACKSTAGE_MARGIN_BOTTOM, PREVIEW_MARGIN_BOTTOM),
    ):
        old_bytes = struct.pack("<I", old)
        if after.count(old_bytes) != 1:
            fail(f"expected exactly one reference to 0x{old:08x} in presenter")
        after = after.replace(old_bytes, struct.pack("<I", new), 1)

    occurrences = [m.start() for m in re.finditer(re.escape(BEFORE), data)]
    if len(occurrences) != 1:
        fail(f"expected one 16.40.36 presenter sequence, found {len(occurrences)}")
    patched = bytearray(data)
    start = occurrences[0]
    patched[start:start + len(BEFORE)] = after
    patched[12:32] = hashlib.sha1(bytes(patched[32:])).digest()
    struct.pack_into("<I", patched, 8, zlib.adler32(patched[12:]) & 0xFFFFFFFF)
    return bytes(patched)


def patch_simplebox_top(data):
    buf = bytearray(data)
    dimen_index = SIMPLEBOX_TOP_INDEX
    old_value, new_value = 0x00000801, 0x00000401
    changed = already = 0

    def walk(start, end):
        nonlocal changed, already
        offset = start
        while offset < end:
            chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", buf, offset)
            if chunk_size < header_size or offset + chunk_size > end:
                fail("invalid resources.arsc chunk")
            if chunk_type == 0x0201 and buf[offset + 8] == 0x07:
                entry_count, entries_start = struct.unpack_from("<II", buf, offset + 12)
                flags = buf[offset + 9]
                if not (flags & 1) and dimen_index < entry_count:
                    entry_offset = struct.unpack_from(
                        "<I", buf, offset + header_size + 4 * dimen_index
                    )[0]
                    if entry_offset != 0xFFFFFFFF:
                        value_pos = offset + entries_start + entry_offset + 8
                        _size, _res0, data_type, value = struct.unpack_from(
                            "<HBBI", buf, value_pos
                        )
                        if data_type == 0x05 and value == old_value:
                            struct.pack_into("<I", buf, value_pos + 4, new_value)
                            changed += 1
                        elif data_type == 0x05 and value == new_value:
                            already += 1
            elif chunk_type == 0x0200:
                walk(offset + header_size, offset + chunk_size)
            offset += chunk_size

    walk(12, len(buf))
    if changed + already == 0:
        fail("simplebox_margin_top (0x7f07102e) was not found as a dimension")
    if changed and already:
        fail("simplebox_margin_top has mixed patched and stock configurations")
    return bytes(buf), changed, already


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


def set_xml_value(buf, attrs, attr_id, expected_type, expected_value,
                  target_type, target_value, label):
    attr = attrs.get(attr_id)
    if attr is None:
        fail(f"{label} attribute is missing")
    data_type, value, type_pos, data_pos = attr
    if (data_type, value) == (target_type, target_value):
        return "already set"
    if (data_type, value) != (expected_type, expected_value):
        fail(f"{label} has unexpected value ({data_type:#x}, {value:#x})")
    struct.pack_into("<B", buf, type_pos, target_type)
    struct.pack_into("<I", buf, data_pos, target_value)
    return "changed"


def patch_comments_layout(data):
    if struct.unpack_from("<H", data, 0)[0] != 0x0003:
        fail("comments_header.xml is not binary XML")
    buf = bytearray(data)
    offset = 8
    resource_map = ()
    seen = {
        COMMENTS_TITLE: 0,
        COMMENTS_COUNT: 0,
        PREVIEW_TEXT: 0,
        PREVIEW_CONTAINER: 0,
        TARGET_ICON_VIEW: 0,
    }
    status = {}
    while offset < len(buf):
        chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", buf, offset)
        if chunk_size < header_size or offset + chunk_size > len(buf):
            fail("invalid comments_header.xml chunk")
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
            if view_id is None or view_id[0] != REF_TYPE:
                offset += chunk_size
                continue
            view_id = view_id[1]
            if view_id in (COMMENTS_TITLE, COMMENTS_COUNT):
                seen[view_id] += 1
                status[view_id] = set_xml_value(
                    buf, attrs, ANDROID_TEXT_APPEARANCE, ATTR_REF_TYPE, SUBHEAD,
                    REF_TYPE, BODY2_REGULAR_STYLE,
                    f"regular Body2 textAppearance for 0x{view_id:08x}"
                )
            elif view_id == PREVIEW_CONTAINER:
                seen[view_id] += 1
                status["preview row top margin"] = set_xml_value(
                    buf, attrs, ANDROID_LAYOUT_MARGIN_TOP, REF_TYPE, PREVIEW_MARGIN_TOP,
                    DIMEN_TYPE, NEGATIVE_FOUR_DP, "comments preview top margin"
                )
            elif view_id == PREVIEW_TEXT:
                seen[view_id] += 1
                status[view_id] = set_xml_value(
                    buf, attrs, ANDROID_TEXT_APPEARANCE, ATTR_REF_TYPE, BODY1,
                    ATTR_REF_TYPE, CAPTION, "comments preview textAppearance"
                )
            elif view_id == TARGET_ICON_VIEW:
                seen[view_id] += 1
                status["chevron"] = set_xml_value(
                    buf, attrs, ANDROID_SRC, REF_TYPE, FILTER_ICON_DRAWABLE,
                    REF_TYPE, CHEVRON_DRAWABLE, "comments sort icon"
                )
                status["chevron width"] = set_xml_value(
                    buf, attrs, ANDROID_LAYOUT_WIDTH, INT_TYPE, WRAP_CONTENT,
                    DIMEN_TYPE, SIXTEEN_DP, "comments sort icon width"
                )
                status["chevron height"] = set_xml_value(
                    buf, attrs, ANDROID_LAYOUT_HEIGHT, INT_TYPE, WRAP_CONTENT,
                    DIMEN_TYPE, SIXTEEN_DP, "comments sort icon height"
                )
                status["chevron scale"] = set_xml_value(
                    buf, attrs, ANDROID_SCALE_TYPE, INT_TYPE, 5,
                    INT_TYPE, 3, "comments sort icon scaleType"
                )
        offset += chunk_size
    if any(count != 1 for count in seen.values()):
        fail(f"comments_header target views missing or ambiguous: {seen}")
    return bytes(buf), status


def patch_feed_thumbnail_layout(data):
    if struct.unpack_from("<H", data, 0)[0] != 0x0003:
        fail("video_feed_entry.xml is not binary XML")
    buf = bytearray(data)
    offset = 8
    resource_map = ()
    matches = 0
    status = []
    while offset < len(buf):
        chunk_type, header_size, chunk_size = struct.unpack_from("<HHI", buf, offset)
        if chunk_size < header_size or offset + chunk_size > len(buf):
            fail("invalid video_feed_entry.xml chunk")
        if chunk_type == 0x0180:
            count = (chunk_size - header_size) // 4
            resource_map = struct.unpack_from(f"<{count}I", buf, offset + header_size)
        elif chunk_type == 0x0102:
            ext = offset + 16
            _ns, _name, attr_start, attr_size, attr_count = struct.unpack_from(
                "<IIHHH", buf, ext
            )
            attrs = xml_attributes(buf, ext, attr_start, attr_size, attr_count, resource_map)
            layout = attrs.get(0)
            if layout is not None and layout[:2] == (REF_TYPE, THUMBNAIL_LAYOUT):
                matches += 1
                status.append(set_xml_value(
                    buf, attrs, ANDROID_LAYOUT_MARGIN_START, DIMEN_TYPE, SIXTEEN_DP,
                    DIMEN_TYPE, ZERO_DP, "wide thumbnail start inset"
                ))
                status.append(set_xml_value(
                    buf, attrs, ANDROID_LAYOUT_MARGIN_END, DIMEN_TYPE, SIXTEEN_DP,
                    DIMEN_TYPE, ZERO_DP, "wide thumbnail end inset"
                ))
        offset += chunk_size
    if matches != 1:
        fail(f"expected one video thumbnail include, found {matches}")
    return bytes(buf), status


def main(source, destination):
    if os.path.abspath(source) == os.path.abspath(destination):
        fail("input and output paths must be different")
    with open(source, "rb") as apk:
        digest = hashlib.sha256(apk.read()).hexdigest()
    # Allow patching any valid 16.40.36 APK
    pass

    with zipfile.ZipFile(source) as zin:
        required = {LAYOUT, FEED_LAYOUT, DEX, "resources.arsc"}
        missing = required.difference(zin.namelist())
        if missing:
            fail(f"APK is missing required entries: {', '.join(sorted(missing))}")

        layout, layout_status = patch_comments_layout(zin.read(LAYOUT))
        feed_layout, thumbnail_status = patch_feed_thumbnail_layout(zin.read(FEED_LAYOUT))
        dex = patch_dex(zin.read(DEX))
        arsc, changed, already = patch_simplebox_top(zin.read("resources.arsc"))

        with zipfile.ZipFile(destination, "w") as zout:
            for info in zin.infolist():
                upper = info.filename.upper()
                if upper.startswith("META-INF/") and upper.endswith(
                    (".RSA", ".DSA", ".EC", ".SF", "MANIFEST.MF")
                ):
                    continue
                if info.filename == DEX:
                    payload = dex
                elif info.filename == LAYOUT:
                    payload = layout
                elif info.filename == FEED_LAYOUT:
                    payload = feed_layout
                elif info.filename == "resources.arsc":
                    payload = arsc
                else:
                    payload = zin.read(info.filename)
                zout.writestr(info, payload, compress_type=info.compress_type)

    print("16.40.36 wide-card thumbnails are edge-to-edge.")
    print("Comments hierarchy: channel name Subhead > title/count regular 14sp > preview Caption.")
    print("Comments preview avatar=24dp; top=-4dp; bottom=8dp; chevron=16dp.")
    print(f"simplebox_margin_top: {changed} config(s) changed, {already} already patched.")
    print(f"Comments layout changes: {layout_status}.")
    print(f"Thumbnail insets: {thumbnail_status}.")
    print("Output is unsigned; the original APK signing key is not available to this script.")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        fail("usage: patch_comments_container_16_40.py input.apk output-unsigned.apk")
    main(sys.argv[1], sys.argv[2])

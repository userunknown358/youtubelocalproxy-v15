#!/usr/bin/env python3
"""Move only the collapsed comments preview avatar/text group to the left edge.

The 15.33.34 comments_header layout applies comment_layout_margin_left (16dp)
to the CircularImageView in the simplebox row. This patch sets only that view's
left/start margins to literal 0dp in the compiled binary XML. It does not touch
reply indentation, comment layout dimensions, row spacing, title/count, or proxy
protobuf data.

Usage: python3 patch_comments_preview_left_edge.py input.apk output.apk
"""
import struct, sys, zipfile

if len(sys.argv) != 3:
    raise SystemExit('usage: patch_comments_preview_left_edge.py input.apk output.apk')
src, dst = sys.argv[1:]
LAYOUT = 'res/layout/comments_header.xml'
ANDROID_LAYOUT_MARGIN_LEFT = 0x010100f7
ANDROID_LAYOUT_MARGIN_START = 0x010103b5


def patch_xml(data):
    b = bytearray(data)
    if struct.unpack_from('<H', b, 0)[0] != 0x0003:
        raise ValueError('not compiled Android XML')
    off = struct.unpack_from('<I', b, 4)[0]
    strings = []
    # First pass: decode the string pool so we can identify the CircularImageView element.
    p = 8
    while p < off:
        typ, hs, size = struct.unpack_from('<HHI', b, p)
        if typ == 0x0001:
            count, styles, flags, strings_start, styles_start = struct.unpack_from('<IIIII', b, p+8)
            utf8 = bool(flags & 0x100)
            offsets = struct.unpack_from('<' + 'I'*count, b, p+hs)
            base = p + strings_start
            for rel in offsets:
                q = base + rel
                if utf8:
                    # UTF-8 pool has UTF-16 length then byte length.
                    def length8(pos):
                        v=b[pos]; return (v & 0x7f, pos+1) if not (v&0x80) else (((v&0x7f)<<8)|b[pos+1], pos+2)
                    _, q = length8(q)
                    n, q = length8(q)
                    strings.append(bytes(b[q:q+n]).decode('utf-8'))
                else:
                    n = struct.unpack_from('<H', b, q)[0]; q += 2
                    strings.append(bytes(b[q:q+2*n]).decode('utf-16le'))
            break
        p += size
    if not strings:
        raise ValueError('string pool not found')

    p = 8
    changed = 0
    targets = {ANDROID_LAYOUT_MARGIN_LEFT, ANDROID_LAYOUT_MARGIN_START}
    while p < len(b):
        typ, hs, size = struct.unpack_from('<HHI', b, p)
        if size < hs or p + size > len(b):
            raise ValueError('invalid XML chunk')
        if typ == 0x0102:  # START_ELEMENT
            name_idx = struct.unpack_from('<I', b, p+20)[0]
            element = strings[name_idx] if name_idx < len(strings) else ''
            if element.endswith('CircularImageView'):
                attr_start, attr_size, count = struct.unpack_from('<HHH', b, p+24)
                a = p + 16 + attr_start
                for i in range(count):
                    at = a + i*attr_size
                    name_idx = struct.unpack_from('<I', b, at+4)[0]
                    attr_name = strings[name_idx] if name_idx < len(strings) else ''
                    if attr_name in {'layout_marginLeft', 'layout_marginStart'}:
                        # Res_value = { size=8, res0=0, dataType=TYPE_DIMENSION, data=0 }.
                        struct.pack_into('<I', b, at+8, 0xffffffff)  # no raw string value
                        struct.pack_into('<HBBI', b, at+12, 8, 0, 0x05, 0)
                        changed += 1
        p += size
    if changed != 2:
        raise ValueError(f'expected to patch exactly left and start margins on avatar, patched {changed}')
    return bytes(b), changed

with zipfile.ZipFile(src, 'r') as zin:
    if LAYOUT not in zin.namelist():
        raise SystemExit('comments_header.xml missing; wrong client APK')
    layout, n = patch_xml(zin.read(LAYOUT))
    with zipfile.ZipFile(dst, 'w') as zout:
        for info in zin.infolist():
            payload = layout if info.filename == LAYOUT else zin.read(info.filename)
            zout.writestr(info, payload, compress_type=info.compress_type)
print(f'Patched only CircularImageView left/start margins to 0dp ({n} attributes); all other layout/protobuf resources preserved.')

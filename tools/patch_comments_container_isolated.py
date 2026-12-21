#!/usr/bin/env python3
"""Patch only the native collapsed comments preview geometry.

The preview uses its own simplebox dimensions. Reply indentation resources are
intentionally not modified, so nested replies cannot move the collapsed row.
"""
import struct, sys, zipfile

if len(sys.argv) != 3:
    raise SystemExit('usage: patch_comments_container_isolated.py input.apk output-unsigned.apk')
src, dst = sys.argv[1:]
layout_path = 'res/layout/comments_header.xml'
subhead = bytes.fromhex('c0 05 04 7f')
body2 = bytes.fromhex('a6 05 04 7f')
body1 = bytes.fromhex('a4 05 04 7f')
chevron = bytes.fromhex('21 01 08 7f')
# Resource entry indexes in this Vanced 15.33.34 resources.arsc.
# Only preview-owned dimensions are changed; reply_layout_margin_left (0x0cfa)
# and reply_layout_indented_margin_left (0x0cf9) are deliberately untouched.
DIMS = {
    0x0e05: ({0x00000801, 0x00000401}, 0x00000401),  # simplebox_margin_top: 4dp
    0x0e03: ({0x00001001, 0x00000801}, 0x00000801),  # simplebox_avatar_margin_right: 8dp
}
with zipfile.ZipFile(src) as zin:
    names = set(zin.namelist())
    if layout_path not in names or 'resources.arsc' not in names:
        raise SystemExit('not a compatible Vanced 15.33.34 APK')
    layout = zin.read(layout_path)
    if layout.count(subhead) == 2:
        layout = layout.replace(subhead, body2, 1)  # title only; count retains native style
    elif layout.count(body2) < 1:
        raise SystemExit('Comments title style reference was not found')
    if layout.count(body1) == 1:
        layout = layout.replace(body1, body2, 1)
    elif layout.count(body2) < 2:
        raise SystemExit('Expected the preview text style reference')
    if layout.count(chevron) != 1:
        raise SystemExit('Expected existing arrows_expand comments sort icon')

    arsc = bytearray(zin.read('resources.arsc'))
    found = {idx: 0 for idx in DIMS}
    def walk(off, end):
        while off < end:
            typ, hs, size = struct.unpack_from('<HHI', arsc, off)
            if size <= 0 or off + size > end:
                raise ValueError('invalid resources.arsc chunk')
            if typ == 0x0201 and arsc[off+8] == 0x07:
                count, start = struct.unpack_from('<II', arsc, off+12)
                flags = arsc[off+9]
                if not (flags & 1):
                    for idx, (accepted, target) in DIMS.items():
                        if idx >= count: continue
                        entry = struct.unpack_from('<I', arsc, off+hs+4*idx)[0]
                        if entry == 0xffffffff: continue
                        pos = off + start + entry + 8
                        _s, _r, dtype, data = struct.unpack_from('<HBBI', arsc, pos)
                        if dtype == 0x05 and data in accepted:
                            struct.pack_into('<I', arsc, pos+4, target)
                            found[idx] += 1
            elif typ == 0x0200:
                walk(off+hs, off+size)
            off += size
    walk(12, len(arsc))
    if any(v == 0 for v in found.values()):
        raise SystemExit(f'could not patch preview dimensions: {found}')
    # Verify replies retain their original, independent dimensions.
    def values_for(idx):
        vals=[]
        def scan(off,end):
            while off<end:
                typ,hs,size=struct.unpack_from('<HHI',arsc,off)
                if typ==0x0201 and arsc[off+8]==0x07:
                    count,start=struct.unpack_from('<II',arsc,off+12)
                    if not (arsc[off+9]&1) and idx<count:
                        ent=struct.unpack_from('<I',arsc,off+hs+4*idx)[0]
                        if ent!=0xffffffff:
                            pos=off+start+ent+8
                            _s,_r,dt,d=struct.unpack_from('<HBBI',arsc,pos)
                            if dt==0x05: vals.append(d)
                elif typ==0x0200: scan(off+hs,off+size)
                off+=size
        scan(12,len(arsc)); return set(vals)
    if 0x00002001 not in values_for(0x0cfa):
        raise SystemExit('reply_layout_margin_left no longer has its stock 32dp value')
    if 0x00004801 not in values_for(0x0cf9):
        raise SystemExit('reply_layout_indented_margin_left no longer has its stock 72dp value')

    with zipfile.ZipFile(dst, 'w') as zout:
        for info in zin.infolist():
            data = layout if info.filename == layout_path else bytes(arsc) if info.filename == 'resources.arsc' else zin.read(info.filename)
            zout.writestr(info, data, compress_type=info.compress_type)
print(f'Preview only: title/text Body2, top=4dp, avatar-to-text gap=8dp; replies untouched; configs={found}.')

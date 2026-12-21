#!/usr/bin/env python3
"""Make a tap on a comment / reply photo or GIF always open the native full-screen image viewer.

WHY
---
`Laaui` (the 15.33.34 comment presenter, classes.dex) draws the photo/GIF through the image
union (CommentRenderer field 24 -> Lavkf -> Lavie). Right after drawing it does:

    0326: iget-boolean v1, v15, Lawkh;.G:Z       // CommentRenderer field 54
    0328: if-eqz v1, 0359                        // G false -> skip the next block
    032a..: setContentDescription(R.string 0x7f1303c6)
            x.setOnClickListener(new Laatw(...))  // Laatw.onClick starts ImageViewerActivity

so the photo is drawn, but with G unset nothing is tappable. The proxy did not send field 54.
`Lawkh.G` is read nowhere else in the client.

WHAT THIS CHANGES
-----------------
The 2-unit `if-eqz v1, +0x31` becomes two `nop`s, so the content description and the click
listener are attached for every comment image regardless of what the proxy sends. Same length,
no other instruction moves. The proxy also sends field 54 = true now (YoutubeiResponses), so
either side alone is enough; the pair is belt and braces.

The viewer (`ImageViewerActivity`, `Laatw.onClick`) is stock: close button, the image, comment
text, author + age, like / dislike and the reply count.

Usage: patch_comment_image_click.py input.apk output-unsigned.apk
then:  zipalign -f -p 4 ... ; apksigner sign --ks debug.keystore ...
"""
import hashlib
import re
import struct
import sys
import zipfile
import zlib

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_comment_image_click.py input.apk output-unsigned.apk")
src, dst = sys.argv[1:]


def h(s):
    return bytes.fromhex(s.replace(" ", "").replace("|", ""))


# iget-boolean v1, v15, Lawkh;.G:Z (field@7941) | if-eqz v1, +0x31 | iget-object v1, v6, Laaui;.x
# (the FrameLayout the click listener is set on). The field index is dex specific, so the
# match is the whole 12-byte run and must be unique.
BEFORE = h("55f1 4179|3801 3100|5461 8406")
AFTER = h("55f1 4179|0000 0000|5461 8406")
assert len(BEFORE) == len(AFTER) == 12


def fix_dex_header(b):
    b[12:32] = hashlib.sha1(bytes(b[32:])).digest()
    struct.pack_into("<I", b, 8, zlib.adler32(bytes(b[12:])) & 0xFFFFFFFF)


def patch_dex(data):
    before = [m.start() for m in re.finditer(re.escape(BEFORE), data)]
    after = [m.start() for m in re.finditer(re.escape(AFTER), data)]
    if after and not before:
        return data, "already patched"
    if len(before) != 1:
        return None, None
    b = bytearray(data)
    b[before[0]:before[0] + len(BEFORE)] = AFTER
    fix_dex_header(b)
    return bytes(b), "patched at 0x%x" % before[0]


with zipfile.ZipFile(src) as zin:
    dex_names = [n for n in zin.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
    new_dex, report = {}, []
    for n in dex_names:
        out, msg = patch_dex(zin.read(n))
        if out is not None:
            new_dex[n] = out
            report.append("%s: %s" % (n, msg))
    if len(report) != 1:
        raise SystemExit("expected exactly one dex with the image click gate, found %d" % len(report))
    with zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            payload = new_dex.get(info.filename)
            if payload is None:
                payload = zin.read(info.filename)
            zout.writestr(info, payload, compress_type=info.compress_type)

print("dex:", "; ".join(report))
print("comment photos/GIFs now always get their tap listener (opens ImageViewerActivity)")

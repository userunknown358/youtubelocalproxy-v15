#!/usr/bin/env python3
"""16.40.36 client: line up the comment like / dislike / reply row (comment_action_toolbar).

Usage: patch_comment_toolbar_16_40.py in.apk out_unsigned.apk   (then zipalign -p 4 + apksigner)

Edits four dimen values in resources.arsc in place (same size). Old values are checked first.
  comment_dislike_button_top_padding  6dp -> 2dp   (dislike icon was 4dp lower than like)
  comment_button_top_padding          5dp -> 2dp   (reply icon was 3dp lower than like)
  comment_dislike_button_padding_left 8dp -> 1dp   (like->dislike gap was ~7dp too wide;
                                                    the reply icon follows the dislike)
  comment_toolbar_text_top_padding    4dp -> 3dp   (counts were ~1dp below the icons)
comment_button_top_padding is also read by comment_action_toolbar_with_labels (not used by the
proxy's comments). The old META-INF signature files are dropped, so the APK must be re-signed.
"""
import struct, sys, zipfile

PATCHES = {  # name -> (offset of the 4-byte value in resources.arsc, old dp, new dp)
    'comment_dislike_button_top_padding': (0x895238, 6, 2),
    'comment_button_top_padding': (0x895008, 5, 2),
    'comment_dislike_button_padding_left': (0x8951B8, 8, 1),
    'comment_toolbar_text_top_padding': (0x895758, 4, 3),
}
def dp(v): return (v << 8) | 1   # 23p0 mantissa, radix 0, unit dp

src, dst = sys.argv[1], sys.argv[2]
zin = zipfile.ZipFile(src)
arsc = bytearray(zin.read('resources.arsc'))
for name, (off, old, new) in PATCHES.items():
    cur = struct.unpack_from('<I', arsc, off)[0]
    if cur != dp(old):
        sys.exit('%s: expected %#x at %#x, found %#x (a different APK?)' % (name, dp(old), off, cur))
    struct.pack_into('<I', arsc, off, dp(new))
zout = zipfile.ZipFile(dst, 'w')
for info in zin.infolist():
    n = info.filename
    if n.startswith('META-INF/') and n.rsplit('.', 1)[-1] in ('SF', 'RSA', 'DSA', 'EC', 'MF'):
        continue
    data = bytes(arsc) if n == 'resources.arsc' else zin.read(n)
    zi = zipfile.ZipInfo(n, info.date_time); zi.compress_type = info.compress_type
    zi.external_attr = info.external_attr
    zout.writestr(zi, data)
zout.close()
print('patched', len(PATCHES), 'dimens')

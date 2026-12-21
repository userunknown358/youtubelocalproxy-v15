#!/usr/bin/env python3
"""Give the collapsed comments preview its own avatar mode and its own dimensions.

WHY
---
The comments_header presenter (`Laatm.a(Lbgjz;I;CharSequence;OnClickListener)V` in the
15.33.34 Vanced dex) sizes and positions the simplebox avatar at BIND TIME from the style
(`mode`) the proxy sends in commentSimpleboxRenderer field 12. Raw 2 -> mode 3 is the REPLY
mode: avatar = `reply_avatar_size`, left/start margin = `reply_layout_margin_left`. The
preview used raw 2, so it was positioned by the same two dimensions as the replies box, and
every earlier XML-only "left edge"/margin patch was overwritten at runtime by those values.

WHAT THIS CHANGES
-----------------
Raw 3 -> mode 4 is the "backstage" branch (backstage_avatar_size + backstage margins). The
proxy never sends raw 3, so that branch is free. This script re-points it, in place and
without changing any instruction length, so that mode 4 reads PREVIEW-OWNED dimensions:

    avatar width/height   simplebox_av_size  = 24dp   (was reply_avatar_size / backstage_avatar_size)
    avatar start/left     simplebox_av_left  = PREVIEW_LEFT_DP (0dp, far left; was 16dp; was reply_layout_margin_left)
    container top         simplebox_margin_top        (0dp after header compaction)
    container bottom      simplebox_margin_bottom     (already preview-owned, 8dp)

`simplebox_av_size` / `simplebox_av_left` do not exist in the stock resources. They are
created by repurposing two apktool placeholder entries (`APKTOOL_DUMMY_e06`, `APKTOOL_DUMMY_e19`:
bool/false, default config only, referenced by nothing) and renaming their keys in place to
same-length names. Nothing in this script touches visibility: the binder still makes the
avatar, text and container VISIBLE exactly as before, and the layout XML is not modified.

The REPLY mode (raw 2) is not re-pointed, so the replies panel box keeps using
reply_avatar_size / reply_layout_margin_left on their own. Because the preview no longer reads
reply_layout_margin_left, the earlier 16dp preview hack on it is undone here: it is restored to
the stock 32dp (0x7f070cfa), which puts the reply box and replies avatars 32dp in and their text
at 72dp, under the parent comment's text. Only 16dp values are changed; 32dp is left as is.

The proxy must send style 3 for the preview (YoutubeiResponses.PREVIEW_SIMPLEBOX_STYLE).

Usage: patch_comments_preview_own_mode.py input.apk output-unsigned.apk
then:  zipalign -f -p 4 ... ; apksigner sign --ks debug.keystore ...
"""
import hashlib
import re
import struct
import sys
import zipfile
import zlib

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_comments_preview_own_mode.py input.apk output-unsigned.apk")
src, dst = sys.argv[1:]


def h(s):
    return bytes.fromhex(s.replace(" ", "").replace("|", ""))


# --- dex: Laatm.a(Lbgjz;ILjava/lang/CharSequence;Landroid/view/View$OnClickListener;)V, mode 4 branch.
# Three "getResources().getDimensionPixelSize(const)" sequences; offsets are searched, not fixed.
GET_RES = "549b 9e05|6e10 9992 0b00|0c0b|"
BEFORE = h(
    GET_RES + "1400 1401 077f|6e20 8093 0b00|0a00|"      # v0 = backstage_avatar_size
    + GET_RES + "1402 1901 077f|6e20 8093 2b00|0a02|"    # v2 = backstage_simple_box_margin_top
    + GET_RES + "1403 1801 077f|6e20 8093 3b00|0a03|"    # v3 = backstage_simple_box_margin_bottom
    + "281b"                                              # goto join
)
AFTER = h(
    GET_RES + "1400 060e 077f|6e20 8093 0b00|0a00|"      # v0 = simplebox_av_size   (0x7f070e06)
    + GET_RES + "1401 190e 077f|6e20 8093 1b00|0a01|"    # v1 = simplebox_av_left   (0x7f070e19)
    + GET_RES + "1403 040e 077f|6e20 8093 3b00|0a03|"    # v3 = simplebox_margin_bottom (0x7f070e04)
    + "281b"
)
assert len(BEFORE) == len(AFTER) == 80


def fix_dex_header(b):
    b[12:32] = hashlib.sha1(bytes(b[32:])).digest()
    struct.pack_into("<I", b, 8, zlib.adler32(bytes(b[12:])) & 0xFFFFFFFF)


def patch_dex(name, data):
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


# --- resources.arsc: repurpose two apktool placeholder dimens -------------------------------
PREVIEW_LEFT_DP = 0   # start margin of the preview avatar: 0 = flush with the left screen edge (was 16)
DIMEN_TYPE_ID = 7
NEW = {  # entry index -> (old key, new key (same length), dimension value as complex dp)
    0x0E06: ("APKTOOL_DUMMY_e06", "simplebox_av_size", 24 << 8 | 0x01),
    0x0E19: ("APKTOOL_DUMMY_e19", "simplebox_av_left", PREVIEW_LEFT_DP << 8 | 0x01),
}


def patch_arsc(data):
    buf = bytearray(data)
    off = 12
    _, _, sz = struct.unpack_from("<HHI", buf, off)
    off += sz                                   # skip global string pool
    pkg = off
    _, hs, pkg_size = struct.unpack_from("<HHI", buf, pkg)
    key_off = struct.unpack_from("<I", buf, pkg + 8 + 4 + 256 + 8)[0]
    kp = pkg + key_off
    count, _styles, flags, sstart, _ = struct.unpack_from("<IIIII", buf, kp + 8)
    khs = struct.unpack_from("<H", buf, kp + 2)[0]
    if not flags & 0x100:
        raise SystemExit("key pool is not UTF-8; unexpected resources.arsc layout")
    offs = struct.unpack_from("<%dI" % count, buf, kp + khs)

    def key_pos(i):
        q = kp + sstart + offs[i]
        for _ in range(2):                      # utf16 length, utf8 length (both < 0x80 here)
            q += 2 if buf[q] & 0x80 else 1
        return q

    def key_name(i):
        q = key_pos(i)
        e = buf.index(0, q)
        return bytes(buf[q:e]).decode("utf-8")

    # default-config dimen chunk is the one with the most entries present
    p = pkg + hs
    chunks = []
    while p < pkg + pkg_size:
        t, ch, cs = struct.unpack_from("<HHI", buf, p)
        if t == 0x0201:
            tid, _f, _r, ec, es = struct.unpack_from("<BBHII", buf, p + 8)
            if tid == DIMEN_TYPE_ID:
                chunks.append((p, ch, ec, es))
        p += cs
    if not chunks:
        raise SystemExit("dimen type chunks not found")
    default = chunks[0]
    report = []
    for idx, (old, new, value) in NEW.items():
        for c in chunks[1:]:
            cp, ch, ec, es = c
            if idx < ec and struct.unpack_from("<I", buf, cp + ch + 4 * idx)[0] != 0xFFFFFFFF:
                raise SystemExit("0x%x exists in a non-default config; refusing" % idx)
        cp, ch, ec, es = default
        eo = struct.unpack_from("<I", buf, cp + ch + 4 * idx)[0]
        if eo == 0xFFFFFFFF:
            raise SystemExit("0x%x has no entry in the default config" % idx)
        epos = cp + es + eo
        _esz, eflags, kidx = struct.unpack_from("<HHI", buf, epos)
        name = key_name(kidx)
        if eflags & 1:
            raise SystemExit("0x%x is a complex entry" % idx)
        _vs, _r0, dtype, dval = struct.unpack_from("<HBBI", buf, epos + 8)
        if name == new and dtype == 0x05 and dval == value:
            report.append("0x7f07%04x %s already %s" % (idx, new, hex(value)))
            continue
        if name == new and dtype == 0x05:      # already converted with another value: just set the new one
            struct.pack_into("<I", buf, epos + 12, value)
            report.append("0x7f07%04x %s = %ddp (updated)" % (idx, new, value >> 8))
            continue
        if name != old or dtype != 0x12 or dval != 0:
            raise SystemExit("0x%x is not the expected placeholder (%s, type %x)" % (idx, name, dtype))
        # the key string must belong to this entry alone
        users = 0
        for (cp2, ch2, ec2, es2) in chunks:
            for o in struct.unpack_from("<%dI" % ec2, buf, cp2 + ch2):
                if o != 0xFFFFFFFF and struct.unpack_from("<I", buf, cp2 + es2 + o + 4)[0] == kidx:
                    users += 1
        if users != 1:
            raise SystemExit("key %s is shared by %d entries" % (old, users))
        q = key_pos(kidx)
        assert len(new) == len(old)
        buf[q:q + len(new)] = new.encode("ascii")
        struct.pack_into("<HBBI", buf, epos + 8, 8, 0, 0x05, value)
        report.append("0x7f07%04x %s = %ddp" % (idx, new, value >> 8))
    # restore reply_layout_margin_left (0x7f070cfa) 16dp -> stock 32dp, every config that defines it
    RIDX, OLD16, NEW32 = 0x0CFA, 0x00001001, 0x00002001
    restored = 0
    already = 0
    for (cp, ch, ec, es) in chunks:
        if RIDX >= ec:
            continue
        eo = struct.unpack_from("<I", buf, cp + ch + 4 * RIDX)[0]
        if eo == 0xFFFFFFFF:
            continue
        pos = cp + es + eo + 8
        _vs, _r0, dtype, dval = struct.unpack_from("<HBBI", buf, pos)
        if dtype == 0x05 and dval == OLD16:
            struct.pack_into("<I", buf, pos + 4, NEW32)
            restored += 1
        elif dtype == 0x05 and dval == NEW32:
            already += 1
    if restored + already == 0:
        raise SystemExit("reply_layout_margin_left not found")
    report.append("reply_layout_margin_left -> 32dp (%d changed, %d already 32dp)" % (restored, already))
    return bytes(buf), report


with zipfile.ZipFile(src) as zin:
    names = zin.namelist()
    dex_names = [n for n in names if re.fullmatch(r"classes\d*\.dex", n)]
    new_dex = {}
    dex_report = []
    for n in dex_names:
        out, msg = patch_dex(n, zin.read(n))
        if out is not None:
            new_dex[n] = out
            dex_report.append("%s: %s" % (n, msg))
    if len(dex_report) != 1:
        raise SystemExit("expected exactly one dex with the mode-4 branch, found %d" % len(dex_report))
    arsc, arsc_report = patch_arsc(zin.read("resources.arsc"))
    with zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            if info.filename in new_dex:
                payload = new_dex[info.filename]
            elif info.filename == "resources.arsc":
                payload = arsc
            else:
                payload = zin.read(info.filename)
            zout.writestr(info, payload, compress_type=info.compress_type)

print("dex   :", "; ".join(dex_report))
print("arsc  :", "; ".join(arsc_report))
print("preview mode 4 now reads simplebox_av_size / simplebox_av_left / simplebox_margin_*; reply_layout_margin_left restored to 32dp")

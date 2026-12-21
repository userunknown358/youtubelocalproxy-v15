#!/usr/bin/env python3
"""Make the comments "Add a public comment/reply..." composer independent from the collapsed preview.

WHY
---
The collapsed comments preview (watch page), the "Add a public comment..." box (comments panel) and the
"Add a public reply..." box (replies panel) are all drawn by ONE layout, res/layout/comments_header.xml,
and bound by ONE presenter (`Laatm.a(Lbgjz;I;CharSequence;OnClickListener)V`, 15.33.34 classes.dex):
  * text view  @id/simplebox        (0x7f0b0de9) is shared by all three, so the preview's smaller text
    appearance (Caption 12sp, client v15) also shrank both composers;
  * the avatar size is chosen at bind time from the simplebox style (commentSimpleboxRenderer field 12):
        raw 3 (mode 4)  preview          -> simplebox_av_size / simplebox_av_left      (already its own)
        raw 2 (mode 3)  reply box        -> reply_avatar_size     (also the size of the reply ROWS)
        raw 0/1         comment composer -> comment_avatar_size   (also the size of the comment ROWS)

WHAT THIS DOES (client only; the proxy is unchanged, it already sends raw 3 / 2 / 0)
------------------------------------------------------------------------------
1. Layout: text view 0x7f0b0de9 goes back from ?textAppearanceCaption to the stock ?textAppearanceBody1.
2. Dex, same method, no length change (instructions are re-packed inside the method):
     preview  (raw 3): setTextSize(SP, PREVIEW_SP)    avatar = simplebox_av_size (untouched)
     composer (raw 0/1/2): setTextSize(SP, COMPOSER_SP)
   so the preview text and the composer text are now set separately, and a recycled view cannot keep a
   stale size from the other mode.
3. Resources: two new dimens (repurposed apktool placeholders, renamed in place):
     simplebox_av_cmnt = COMMENT_COMPOSER_AVATAR_DP   avatar of "Add a public comment..."
     simplebox_av_rply = REPLY_COMPOSER_AVATAR_DP     avatar of "Add a public reply..."
   The binder reads these instead of comment_avatar_size / reply_avatar_size, so the composer avatars no
   longer move with the comment / reply ROW avatars, and never with the preview (simplebox_av_size).
   The reply box also gets its own left offset, simplebox_lf_rply = REPLY_COMPOSER_LEFT_DP, so its text lines
   up under the parent comment's text as in the reference. comment_layout_margin_left / reply_layout_margin_left
   (rows) are NOT touched.

TUNING: edit the four constants below and rerun on the SAME input APK (v17).
Usage: patch_comments_composer_separate.py input.apk output-unsigned.apk
then:  zipalign -f -p 4 ... ; apksigner sign --ks debug.keystore --ks-pass pass:android ...
"""
import hashlib
import re
import struct
import sys
import zipfile
import zlib

# ----------------------------- tunables --------------------------------------------------------
PREVIEW_SP = 12.0                # text of the collapsed preview line (was Caption 12sp)
COMPOSER_SP = 14.0               # text of "Add a public comment..." / "Add a public reply..." (stock Body1)
COMMENT_COMPOSER_AVATAR_DP = 40  # avatar next to "Add a public comment..." (was comment_avatar_size 40dp)
REPLY_COMPOSER_AVATAR_DP = 24    # avatar next to "Add a public reply..."   (was reply_avatar_size 24dp)
REPLY_COMPOSER_LEFT_DP = 36      # left offset of the reply box avatar; 36 + 24 + 12 (avatar gap) = text at 72dp, under the parent text
REPLY_VMARGIN_MULT = 3           # reply box top margin = this x simplebox_margin_top (4dp) -> 12dp; bottom = same value.
                                 # With the 32dp text row that gives a 56dp band, ~16dp above/below the 24dp avatar (reference 82356)
# -----------------------------------------------------------------------------------------------

if len(sys.argv) != 3:
    raise SystemExit("usage: patch_comments_composer_separate.py input.apk output-unsigned.apk")
src, dst = sys.argv[1:]

LAYOUT = "res/layout/comments_header.xml"
SIMPLEBOX_TEXT_ID = 0x7F0B0DE9
ATTR_TEXT_APPEARANCE = 0x01010034
ATTR_ID = 0x010100D0
CAPTION, BODY1 = 0x7F0405A9, 0x7F0405A4

# new dimens: entry index -> (placeholder key, new key (same length), dp)
NEW_DIMENS = {
    0x0E1B: ("APKTOOL_DUMMY_e1b", "simplebox_av_cmnt", COMMENT_COMPOSER_AVATAR_DP),
    0x0E1F: ("APKTOOL_DUMMY_e1f", "simplebox_av_rply", REPLY_COMPOSER_AVATAR_DP),
    0x0E20: ("APKTOOL_DUMMY_e20", "simplebox_lf_rply", REPLY_COMPOSER_LEFT_DP),
}
ID_CMNT, ID_RPLY, ID_RPLY_LEFT = 0x7F070E1B, 0x7F070E1F, 0x7F070E20

ORIG_HEX = "54949e056e10999204000c0614056502077f6e20809356000a001405ba02077f6e20809356000a011405050e077f6e20809356000a021405040e077f6e20809356000a031a057a9f12076e309a9254070c041a05538412177230fa9254070a080000000000000000d80b0bff12341225325b2d00324b030028431400060e077f6e20809306000a001401190e077f6e20809316000a01000000000000000039080f00549ba305150600ff6e205b9a6b00549baf0512f66e20e59d6b00549ba40512066e20889a6b00281b549b9e056e1099920b000c0b1400f80c077f6e2080930b000a00549b9e056e1099920b000c0b1401fa0c077f6e2080931b000a01"
ORIG = bytes.fromhex(ORIG_HEX)           # units 0x00..0x7e of Laatm.a(Lbgjz;ILjava/lang/CharSequence;OnClickListener)V
assert len(ORIG) == 0x7F * 2

SET_TEXT_SIZE = 0x9DE8                   # method@9de8 = TextView.setTextSize(IF)V in classes.dex
FIELD_TEXT = 0x05AF                      # field@05af  = Laatm.r : TextView  (@id/simplebox)
GET_DIM_PX = 0x9380                      # Resources.getDimensionPixelSize(I)I


def u(*units):
    return b"".join(struct.pack("<H", x) for x in units)


def const_high16(reg, sp):
    bits = struct.unpack("<I", struct.pack("<f", float(sp)))[0]
    if bits & 0xFFFF:
        raise SystemExit("%s sp cannot be encoded as const/high16 (use whole or half sp values)" % sp)
    return u(0x15 | (reg << 8), bits >> 16)


def text_size_block(sp):
    """8 code units: v11 = this.r; v6 = 2 (SP); v7 = sp; v11.setTextSize(v6, v7)."""
    b = bytes([0x54, 0x9B]) + struct.pack("<H", FIELD_TEXT)      # iget-object v11, v9, Laatm.r
    b += u(0x12 | (0x26 << 8))                                   # const/4 v6, #2
    b += const_high16(7, sp)                                      # const/high16 v7, #sp
    b += bytes([0x6E, 0x30]) + struct.pack("<H", SET_TEXT_SIZE) + u(0x076B)  # invoke-virtual {v11,v6,v7}
    assert len(b) == 16
    return b


def const_id(reg, rid):
    return bytes([0x14, reg]) + struct.pack("<I", rid)


def invoke_res(c, d):                     # invoke-virtual {vC, vD}, Resources.getDimensionPixelSize
    return bytes([0x6E, 0x20]) + struct.pack("<H", GET_DIM_PX) + u((d << 4) | c)


def build_new():
    n = bytearray(ORIG)

    def put(unit, data):
        n[unit * 2:unit * 2 + len(data)] = data

    # (a) default (raw 0/1) avatar: comment_avatar_size -> own dimen   (const v5 at unit 6)
    put(0x06, const_id(5, ID_CMNT))
    # (b) re-pack 0x34..0x4a (23 units) up by 4 over the two nop groups -> 8 free units at 0x47..0x4e
    seg = ORIG[0x34 * 2:0x4B * 2]
    put(0x30, seg)
    put(0x34, u(0x5B32, 0x0031))          # if-eq v11,v5 -> reply branch at 0x65   (0x34 + 0x31)
    #       0x36: if-eq v11,v4 -> 0x39 (preview)  : offset 3, unchanged bytes
    put(0x38, u(0x28 | (0x3F << 8)))           # goto 0x77  (default mode -> composer text-size block)
    # (c) preview text size in the freed units (preview path only)
    put(0x47, text_size_block(PREVIEW_SP))
    # (d) reply branch: reuse v6 (Resources) instead of re-fetching it, then the shared composer block
    reply = const_id(0, ID_RPLY) + invoke_res(6, 0) + u(0x000A) \
        + const_id(1, ID_RPLY_LEFT) + invoke_res(6, 1) + u(0x010A)
    assert len(reply) == 14 * 2
    # reply box vertical margins: v2 = top x MULT, v3 = v2   (px arithmetic, 3 units + 1 nop)
    vm = u(0x02DA, (REPLY_VMARGIN_MULT << 8) | 0x02) + u(0x2301) + u(0x0000)
    block = text_size_block(COMPOSER_SP)
    put(0x65, reply + vm + block)
    assert len(n) == len(ORIG)
    return bytes(n)


NEW = build_new()


def fix_dex_header(b):
    b[12:32] = hashlib.sha1(bytes(b[32:])).digest()
    struct.pack_into("<I", b, 8, zlib.adler32(bytes(b[12:])) & 0xFFFFFFFF)


def patch_dex(data):
    before = [m.start() for m in re.finditer(re.escape(ORIG), data)]
    after = [m.start() for m in re.finditer(re.escape(NEW), data)]
    if len(before) == 1 and not after:
        b = bytearray(data)
        b[before[0]:before[0] + len(ORIG)] = NEW
        fix_dex_header(b)
        return bytes(b), "patched at 0x%x" % before[0]
    if len(after) == 1 and not before:
        return data, "already patched"
    return None, None


# ------------------------------------------------------------------------------------------------
# binary XML: put @id/simplebox (0x7f0b0de9) back to ?textAppearanceBody1
def patch_layout(data):
    b = bytearray(data)
    if struct.unpack_from("<H", b, 0)[0] != 0x0003:
        raise SystemExit("layout is not binary XML")
    off = 8
    resmap = None
    pos_text = None
    cur_elem = None
    while off < len(b):
        typ, hs, size = struct.unpack_from("<HHI", b, off)
        if typ == 0x0180:
            n = (size - hs) // 4
            resmap = struct.unpack_from("<%dI" % n, b, off + hs)
        elif typ == 0x0102:
            ext = off + 16
            _ns, _name, astart, asize, acount = struct.unpack_from("<IIHHH", b, ext)
            attrs = ext + astart
            found_id = None
            text_pos = None
            for i in range(acount):
                a = attrs + i * asize
                _ans, aname, _raw, _sz, _r0, dtype, adata = struct.unpack_from("<IIIHBBI", b, a)
                rid = resmap[aname] if resmap and aname < len(resmap) else 0
                if rid == ATTR_ID:
                    found_id = adata
                elif rid == ATTR_TEXT_APPEARANCE:
                    text_pos = (a + 16, adata)
            if found_id == SIMPLEBOX_TEXT_ID:
                if text_pos is None:
                    raise SystemExit("simplebox text view has no textAppearance attribute")
                pos_text = text_pos
        off += size
    if pos_text is None:
        raise SystemExit("@id/simplebox element not found in comments_header.xml")
    pos, val = pos_text
    if val == BODY1:
        return bytes(b), "already ?textAppearanceBody1"
    if val != CAPTION:
        raise SystemExit("unexpected textAppearance 0x%08x on @id/simplebox" % val)
    struct.pack_into("<I", b, pos, BODY1)
    return bytes(b), "@id/simplebox: ?textAppearanceCaption -> ?textAppearanceBody1"


# ------------------------------------------------------------------------------------------------
# resources.arsc: two new dimens from apktool placeholders
def patch_arsc(data, other_blobs):
    buf = bytearray(data)
    off = 12
    _, _, sz = struct.unpack_from("<HHI", buf, off)
    off += sz
    pkg = off
    _, hs, pkg_size = struct.unpack_from("<HHI", buf, pkg)
    key_off = struct.unpack_from("<I", buf, pkg + 8 + 4 + 256 + 8)[0]
    kp = pkg + key_off
    count, _styles, flags, sstart, _ = struct.unpack_from("<IIIII", buf, kp + 8)
    khs = struct.unpack_from("<H", buf, kp + 2)[0]
    if not flags & 0x100:
        raise SystemExit("key pool is not UTF-8")
    offs = struct.unpack_from("<%dI" % count, buf, kp + khs)

    def key_pos(i):
        q = kp + sstart + offs[i]
        for _ in range(2):
            q += 2 if buf[q] & 0x80 else 1
        return q

    def key_name(i):
        q = key_pos(i)
        return bytes(buf[q:buf.index(0, q)]).decode("utf-8")

    names = {key_name(i): i for i in range(count)}
    p = pkg + hs
    chunks, all_types = [], []
    while p < pkg + pkg_size:
        t, ch, cs = struct.unpack_from("<HHI", buf, p)
        if t == 0x0201:
            tid, _f, _r, ec, es = struct.unpack_from("<BBHII", buf, p + 8)
            all_types.append((p, ch, ec, es))
            if tid == 7:
                chunks.append((p, ch, ec, es))
        p += cs
    default = chunks[0]
    report = []
    for idx, (old, new, dp) in NEW_DIMENS.items():
        value = (dp << 8) | 0x01
        rid = 0x7F070000 | idx
        # nothing may reference the placeholder id
        pat = struct.pack("<I", rid)
        for name, blob in other_blobs.items():
            if pat in blob:
                raise SystemExit("0x%08x is referenced by %s; refusing" % (rid, name))
        for (cp, ch, ec, es) in chunks[1:]:
            if idx < ec and struct.unpack_from("<I", buf, cp + ch + 4 * idx)[0] != 0xFFFFFFFF:
                raise SystemExit("0x%x exists in a non-default config; refusing" % idx)
        cp, ch, ec, es = default
        eo = struct.unpack_from("<I", buf, cp + ch + 4 * idx)[0]
        if eo == 0xFFFFFFFF:
            raise SystemExit("0x%x has no default entry" % idx)
        epos = cp + es + eo
        _esz, eflags, kidx = struct.unpack_from("<HHI", buf, epos)
        name = key_name(kidx)
        if eflags & 1:
            raise SystemExit("0x%x is a complex entry" % idx)
        _vs, _r0, dtype, dval = struct.unpack_from("<HBBI", buf, epos + 8)
        if name == new and dtype == 0x05 and dval == value:
            report.append("%s already %ddp" % (new, dp))
            continue
        if name == new and dtype == 0x05:
            struct.pack_into("<I", buf, epos + 12, value)        # re-tune an existing patched entry
            report.append("%s re-set to %ddp" % (new, dp))
            continue
        if name != old or dtype != 0x12 or dval != 0:
            raise SystemExit("0x%x is not the expected placeholder (%s)" % (idx, name))
        users = 0
        for (cp2, ch2, ec2, es2) in all_types:
            for o in struct.unpack_from("<%dI" % ec2, buf, cp2 + ch2):
                if o != 0xFFFFFFFF and struct.unpack_from("<I", buf, cp2 + es2 + o + 4)[0] == kidx:
                    users += 1
        if users != 1:
            raise SystemExit("key %s is shared by %d entries" % (old, users))
        if new in names:
            raise SystemExit("key %s already exists" % new)
        assert len(new) == len(old)
        q = key_pos(kidx)
        buf[q:q + len(new)] = new.encode("ascii")
        struct.pack_into("<HBBI", buf, epos + 8, 8, 0, 0x05, value)
        report.append("0x%08x %s = %ddp" % (rid, new, dp))
    return bytes(buf), report


with zipfile.ZipFile(src) as zin:
    names = zin.namelist()
    dex_names = [n for n in names if re.fullmatch(r"classes\d*\.dex", n)]
    new_dex, dex_report = {}, []
    for n in dex_names:
        out, msg = patch_dex(zin.read(n))
        if out is not None:
            new_dex[n] = out
            dex_report.append("%s: %s" % (n, msg))
    if len(dex_report) != 1:
        raise SystemExit("expected exactly one dex containing the binder, found %d (input must be v17)" % len(dex_report))
    layout, layout_msg = patch_layout(zin.read(LAYOUT))
    blobs = {n: zin.read(n) for n in names
             if n.endswith(".dex") or (n.startswith("res/") and n.endswith(".xml")) or n == "AndroidManifest.xml"}
    arsc, arsc_report = patch_arsc(zin.read("resources.arsc"), blobs)
    with zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            if info.filename in new_dex:
                payload = new_dex[info.filename]
            elif info.filename == LAYOUT:
                payload = layout
            elif info.filename == "resources.arsc":
                payload = arsc
            else:
                payload = zin.read(info.filename)
            zout.writestr(info, payload, compress_type=info.compress_type)

print("dex    :", "; ".join(dex_report))
print("layout :", layout_msg)
print("arsc   :", "; ".join(arsc_report))
print("reply-box left %ddp, vertical margins %dx simplebox_margin_top" % (REPLY_COMPOSER_LEFT_DP, REPLY_VMARGIN_MULT))
print("preview %.1fsp | composer %.1fsp | comment-composer avatar %ddp | reply-composer avatar %ddp"
      % (PREVIEW_SP, COMPOSER_SP, COMMENT_COMPOSER_AVATAR_DP, REPLY_COMPOSER_AVATAR_DP))

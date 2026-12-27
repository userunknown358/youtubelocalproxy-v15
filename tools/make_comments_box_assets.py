#!/usr/bin/env python3
"""Builds comments_box.bin / comments_box_templates.bin from the captured zero_state assets
(the former "elements5s92g1" style: title with grey count beside it, 92% text).
All edits are fixed size, so protobuf lengths do not change."""
import os, struct
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app/src/main/assets')
e = bytearray(open(A + '/zero_state.bin', 'rb').read())
t = bytearray(open(A + '/zero_state_templates.bin', 'rb').read())

# Text style table: 14 entries. Sizes below 16 sp become 16 sp, then everything x0.92.
STYLES = [(1090,14),(1139,12),(1188,14),(1236,14),(1285,20),(1334,12),(1383,14),
          (1433,14),(1482,12),(1532,24),(1582,10),(1632,14),(1682,16),(1731,20)]
for off, size in STYLES:
    assert e[off-1] == 0x15 and struct.unpack_from('<f', e, off)[0] == size, off
    struct.pack_into('<f', e, off, round(max(size, 16) * 0.92 * 2) / 2)

# Text colours: the element cannot follow the app theme, and near-white (F1F1F1) is invisible on
# light. One mid grey reads on both. ARGB varints under tag 0x18, always 5 bytes.
def colour(argb, tag=0x18):
    out = bytearray([tag])
    while argb > 0x7f:
        out.append(argb & 0x7f | 0x80)
        argb >>= 7
    out.append(argb)
    return bytes(out)
for old in (0xFFF1F1F1, 0xFFAAAAAA):
    assert colour(old) in e
    e = e.replace(colour(old), colour(0xFF858585))
    # The element also carries a dark theme colour table (entries {1: id, 2: ARGB}, tag 0x10),
    # which wins over the inline colour. Without this "Comments" stays F1F1F1 on light.
    assert colour(old, 0x10) in e
    e = e.replace(colour(old, 0x10), colour(0xFF858585, 0x10))

# The theme table is cached by name, and zero_state.bin uses the same name: give ours its own.
THEME = b'theme|6bb7a6b847edbf43'
assert e.count(THEME) == 2
e = e.replace(THEME, b'theme|6bb7a6b847edbf44')

# Template: row direction (title, count side by side) and spacing floats.
assert t[218] == 3
t[218] = 1
for off, old, new in ((1053, 8.0, 4.0), (1066, 48.0, 12.0), (1517, 8.0, 12.0)):
    assert struct.unpack_from('<f', t, off)[0] == old, off
    struct.pack_into('<f', t, off, new)

# The client caches templates by name: change the hash whenever any byte above changes.
OLD, NEW = b'eda2fd638965373e', b'eda2fd638965373a'
assert e.count(OLD) == 2 and t.count(OLD) == 1
open(A + '/comments_box.bin', 'wb').write(bytes(e).replace(OLD, NEW))
open(A + '/comments_box_templates.bin', 'wb').write(bytes(t).replace(OLD, NEW))

# "No comments yet": the same colour fix, into copies so the captured files stay as this script's input.
z = bytes(open(A + '/zero_state.bin', 'rb').read())
for tag in (0x18, 0x10):
    for old in (0xFFF1F1F1, 0xFFAAAAAA):
        z = z.replace(colour(old, tag), colour(0xFF858585, tag))
assert z.count(THEME) == 2
# v144: fresh theme and template names. ...bf45 / ...3739 were names of earlier trial layouts that the
# client may still have cached, so it drew those instead of this stacked, centred layout.
z = z.replace(THEME, b'theme|6bb7a6b847edc9e1')
# v147: the element also carries an entity key and a decimal template id that are the same in the
# comments box. Opening the empty comments panel, closing it and scrolling away and back made the
# client rebuild the box from the empty state's template, so the empty state gets its own.
import base64
KEY_OLD = base64.b64encode(b'\x12\x0bVDukePZi7S8 }(\x01').rstrip(b'=')  # the '=' is sent as %3D
KEY_NEW = base64.b64encode(b'\x12\x0bXDukePZi7S8 }(\x01').rstrip(b'=')
assert z.count(KEY_OLD) == 2 and len(KEY_OLD) == len(KEY_NEW)
z = z.replace(KEY_OLD, KEY_NEW)
assert z.count(b'1797111150785374152') == 1
z = z.replace(b'1797111150785374152', b'1797111150785374153')
# v148: the element header (field 5: {1: 13, 2: 6075, 3: 1, 4: {1: 64-bit id, ...}}) is also the same
# in the box and is not in the template, so it is the element's own identity: change its instance
# number and 64-bit id for the empty state (same lengths).
assert z[:12] == bytes.fromhex('2a1c080d10bb2f180122130 8'.replace(' ', '')) and z[12:20] == bytes.fromhex('ea908fdee8ce9803')
z = z[:5] + b'\xbc' + z[6:12] + b'\xeb' + z[13:]
for src, data in (('zero_state_grey.bin', z),
                  ('zero_state_grey_templates.bin', open(A + '/zero_state_templates.bin', 'rb').read())):
    assert OLD in data
    # v145: also its own base name, so the client cannot share a template between this empty state
    # and the comments box (v144 only changed the hash and the box then drew the stacked layout).
    data = data.replace(b'comment_zero_state.eml-fe|' + OLD, b'comment_zero_stat2.eml-fe|eda2fd6389653c71')
    # v146: the template's component ids are shared with the comments box template; the client
    # rebuilt the box from the empty state's template after a scroll away and back (same length).
    data = data.replace(b'id.ui.comment_zero_state', b'id.ui.comment_zero_stat2')
    open(A + '/' + src, 'wb').write(data)

# Dark theme (Settings > Layout > "Light comments text"): light grey "Comments", darker grey count.
# Built from zero_state.bin, where the title (F1F1F1) and second text (AAAAAA) still differ;
# comments_box.bin has both as 858585. Own theme and template names, as the client caches by name.
source = open(A + '/zero_state.bin', 'rb').read()
light = bytearray(open(A + '/comments_box.bin', 'rb').read())
assert len(source) == len(light)
for tag in (0x18, 0x10):
    for old, new in ((0xFFF1F1F1, 0xFFE1E1E1), (0xFFAAAAAA, 0xFF858585)):
        want, at, found = colour(old, tag), 0, 0
        while (at := source.find(want, at)) >= 0:
            light[at:at + len(want)] = colour(new, tag)
            at, found = at + len(want), found + 1
        assert found, hex(old)
BOX_THEME = b'theme|6bb7a6b847edbf44'
light = bytes(light)
assert light.count(BOX_THEME) == 2 and NEW in light
light = light.replace(BOX_THEME, b'theme|6bb7a6b847edbf48')
for name, data in (('comments_box_light.bin', light),
                   ('comments_box_light_templates.bin', open(A + '/comments_box_templates.bin', 'rb').read())):
    assert NEW in data
    open(A + '/' + name, 'wb').write(data.replace(NEW, b'eda2fd6389653736'))

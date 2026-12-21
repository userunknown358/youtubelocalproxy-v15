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

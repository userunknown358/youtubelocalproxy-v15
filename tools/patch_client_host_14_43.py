#!/usr/bin/env python3
"""
Point a stock YouTube 14.43.55 (com.google.android.youtube, classes.dex) at the local proxy.

    python3 tools/patch_client_host_14_43.py in.apk out_unsigned.apk [port]

What it changes (all in classes.dex; found by string content, not by fixed index):
  1. The PRODUCTION youtubei host. In 14.43.55 it is the first constant of an enum (obfuscated
     `zrl`): const-string "https://youtubei.googleapis.com" followed by <init>. Its
     const-string is repointed to the string that held the enum's own debug host
     "http://127.0.0.1:8787", whose text is changed to "http://127.0.0.1:<port>" (same length).
  2. The connectivity check URL "https://youtubei.googleapis.com/generate_204" (a default of
     a proto list). Its const-string is repointed to the string slot that held the unused CAMI
     sandbox host "http://cami-youtubei.sandbox.googleapis.com", rewritten to
     "http://127.0.0.1:<port>/generate_204".
  3. The host allow-list entry "youtubei.googleapis.com" (an array of Google hosts built next to
     yt3.ggpht.com / www.gstatic.com) is repointed to the existing string "127.0.0.1", so the
     app treats the proxy as one of its own hosts.

Why this way: a dex string table must stay sorted and its strings unique. Editing a string in
place to a different host puts it out of order, and the older scripts (patch_inplace.py) also
left the uleb128 length prefix at the old size, which ART reads as a string with trailing NULs.
Here both replacement strings sort into the slot they take over, lengths are rewritten, and the
dex checksum + SHA-1 are recomputed.

Output is NOT signed (META-INF signature files are dropped, entries are 4-byte aligned, .so
files 4096). Sign it yourself (apksigner with debug.keystore). The package is the stock
com.google.android.youtube, so it only installs over a build with the same signature.

Idempotent: running it on an already patched APK reports "already patched" and copies it.
Nothing here was run on a device.
"""
import hashlib
import re
import struct
import sys
import zipfile
import zlib


# ---------------------------------------------------------------- dex helpers

def uleb_read(d, o):
    r = s = 0
    while True:
        b = d[o]
        o += 1
        r |= (b & 0x7F) << s
        if b < 0x80:
            return r, o
        s += 7


def uleb_write(v):
    out = bytearray()
    while True:
        b = v & 0x7F
        v >>= 7
        if v:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


class Dex:
    def __init__(self, data):
        self.d = bytearray(data)
        self.n, self.off = struct.unpack_from('<II', self.d, 56)
        self.strs = None

    def data_offset(self, i):
        return struct.unpack_from('<I', self.d, self.off + 4 * i)[0]

    def string(self, i):
        o = self.data_offset(i)
        _, p = uleb_read(self.d, o)
        return bytes(self.d[p:self.d.index(b'\0', p)]).decode('utf-8', 'replace')

    def all_strings(self):
        if self.strs is None:
            self.strs = [self.string(i) for i in range(self.n)]
        return self.strs

    def index(self, text):
        found = [i for i, s in enumerate(self.all_strings()) if s == text]
        return found[0] if len(found) == 1 else (None if not found else found)

    def extent(self, i):
        """(start of the length prefix, end of the NUL terminator's slot = start of next data)"""
        o = self.data_offset(i)
        _, p = uleb_read(self.d, o)
        return o, self.d.index(b'\0', p) + 1

    def rewrite_string(self, i, text):
        raw = text.encode('ascii')
        o, end = self.extent(i)
        new = uleb_write(len(raw)) + raw + b'\0'
        if len(new) > end - o:
            raise ValueError('replacement for string %d is longer than the original' % i)
        self.d[o:end] = new + b'\0' * (end - o - len(new))
        self.strs = None

    def const_string_sites(self, idx):
        """Offsets of `const-string vAA, idx` (opcode 0x1a) that carry this index."""
        lo, hi = idx & 0xFF, idx >> 8
        pat = re.compile(b'\x1a.' + bytes([lo, hi]), re.S)
        return [m.start() for m in pat.finditer(bytes(self.d)) if m.start() % 2 == 0]

    def patch_tintable_image_view(self):
        """NOP out invoke-virtual calls to framework tint methods (setImageTintList, setButtonTintList, etc.) which crash on Android 4.4 (KitKat)."""
        target_names = {
            'setImageTintList', 'setButtonTintList', 'setProgressTintList',
            'setThumbTintList', 'setTrackTintList', 'setBackgroundTintList',
            'setCompoundDrawableTintList'
        }
        strs = self.all_strings()
        name_indices = {self.index(s) for s in target_names if s in strs and isinstance(self.index(s), int)}
        if not name_indices:
            return 0
        meth_off = struct.unpack_from('<I', self.d, 92)[0]
        meth_cnt = struct.unpack_from('<I', self.d, 88)[0]
        target_meth_ids = set()
        for i in range(meth_cnt):
            cls_idx, proto_idx, n_idx = struct.unpack_from('<HHI', self.d, meth_off + 8 * i)
            if n_idx in name_indices:
                target_meth_ids.add(i)

        patched = 0
        for m_id in target_meth_ids:
            m_bytes = struct.pack('<H', m_id)
            pat = re.compile(b'\x6e.' + re.escape(m_bytes), re.S)
            for match in pat.finditer(bytes(self.d)):
                offset = match.start()
                if offset % 2 == 0:
                    self.d[offset:offset+6] = b'\x00\x00\x00\x00\x00\x00'
                    patched += 1
        return patched

    def patch_gms_certificates(self):
        """NOP out Parcel.readException calls inside Ldns;->b to suppress GoogleCertificatesRslt SecurityException."""
        strs = self.all_strings()
        if 'Ldns;' not in strs or 'readException' not in strs:
            return 0
        dns_type_idx = self.index('Ldns;')
        read_exc_name_idx = self.index('readException')

        type_off = struct.unpack_from('<I', self.d, 68)[0]
        type_cnt = struct.unpack_from('<I', self.d, 64)[0]
        dns_type_id = None
        for i in range(type_cnt):
            if struct.unpack_from('<I', self.d, type_off + 4 * i)[0] == dns_type_idx:
                dns_type_id = i
                break
        if dns_type_id is None:
            return 0

        meth_off = struct.unpack_from('<I', self.d, 92)[0]
        meth_cnt = struct.unpack_from('<I', self.d, 88)[0]
        read_exc_meth_ids = set()
        for i in range(meth_cnt):
            cls_i, proto_i, name_i = struct.unpack_from('<HHI', self.d, meth_off + 8 * i)
            if name_i == read_exc_name_idx:
                read_exc_meth_ids.add(i)

        if not read_exc_meth_ids:
            return 0

        class_defs_off = struct.unpack_from('<I', self.d, 100)[0]
        class_defs_cnt = struct.unpack_from('<I', self.d, 96)[0]
        dns_def_idx = None
        for i in range(class_defs_cnt):
            if struct.unpack_from('<I', self.d, class_defs_off + 32 * i)[0] == dns_type_id:
                dns_def_idx = i
                break
        if dns_def_idx is None:
            return 0

        class_data_off = struct.unpack_from('<I', self.d, class_defs_off + 32 * dns_def_idx + 24)[0]
        if class_data_off == 0:
            return 0

        p = class_data_off
        st_num, p = uleb_read(self.d, p)
        inst_num, p = uleb_read(self.d, p)
        dir_num, p = uleb_read(self.d, p)
        vir_num, p = uleb_read(self.d, p)

        for _ in range(st_num + inst_num):
            _, p = uleb_read(self.d, p)
            _, p = uleb_read(self.d, p)

        for _ in range(dir_num):
            _, p = uleb_read(self.d, p)
            _, p = uleb_read(self.d, p)
            _, p = uleb_read(self.d, p)

        vir_code_offs = []
        for _ in range(vir_num):
            _, p = uleb_read(self.d, p)
            _, p = uleb_read(self.d, p)
            code_off, p = uleb_read(self.d, p)
            if code_off != 0:
                vir_code_offs.append(code_off)

        patched = 0
        for code_off in vir_code_offs:
            insns_sz = struct.unpack_from('<I', self.d, code_off + 12)[0]
            start = code_off + 16
            end = start + insns_sz * 2
            for p_off in range(start, end - 5, 2):
                if self.d[p_off] == 0x6e:
                    m_idx = struct.unpack_from('<H', self.d, p_off + 2)[0]
                    if m_idx in read_exc_meth_ids:
                        self.d[p_off : p_off + 6] = b'\x00\x00\x00\x00\x00\x00'
                        patched += 1
        return patched

    def fix_header(self):
        sha1 = hashlib.sha1(bytes(self.d[32:])).digest()
        self.d[12:32] = sha1
        self.d[8:12] = struct.pack('<I', zlib.adler32(bytes(self.d[12:])) & 0xFFFFFFFF)


def patch_dex(data, port):
    dx = Dex(data)
    host = 'http://127.0.0.1:%d' % port
    gen = host + '/generate_204'
    already_patched_host = dx.index('http://127.0.0.1:8787') is None

    if not already_patched_host:
        names = {
            'prod': 'https://youtubei.googleapis.com',
            'gen': 'https://youtubei.googleapis.com/generate_204',
            'bare': 'youtubei.googleapis.com',
            'dev': 'http://127.0.0.1:8787',
            'cami': 'http://cami-youtubei.sandbox.googleapis.com',
            'local': '127.0.0.1',
        }
        ix = {k: dx.index(v) for k, v in names.items()}
        if ix['prod'] is None or ix['gen'] is None:
            raise SystemExit('no youtubei host strings in this dex')
        for k, v in ix.items():
            if not isinstance(v, int):
                raise SystemExit('string %r is %s in classes.dex' % (names[k], 'missing' if v is None else 'not unique'))
        sites = {}
        for k in ('prod', 'gen', 'bare'):
            sites[k] = dx.const_string_sites(ix[k])
            if len(sites[k]) != 1:
                raise SystemExit('expected exactly one const-string of %r, found %d' % (names[k], len(sites[k])))
        # Where the string table will keep its order: the dev host and the CAMI host are
        # neighbours ("http://127..." < "http://cami..."), and both new texts sort between the
        # dev host's neighbours.
        if ix['cami'] != ix['dev'] + 1:
            raise SystemExit('dev/cami host slots are not adjacent; the sorted-slot trick does not apply')
        strings = dx.all_strings()
        before, after = strings[ix['dev'] - 1], strings[ix['cami'] + 1]
        if not (before < host < gen < after):
            raise SystemExit('replacement strings would break the string table order')

        dx.rewrite_string(ix['dev'], host)
        dx.rewrite_string(ix['cami'], gen)
        for k, target in (('prod', ix['dev']), ('gen', ix['cami']), ('bare', ix['local'])):
            o = sites[k][0]
            dx.d[o + 2:o + 4] = struct.pack('<H', target)  # 16-bit string index (const-string)
        if max(ix['dev'], ix['cami'], ix['local']) > 0xFFFF:
            raise SystemExit('string index does not fit const-string')
        # Sanity: the table must still be strictly sorted around the slots we touched.
        s = dx.all_strings()
        for i in range(ix['dev'] - 1, ix['cami'] + 2):
            assert s[i] < s[i + 1], (i, s[i], s[i + 1])

    n_nop = dx.patch_tintable_image_view() + dx.patch_gms_certificates()
    if already_patched_host and n_nop == 0:
        return None  # already patched: the dev and CAMI slots hold local texts and TintableImageView is patched

    dx.fix_header()
    return bytes(dx.d)


# ---------------------------------------------------------------- zip helpers

SIG = re.compile(r'^META-INF/[^/]+\.(SF|RSA|DSA|EC)$|^META-INF/MANIFEST\.MF$')


def rebuild(src, dst, replacements):
    """Copy src to dst without recompressing, replacing the named entries, dropping signatures."""
    zin = zipfile.ZipFile(src)
    raw = open(src, 'rb')
    out = open(dst, 'wb')
    central = []
    for info in zin.infolist():
        if SIG.match(info.filename):
            continue
        name = info.filename.encode('utf-8')
        if info.filename in replacements:
            data = replacements[info.filename]
            method = zipfile.ZIP_DEFLATED if info.compress_type == zipfile.ZIP_DEFLATED else zipfile.ZIP_STORED
            if method == zipfile.ZIP_DEFLATED:
                c = zlib.compressobj(9, zlib.DEFLATED, -15)
                payload = c.compress(data) + c.flush()
            else:
                payload = data
            crc, usize = zlib.crc32(data) & 0xFFFFFFFF, len(data)
        else:
            raw.seek(info.header_offset)
            hdr = raw.read(30)
            n, m = struct.unpack_from('<HH', hdr, 26)
            raw.seek(info.header_offset + 30 + n + m)
            payload = raw.read(info.compress_size)
            method, crc, usize = info.compress_type, info.CRC, info.file_size
        align = 0
        if method == zipfile.ZIP_STORED:
            align = 4096 if info.filename.endswith('.so') else 4
        start = out.tell() + 30 + len(name)
        pad = (-start) % align if align else 0
        flags = 0x800 if any(b > 127 for b in name) else 0
        dt = info.date_time
        dostime = (dt[3] << 11) | (dt[4] << 5) | (dt[5] // 2)
        dosdate = ((dt[0] - 1980) << 9) | (dt[1] << 5) | dt[2]
        offset = out.tell()
        out.write(struct.pack('<IHHHHHIIIHH', 0x04034B50, 20, flags, method, dostime, dosdate,
                              crc, len(payload), usize, len(name), pad))
        out.write(name)
        out.write(b'\0' * pad)
        out.write(payload)
        central.append((name, flags, method, dostime, dosdate, crc, len(payload), usize, offset, info.external_attr))
    cd_start = out.tell()
    for name, flags, method, dostime, dosdate, crc, csize, usize, offset, ext in central:
        out.write(struct.pack('<IHHHHHHIIIHHHHHII', 0x02014B50, 20, 20, flags, method, dostime, dosdate,
                              crc, csize, usize, len(name), 0, 0, 0, 0, ext, offset))
        out.write(name)
    cd_size = out.tell() - cd_start
    out.write(struct.pack('<IHHHHIIH', 0x06054B50, 0, 0, len(central), len(central), cd_size, cd_start, 0))
    out.close()
    raw.close()


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    src, dst = sys.argv[1], sys.argv[2]
    port = int(sys.argv[3]) if len(sys.argv) > 3 else 8080
    z = zipfile.ZipFile(src)
    replacements = {}
    for item in z.infolist():
        if item.filename.endswith('.dex'):
            dex_data = z.read(item.filename)
            if item.filename == 'classes.dex':
                patched = patch_dex(dex_data, port)
                if patched is not None:
                    replacements[item.filename] = patched
            else:
                dx = Dex(dex_data)
                n = dx.patch_tintable_image_view() + dx.patch_gms_certificates()
                if n > 0:
                    dx.fix_header()
                    replacements[item.filename] = bytes(dx.d)
                    print('patched', n, 'call sites in', item.filename)
    if not replacements:
        print('already patched; copying unchanged')
        replacements['classes.dex'] = z.read('classes.dex')
    rebuild(src, dst, replacements)
    print('wrote', dst, '(unsigned; zipalign is already done, now sign with apksigner)')


if __name__ == '__main__':
    main()

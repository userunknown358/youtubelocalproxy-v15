import zipfile
import shutil
import os
import subprocess
import hashlib
import zlib

def fix_dex_header(dex_bytes):
    ba = bytearray(dex_bytes)
    adler = zlib.adler32(ba[12:]) & 0xFFFFFFFF
    ba[8:12] = adler.to_bytes(4, 'little')
    sha1 = hashlib.sha1(ba[32:]).digest()
    ba[12:32] = sha1
    return bytes(ba)

apk_in = r"C:\Users\sayem\Downloads\YouTube 17.34.35 (Android 6.0+, Patched by Pritery).apk"
apk_out = r"C:\Users\sayem\Downloads\YouTube_17.34.35_InPlace_Patched.apk"

shutil.copy(apk_in, apk_out)

print("Updating dex in-place...")
temp_zip = apk_out + ".tmp"
with zipfile.ZipFile(apk_in, 'r') as zin, zipfile.ZipFile(temp_zip, 'w', zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        buffer = zin.read(item.filename)
        if item.filename.startswith('META-INF/') and item.filename.endswith(('.SF', '.RSA', '.DSA', '.MF')):
            continue
        if item.filename.endswith('.dex'):
            orig_gen = b'https://youtubei.googleapis.com/generate_204'
            new_gen = b'http://127.0.0.1:8787/generate_204'
            new_gen = new_gen + b'\x00' * (len(orig_gen) - len(new_gen))

            orig_host = b'https://youtubei.googleapis.com'
            new_host = b'http://127.0.0.1:8787'
            new_host = new_host + b'\x00' * (len(orig_host) - len(new_host))

            if orig_gen in buffer or orig_host in buffer:
                print(f"Patching {item.filename}...")
                buffer = buffer.replace(orig_gen, new_gen)
                buffer = buffer.replace(orig_host, new_host)
                buffer = fix_dex_header(buffer)

        if item.filename == 'resources.arsc':
            zout.writestr(item, buffer, compress_type=zipfile.ZIP_STORED)
        else:
            zout.writestr(item, buffer)

os.replace(temp_zip, apk_out)
print(f"Patched APK created at {apk_out}")

build_tools_dir = r"C:\Users\sayem\AppData\Local\Android\Sdk\build-tools"
apksigner = None
zipalign = None
if os.path.exists(build_tools_dir):
    versions = sorted(os.listdir(build_tools_dir), reverse=True)
    for v in versions:
        if not apksigner:
            cand = os.path.join(build_tools_dir, v, "apksigner.bat")
            if os.path.exists(cand): apksigner = cand
        if not zipalign:
            cand = os.path.join(build_tools_dir, v, "zipalign.exe")
            if os.path.exists(cand): zipalign = cand

apk_aligned = r"C:\Users\sayem\Downloads\YouTube_17.34.35_Final.apk"
if zipalign:
    if os.path.exists(apk_aligned): os.remove(apk_aligned)
    subprocess.run([zipalign, '-f', '4', apk_out, apk_aligned], check=True)
    print("Zipaligned!")
else:
    apk_aligned = apk_out

keystore = r"C:\Users\sayem\Downloads\YoutubeLocalProxy-main-15_33-account-page/YoutubeLocalProxy-main\debug.keystore"
if apksigner and os.path.exists(keystore):
    print("Signing...")
    cmd = [apksigner, 'sign', '--ks', keystore, '--ks-key-alias', 'androiddebugkey', '--ks-pass', 'pass:android', '--key-pass', 'pass:android', apk_aligned]
    subprocess.run(cmd, check=True)
    print("Signed successfully!")

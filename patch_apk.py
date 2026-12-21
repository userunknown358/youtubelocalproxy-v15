import zipfile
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
apk_out_unaligned = r"C:\Users\sayem\Downloads\YouTube_17.34.35_unaligned.apk"
apk_out_aligned = r"C:\Users\sayem\Downloads\YouTube_17.34.35_Proxy_Patched.apk"
temp_dir = r"C:\Users\sayem\Downloads\apk_temp"

print("Extracting APK...")
if not os.path.exists(temp_dir):
    os.makedirs(temp_dir)

with zipfile.ZipFile(apk_in, 'r') as z:
    z.extractall(temp_dir)

print("Patching dex files...")
for root, dirs, files in os.walk(temp_dir):
    for file in files:
        if file.endswith('.dex'):
            dex_path = os.path.join(root, file)
            with open(dex_path, 'rb') as f:
                content = f.read()

            orig_gen = b'https://youtubei.googleapis.com/generate_204'
            new_gen = b'http://127.0.0.1:8787/generate_204'
            assert len(new_gen) <= len(orig_gen)
            new_gen = new_gen + b'\x00' * (len(orig_gen) - len(new_gen))

            orig_host = b'https://youtubei.googleapis.com'
            new_host = b'http://127.0.0.1:8787'
            assert len(new_host) <= len(orig_host)
            new_host = new_host + b'\x00' * (len(orig_host) - len(new_host))

            if orig_gen in content or orig_host in content:
                print(f"Patching {file}...")
                content = content.replace(orig_gen, new_gen)
                content = content.replace(orig_host, new_host)
                content = fix_dex_header(content)
                with open(dex_path, 'wb') as f:
                    f.write(content)

print("Removing old META-INF...")
meta_dir = os.path.join(temp_dir, 'META-INF')
if os.path.exists(meta_dir):
    for f in os.listdir(meta_dir):
        if f.endswith(('.SF', '.RSA', '.DSA', '.MF')):
            os.remove(os.path.join(meta_dir, f))

print("Repacking APK...")
def zip_dir(dir_path, zip_path):
    with zipfile.ZipFile(zip_path, 'w', zipfile.ZIP_DEFLATED) as zf:
        for root, dirs, files in os.walk(dir_path):
            for file in files:
                full_path = os.path.join(root, file)
                rel_path = os.path.relpath(full_path, dir_path)
                if rel_path == 'resources.arsc':
                    zf.write(full_path, rel_path, compress_type=zipfile.ZIP_STORED)
                else:
                    zf.write(full_path, rel_path)

if os.path.exists(apk_out_unaligned):
    os.remove(apk_out_unaligned)
zip_dir(temp_dir, apk_out_unaligned)

print("Zipaligning APK...")
zipalign = None
build_tools_dir = r"C:\Users\sayem\AppData\Local\Android\Sdk\build-tools"
if os.path.exists(build_tools_dir):
    versions = sorted(os.listdir(build_tools_dir), reverse=True)
    for v in versions:
        candidate = os.path.join(build_tools_dir, v, "zipalign.exe")
        if os.path.exists(candidate):
            zipalign = candidate
            break

if os.path.exists(apk_out_aligned):
    os.remove(apk_out_aligned)

if zipalign:
    print(f"Using zipalign from {zipalign}")
    subprocess.run([zipalign, '-f', '4', apk_out_unaligned, apk_out_aligned], check=True)
    print("Zipaligned successfully!")
else:
    print("Zipalign not found, copying unaligned.")
    import shutil
    shutil.copy(apk_out_unaligned, apk_out_aligned)

print("Signing APK...")
keystore = r"C:\Users\sayem\Downloads\YoutubeLocalProxy-main-15_33-account-page/YoutubeLocalProxy-main\debug.keystore"
apksigner = None
if os.path.exists(build_tools_dir):
    versions = sorted(os.listdir(build_tools_dir), reverse=True)
    for v in versions:
        candidate = os.path.join(build_tools_dir, v, "apksigner.bat")
        if os.path.exists(candidate):
            apksigner = candidate
            break

if apksigner and os.path.exists(keystore):
    print(f"Using apksigner from {apksigner}")
    cmd = [apksigner, 'sign', '--ks', keystore, '--ks-key-alias', 'androiddebugkey', '--ks-pass', 'pass:android', '--key-pass', 'pass:android', apk_out_aligned]
    subprocess.run(cmd, check=True)
    print("Signed successfully!")
else:
    print("Apksigner or keystore not found for signing.")

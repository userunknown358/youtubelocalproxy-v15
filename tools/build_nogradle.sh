set -e
T=/home/claude/tools; W=/home/claude/build; S=/home/claude/src/app/src/main; BT=$T/android-13
export PATH=$BT:$PATH LD_LIBRARY_PATH=$BT/lib64
rm -rf $W; mkdir -p $W/{classes,dex,gen,pkg}; cd $W
cp $S/AndroidManifest.xml AndroidManifest.xml
aapt2 compile --dir $S/res -o res.zip
aapt2 link -o base.apk -I $T/android.jar --manifest AndroidManifest.xml --java gen -A $S/assets --custom-package com.viitube.proxy --replace-version --min-sdk-version 9 --target-sdk-version 33 --version-code 157 --version-name 0.5.149 --debug-mode res.zip
find $S/java gen -name '*.java' > srcs.txt
CP=$T/android.jar:$T/nanohttpd-2.3.1.jar:$T/aar/classes.jar
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -g:none -nowarn -encoding UTF-8 -cp $CP -d classes @srcs.txt
python3 - <<'PY'
import os
for r,_,fs in os.walk('classes'):
    for f in fs:
        p=os.path.join(r,f); b=open(p,'rb').read()
        open(p,'wb').write(b.replace(b'\x00\x10MethodParameters',b'\x00\x10XethodParameters'))
PY
(cd classes && zip -q -r ../classes.jar .)
d8 --min-api 9 --output dex classes.jar $T/nanohttpd-2.3.1.jar $T/aar/classes.jar --lib $T/android.jar
cd pkg; unzip -q ../base.apk; cp ../dex/*.dex .
for abi in $(ls $T/aar/jni); do mkdir -p lib/$abi; cp $T/aar/jni/$abi/*.so lib/$abi/; done
zip -q -X -0 ../unsigned.apk resources.arsc
zip -q -X -r ../unsigned.apk . -x resources.arsc
cd ..; zipalign -f -p 4 unsigned.apk aligned.apk
OUT=/mnt/user-data/outputs/YoutubeLocalProxy-v112.apk
apksigner sign --ks /home/claude/src/debug.keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey --out $OUT aligned.apk
rm -f $OUT.idsig
apksigner verify --print-certs $OUT | head -3; zipalign -c -p 4 $OUT && echo aligned-ok
aapt2 dump badging $OUT | head -3; unzip -l $OUT | grep -c assets/; ls -lh $OUT

Reads protobuf field numbers out of a YouTube APK (dexdump -d of every classes*.dex into d.txt, d2.txt ... next to the apk folder), then compares them with app/src/main/proto.
Run order: ext.py (extensions) -> extract.py + decode.py (message tables) -> verify.py. Paths are the ones used on the machine that made them (/home/claude); edit them first.

# apk16_analysis - helper scripts used to find the Home card style field (2026-12-09)

Run in a directory holding the unzipped client (`classes*.dex`, `resources.arsc`), using `tools/dexdis.py` from the parent folder.

- `scan.py classesN.dex[,classesM.dex] 'text' ['text2' ...]` - disassembles every method and prints those whose smali-like text contains any of the strings (find callers, `const-class` users, field readers).
- `arsc.py` - parses `resources.arsc` into `res.pkl` (resource id -> type/name/value, plus the global string pool). Use it to turn names such as `video_with_context_full_bleed_isolated` into ids (0x7f0e06a2) and layout names into `res/layout/*.xml` paths.
- `axml.py file.axml` - prints a binary layout XML as a tree with attributes (ids resolved to names, dimensions in dp). Layout files: `unzip` the path found via `arsc.py`.
Full write-up: HANDOFF.md section "Home + watch page thumbnails edge-to-edge on 16.x".

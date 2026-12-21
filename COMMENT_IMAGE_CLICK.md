# Comment image tap -> native image viewer (client v21 + proxy)

See the HANDOFF.md section "Comment photo / GIF tap opens the image viewer" and the CHANGELOG entry.

- Cause: `Laaui` attaches the image click listener (`Laatw` -> `ImageViewerActivity`) only if `Lawkh.G` (CommentRenderer field 54, bool) is true; the proxy never sent it.
- Proxy: sends field 54 = 1 with every comment image (`YoutubeiResponses.commentRenderer`).
- Client: `tools/patch_comment_image_click.py` nops the gate (`3801 3100` -> `0000 0000`), same length, dex checksums fixed.
- Not run on a device.

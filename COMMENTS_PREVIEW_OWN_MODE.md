# Comments preview: own avatar mode (v8)

**Problem.** The collapsed watch-page comments preview was drawn in the *reply* avatar mode.
`Laatm.a(Lbgjz;I;CharSequence;OnClickListener)V` (the comments_header presenter, 15.33.34 `classes.dex`) sizes and
positions the simplebox avatar **at bind time** from commentSimpleboxRenderer field 12:

| raw field 12 | `Lbfow.a` mode | avatar size | avatar left/start | container top / bottom |
|---|---|---|---|---|
| 0 or 1 | 1 / 2 | `comment_avatar_size` | `comment_layout_margin_left` | `simplebox_margin_top` / `_bottom` |
| **2** | **3 (reply)** | `reply_avatar_size` | `reply_layout_margin_left` | `simplebox_margin_top` / `_bottom` |
| 3 | 4 (backstage) | `backstage_avatar_size` | `comment_layout_margin_left` | `backstage_simple_box_margin_top` / `_bottom` |

The proxy sent raw 2 for the preview, so the preview was positioned by the replies' own dimensions. Because these
values are applied from code, the earlier layout-XML margin edits (v7's literal 0dp avatar margins) were overwritten
at runtime; that is why the preview kept following `reply_layout_margin_left`.

**Fix (this delivery).**
- Proxy: the preview payload sends `PREVIEW_SIMPLEBOX_STYLE = 3` (`YoutubeiResponses`). The replies box keeps raw 2.
- Client: `tools/patch_comments_preview_own_mode.py` re-points the mode-4 branch, in place and without changing any
  instruction length, at preview-owned dimensions:
  - avatar width/height = `simplebox_av_size` (0x7f070e06) = 24dp
  - avatar start/left = `simplebox_av_left` (0x7f070e19) = 16dp
  - container top = `simplebox_margin_top` (8dp after the v24 header-spacing correction), bottom = `simplebox_margin_bottom` (8dp)
  The two new dimens reuse apktool placeholder entries (`APKTOOL_DUMMY_e06`, `APKTOOL_DUMMY_e19`: bool/false, default
  config only, referenced by nothing) renamed in place to same-length keys. The dex header SHA-1 and Adler-32 are recomputed.
- The compact preview geometry is 24dp avatar, 16dp left, 8dp top, and 8dp bottom.
- The v24 15.33.34 client was screenshot-checked on-device; the avatar now has visible clearance below the header.

**Visibility is unchanged.** Nothing sets or clears visibility: the binder still makes the avatar, text and container
VISIBLE as before, the layout XML is not modified, and the proxy still sends the same avatar thumbnail (48x48) and one text line.

**Replies alignment (v9).** Device screenshots 82354/82356 showed the reply box and replies avatars at 16dp with their text at 56dp; the target has
avatars 32dp in and text at 72dp, under the parent comment's text. That is the stock `reply_layout_margin_left` = 32dp, which the older preview patches had
cut to 16dp. The preview no longer reads it, so the script restores 32dp (only 16dp values are changed; idempotent).

**Not touched.** Reply mode (raw 2), `reply_avatar_size` (24dp), `reply_layout_indented_margin_left` (72dp), the comment rows, and the composer in the full comments list (raw 0).

**Pairing.** Use the v8 client with the v8 proxy for the compact 15.33.34 preview. An unpatched 15.33.34 client
given raw 3 draws the preview with its backstage dimensions (40dp avatar, 16dp top/bottom). Stock 16.x/17.x
clients also use raw 3 with their native backstage dimensions; they do not need a patch for the preview to render.
To apply the compact 15.33.34 geometry specifically to the supplied 16.40.36 APK, use
`tools/patch_comments_container_16_40.py`. It uses a 24dp avatar and -4dp/8dp top/bottom margins to bring the preview
closer to the title/count without changing the shared composer spacing. The comments title/count use the regular
14sp Body2 style (smaller than the
watch-page channel name's Subhead), and the preview text uses Caption. The sort chevron uses the existing
`yt_outline_chevron_expand_black_24` drawable in a 16dp fit-center view. The default wide-card thumbnail include
loses only its horizontal 16dp margins, so image thumbnails reach the display edges while the text stays inset.
The script emits an unsigned APK; installing it as an update requires a compatible signing key.

**Open / unverified.** Static checks only (see BUILD_RESULT_2026-12-03.md); no device. the v9 restore of
`reply_layout_margin_left` to 32dp is matched to the screenshots by arithmetic (32dp + 24dp avatar + 16dp gap = 72dp text), not seen on a device.

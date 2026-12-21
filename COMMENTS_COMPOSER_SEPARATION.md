# Comments composer separated from the preview (client v20)

Input: `YouTube_Vanced15_CommentsPreviewCentered_v17.apk` -> `YouTube_Vanced15_CommentsComposerSeparate_v20.apk`
Script: `tools/patch_comments_composer_separate.py` (proxy unchanged; it already sends raw 3 = preview, 2 = reply box, 0 = comment box).
Reference: screenshot 82356 (reply box: 24dp avatar, 14sp text, text under the parent comment's text at 72dp).

## Cause
Preview, "Add a public comment..." and "Add a public reply..." share one layout (`comments_header.xml`) and one binder (`Laatm.a`).
Text view `@id/simplebox` (0x7f0b0de9) was shared, so the preview's Caption 12sp (v15) shrank both composers. The composer avatars
and the reply box's left offset were read from the comment / reply ROW dimens.

## Independent controls (constants at the top of the script)
| What | Value | Where |
|---|---|---|
| Preview line text | 12sp | `PREVIEW_SP`, set in the binder for raw 3 |
| Composer text (comment + reply) | 14sp | `COMPOSER_SP`, set in the binder for raw 0/1/2 |
| Comment box avatar | 40dp | new dimen `simplebox_av_cmnt` (0x7f070e1b) |
| Reply box avatar | 24dp | new dimen `simplebox_av_rply` (0x7f070e1f) |
| Reply box left offset | 36dp (36+24+12 = text at 72dp) | new dimen `simplebox_lf_rply` (0x7f070e20) |
| Reply box top/bottom margin | 12dp each (3 x `simplebox_margin_top`), band ~56dp like the reference | `REPLY_VMARGIN_MULT`, binder arithmetic for raw 2 only |
| Preview avatar / left | 32dp / 12dp | existing `simplebox_av_size` / `simplebox_av_left` |

Layout: `@id/simplebox` back to `?textAppearanceBody1`. Rows (`reply_layout_margin_left` 32dp etc.) untouched.
Note: the avatar-to-text gap is 12dp in the shared layout (the preview uses it), so the reply box avatar sits at 36dp, not the
reference's ~32dp, to keep its text at 72dp. Change `REPLY_COMPOSER_LEFT_DP` to 32 to put the avatar at 32dp (text at 68dp).

## Why v20
Screenshot 82389 (v19): text size already matched (ascender height 38px in both the comment and the reply box), but the reply band was ~43dp
(8dp above / 11dp below the avatar) because top/bottom margins come from the binder (simplebox_margin_top/bottom 4/8dp, shared with the preview;
layout margins are overridden at runtime). v20 sets the reply box margins to 12dp/12dp (reference 82356: ~16dp gaps around the avatar).

## How
Same method, same length: instructions 0x34..0x4a moved up 4 units to open 8 free units for the preview's setTextSize;
the reply branch reuses the Resources object (saves 12 units) and shares one setTextSize block with the default branch.
Dex SHA-1/Adler-32 recomputed. Only classes.dex, resources.arsc and comments_header.xml change.

## Checks run
dexdump checksum + disassembly of all branch targets, d8 parse, aapt2 dump of dimens/layout, zipalign -p 4, apksigner v1/v2/v3,
same debug cert (SHA-256 d2266b12...f527), resources.arsc stored. NOT run: install / on-screen test.

## Follow-up: independent reply spacing (client v22)

The compact watch-page preview initially set the shared `simplebox_margin_top` to 0dp. Since the v20 reply-composer
branch derived its top and bottom margins from that same dimension, the reply input band collapsed. The v22 client
patch gave the reply composer its own `simplebox_rply_vm` dimension (12dp), read only in the reply-composer branch.
After the channel avatar was reported touching the header, v24 restores the shared top margin to 8dp; the reply
composer keeps its independent 12dp top/bottom margins.

Input: `YouTube_Vanced15_Subscriptions_60dp.apk`. The first v22 build is superseded: its reply branch reused a
register later used as an array index and crashed while laying out the Replies panel. The corrected
`YouTube_Vanced15_ReplyComposerGap_v23.apk` uses a scratch register that is reset before that array access.
`YouTube_Vanced15_ReplyComposerGap_v24.apk` changes only `simplebox_margin_top` from 0dp to 8dp on top of v23;
its DEX files are byte-identical to v23. V24 is aligned, signature-verified, and installed with `adb install -r` on
the Pixel 7 Pro. An on-device screenshot confirms visible clearance above the channel avatar.

# Proxy protobufs vs YouTube 17.03.38 (Vanced build)

Method: dexdump of all 6 dex files; decoded 5,916 of 6,371 protobuf-lite message tables (field number, type, presence) and 1,056 extension definitions. The remaining 455 tables did not decode (oneof/map-heavy), so a class missing here may still exist.

## Extension / renderer numbers used by the proxy (60 distinct)

- Present in 17.03.38 as a defined extension, a code constant, or a message field: **58 of 60**.
- Absent everywhere I could look: 46887524 (guideSection), 50982577 (entry).
- Defined as real extensions (name confirmed in the app): 24. The rest (e.g. 50630979 video, 50742631 playlist, 50794305 channel, 52047593 continuation) are not extensions in 17.x: the app reads them as renderer-type ids / plain message fields, so they still work but cannot be named from the dex.

## Messages

- 152 messages: every field number exists with a matching wire type in at least one 17.03.38 message (weak check for small messages).
- 70 messages contain only extension fields (checked above).
- 12 messages have no matching 17.03.38 class. Closest-class differences (class names are obfuscated and may be the wrong guess):

    android_full_next.proto authorRendererData.subscribeButtonData.subContents best aeoq of 13 missing [(31, 'identifier', 2)] wire-mismatch [(6, 'int6', 0, 2), (8, 'int8', 0, 2)]
    android_full_next.proto videoMetadataRenderer best alhx of 21 missing [(11, 'likeStatus', 0), (12, 'videoId', 2), (24, 'isLimitedState', 0), (38, 'pb38', 0), (43, 'pb43', 0)] wire-mismatch []
    android_player.proto root.playabilityStatus best ahcf of 5 missing [(9, 'playableInEmbed', 0)] wire-mismatch []
    android_player.proto root.playerFormats.format best agbt of 20 missing [(16, 'videoQuality', 2), (44, 'audioBitrate', 0), (45, 'audioSample', 0), (46, 'audioChannels', 0), (49, 'isDrc', 0)] wire-mismatch []
    android_player.proto root.metadata best ajjw of 15 missing [(18, 'keyword', 2), (37, 'isPrivate', 0), (38, 'isUnpluggedCorpus', 0), (41, 'isLiveContent', 0)] wire-mismatch [(16, 'videoLength', 0, 2), (20, 'isOwnerViewing', 0, 2), (31, 'allowRatings', 0, 2)]
    bare_android_request.proto root.contextType.clientType best akav of 5 missing [(46, 'd', 0)] wire-mismatch []
    search_request_params.proto SearchRequestParams best adka of 4 missing [(61, 'something', 2)] wire-mismatch []
    search_request_params.proto SearchRequestParams.Filter best dmt of 15 missing [(23, 'location', 0), (24, 'location_param', 2), (25, 'hdr', 0), (26, 'vr180', 0)] wire-mismatch []
    video_list_proto.proto subscribeButtonData.subContents best aeoq of 11 missing [(31, 'identifier', 2)] wire-mismatch [(6, 'int6', 0, 2), (8, 'int8', 0, 2)]
    video_list_proto.proto aboutRenderer best afej of 10 missing [(15, 'int15', 0), (23, 'int23', 0)] wire-mismatch []
    video_list_proto.proto root.headerRender.c4Header best agzq of 11 missing [] wire-mismatch [(60, 'renderStyle', 0, 2)]
    video_list_proto.proto root.headerRender.vlHeader best ajri of 12 missing [] wire-mismatch [(16, 'public', 0, 2)]


## Not done
- No new `.proto` files were written: the checks above found no field number that clearly moved between 16.02 and 17.03, so there is nothing safe to rewrite. The 12 differences are fields the proxy sends that the app may simply ignore.
- The proxy's supported range is 16.01-17.39 for this protobuf family. 16.01 and 17.04-17.39 are untested assumptions; only 16.02.35 and 17.03.38 were inspected. Re-run the scripts in yt17_03_tools on another APK to check them.

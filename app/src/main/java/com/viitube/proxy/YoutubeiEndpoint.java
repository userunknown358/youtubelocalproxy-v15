package com.viitube.proxy;

import android.content.Context;
import com.viitube.proxy.proto.AndroidNextRequestProto;
import com.viitube.proxy.proto.AndroidSearchRequestProto;
import com.viitube.proxy.proto.BareAndroidRequestProto;
import com.viitube.proxy.proto.ProtoWriter;
import fi.iki.elonen.NanoHTTPD;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Second API next to the GData feeds: the protobuf Innertube API (/youtubei/v1/...) of the
 * 2015-2016 YouTube Android apps. Requests and answers follow the gdatav2innertube server
 * (messages in app/src/main/proto, compiled by tools/protoc_java.py); the data comes from the
 * same YouTube lookups as the GData feeds.
 */
public class YoutubeiEndpoint implements Endpoint {

    private static final String TAG = "Youtubei";
    private static final String PROTOBUF = "application/x-protobuf";
    private static final int MAX_BODY = 2 * 1024 * 1024;
    private static final int PAGE_SIZE = 20;
    private static final String HOME_TOKEN = "h";
    /** Uploads on the first page of a channel; the rest is loaded while scrolling. */
    private static final int CHANNEL_UPLOADS = 30;

    private final String mode;

    public YoutubeiEndpoint(String mode) {
        this.mode = mode;
    }

    /**
     * Apps from this version on can sign in themselves (see LoginActivity / the patched v12). This
     * covers 11.01.70, 14.38 and 15.33.34.
     */
    static final int SIGN_IN_VERSION = 11;

    /**
     * Settings -> Data -> "Dump client requests": saves every request body the YouTube app sends (its
     * protobuf) as <time>_<mode>_<path>.pb in Android/data/<package>/files/dump/, with the headers
     * (no authorization/cookie values) in a .txt next to it.
     */
    static void dumpRequest(String mode, NanoHTTPD.IHTTPSession session, byte[] body, Context context) {
        try {
            java.io.File dir = new java.io.File(context.getExternalFilesDir(null), "dump");
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            String name = System.currentTimeMillis() + "_" + mode + "_"
                    + session.getUri().replaceAll("[^A-Za-z0-9]+", "_");
            if (name.length() > 120) name = name.substring(0, 120);
            java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name + ".pb"));
            try { out.write(body); } finally { out.close(); }
            StringBuilder head = new StringBuilder(session.getMethod() + " " + session.getUri() + "\n");
            for (java.util.Map.Entry<String, String> e : session.getHeaders().entrySet()) {
                String k = e.getKey();
                head.append(k).append(": ").append(k.equals("authorization") || k.equals("cookie") ? "<hidden>" : e.getValue()).append('\n');
            }
            out = new java.io.FileOutputStream(new java.io.File(dir, name + ".txt"));
            try { out.write(head.toString().getBytes("UTF-8")); } finally { out.close(); }
        } catch (Exception e) {
            android.util.Log.w(TAG, "dump failed: " + e);
        }
    }

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        // Always read the body: NanoHTTPD would take unread bytes for the next request on a
        // kept-alive connection.
        byte[] body = readBody(session);
        if (config != null && config.getBool("dump_protobufs", false)) dumpRequest(mode, session, body, context);
        String auth = session.getHeaders().get("authorization");
        // An app that can sign in but sent no token is signed out: answer it without the account
        // (home, related videos, subscribe buttons...), as YouTube would. Older apps cannot sign
        // in at all, so they keep getting the proxy's account.
        AppVersion appVersion = appVersion(body, session);
        // The response builders read the app's major.minor from the thread (15.33 and 15.x differ).
        AppVersion.set(appVersion);
        if (appVersion.atLeast(17, 40)) {
            android.util.Log.i(TAG, "App " + appVersion
                    + " is newer than supported version 17.39; protobuf compatibility is unverified");
        }
        YouTubeAuth.setAnonymous(auth == null && appVersion.major >= SIGN_IN_VERSION);
        try {
            return handle(session, body, auth, config, context);
        } finally {
            YouTubeAuth.setAnonymous(false);
            AppVersion.clear();
        }
    }

    private NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, byte[] body, String auth,
                                      Config config, Context context) throws Exception {
        // The language the proxy writes its own labels in, for this request's thread.
        YoutubeiResponses.setLanguage(InnertubeEndpoint.hl(config));
        android.util.Log.i(TAG, "req " + mode + " " + session.getUri()
                + (auth == null ? " (no auth)" : auth.toLowerCase(java.util.Locale.US).startsWith("bearer")
                        ? " (Bearer len " + auth.length() + ")" : " (" + auth.split(" ")[0] + ")"));
        if ("config".equals(mode)) return config(session);
        if ("device_204".equals(mode)) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NO_CONTENT, "text/plain", "");
        }
        if ("deviceregistration".equals(mode)) {
            String deviceId = RegisterDeviceEndpoint.getPersistentDeviceId(context);
            String deviceKey = "AP+lc79/lqV58X9FLDdn7SiOzH8hDb1ItXMmm25Cb4YDLWZkI+gXBiwwOvcssAY";
            try {
                String ua = session.getHeaders().get("user-agent");
                if ((ua != null && ua.contains("youtube.tv")) || AppVersion.current().major == 1) {
                    deviceKey = android.util.Base64.encodeToString(
                            TvDeviceKey.mint(TvDeviceKey.randomDeviceKey()), android.util.Base64.NO_WRAP);
                }
            } catch (Exception e) {
                android.util.Log.w(TAG, "TvDeviceKey mint failed: " + e);
            }
            JSONObject device = new JSONObject()
                    .put("id", deviceId)
                    .put("key", deviceKey);
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                    "application/json", device.toString());
        }
        if ("c2dm".equals(mode)) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/plain",
                    "id=" + randomId(40));
        }
        if ("accounts_list".equals(mode)) return accountsList(session, body, config);
        if ("guide".equals(mode)) {
            int version = guideVersion(body, session);
            if (AppVersion.current().major >= 16 && YoutubeiResponses.shortsVideoId.isEmpty()) {
                try {
                    for (InnertubeEndpoint.Video v : InnertubeEndpoint.recentShorts(config)) {
                        int seconds = v.duration.isEmpty() ? 0 : InnertubeEndpoint.durationSecondsPublic(v.duration);
                        if (seconds > 0 && seconds <= 60) {
                            YoutubeiResponses.shortsVideoId = v.id;
                            break;
                        }
                    }
                } catch (Exception e) {
                    android.util.Log.i(TAG, "No Short for the Shorts tab: " + e);
                }
            }
            byte[] guide = YoutubeiResponses.guide(version, config);
            // A signed-in v12+ gets the top bar youtube.com sent it: camera and the account avatar.
            // A signed-out 14.38+ gets a guest avatar whose menu is the list of accounts.
            byte[] topbar = null;
            if (auth != null && version >= 12 && YouTubeAuth.signedIn()) {
                topbar = topbar(config);
            } else if (AppVersion.current().hasGuestAvatar()) {
                // An authorization header is not proof that this proxy session resolved to an
                // active YouTube account. In that case the signed-in branch above is skipped;
                // still return the guest toolbar so the Search action is not lost on the header.
                topbar = guestTopbar(config);
            }
            if (topbar != null) {
                ProtoWriter out = new ProtoWriter();
                out.writeBytes(4, bytesField(MOBILE_TOPBAR_RENDERER, topbar));  // adjb.items
                byte[] extra = out.toByteArray();
                byte[] joined = new byte[guide.length + extra.length];
                System.arraycopy(guide, 0, joined, 0, guide.length);
                System.arraycopy(extra, 0, joined, guide.length, extra.length);
                guide = joined;
            }
            return withTapToPause(protobuf(guide));
        }
        if ("unknown".equals(mode) && session.getUri().endsWith("/reel/reel_item_watch")) {
            return withTapToPause(reelItemWatch(body, session, config, context));
        }
        if ("unknown".equals(mode) && session.getUri().endsWith("/reel/reel_watch_sequence")) {
            return reelWatchSequence(body, config, context);
        }
        if ("unknown".equals(mode)) {
            // A /youtubei/v1 endpoint this proxy does not serve (liking, subscribing, uploading).
            // An empty message leaves that part of the screen empty; a 404 or a 400 shows an error.
            String path = session.getUri().substring(session.getUri().indexOf("/v1/") + 4);
            if (path.equals("account/get_setting")) return protobuf(aboutSettings());
            // The apps drop a zero-length answer without calling back (the like button would never
            // turn on), so these get a message with one field the app does not know and skips.
            byte[] action = AccountActions.answer(path, body, config, context);
            if (action != null) return protobuf(action);
            if (path.startsWith("upload/")) {
                // Kept in the log until the proxy can answer these: they carry the video's details.
                StringBuilder hex = new StringBuilder();
                for (byte b : body) hex.append(String.format("%02x", b & 0xff));
                for (int i = 0; i < hex.length(); i += 3000) {
                    android.util.Log.i("Upload", path + " " + (i / 3000) + " "
                            + hex.substring(i, Math.min(hex.length(), i + 3000)));
                }
            }
            if (path.equals("upload/create")) return protobuf(createDraftAnswer());
            android.util.Log.i(TAG, "No answer for " + session.getUri() + " (" + body.length + " bytes)");
            return protobuf(new byte[0]);
        }

        if ("search".equals(mode)) return search(body, config, context);
        BareAndroidRequestProto.Root request;
        try {
            request = BareAndroidRequestProto.Root.parseFrom(body);
        } catch (IOException e) {
            // Not something this proxy can read; an empty answer keeps the app going.
            android.util.Log.w(TAG, "Unreadable " + mode + " request (" + body.length + " bytes): " + e);
            return protobuf(new byte[0]);
        }
        if ("browse".equals(mode)) return browse(request, session, config, context);
        if ("next".equals(mode)) return next(request, body, session, config, context);
        if ("player".equals(mode)) return player(request, session, config);
        if ("resolve_url".equals(mode)) return resolveUrl(request.getBrowseId(), config);
        // An endpoint this proxy does not serve. An empty message is what the apps handle best:
        // they leave the part of the screen it belongs to empty instead of showing an error.
        android.util.Log.i(TAG, "No answer for " + session.getUri() + " (" + body.length + " bytes)");
        return protobuf(new byte[0]);
    }

    /**
     * upload/create for the 15.33.34 app (response Lbake): 3 {64128279: {1: {2: videoId},
     * 2: [{65387055: feedback continuation}, {78753760: {1: 1 = registered}}]}}. The video id is a
     * placeholder until the proxy really uploads to YouTube.
     */
    private static byte[] createDraftAnswer() {
        com.viitube.proxy.proto.ProtoWriter ids = new com.viitube.proxy.proto.ProtoWriter();
        ids.writeString(2, "proxy" + String.format(java.util.Locale.US, "%06d",
                System.currentTimeMillis() / 1000 % 1000000));
        com.viitube.proxy.proto.ProtoWriter feedback = new com.viitube.proxy.proto.ProtoWriter();
        feedback.writeBytes(65387055, new byte[0]);
        com.viitube.proxy.proto.ProtoWriter status = new com.viitube.proxy.proto.ProtoWriter();
        status.writeInt32(1, 1);
        com.viitube.proxy.proto.ProtoWriter registered = new com.viitube.proxy.proto.ProtoWriter();
        registered.writeBytes(78753760, status.toByteArray());
        com.viitube.proxy.proto.ProtoWriter created = new com.viitube.proxy.proto.ProtoWriter();
        created.writeBytes(1, ids.toByteArray());
        created.writeBytes(2, feedback.toByteArray());
        created.writeBytes(2, registered.toByteArray());
        com.viitube.proxy.proto.ProtoWriter contents = new com.viitube.proxy.proto.ProtoWriter();
        contents.writeBytes(64128279, created.toByteArray());
        com.viitube.proxy.proto.ProtoWriter response = new com.viitube.proxy.proto.ProtoWriter();
        response.writeBytes(3, contents.toByteArray());
        return response.toByteArray();
    }

    // The account switcher's response (account/accounts_list), with its renderer field numbers read
    // from the decompiled 12.45.56 app (protobuf-nano, so every number is in the smali):
    //   GetAccountsListResponse ablp { contents = 3 (repeated) }
    //   ablq (one entry) { accountSectionListRenderer = ext 77108254 }
    //   ablf accountSectionListRenderer { contents = 1 (repeated) }
    //   abli (one item) { accountItemRenderer = ext 63434476 }
    //   ablc accountItemRenderer { accountName = 5 (FormattedString) }
    //   addp FormattedString { simpleText = 4 (string) }
    private static final int ACCOUNT_SECTION_LIST_RENDERER = 77108254;
    private static final int ACCOUNT_ITEM_RENDERER = 63434476;
    private static final int ACCOUNT_ITEM = 62381864;                 // Lable -> Labkz
    private static final int SELECT_ACTIVE_IDENTITY_ENDPOINT = 77196420; // acdz.cv -> afdl
    private static final int DATASYNC_ID_TOKEN = 77196997;            // Lablv.a -> Laehq (identity id)
    private static final int ACCOUNT_NAME_TOKEN = 77208462;           // Lablv.c -> Labps (account name)
    private static final int ACCOUNT_STATE_TOKEN = 86274336;          // ActiveIdentitySupportedTokens.accountStateToken (11.01)
    private static final int DATA_SYNC_ID_TOKEN = 153880528;          // Lablv.f -> Lacuf (dataSyncId)
    private static final String DEFAULT_AVATAR = YoutubeiResponses.DEFAULT_AVATAR;

    static class ChannelAccount {
        String name = "";
        String photoUrl = "";
        String emailOrHandle = "";
        String datasyncId = "";
        String channelId = "";
        boolean isSelected = false;
        boolean hasChannel = true;
        boolean isDisabled = false;
    }

    private static void collectAccountItems(Object node, List<JSONObject> out) {
        if (node instanceof org.json.JSONArray) {
            org.json.JSONArray arr = (org.json.JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                collectAccountItems(arr.opt(i), out);
            }
        } else if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            JSONObject item = obj.optJSONObject("accountItemRenderer");
            if (item != null) {
                out.add(item);
            } else {
                java.util.Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    collectAccountItems(obj.opt(keys.next()), out);
                }
            }
        }
    }

    private static String findText(Object node) {
        if (node == null) return "";
        if (node instanceof String) return (String) node;
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            if (obj.has("simpleText")) return obj.optString("simpleText", "");
            org.json.JSONArray runs = obj.optJSONArray("runs");
            if (runs != null && runs.length() > 0) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < runs.length(); i++) {
                    JSONObject r = runs.optJSONObject(i);
                    if (r != null) sb.append(r.optString("text", ""));
                }
                return sb.toString();
            }
        }
        return "";
    }

    private static String findPhoto(Object node) {
        if (node == null) return "";
        if (node instanceof String) return (String) node;
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            org.json.JSONArray thumbs = obj.optJSONArray("thumbnails");
            if (thumbs != null && thumbs.length() > 0) {
                JSONObject last = thumbs.optJSONObject(thumbs.length() - 1);
                if (last != null) return last.optString("url", "");
            }
            if (obj.has("url")) return obj.optString("url", "");
        }
        return "";
    }

    private static List<ChannelAccount> fetchAccountChannels(Config config) {
        List<ChannelAccount> channels = new ArrayList<ChannelAccount>();
        if (!YouTubeAuth.signedIn()) return channels;
        String currentEmail = YouTubeAuth.storedEmail();
        try {
            JSONObject answer = InnertubeEndpoint.request("account/accounts_list",
                    InnertubeEndpoint.context(config), config);

            java.util.regex.Matcher emailMatcher = java.util.regex.Pattern
                    .compile("[\\w.+-]+@[\\w.-]+\\.[A-Za-z]{2,}").matcher(answer.toString());
            if (currentEmail.isEmpty() && emailMatcher.find()) {
                currentEmail = emailMatcher.group();
                YouTubeAuth.saveEmail(currentEmail);
            }

            List<JSONObject> items = new ArrayList<JSONObject>();
            collectAccountItems(answer, items);
            String currentDatasync = YouTubeAuth.datasyncId();
            boolean foundActive = false;

            for (JSONObject item : items) {
                ChannelAccount ch = new ChannelAccount();
                ch.name = findText(item.opt("accountName"));
                if (ch.name.isEmpty()) ch.name = findText(item.opt("title"));
                ch.photoUrl = findPhoto(item.opt("accountPhoto"));
                if (ch.photoUrl.isEmpty()) ch.photoUrl = findPhoto(item.opt("avatar"));
                ch.isSelected = item.optBoolean("isSelected", false);
                ch.hasChannel = item.optBoolean("hasChannel", true);
                ch.isDisabled = item.optBoolean("isDisabled", false);
                ch.emailOrHandle = findText(item.opt("channelHandle"));
                if (ch.emailOrHandle.isEmpty()) ch.emailOrHandle = findText(item.opt("email"));
                if (ch.emailOrHandle.isEmpty()) ch.emailOrHandle = findText(item.opt("byline"));

                JSONObject endpoint = item.optJSONObject("serviceEndpoint");
                if (endpoint == null) endpoint = item.optJSONObject("navigationEndpoint");
                JSONObject selectEndpoint = endpoint != null ? endpoint.optJSONObject("selectActiveIdentityEndpoint") : null;
                if (selectEndpoint != null) {
                    org.json.JSONArray tokens = selectEndpoint.optJSONArray("supportedTokens");
                    for (int k = 0; tokens != null && k < tokens.length(); k++) {
                        JSONObject tok = tokens.optJSONObject(k);
                        if (tok != null) {
                            JSONObject dsTok = tok.optJSONObject("dataSyncIdToken");
                            if (dsTok != null && !dsTok.optString("token", "").isEmpty()) {
                                ch.datasyncId = dsTok.optString("token", "");
                                break;
                            }
                            // The other spelling youtube.com uses for the same token.
                            JSONObject syncTok = tok.optJSONObject("datasyncIdToken");
                            if (syncTok != null && !syncTok.optString("datasyncIdToken", "").isEmpty()) {
                                ch.datasyncId = syncTok.optString("datasyncIdToken", "");
                                break;
                            }
                            JSONObject nameTok = tok.optJSONObject("accountNameToken");
                            if (nameTok != null && ch.datasyncId.isEmpty()) {
                                ch.datasyncId = nameTok.optString("token", "");
                            }
                        }
                    }
                    if (ch.datasyncId.isEmpty()) {
                        ch.datasyncId = selectEndpoint.optString("datasyncId",
                                selectEndpoint.optString("identityToken", ""));
                    }
                }
                if (ch.datasyncId.isEmpty()) ch.datasyncId = item.optString("datasyncId", "");

                if (!currentDatasync.isEmpty() && currentDatasync.equals(ch.datasyncId)) {
                    ch.isSelected = true;
                    foundActive = true;
                    YouTubeAuth.selectChannel(ch.datasyncId, ch.name, ch.photoUrl, currentEmail, ch.channelId);
                } else if (currentDatasync.isEmpty() && ch.isSelected) {
                    foundActive = true;
                    YouTubeAuth.selectChannel(ch.datasyncId, ch.name, ch.photoUrl, currentEmail, ch.channelId);
                } else if (!currentDatasync.isEmpty()) {
                    ch.isSelected = false;
                }

                if (!ch.name.isEmpty() || !ch.datasyncId.isEmpty()) {
                    channels.add(ch);
                }
            }

            if (!foundActive && !channels.isEmpty()) {
                ChannelAccount active = channels.get(0);
                active.isSelected = true;
                YouTubeAuth.selectChannel(active.datasyncId, active.name, active.photoUrl, currentEmail, active.channelId);
            }
        } catch (Exception e) {
            android.util.Log.w(TAG, "fetchAccountChannels failed: " + e);
        }

        if (channels.isEmpty()) {
            ChannelAccount fallback = new ChannelAccount();
            fallback.name = YouTubeAuth.accountName();
            fallback.photoUrl = YouTubeAuth.accountPhoto();
            fallback.emailOrHandle = currentEmail.isEmpty() ? YouTubeAuth.accountEmail() : currentEmail;
            fallback.datasyncId = YouTubeAuth.datasyncId();
            fallback.isSelected = true;
            channels.add(fallback);
        }
        return channels;
    }

    /**
     * The account switcher's list. The app reaches signed-in state once this names an account; the
     * proxy builds it from the web session it holds ({@link YouTubeAuth}), since Google will not
     * mint the resigned app a real token to fetch it with. The account item (Labkz) carries the
     * display name (field 4), a photo (field 6) and isSelected=true (field 7), so the app shows it
     * as the active, signed-in account.
     */
    private NanoHTTPD.Response accountsList(NanoHTTPD.IHTTPSession session, byte[] body,
                                            Config config) {
        List<ChannelAccount> channels = fetchAccountChannels(config);
        if (channels.isEmpty()) {
            ChannelAccount fallback = new ChannelAccount();
            fallback.name = YouTubeAuth.accountName().isEmpty() ? "YouTube User" : YouTubeAuth.accountName();
            fallback.photoUrl = YouTubeAuth.accountPhoto().isEmpty() ? DEFAULT_AVATAR : YouTubeAuth.accountPhoto();
            fallback.emailOrHandle = YouTubeAuth.accountEmail().isEmpty() ? "user@gmail.com" : YouTubeAuth.accountEmail();
            fallback.datasyncId = "proxy";
            fallback.isSelected = true;
            fallback.hasChannel = true;
            channels.add(fallback);
        }
        String defaultEmail = signedInEmail(config);
        if (defaultEmail.isEmpty()) defaultEmail = "user@gmail.com";

        ProtoWriter section = new ProtoWriter();
        for (ChannelAccount ch : channels) {
            String name = ch.name.isEmpty() ? defaultEmail : ch.name;
            String emailOrHandle = ch.emailOrHandle.isEmpty() ? defaultEmail : ch.emailOrHandle;
            String picture = ch.photoUrl.isEmpty() ? YouTubeAuth.accountPhoto() : ch.photoUrl;

            ProtoWriter photo = new ProtoWriter();
            photo.writeBytes(1, thumbnail(picture.isEmpty() ? DEFAULT_AVATAR
                    : YoutubeiResponses.largeAvatar(picture), 240, 240));

            String datasync = ch.datasyncId.isEmpty() ? YouTubeAuth.datasyncId() : ch.datasyncId;
            if (datasync.isEmpty()) datasync = "proxy";

            ProtoWriter identity = new ProtoWriter();
            identity.writeBytes(1, bytesField(DATASYNC_ID_TOKEN, stringMessage(datasync)));
            identity.writeBytes(1, bytesField(ACCOUNT_NAME_TOKEN, stringMessage(emailOrHandle)));
            identity.writeBytes(1, bytesField(DATA_SYNC_ID_TOKEN, stringMessage(datasync)));
            // 11.01: ActiveIdentitySupportedTokens.accountStateToken (ext 86274336) {1 hasChannel, 2 isMerged}.
            // AccountItem.hasChannel() reads it and threw a NullPointerException (upload button) without it.
            ProtoWriter stateToken = new ProtoWriter();
            stateToken.writeBool(1, ch.hasChannel);
            stateToken.writeBool(2, false);
            identity.writeBytes(1, bytesField(ACCOUNT_STATE_TOKEN, stateToken.toByteArray()));
            byte[] endpoint = bytesField(SELECT_ACTIVE_IDENTITY_ENDPOINT, identity.toByteArray());

            ProtoWriter account = new ProtoWriter();
            account.writeBytes(4, formattedString(name));
            account.writeBytes(6, photo.toByteArray());
            account.writeBool(7, ch.isSelected);
            if (AppVersion.current().major < 12) {
                // 11.01 AccountItemRenderer (computeSerializedSize): 8 isDisabled, 10 hasChannel.
                account.writeBool(8, ch.isDisabled);
                account.writeBool(10, ch.hasChannel);
            } else {
                // 12.45: 8 hasChannel, 10 isDisabled.
                account.writeBool(8, ch.hasChannel);
                account.writeBool(10, ch.isDisabled);
            }
            account.writeBytes(12, endpoint);
            byte[] accountUnion = bytesField(ACCOUNT_ITEM, account.toByteArray());

            ProtoWriter item = new ProtoWriter();
            item.writeBytes(1, accountUnion);
            item.writeBytes(5, formattedString(name));
            if (!emailOrHandle.isEmpty()) {
                item.writeBytes(6, formattedString(emailOrHandle));
            }

            byte[] itemUnion = bytesField(ACCOUNT_ITEM_RENDERER, item.toByteArray());
            section.writeBytes(1, itemUnion);
        }

        byte[] sectionUnion = bytesField(ACCOUNT_SECTION_LIST_RENDERER, section.toByteArray());
        return protobuf(bytesField(3, sectionUnion));
    }

    /** A message whose only field is the string at field 1 (the identity tokens). */
    private static byte[] stringMessage(String value) {
        ProtoWriter writer = new ProtoWriter();
        writer.writeString(1, value);
        return writer.toByteArray();
    }

    /**
     * The Google account's email. The sign-in page leaves no email behind, so it is read once from
     * the web client's account/accounts_list (signed with the session) and kept.
     */
    private static String signedInEmail(Config config) {
        String email = YouTubeAuth.storedEmail();
        if (!email.isEmpty() && !YouTubeAuth.accountPhoto().isEmpty()) return email;
        try {
            JSONObject answer = InnertubeEndpoint.request("account/accounts_list",
                    InnertubeEndpoint.context(config), config);
            java.util.regex.Matcher photo = java.util.regex.Pattern
                    .compile("\"accountPhoto\":\\{\"thumbnails\":\\[\\{\"url\":\"([^\"]+)\"")
                    .matcher(answer.toString());
            if (photo.find()) YouTubeAuth.savePhoto(photo.group(1).replace("\\/", "/"));
            if (!email.isEmpty()) return email;
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("[\\w.+-]+@[\\w.-]+\\.[A-Za-z]{2,}").matcher(answer.toString());
            if (m.find()) {
                YouTubeAuth.saveEmail(m.group());
                return m.group();
            }
            android.util.Log.w(TAG, "accounts_list has no email");
        } catch (Exception e) {
            android.util.Log.w(TAG, "email lookup failed: " + e);
        }
        return YouTubeAuth.accountEmail();
    }

    /** addp FormattedString with one run: {runs = 1 {text = 1}}. */
    static byte[] formattedString(String text) {
        ProtoWriter run = new ProtoWriter();
        run.writeString(1, text);
        return bytesField(1, run.toByteArray());
    }

    /** afov thumbnail entry: {url = 1, width = 2, height = 3}. */
    static byte[] thumbnail(String url, int width, int height) {
        ProtoWriter writer = new ProtoWriter();
        writer.writeString(1, url);
        writer.writeInt32(2, width);
        writer.writeInt32(3, height);
        return writer.toByteArray();
    }
    private static byte[] aboutSettings() {
    ProtoWriter category = new ProtoWriter();

    // normal row
    category.writeBytes(3, linkRow("Proxy Continued by", "userunknown358",
            "https://github.com/userunknown358"));
    // row that opens a popup
    category.writeBytes(3, popupRow("Project information", "Made by userunknown358, this project brings accuracy to modern YouTube clients",
            "Insert title here... XD", "Served by the proxy, currently vibecoded slop, may be modified by hand at some point. If you are seeing this on a PLE tweak keep in mind that this is an unofficial addon, not made by me"));

    // Category id on the wire. 15.33.34's AboutPrefsFragment asks SettingsActivity for category 10009,
    // and SettingsActivity compares that with bfgp.a(wireValue), which maps wire N to N+1 (10008 -> 10009).
    // 10009 on the wire became 10010, so the About page never found its rows.
    category.writeInt32(4, 10008); // About category
    byte[] wrapped = bytesField(66930374, category.toByteArray());
    ProtoWriter out = new ProtoWriter();
    out.writeBytes(6, wrapped);
    out.writeBytes(7, wrapped);
    return out.toByteArray();
}

private static byte[] row(String title, String summary) {
    ProtoWriter r = new ProtoWriter();
    r.writeBytes(1, text(title));
    if (summary != null) r.writeBytes(3, text(summary));
    return bytesField(76886494, r.toByteArray());
}

private static byte[] linkRow(String title, String summary, String url) {
    ProtoWriter r = new ProtoWriter();
    r.writeBytes(1, text(title));
    r.writeBytes(3, text(summary));
    r.writeBytes(4, urlEndpoint(url));
    return bytesField(76886494, r.toByteArray());
}

private static byte[] popupRow(String title, String summary,
                               String popupTitle, String message) {
    ProtoWriter dialog = new ProtoWriter();
    dialog.writeBytes(1, text(popupTitle));
    dialog.writeBytes(3, text("OK"));
    dialog.writeBytes(8, text(message));
    byte[] command = bytesField(79289575,
            bytesField(1, bytesField(64099105, dialog.toByteArray())));

    ProtoWriter r = new ProtoWriter();
    r.writeBytes(1, text(title));
    if (summary != null) r.writeBytes(3, text(summary));
    r.writeBytes(4, command);
    return bytesField(76886494, r.toByteArray());
}

private static byte[] text(String s) {
    ProtoWriter run = new ProtoWriter();
    run.writeString(1, s);
    return bytesField(1, run.toByteArray());
}

    /** One length-delimited field: tag (field, wire 2), length, value. */
    static byte[] bytesField(int field, byte[] value) {
        ProtoWriter writer = new ProtoWriter();
        writer.writeBytes(field, value);
        return writer.toByteArray();
    }

    // The top bar of a signed-in 12.45.56 comes from the guide response (adjb): one of its items
    // (adjc, field 4) carries mobileTopbarRenderer aedl {title = 1, buttons = 4}. Each button
    // (aedk) is a buttonRenderer abxa (ext 65153809: icon = 8 {iconType = 1}, navigationEndpoint
    // = 9, accessibility = 10 {label = 1}) or the account avatar afqs (ext 120823052: avatar = 2
    // thumbnails, menu = 3). The avatar opens a multiPageMenuRenderer aeen (aeer ext 120770929):
    // header = 1 (aeem ext 77195710 -> activeAccountHeaderRenderer ablu {name = 1, photo = 2,
    // email lines = 7}), sections = 2 (aeeq ext 122175950 -> aeep {items = 1 (aeeo ext 79129962 ->
    // compactLinkRenderer acgl {icon = 1, title = 3, navigationEndpoint = 4})}).
    private static final int MOBILE_TOPBAR_RENDERER = 123267149;
    private static final int TOPBAR_BUTTON = 65153809;
    private static final int TOPBAR_AVATAR = 120823052;
    private static final int MULTI_PAGE_MENU = 120770929;
    static final int ACTIVE_ACCOUNT_HEADER = 77195710;
    private static final int MENU_SECTION = 122175950;
    private static final int COMPACT_LINK = 79129962;
    // NavigationEndpoint (acdz) fields the menu uses; each has a handler in the app (cdv's map).
    private static final int UPLOAD_ENDPOINT = 63555155;      // afur: the system's video picker
    private static final int CAMERA_ENDPOINT = 98957793;      // 14.38+: native create flow ("Start the show": Photos and Camera access, then camera/gallery)
    static final int SETTINGS_ENDPOINT = 50078082;    // absm: SettingsActivity
    static final int SIGN_OUT_ENDPOINT = 54240896;    // afie: signs the app out
    static final int SIGN_IN_ENDPOINT = 49706687;     // afic: the account picker
    static final int BROWSE_ENDPOINT = 48687626;      // abwg {browseId = 2}
    // IconType values, from the app's icon table (gsu).
    private static final int SEARCH_ENDPOINT = 48687709;      // afcn: empty query = search box
    private static final int ICON_VIDEO_CAMERA = 141;
    private static final int ICON_SEARCH = 60;
    private static final int ICON_ACCOUNT_CIRCLE = 239;
    static final int ICON_ACCOUNT_BOX = 258;
    static final int ICON_SWITCH_ACCOUNT = 182;
    static final int ICON_SETTINGS = 44;
    static final int ICON_EXIT = 381;
    private static final int ICON_BAR_CHART = 728;
    private static final int MENU_TITLE = 123890900;           // title wrapper of the menu (15.33)
    private static final int MENU_FOOTER = 242554289;          // privacy / terms footer (15.33)

    // 15.33.34 account menu icons. Read from YouTube_Vanced15.apk (IconType enum aypn + drawable table
    // gdo): the ids used before (574 INSERT_CHART, 473 TV, 456 YOUTUBE_RED_LOGO_SHORT) either have no
    // drawable in 15.33.34 (574 -> resource 0, blank) or draw something else (473 is a big blue TV glyph,
    // 456 the red "YouTube Premium" wordmark header image). These are the ones with a menu-sized drawable:
    //   149 ASSESSMENT    quantum_ic_assessment_grey600_24  (bar chart, "Time watched")
    //   117 quantum_ic_video_youtube_grey600_24              (grey filled logo, Premium row)
    //   437 YOUTUBE_ROUND  product_logo_youtube_color_36     (round red YouTube logo, Premium)
    private static final int ICON15_STUDIO = 34;        // CREATOR_STUDIO, quantum_ic_youtube_creator_grey600_24
    private static final int ICON15_OPEN_IN_NEW = 240;  // OPEN_IN_NEW, quantum_ic_open_in_new_grey600_12
    private static final int ICON15_YOUR_DATA = 631;    // SHIELD_WITH_AVATAR, ic_shield_with_avatar
    private static final int ICON15_TIME_WATCHED = 149;
    private static final int ICON15_PREMIUM_FILLED = 117; // quantum_ic_video_youtube_grey600_24
    private static final int ICON15_PREMIUM = 595; // VIDEO_YOUTUBE (595): yt_outline_youtube_logo_icon_black_24

    private static final int ICON_NOTIFICATIONS = 264; // NOTIFICATIONS (264): yt_outline_bell_black_24
    private static final int ICON_NOTIFICATIONS_OUTLINE_16 = 269;
    private static final int ICON_PIVOT_ADD = 734;

    private static ProtoWriter notificationsButton() {
        ProtoWriter notifications = new ProtoWriter();
        // 16.x and 17.x icon tables: 264 (NOTIFICATIONS) is the filled grey bell; the outline bell
        // (yt_outline_bell_black_24) is 269 (NOTIFICATIONS_NONE). Read from 16.40.36 and 17.03.38.
        notifications.writeBytes(8, icon(AppVersion.current().major >= 16 ? ICON_NOTIFICATIONS_OUTLINE_16 : ICON_NOTIFICATIONS));
        ProtoWriter notifBrowse = new ProtoWriter();
        notifBrowse.writeString(2, "FEnotifications_inbox");
        notifications.writeBytes(9, bytesField(BROWSE_ENDPOINT, notifBrowse.toByteArray()));
        notifications.writeBytes(10, stringMessage(YoutubeiResponses.tr(YoutubeiResponses.notificationsLabel())));
        return notifications;
    }

    /** The camera/upload endpoint of the header's floating button (same choice as the toolbar's camera). */
    static byte[] uploadFabEndpoint() {
        // 11.x has no creation sheet; its client knows uploadEndpoint (63555155) and cameraEndpoint.
        if (AppVersion.current().major < 12) return bytesField(UPLOAD_ENDPOINT, new byte[0]);
        return YoutubeiResponses.hasCreationSheet()
                ? YoutubeiResponses.creationSheetEndpoint()
                : bytesField(AppVersion.current().atLeast(14, 38) ? CAMERA_ENDPOINT : UPLOAD_ENDPOINT, new byte[0]);
    }

    private static byte[] topbar(Config config) {
        boolean newLayout = AppVersion.current().hasModernLayoutFamily()
                || (config != null && config.getBool("new_layout", false));
        ProtoWriter camera = new ProtoWriter();                      // abxa buttonRenderer
        camera.writeBytes(8, icon(ICON_VIDEO_CAMERA));
        camera.writeBytes(9, YoutubeiResponses.hasCreationSheet()
                ? YoutubeiResponses.creationSheetEndpoint()
                : bytesField(AppVersion.current().atLeast(14, 38) ? CAMERA_ENDPOINT : UPLOAD_ENDPOINT,
                new byte[0]));
        camera.writeBytes(10, stringMessage(YoutubeiResponses.tr("Create")));

        String email = signedInEmail(config);
        String name = YouTubeAuth.accountName();
        if (name.isEmpty()) name = email;
        String picture = YouTubeAuth.accountPhoto();
        ProtoWriter photo = new ProtoWriter();                       // afov
        photo.writeBytes(1, thumbnail(picture.isEmpty() ? DEFAULT_AVATAR
                : YoutubeiResponses.largeAvatar(picture), 240, 240));

        ProtoWriter header = new ProtoWriter();                      // ablu
        header.writeBytes(1, formattedString(name));
        header.writeBytes(2, photo.toByteArray());
        header.writeBytes(7, formattedString(email));

        ProtoWriter section = new ProtoWriter();                     // aeep
        String channel = ownChannel(config);
        if (!channel.isEmpty()) {
            ProtoWriter browse = new ProtoWriter();                  // abwg
            browse.writeString(2, channel);
            section.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_ACCOUNT_BOX,
                    YoutubeiResponses.tr("My channel"), bytesField(BROWSE_ENDPOINT, browse.toByteArray()))));
        }
        section.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_SWITCH_ACCOUNT,
                YoutubeiResponses.tr("Switch account"), bytesField(SIGN_IN_ENDPOINT, new byte[0]))));
        section.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_SETTINGS,
                YoutubeiResponses.tr("Settings"), bytesField(SETTINGS_ENDPOINT, new byte[0]))));
        section.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_EXIT,
                YoutubeiResponses.tr("Sign out"), bytesField(SIGN_OUT_ENDPOINT, new byte[0]))));

        ProtoWriter menu = new ProtoWriter();                        // aeen
        if (AppVersion.current().hasExplore()) {
            // 15.33 layout, as the current app draws it: toolbar title "Account", a header of
            // name / email / blue "Manage your Google Account", two groups, and the Privacy Policy
            // and Terms of Service footer. Field numbers are read from the 15.33.34 binary:
            //   multiPageMenuRenderer: header = 1, sections = 2, footer = 5, title = 6
            //   header (account header): name = 1, photo = 2, manage endpoint = 5, email = 9,
            //     manage text = 11 (drawn in the link colour)
            //   title = 6 {123890900 {text = 2}}
            //   footer = 5 {242554289 {text1 = 1, text2 = 2, endpoint1 = 4, endpoint2 = 5}}
            header = new ProtoWriter();
            header.writeBytes(1, formattedString(name));
            header.writeBytes(2, photo.toByteArray());
            header.writeBytes(5, urlEndpoint("https://myaccount.google.com/"));
            header.writeBytes(9, formattedString(email));
            header.writeBytes(11, formattedString(YoutubeiResponses.tr("Manage your Google Account")));
            menu.writeBytes(1, bytesField(ACTIVE_ACCOUNT_HEADER, header.toByteArray()));

            java.util.List<ProtoWriter> groups = new java.util.ArrayList<ProtoWriter>();
            if (AppVersion.current().hasNewPivotIcons()) {
                // 16.x and later, as 17.03 draws it: channel, incognito, add account | Premium,
                // purchases, time watched, your data | settings, help | Music, Kids.
                ProtoWriter n1 = new ProtoWriter();
                if (!channel.isEmpty()) {
                    ProtoWriter browse = new ProtoWriter();
                    browse.writeString(2, channel);
                    n1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_ACCOUNT_BOX,
                            YoutubeiResponses.tr("Your channel"), bytesField(BROWSE_ENDPOINT, browse.toByteArray()))));
                }
                n1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(504, YoutubeiResponses.tr("Turn on Incognito"),
                        urlEndpoint("https://www.youtube.com/"))));
                n1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(428, YoutubeiResponses.tr("Add account"),
                        bytesField(SIGN_IN_ENDPOINT, new byte[0]))));
                ProtoWriter n2 = new ProtoWriter();
                n2.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON15_PREMIUM, YoutubeiResponses.tr("Get YouTube Premium"),
                        urlEndpoint("https://www.youtube.com/premium"))));
                n2.writeBytes(1, bytesField(COMPACT_LINK, menuLink(4, YoutubeiResponses.tr("Purchases and memberships"),
                        urlEndpoint("https://www.youtube.com/paid_memberships"))));
                ProtoWriter hist2 = new ProtoWriter();
                hist2.writeString(2, "FElibrary");
                n2.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON15_TIME_WATCHED, YoutubeiResponses.tr("Time watched"),
                        bytesField(BROWSE_ENDPOINT, hist2.toByteArray()))));
                n2.writeBytes(1, bytesField(COMPACT_LINK, menuLink(631, YoutubeiResponses.tr("Your data in YouTube"),
                        urlEndpoint("https://myaccount.google.com/yourdata/youtube"))));
                ProtoWriter n3 = new ProtoWriter();
                n3.writeBytes(1, bytesField(COMPACT_LINK, menuLink(44, YoutubeiResponses.tr("Settings"),
                        bytesField(SETTINGS_ENDPOINT, new byte[0]))));
                n3.writeBytes(1, bytesField(COMPACT_LINK, menuLink(513, YoutubeiResponses.tr("Help & feedback"),
                        urlEndpoint("https://support.google.com/youtube"))));
                ProtoWriter n4 = new ProtoWriter();
                n4.writeBytes(1, bytesField(COMPACT_LINK, menuLink(879, YoutubeiResponses.tr("YouTube Music"),
                        urlEndpoint("https://music.youtube.com/"))));
                n4.writeBytes(1, bytesField(COMPACT_LINK, menuLink(880, YoutubeiResponses.tr("YouTube Kids"),
                        urlEndpoint("https://www.youtubekids.com/"))));
                groups.add(n1); groups.add(n2); groups.add(n3); groups.add(n4);
            } else {
            // 15.33 / 15.34 menu, in the order of the reference screenshot: Your channel, YouTube
            // Studio (external-link icon at the right), Time watched, Get YouTube Premium, Paid
            // memberships, Switch account, Turn on Incognito, Your data in YouTube | Settings,
            // Help and feedback.
            ProtoWriter g1 = new ProtoWriter();
            if (!channel.isEmpty()) {
                ProtoWriter browse = new ProtoWriter();
                browse.writeString(2, channel);
                g1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_ACCOUNT_BOX,
                        YoutubeiResponses.tr("Your channel"), bytesField(BROWSE_ENDPOINT, browse.toByteArray()))));
            }
            g1.writeBytes(1, bytesField(COMPACT_LINK, menuLinkSecondary(ICON15_STUDIO,
                    YoutubeiResponses.tr("YouTube Studio"), urlEndpoint("https://studio.youtube.com/"),
                    ICON15_OPEN_IN_NEW)));
            ProtoWriter hist = new ProtoWriter();
            hist.writeString(2, "FElibrary");
            g1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON15_TIME_WATCHED, YoutubeiResponses.tr("Time watched"),
                    bytesField(BROWSE_ENDPOINT, hist.toByteArray()))));
            g1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON15_PREMIUM_FILLED, YoutubeiResponses.tr("Get YouTube Premium"),
                    urlEndpoint("https://www.youtube.com/premium"))));
            g1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(321, YoutubeiResponses.tr("Paid memberships"),
                    urlEndpoint("https://www.youtube.com/paid_memberships"))));
            g1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_SWITCH_ACCOUNT, YoutubeiResponses.tr("Switch account"),
                    bytesField(SIGN_IN_ENDPOINT, new byte[0]))));
            g1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(504, YoutubeiResponses.tr("Turn on Incognito"),
                    urlEndpoint("https://www.youtube.com/"))));
            g1.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON15_YOUR_DATA, YoutubeiResponses.tr("Your data in YouTube"),
                    urlEndpoint("https://myaccount.google.com/yourdata/youtube"))));
            ProtoWriter g2 = new ProtoWriter();
            g2.writeBytes(1, bytesField(COMPACT_LINK, menuLink(ICON_SETTINGS, YoutubeiResponses.tr("Settings"),
                    bytesField(SETTINGS_ENDPOINT, new byte[0]))));
            g2.writeBytes(1, bytesField(COMPACT_LINK, menuLink(80, YoutubeiResponses.tr("Help and feedback"),
                    urlEndpoint("https://support.google.com/youtube"))));
            groups.add(g1); groups.add(g2);
            }
            for (ProtoWriter g : groups) {
                menu.writeBytes(2, bytesField(MENU_SECTION, g.toByteArray()));
            }


            ProtoWriter titleText = new ProtoWriter();
            titleText.writeBytes(2, formattedString(YoutubeiResponses.tr("Account")));
            menu.writeBytes(6, bytesField(MENU_TITLE, titleText.toByteArray()));

            ProtoWriter footer = new ProtoWriter();
            footer.writeBytes(1, formattedString(YoutubeiResponses.tr("Privacy Policy")));
            footer.writeBytes(2, formattedString(YoutubeiResponses.tr("Terms of Service")));
            footer.writeBytes(4, urlEndpoint("https://policies.google.com/privacy"));
            footer.writeBytes(5, urlEndpoint("https://www.youtube.com/t/terms"));
            menu.writeBytes(5, bytesField(MENU_FOOTER, footer.toByteArray()));
        } else {
        menu.writeBytes(1, bytesField(ACTIVE_ACCOUNT_HEADER, header.toByteArray()));
        menu.writeBytes(2, bytesField(MENU_SECTION, section.toByteArray()));
        }

        ProtoWriter avatar = new ProtoWriter();                      // afqs
        avatar.writeBytes(2, photo.toByteArray());
        avatar.writeBytes(3, bytesField(MULTI_PAGE_MENU, menu.toByteArray()));

        ProtoWriter bar = new ProtoWriter();                         // aedl
        // Search, as the app expects it here: a button with an empty searchEndpoint (afcn), which
        // opens the search box; with the avatar shown the menu's own search item goes away.
        ProtoWriter search = new ProtoWriter();                      // abxa
        search.writeBytes(8, icon(ICON_SEARCH));
        search.writeBytes(9, bytesField(SEARCH_ENDPOINT, new byte[0]));
        search.writeBytes(10, stringMessage(YoutubeiResponses.tr("Search")));

        // 15.49 and below always keep camera on header; 16.01+ defaults to pivot bar unless header_create is set
        boolean showHeaderCamera = (!AppVersion.current().atLeast(16, 1)
                && !YoutubeiResponses.createInClassicPivot(config))
                || (AppVersion.current().atLeast(16, 1) && config != null
                && config.getBool("header_create", false));
        if (showHeaderCamera) {
            bar.writeBytes(4, bytesField(TOPBAR_BUTTON, camera.toByteArray()));
        }
        // 13.0 to 15.19 have Notifications in the bottom bar, so the header has no bell.
        if (!AppVersion.current().isV13ToV1519()) {
            bar.writeBytes(4, bytesField(TOPBAR_BUTTON, notificationsButton().toByteArray()));
        }
        bar.writeBytes(4, bytesField(TOPBAR_BUTTON, search.toByteArray()));
        bar.writeBytes(4, bytesField(TOPBAR_AVATAR, avatar.toByteArray()));
        return bar.toByteArray();
    }

    /**
     * The header of a signed-out 14.38+ app: search and the account icon, which opens the account
     * picker (the "Accounts" dialog). It is a plain button because the avatar renderer only reads a
     * multiPageMenu and would ignore the picker endpoint.
     */
    private static byte[] guestTopbar(Config config) {
        ProtoWriter account = new ProtoWriter();                     // abxa
        account.writeBytes(8, icon(ICON_ACCOUNT_CIRCLE));
        account.writeBytes(9, bytesField(SIGN_IN_ENDPOINT, new byte[0]));
        account.writeBytes(10, stringMessage(YoutubeiResponses.tr("Sign in")));

        ProtoWriter search = new ProtoWriter();
        search.writeBytes(8, icon(ICON_SEARCH));
        search.writeBytes(9, bytesField(SEARCH_ENDPOINT, new byte[0]));
        search.writeBytes(10, stringMessage(YoutubeiResponses.tr("Search")));

        // Signed out: no create (camera) or notifications (bell) buttons on top bar
        ProtoWriter bar = new ProtoWriter();
        bar.writeBytes(4, bytesField(TOPBAR_BUTTON, search.toByteArray()));
        bar.writeBytes(4, bytesField(TOPBAR_BUTTON, account.toByteArray()));
        return bar.toByteArray();
    }

    /** urlEndpoint (ext 49679253): {url = 1}. */
    static byte[] urlEndpoint(String url) {
        ProtoWriter u = new ProtoWriter();
        u.writeString(1, url);
        return bytesField(49679253, u.toByteArray());
    }

    private static final String PROXY_BASE = "http://127.0.0.1:8080/proxy/";

    private static byte[] menuThumbnail(String url, int width, int height) {
        ProtoWriter thumb = new ProtoWriter();
        thumb.writeBytes(1, thumbnail(url, width, height));
        ProtoWriter thumbs = new ProtoWriter();
        thumbs.writeBytes(1, thumb.toByteArray());
        return thumbs.toByteArray();
    }

    private static byte[] menuThumbnailLink(String imageUrl, String title, byte[] endpoint) {
        ProtoWriter link = new ProtoWriter();
        link.writeBytes(2, menuThumbnail(imageUrl, 96, 96));
        link.writeBytes(3, formattedString(title));
        link.writeBytes(4, endpoint);
        return link.toByteArray();
    }

    /** compactLinkRenderer acgl: icon = 1, title = 3, navigationEndpoint = 4. */
    private static byte[] menuLink(int iconType, String title, byte[] endpoint) {
        ProtoWriter link = new ProtoWriter();
        link.writeBytes(1, icon(iconType));
        link.writeBytes(3, formattedString(title));
        link.writeBytes(4, endpoint);
        return link.toByteArray();
    }

    /**
     * A menu row with a second icon at its right edge (compactLinkRenderer Lawph field 7 = icon,
     * drawn by the client's compact_link_secondary_icon stub). Used for "YouTube Studio", which
     * leaves the app.
     */
    private static byte[] menuLinkSecondary(int iconType, String title, byte[] endpoint, int secondaryIconType) {
        ProtoWriter link = new ProtoWriter();
        link.writeBytes(1, icon(iconType));
        link.writeBytes(3, formattedString(title));
        link.writeBytes(4, endpoint);
        link.writeBytes(7, icon(secondaryIconType));
        return link.toByteArray();
    }

    /** Icon adkz {iconType = 1}. */
    private static byte[] icon(int iconType) {
        ProtoWriter writer = new ProtoWriter();
        writer.writeInt32(1, iconType);
        writer.writeInt32(2, 2);
        writer.writeInt32(3, 2);
        return writer.toByteArray();
    }

    /**
     * The account's own channel id: its handle from youtube.com's account list, resolved once to
     * the channel's id and kept.
     */
    static String ownChannel(Config config) {
        String channel = YouTubeAuth.ownChannel();
        if (!channel.isEmpty()) return channel;
        try {
            JSONObject accounts = InnertubeEndpoint.request("account/accounts_list",
                    InnertubeEndpoint.context(config), config);
            java.util.regex.Matcher handle = java.util.regex.Pattern
                    .compile("\"isSelected\":true.*?\"channelHandle\":\\{\"simpleText\":\"(@[^\"]+)\"")
                    .matcher(accounts.toString());
            if (!handle.find()) return "";
            JSONObject resolved = InnertubeEndpoint.request("navigation/resolve_url",
                    InnertubeEndpoint.context(config).put("url", "https://www.youtube.com/" + handle.group(1)),
                    config);
            java.util.regex.Matcher id = java.util.regex.Pattern
                    .compile("\"browseId\":\"(UC[A-Za-z0-9_-]{22})\"").matcher(resolved.toString());
            if (id.find()) {
                YouTubeAuth.saveOwnChannel(id.group(1));
                return id.group(1);
            }
        } catch (Exception e) {
            android.util.Log.w(TAG, "own channel lookup failed: " + e);
        }
        return "";
    }

    // ------------------------------------------------------------------ continuation tokens

    /**
     * Tokens for the endless lists. The app only sends them back, so the proxy keeps no state
     * for them: a token says which list it belongs to, how far that list got and what it is
     * about ("vtp1|s|40|cats" is the search for cats from result 40 on).
     */
    private static final String TOKEN_PREFIX = "vtp1|";
    private static final String SEARCH_TOKEN = "s";
    private static final String COMMENTS_TOKEN = "c";
    /** The comments newest first, as the comments' sort menu chooses them. */
    private static final String NEWEST_COMMENTS_TOKEN = "cn";
    /** Top comments chosen in the sort menu (its pages after the first are "ci"). */
    private static final String TOP_COMMENTS_SORT_TOKEN = "cs";
    /** Top comments continued in their own section (apps from 12 on). */
    private static final String SECTION_COMMENTS_TOKEN = "ci";

    /** The first replies-page request (15.33.34 replies panel). */
    private static final String REPLIES_TOKEN = "cr";
    /** Later pages of that replies panel; carries an opaque upstream continuation token. */
    private static final String REPLIES_PAGE_TOKEN = "crp";
    /** An answer with nothing in it: the collapsed comments box has no list below it. */
    private static final String EMPTY_TOKEN = "ce";

    static String repliesToken(String videoId, String commentId) {
        return continuationToken(REPLIES_TOKEN, 0, videoId + "|" + commentId);
    }

    /** The next page of a replies list, encoded as a compact URL-safe proxy continuation. */
    private static String repliesPageToken(String videoId, String commentId, String upstreamToken) {
        String encoded = android.util.Base64.encodeToString(upstreamToken.getBytes(java.nio.charset.Charset.forName("UTF-8")),
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        return continuationToken(REPLIES_PAGE_TOKEN, 0, videoId + "|" + commentId + "|" + encoded);
    }

    static String emptyToken(String videoId) {
        return continuationToken(EMPTY_TOKEN, 0, videoId);
    }

    /** The reload tokens of the comments' sort menu: top comments, newest first. */
    static String commentsSortToken(String videoId, boolean newest) {
        return continuationToken(newest ? NEWEST_COMMENTS_TOKEN : TOP_COMMENTS_SORT_TOKEN, 0, videoId);
    }
    private static final String UPLOADS_TOKEN = "u";
    /** The Videos tab sorted by popularity and oldest first (ChannelEndpoint.SORT_*). */
    private static final String POPULAR_TOKEN = "up";
    private static final String OLDEST_TOKEN = "uo";

    /** The reload token of a "Sort by" choice: 0 newest, 1 most popular, 2 oldest. */
    static String sortToken(int sort, String channelId) {
        return continuationToken(sort == 1 ? POPULAR_TOKEN : sort == 2 ? OLDEST_TOKEN : UPLOADS_TOKEN,
                0, channelId);
    }
    /** The Community tab and the Playlists tab of a channel load further pages too. */
    private static final String COMMUNITY_TOKEN = "p";
    private static final String PLAYLISTS_TOKEN = "l";
    private static final String RELATED_TOKEN = "r";

    private static String continuationToken(String kind, int offset, String argument) {
        return TOKEN_PREFIX + kind + "|" + offset + "|" + argument;
    }

    /** {kind, offset, argument} of one of this proxy's tokens, or null for anything else. */
    private static String[] parseToken(String token) {
        if (token == null || !token.startsWith(TOKEN_PREFIX)) return null;
        String[] parts = token.substring(TOKEN_PREFIX.length()).split("\\|", 3);
        if (parts.length < 3 || parts[0].isEmpty() || parts[2].isEmpty()) return null;
        try {
            Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        return parts;
    }

    /**
     * How far a list may be scrolled. The offset is clamped, so a token is only written while it
     * stays below the limit: a clamped offset would answer the same page again and the list would
     * never end.
     */
    private static final int MAX_OFFSET = 1000;

    private static int tokenOffset(String[] parts) {
        int offset = Integer.parseInt(parts[1]);
        return offset < 0 ? 0 : Math.min(offset, MAX_OFFSET);
    }

    /** The token for the entries after this page, or "" when the list ends here. */
    private static String nextToken(String kind, int offset, int count, boolean more, String argument) {
        if (!more || count <= 0 || offset + count >= MAX_OFFSET) return "";
        return continuationToken(kind, offset + count, argument);
    }

    private static List<InnertubeEndpoint.Video> slice(List<InnertubeEndpoint.Video> videos,
                                                       int offset, int limit) {
        int start = Math.min(offset, videos.size());
        int count = Math.min(limit, videos.size() - start);
        List<InnertubeEndpoint.Video> page = new ArrayList<InnertubeEndpoint.Video>(count);
        for (int i = start; i < start + count; i++) page.add(videos.get(i));
        return page;
    }

    private static final java.util.Map<String, String> NO_AVATARS =
            java.util.Collections.unmodifiableMap(new java.util.HashMap<String, String>());

    /**
     * The channel pictures the feed cards of the 2017 apps show left of the title. Ones already
     * known are free; the rest are looked up at once, with a budget, because the feed they
     * belong to is then kept for an hour. A channel that does not answer in time keeps the
     * default picture.
     */
    /**
     * Wide Up next cards (15.33+) show the channel picture; related videos that arrive without one
     * get it from the same budgeted lookup the Home feed uses.
     */
    private static void fillRelatedAvatars(List<InnertubeEndpoint.Video> videos, Config config) {
        if (!AppVersion.current().hasWideVideoCards() || videos == null || videos.isEmpty()) return;
        java.util.Map<String, String> found = feedAvatars(videos, config);
        for (InnertubeEndpoint.Video video : videos) {
            if (video.channelAvatar.isEmpty()) {
                String avatar = found.get(video.channelId);
                if (avatar != null) video.channelAvatar = avatar;
            }
        }
    }

    private static java.util.Map<String, String> feedAvatars(List<InnertubeEndpoint.Video> videos,
                                                             Config config) {
        java.util.Map<String, String> found = new java.util.HashMap<String, String>();
        List<String> missing = new ArrayList<String>();
        synchronized (AVATARS) {
            for (InnertubeEndpoint.Video video : videos) {
                String id = video.channelId;
                // Most feed answers carry the picture already; only the rest is looked up.
                if (!video.channelAvatar.isEmpty() || !id.matches("UC[A-Za-z0-9_-]{22}")
                        || found.containsKey(id) || missing.contains(id)) {
                    continue;
                }
                String avatar = AVATARS.get(id);
                if (avatar != null) found.put(id, avatar);
                else missing.add(id);
            }
        }
        if (missing.isEmpty()) return found;
        List<Future<ChannelEndpoint.ChannelInfo>> pending =
                new ArrayList<Future<ChannelEndpoint.ChannelInfo>>(missing.size());
        for (String id : missing) pending.add(LOADERS.submit(new ChannelInfoTask(id, config)));
        long deadline = System.currentTimeMillis() + AVATAR_BUDGET_MS;
        for (int i = 0; i < pending.size(); i++) {
            try {
                long left = deadline - System.currentTimeMillis();
                ChannelEndpoint.ChannelInfo info = pending.get(i).get(Math.max(1, left),
                        TimeUnit.MILLISECONDS);
                if (info.avatar.isEmpty()) continue;
                found.put(missing.get(i), info.avatar);
                synchronized (AVATARS) {
                    AVATARS.put(missing.get(i), info.avatar);
                }
            } catch (Exception e) {
                // The lookup keeps running and fills the cache for the next time the feed is built.
                android.util.Log.i(TAG, "No channel picture for " + missing.get(i) + " yet");
            }
        }
        return found;
    }

    /** How long a feed waits for the channel pictures it does not know yet. */
    private static final long AVATAR_BUDGET_MS = 2500;

    /** Channel avatars of pages already answered, so later pages show the same picture. */
    private static final java.util.Map<String, String> AVATARS =
            new java.util.LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, String> eldest) {
                    return size() > 32;
                }
            };

    // ------------------------------------------------------------------ browse

    /** The leanback app's sidebar pages; null for a page handled by the common code. */
    private byte[] tvBrowse(String id, String gl, long now, Config config, Context context)
            throws Exception {
        ProtoWriter list = new ProtoWriter();
        if (id.equals("default") || id.startsWith("FEwhat_to_watch")) {
            List<InnertubeEndpoint.Video> home = YouTubeAuth.signedIn()
                    ? InnertubeEndpoint.accountFeed("FEwhat_to_watch", 30, config, gl)
                    : InnertubeEndpoint.homeRecommendations(30, config, gl);
            TvResponses.shelf(list, "Recommended", home, now);
            TvResponses.shelf(list, "Popular on YouTube", popular(gl, "", 20, config), now);
            TvResponses.shelf(list, "Music", popular(gl, "Music", 20, config), now);
        } else if (id.startsWith("FEtrending")) {
            TvResponses.shelf(list, "Popular on YouTube", popular(gl, "", 30, config), now);
        } else if (id.startsWith("FEmusic")) {
            TvResponses.shelf(list, "Music", popular(gl, "Music", 30, config), now);
        } else if (id.equals("FEsubscriptions") || id.equals("FEhistory") || id.equals("VLWL")) {
            String title = id.equals("VLWL") ? "Watch Later"
                    : id.equals("FEhistory") ? "History" : "Subscriptions";
            TvResponses.shelf(list, title, InnertubeEndpoint.accountFeed(id, 30, config, gl), now);
        } else if (id.startsWith("UC") || id.startsWith("@")) {
            String channelId = ChannelEndpoint.resolveChannelId(id, config);
            if (channelId.matches("UC[A-Za-z0-9_-]{22}")) {
                ChannelEndpoint.Uploads uploads = ChannelEndpoint.loadUploads(channelId, 30, config);
                String title = uploads.channelName.isEmpty() ? "Uploads" : uploads.channelName;
                TvResponses.shelf(list, title, uploads.videos, now);
            } else {
                return null;
            }
        } else {
            return null;
        }
        return TvResponses.browse(list);
    }

    private static NanoHTTPD.Response blockedChannel() {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.BAD_REQUEST, "text/plain",
                "400: channel blocked");
    }

    private NanoHTTPD.Response browse(BareAndroidRequestProto.Root request, NanoHTTPD.IHTTPSession session,
                                      Config config, Context context) throws Exception {
        String id = request.getBrowseId();
        int version = clientMajorVersion(request, session);
        String gl = InnertubeEndpoint.popularRegion(requestRegion(request), config);
        if (!request.getContinuation().isEmpty()) {
            return browseContinuation(request.getContinuation(), config, context);
        }
        // The app's own replies panel sends the command's first field as the browse id.
        if (id.startsWith(TOKEN_PREFIX + REPLIES_TOKEN + "|")) {
            return browseContinuation(id, config, context);
        }
        if (id.isEmpty()) id = "FEwhat_to_watch";
        long now = System.currentTimeMillis();
        String ua = session.getHeaders().get("user-agent");
        boolean isTv = version == 1 || (ua != null && ua.toLowerCase(java.util.Locale.US).contains("youtube.tv"))
                || "7".equals(session.getHeaders().get("x-youtube-client-name"));
        if (isTv) {
            byte[] tv = tvBrowse(id, gl, now, config, context);
            if (tv != null) return protobuf(tv);
        }
        android.util.Log.i(TAG, "browse " + id + " (app " + version + ", country " + gl + ")");

        // 11.x: Back re-requests the browse id of the tab that was open (FEtrending, FEsubscriptions,
        // FEaccount). Those ids used to get a single-page answer without the tab bar, so the tabs
        // vanished. Answer with the whole tabbed home, that tab selected.
        String selectedTab = null;
        if (version >= 11 && version < YoutubeiResponses.PIVOT_BAR_VERSION && request.getParams().isEmpty()
                && (id.equals("FEtrending") || id.equals("FEsubscriptions") || id.equals("FEaccount"))) {
            selectedTab = id;
            id = "FEwhat_to_watch";
            android.util.Log.i(TAG, "browse " + selectedTab + " -> tabbed home, tab selected");
        }
        // The Shorts shelf setting is part of the Home cache key, so switching it shows at once.
        final String selSuffix = (selectedTab == null ? "" : "_sel" + selectedTab)
                + (YoutubeiResponses.shortsShelfEnabled() ? "_shelf_byline" : "");

        if (YoutubeiResponses.CHANNEL_SETTINGS_BROWSE_ID.equals(id)) {
            // The own channel's cogwheel. Not implemented yet: HTTP 400 is the intended result for now.
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.BAD_REQUEST, "text/plain",
                    "400: channel settings are not implemented yet");
        }

        // The channel header's Block button. A blocked channel's page, its tabs included, answers
        // HTTP 400, which the app shows as "There was a problem with the server [400]". Unblocking
        // is in the proxy: Settings > Blocked.
        // Know the account's own channel first: it is exempt from blocking.
        if (YouTubeAuth.signedIn() && (id.startsWith("UC") || id.startsWith(BlockList.BLOCK_PAGE))) {
            ownChannel(config);
        }
        if (id.startsWith(BlockList.BLOCK_PAGE)) {
            String channel = id.substring(BlockList.BLOCK_PAGE.length());
            BlockList.blockChannel(channel, BlockList.nameOf(channel));
            return blockedChannel();
        }
        if (id.startsWith("UC") && BlockList.channelBlocked(id, "")) return blockedChannel();
        // Settings > Date filter: a channel created after the cutoff date is not shown.
        if (id.startsWith("UC") && DateFilter.channelTooNew(id, config)) return blockedChannel();
        // Settings > Hidden countries: a channel from a listed country is not shown.
        if (id.startsWith("UC") && CountryFilter.channelHidden(id, config)) return blockedChannel();

        // A tapped Home chip: its own videos, with the chip bar kept and that chip selected.
        YoutubeiResponses.ACTIVE_CHIP.set("");
        String chipParams = request.getParams();
        if (id.startsWith("FEwhat_to_watch") && chipParams.startsWith(InnertubeEndpoint.CHIP_PARAMS)) {
            String token = chipParams.substring(InnertubeEndpoint.CHIP_PARAMS.length());
            List<InnertubeEndpoint.Video> videos = token.startsWith(InnertubeEndpoint.CATEGORY_CHIP)
                    ? popular(gl, token.substring(InnertubeEndpoint.CATEGORY_CHIP.length()), 30, config)
                    : InnertubeEndpoint.chipFeed(token, 30, config, gl);
            YoutubeiResponses.ACTIVE_CHIP.set(token);
            return protobuf(YoutubeiResponses.home(version, videos, videos, now,
                    feedAvatars(videos, config), null, null, null));
        }
        // Settings > Date filter: Home comes a few videos at a time and goes on as it is scrolled.
        // Not cached: the later pages have to follow on from this one.
        if (id.startsWith("FEwhat_to_watch") && DateFilter.active()) {
            InnertubeEndpoint.RelatedPage first = InnertubeEndpoint.datedHome(0, config, gl);
            List<InnertubeEndpoint.Video> home = first.videos;
            boolean v11 = version >= 11;
            // Only the 11.x tab strip shows these with Home; newer apps ask when their tab is opened.
            boolean account = v11 && version < YoutubeiResponses.PIVOT_BAR_VERSION && YouTubeAuth.signedIn();
            YoutubeiResponses.HOME_NEXT.set(
                    nextToken(HOME_TOKEN, 0, home.size(), first.hasMore, "date"));
            try {
                return protobuf(YoutubeiResponses.home(version, home,
                        v11 ? home : popular(gl, "Music", 20, config), now,
                        v11 && version >= YoutubeiResponses.PIVOT_BAR_VERSION
                                ? feedAvatars(home, config) : NO_AVATARS,
                        account ? InnertubeEndpoint.accountFeed("FEsubscriptions", 40, config) : null,
                        account ? InnertubeEndpoint.subscribedChannels(config) : null, selectedTab));
            } finally {
                YoutubeiResponses.HOME_NEXT.remove();
            }
        }
        if (id.startsWith("FEwhat_to_watch") && YouTubeAuth.signedIn()) {
            // Signed in: the account's own recommendations, as youtube.com shows them.
            String key = "home_account_" + gl + "_" + Integer.toHexString(YouTubeAuth.accountName().hashCode()) + "_"
                    + (version == 1 ? "tv1_shelves_v3_country" : version >= YoutubeiResponses.PIVOT_BAR_VERSION
                    ? "v12_chiprow65_country" : version >= 11 ? "v11_country" : "v10_country") + selSuffix;
            byte[] cached = cached(context, key, POPULAR_MAX_AGE_MS);
            if (cached != null) return protobuf(cached);
            List<InnertubeEndpoint.Video> home = InnertubeEndpoint.accountFeed("FEwhat_to_watch", 30, config, gl);
            if (home.isEmpty()) home = InnertubeEndpoint.homeRecommendations(30, config, gl);
            if (!home.isEmpty()) {
                boolean v11 = version >= 11;
                List<InnertubeEndpoint.Video> second = v11 ? home : popular(gl, "Music", 20, config);
                List<InnertubeEndpoint.Video> subs = v11 && YouTubeAuth.signedIn()
                        ? InnertubeEndpoint.accountFeed("FEsubscriptions", 40, config) : null;
                List<String[]> channelBar = v11 && YouTubeAuth.signedIn()
                        ? InnertubeEndpoint.subscribedChannels(config) : null;
                byte[] answer = YoutubeiResponses.home(version, home, second, now,
                        v11 && version >= YoutubeiResponses.PIVOT_BAR_VERSION
                                ? feedAvatars(home, config) : NO_AVATARS, subs, channelBar, selectedTab);
                store(context, key, answer);
                return protobuf(answer);
            }
        }
        if (id.startsWith("FEwhat_to_watch")) {
            final boolean v11 = version >= 11;
            String key = "home_" + gl + "_"
                    + (version == 1 ? "tv1_shelves_v3"
                    : version >= YoutubeiResponses.PIVOT_BAR_VERSION ? "v12_chiprow65" : v11 ? "v11" : "v10")
                    + selSuffix;
            TasteProfile taste = TasteProfile.get(context);
            boolean profiled = taste.ready();
            // With a date set, Home follows every search and watched video.
            if (profiled || DateFilter.active()) key += "_" + taste.signature();
            byte[] cached = cached(context, key, profiled ? PROFILE_MAX_AGE_MS : POPULAR_MAX_AGE_MS);
            if (cached != null) return protobuf(cached);
            List<InnertubeEndpoint.Video> home = InnertubeEndpoint.homeRecommendations(30, config, gl);
            if (home.isEmpty() && profiled) home = profiledFeed(taste, gl, config, context);
            if (home.isEmpty()) home = popular(gl, "", 30, config);
            List<InnertubeEndpoint.Video> second = v11 ? home : popular(gl, "Music", 20, config);
            List<InnertubeEndpoint.Video> subs = v11 && YouTubeAuth.signedIn()
                    ? InnertubeEndpoint.accountFeed("FEsubscriptions", 40, config) : null;
            List<String[]> channelBar = v11 && YouTubeAuth.signedIn()
                    ? InnertubeEndpoint.subscribedChannels(config) : null;
            byte[] answer = YoutubeiResponses.home(version, home, second, now,
                    v11 && version >= YoutubeiResponses.PIVOT_BAR_VERSION
                            ? feedAvatars(home, config) : NO_AVATARS, subs, channelBar, selectedTab);
            if (!home.isEmpty()) store(context, key, answer);
            return protobuf(answer);
        }
        if (id.startsWith("FEtrending") || id.startsWith("FEexplore") || id.startsWith("FEmusic")) {
            boolean music = id.startsWith("FEmusic");
            // 15.33's bottom bar has Explore where the older apps have Trending; it is served the
            // same chart (and the same category bar), under its own browse id so that picking a
            // category stays inside the tab.
            boolean explore = id.startsWith("FEexplore");
            // A category of the Trending tab's bar ("vtpcat:Gaming"), or the whole chart.
            String params = request.getParams();
            String category = music ? "Music" : "";
            if (!music && params.startsWith(CATEGORY_PARAMS)) {
                String chosen = params.substring(CATEGORY_PARAMS.length());
                for (String known : TRENDING_CATEGORIES) if (known.equals(chosen)) category = chosen;
            }
            boolean feedCards = AppVersion.current().hasWideVideoCards();
            if (explore && feedCards && AppVersion.current().atLeast(15, 33) && !params.startsWith(CATEGORY_PARAMS)) {
                // v116: the Explore tab itself: the category tiles, then the Trending videos.
                String homeKey = "exploretiles_" + gl + "_v1";
                byte[] homeCached = cached(context, homeKey, POPULAR_MAX_AGE_MS);
                if (homeCached != null) return protobuf(homeCached);
                List<InnertubeEndpoint.Video> trending = popular(gl, "", 30, config);
                byte[] page = YoutubeiResponses.explorePage(CATEGORY_PARAMS, trending, now,
                        feedAvatars(trending, config));
                if (!trending.isEmpty()) store(context, homeKey, page);
                return protobuf(page);
            }
            String key = (music ? "music_" : explore ? "explore_" : "trending_") + gl
                    + (category.isEmpty() || music ? "" : "_" + category)
                    + (feedCards ? "_v12" : "");
            boolean chips = feedCards && !music && AppVersion.current().atLeast(15, 33);
            if (chips) key += "_chips65";
            byte[] cached = cached(context, key, POPULAR_MAX_AGE_MS);
            if (cached != null) return protobuf(cached);
            List<InnertubeEndpoint.Video> videos = popular(gl, category, 30, config);
            String chartTitle = explore ? "Explore" : "Trending";
            String title = music ? "Music" : category.isEmpty() ? YoutubeiResponses.tr(chartTitle)
                    : YoutubeiResponses.tr(category);
            if (chips) {
                byte[] answer = YoutubeiResponses.categoryChipList(explore ? "FEexplore" : "FEtrending",
                        title, videos, now, feedAvatars(videos, config), CATEGORY_PARAMS,
                        TRENDING_CATEGORIES, music ? "" : category);
                if (!videos.isEmpty()) store(context, key, answer);
                return protobuf(answer);
            }
            com.viitube.proxy.proto.ChannelBarProto bar = feedCards && !music
                    ? categoryBar(explore ? "FEexplore" : "FEtrending") : null;
            byte[] answer = YoutubeiResponses.videoList(music ? "FEmusic" : explore ? "FEexplore" : "Trending",
                    title, videos, now, feedCards, feedCards ? feedAvatars(videos, config) : NO_AVATARS,
                    bar, null);
            if (!videos.isEmpty()) store(context, key, answer);
            return protobuf(answer);
        }
        if (id.startsWith("FEshorts")) {
            List<InnertubeEndpoint.Video> videos =
                    new ArrayList<InnertubeEndpoint.Video>(InnertubeEndpoint.recentShorts(config));
            for (String query : new String[]{"#shorts", "shorts", "short video"}) {
                if (!videos.isEmpty()) break;
                try {
                    InnertubeEndpoint.SearchPage page = InnertubeEndpoint.searchPage(query, 1, 20, config, context);
                    for (InnertubeEndpoint.Video v : InnertubeEndpoint.completeFeedVideos(page.videos)) {
                        int seconds = v.duration.isEmpty() ? 0 : InnertubeEndpoint.durationSecondsPublic(v.duration);
                        if (seconds > 0 && seconds <= 60) videos.add(v);
                    }
                } catch (Exception e) {
                    android.util.Log.i(TAG, "Shorts query " + query + " failed: " + e);
                }
                if (!videos.isEmpty()) break;
            }
            if (!videos.isEmpty()) {
                String videoId = videos.get(0).id;
                boolean slim = version >= YoutubeiResponses.PIVOT_BAR_VERSION;
                boolean withComments = slim && config.getBool("show_comments", true);
                InnertubeEndpoint.WatchPage page = InnertubeEndpoint.watchPage(videoId, PAGE_SIZE, config, context);
                TasteProfile.get(context).rememberWatch(videoId, page.video.channelId);
                TasteProfile.get(context).rememberWatched(page.video.title, page.video.channel);
                List<InnertubeEndpoint.Comment> comments = new ArrayList<InnertubeEndpoint.Comment>();
                String relatedToken = withComments ? ""
                        : nextToken(RELATED_TOKEN, 0, page.related.size(), true, videoId);
                boolean sortable = version >= YoutubeiResponses.PIVOT_BAR_VERSION;
                String moreComments = !withComments ? ""
                        : continuationToken(sortable ? SECTION_COMMENTS_TOKEN : COMMENTS_TOKEN, comments.size(), videoId);
                YoutubeiResponses.Queue queue = queue(videoId, "", 0, config);
                if (YouTubeAuth.signedIn()) ownChannel(config);
                fillRelatedAvatars(page.related, config);
                byte[] answer = YoutubeiResponses.next(page, System.currentTimeMillis(), version,
                        relatedToken, moreComments, comments, queue, config);
                return protobuf(answer);
            }
        }
        // Signed out: the native "sign in" pages, not a public feed. Keep these before the feeds.
        if (!YouTubeAuth.signedIn() && AppVersion.current().atLeast(13, 0)) {
            if (id.startsWith("FEsubscriptions")) return protobuf(YoutubeiResponses.subscriptions(false));
            if (id.startsWith("FElibrary")) return protobuf(YoutubeiResponses.libraryZeroState());
        }
        if (id.startsWith("FEsubscriptions")) {
            List<InnertubeEndpoint.Video> videos = null;
            if (YouTubeAuth.signedIn()) {
                videos = InnertubeEndpoint.accountFeed("FEsubscriptions", 40, config);
            }
            if (videos == null || videos.isEmpty()) {
                videos = InnertubeEndpoint.homeRecommendations(40, config, gl);
            }
            if (videos == null || videos.isEmpty()) {
                videos = popular(gl, "", 40, config);
            }
            boolean feedCards = AppVersion.current().hasWideVideoCards();
            // v89: the Shorts shelf shows only the subscribed channels' Shorts.
            List<InnertubeEndpoint.Video> shorts = new ArrayList<InnertubeEndpoint.Video>();
            if (feedCards && YoutubeiResponses.shortsShelfEnabled() && YouTubeAuth.signedIn()) {
                java.util.Set<String> subscribed = new java.util.LinkedHashSet<String>();
                for (String[] channel : InnertubeEndpoint.subscribedChannels(config)) {
                    subscribed.add(channel[0]);
                }
                // Channels that uploaded lately (they are in the feed) are asked first.
                java.util.Set<String> ids = new java.util.LinkedHashSet<String>();
                if (videos != null) {
                    for (InnertubeEndpoint.Video v : videos) {
                        if (subscribed.contains(v.channelId)) ids.add(v.channelId);
                    }
                }
                ids.addAll(subscribed);
                shorts = InnertubeEndpoint.channelShorts(new ArrayList<String>(ids), config);
                if (videos != null) {
                    videos = new ArrayList<InnertubeEndpoint.Video>(videos);
                    removeShorts(videos, shorts);
                }
            }
            List<String[]> channelBar = YouTubeAuth.signedIn() ? InnertubeEndpoint.subscribedChannels(config) : null;
            try {
                if (!shorts.isEmpty()) YoutubeiResponses.LIST_SHELF.set(YoutubeiResponses.shortsShelf(shorts));
                byte[] answer = YoutubeiResponses.videoList("FEsubscriptions", "Subscriptions", videos, now,
                        feedCards, feedCards ? feedAvatars(videos, config) : NO_AVATARS, channelBar,
                        AppVersion.current().atLeast(15, 33)
                                && config != null && config.getBool("subs_channel_shelf", false));
                return protobuf(answer);
            } finally {
                YoutubeiResponses.LIST_SHELF.remove();
            }
        }
        if (id.equals(YoutubeiResponses.ALL_CHANNELS) && YouTubeAuth.signedIn()) {
            // "ALL" of the Subscriptions bar: every subscribed channel.
            return protobuf(YoutubeiResponses.channelList(id, YoutubeiResponses.tr("Subscriptions"),
                    InnertubeEndpoint.subscribedChannels(config)));
        }
        if (isNotificationsId(id)) {
            // The Notifications tab of the 15.33 bottom bar: the account's notifications as a video list.
            boolean activityPage = id.toLowerCase(java.util.Locale.US).startsWith("feactivity");
            String lowerId = id.toLowerCase(java.util.Locale.US);
            // The chips of the Notifications page: Comments and Mentions show part of the inbox.
            String filter = activityPage ? "" : lowerId.contains("mentions") ? "mentions"
                    : lowerId.contains("comments") ? "comments" : "";
            String pageId = activityPage ? id : filter.isEmpty() ? "FEnotifications_inbox"
                    : "FEnotifications_" + filter;
            String pageTitle = activityPage ? "Activity" : YoutubeiResponses.notificationsPageTitle();
            if (!YouTubeAuth.signedIn()) {
                return protobuf(YoutubeiResponses.notificationsSignedOut(pageId, pageTitle));
            }
            // The app's own Notifications page: its rows (Today / This week ...), one per notification.
            // Signed in with nothing to show, notificationList supplies the native icon-message empty state.
            // Keep the response tab identifier aligned with the browse id the Activity pivot
            // actually requested. Returning FEnotifications_inbox for an FEactivity request can
            // make older clients retain the previous browse header/tab state.
            String language = InnertubeEndpoint.hl(config);
            String key = "notifications_" + Integer.toHexString(YouTubeAuth.accountName().hashCode())
                    + "_" + pageId + "_" + Integer.toHexString(language.hashCode()) + "_v7";
            byte[] cached = cached(context, key, 2L * 60 * 1000);
            if (cached != null) return protobuf(cached);
            List<InnertubeEndpoint.Notification> inbox = InnertubeEndpoint.notificationInbox(40, config);
            InnertubeEndpoint.resetUnseenNotificationCount();
            List<InnertubeEndpoint.Notification> shown = new java.util.ArrayList<InnertubeEndpoint.Notification>();
            for (InnertubeEndpoint.Notification n : inbox) {
                boolean mention = n.message.toLowerCase(java.util.Locale.US).contains("mention");
                if (filter.isEmpty() || ("comments".equals(filter) && !n.commentId.isEmpty())
                        || ("mentions".equals(filter) && mention)) {
                    shown.add(n);
                }
            }
            byte[] answer = YoutubeiResponses.notificationList(pageId, pageTitle, shown, filter);
            if (!shown.isEmpty()) store(context, key, answer);
            return protobuf(answer);
        }
        if (id.startsWith("FEhistory")) {
            // The Library's History row: everything the account watched, newest first.
            List<InnertubeEndpoint.Video> watched = InnertubeEndpoint.watchHistory(40, config);
            // Compact rows (small thumbnail left; title, channel, "age - views", 3-dot menu), not the
            // wide feed cards: that is how the History list looks in the target screenshot (89364).
            return protobuf(YoutubeiResponses.historyList(watched, now, false, NO_AVATARS));
        }
        if (id.startsWith("FEmy_videos")) {
            String myChannel = ownChannel(config);
            List<InnertubeEndpoint.Video> uploads = new java.util.ArrayList<InnertubeEndpoint.Video>();
            if (!myChannel.isEmpty()) {
                try {
                    uploads = ChannelEndpoint.loadUploads(myChannel, 30, config).videos;
                } catch (Exception e) {
                    android.util.Log.w(TAG, "FEmy_videos loadUploads failed: " + e);
                }
            }
            return protobuf(YoutubeiResponses.videoList("FEmy_videos", YoutubeiResponses.tr("My videos"), uploads, now));
        }
        if (id.startsWith("FElibrary")) {
            List<String[]> playlists = InnertubeEndpoint.accountPlaylists(config);
            if (AppVersion.current().hasNativeLibrary() && YouTubeAuth.signedIn()) {
                // 14.38 / 15.33+: Recent shelf, History / Your videos / Purchases / Watch later, Playlists.
                boolean alphabetical = YoutubeiResponses.LIBRARY_SORT_AZ.equals(request.getParams());
                return protobuf(YoutubeiResponses.library(playlists,
                        recentVideos(config),
                        ownChannel(config), alphabetical));
            }
            return protobuf(YoutubeiResponses.library(playlists,
                    recentVideos(config)));
        }
        if (id.startsWith("FEaccount")) return protobuf(YoutubeiResponses.account());
        if (id.startsWith("VL")) {
            String playlistId = id.substring(2);
            if (!playlistId.matches("[A-Za-z0-9_-]+")) return protobuf(new byte[0]);
            // Watch later, Liked videos and private playlists only exist for the account.
            String key = "playlist_" + playlistId + (YouTubeAuth.signedIn() ? "_a" : "");
            byte[] cached = cached(context, key, 15L * 60 * 1000);
            if (cached != null) return protobuf(cached);
            PlaylistEndpoint.Playlist playlist = PlaylistEndpoint.fetchPlaylist(playlistId, 100, config);
            byte[] answer = YoutubeiResponses.playlist(playlistId, playlist);
            store(context, key, answer);
            return protobuf(answer);
        }
        if (id.startsWith("UC") || id.startsWith("@")) {
            String channelId = ChannelEndpoint.resolveChannelId(id, config);
            if (!channelId.matches("UC[A-Za-z0-9_-]{22}")) {
                android.util.Log.i(TAG, "Unknown channel " + id);
                return protobuf(new byte[0]);
            }
            String params = request.getParams();
            int sort = -1;
            if (params.startsWith(YoutubeiResponses.SORT_PARAMS)) {
                try {
                    sort = Integer.parseInt(params.substring(YoutubeiResponses.SORT_PARAMS.length()));
                } catch (NumberFormatException e) {
                    sort = -1;
                }
            }
            return protobuf(channel(channelId, config, context, now, version, sort));
        }
        android.util.Log.i(TAG, "No answer for browse id " + id);
        return protobuf(new byte[0]);
    }

    /** A page of the Videos tab sorted by popularity or oldest first. */
    private NanoHTTPD.Response sortedUploadsPage(String channelId, String kind, int offset, Config config,
                                                 Context context) throws Exception {
        int sort = POPULAR_TOKEN.equals(kind) ? ChannelEndpoint.SORT_POPULAR : ChannelEndpoint.SORT_OLDEST;
        String key = "uploads_" + kind + "_" + channelId + "_" + offset;
        byte[] cached = cached(context, key, 30L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        ChannelEndpoint.Uploads uploads = ChannelEndpoint.loadSortedUploads(channelId, sort,
                offset + PAGE_SIZE, config);
        List<InnertubeEndpoint.Video> page = slice(uploads.videos, offset, PAGE_SIZE);
        boolean more = uploads.hasMore || uploads.videos.size() > offset + page.size();
        String next = nextToken(kind, offset, page.size(), more, channelId);
        String avatar;
        synchronized (AVATARS) {
            avatar = AVATARS.get(channelId);
        }
        byte[] answer = YoutubeiResponses.browseVideosContinuation(page, avatar, System.currentTimeMillis(),
                next, null);
        if (!page.isEmpty()) store(context, key, answer);
        return protobuf(answer);
    }

    /**
     * More videos for a list the app is already showing. Only the channel uploads are paged this
     * way; a token this proxy did not write gets an empty answer, which ends the list.
     */
    private NanoHTTPD.Response browseContinuation(String token, Config config, Context context)
            throws Exception {
        String[] parts = parseToken(token);
        if (parts == null) {
            android.util.Log.i(TAG, "No answer for this continuation");
            return protobuf(new byte[0]);
        }
        if (HOME_TOKEN.equals(parts[0])) {
            int offset = tokenOffset(parts);
            InnertubeEndpoint.RelatedPage page = InnertubeEndpoint.datedHome(offset, config,
                    InnertubeEndpoint.popularRegion(null, config));
            boolean feedCards = AppVersion.current().hasWideVideoCards();
            return protobuf(YoutubeiResponses.homeContinuation(page.videos, feedCards,
                    feedCards ? feedAvatars(page.videos, config) : NO_AVATARS, System.currentTimeMillis(),
                    nextToken(HOME_TOKEN, offset, page.videos.size(), page.hasMore, "date")));
        }
        if (REPLIES_TOKEN.equals(parts[0])) {
            String[] replyArgs = parts[2].split("\\|", 2);
            if (replyArgs.length != 2 || !InnertubeEndpoint.isValidVideoId(replyArgs[0])) return protobuf(new byte[0]);
            String videoId = replyArgs[0];
            String commentId = replyArgs[1];
            InnertubeEndpoint.ReplyPage page = skipEmptyReplies(
                    InnertubeEndpoint.firstRepliesPage(videoId, commentId, config), videoId, commentId, config);
            InnertubeEndpoint.Comment parent = InnertubeEndpoint.findComment(videoId, commentId, config);
            if (parent != null) parent.renderMedia = AppVersion.current().atLeast(15, 33);
            String next = page.continuation.isEmpty() ? ""
                    : repliesPageToken(videoId, commentId, page.continuation);
            return protobuf(YoutubeiResponses.repliesPage(parent, page.comments,
                    System.currentTimeMillis(), videoId, next));
        }
        if (REPLIES_PAGE_TOKEN.equals(parts[0])) {
            String[] replyArgs = parts[2].split("\\|", 3);
            if (replyArgs.length != 3 || !InnertubeEndpoint.isValidVideoId(replyArgs[0])) return protobuf(new byte[0]);
            final String upstream;
            try {
                byte[] decoded = android.util.Base64.decode(replyArgs[2],
                        android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
                upstream = new String(decoded, java.nio.charset.Charset.forName("UTF-8"));
            } catch (IllegalArgumentException invalidToken) {
                return protobuf(new byte[0]);
            }
            if (upstream.isEmpty()) return protobuf(new byte[0]);
            InnertubeEndpoint.ReplyPage page = skipEmptyReplies(
                        InnertubeEndpoint.nextRepliesPage(replyArgs[0], replyArgs[1], upstream, config),
                        replyArgs[0], replyArgs[1], config);
            String next = page.continuation.isEmpty() || page.continuation.equals(upstream) ? ""
                    : repliesPageToken(replyArgs[0], replyArgs[1], page.continuation);
            return protobuf(YoutubeiResponses.repliesContinuation(page.comments, next, replyArgs[0]));
        }
        if ("pl".equals(parts[0])) {
            String playlistId = parts[2];
            if (!playlistId.matches("[A-Za-z0-9_-]+")) return protobuf(new byte[0]);
            int offset;
            try { offset = Math.max(0, Math.min(Integer.parseInt(parts[1]), 5900)); }
            catch (NumberFormatException invalidOffset) { return protobuf(new byte[0]); }
            PlaylistEndpoint.Playlist playlist = PlaylistEndpoint.fetchPlaylist(
                    playlistId, offset + 100, config);
            return protobuf(YoutubeiResponses.playlistContinuation(playlistId, playlist, offset, 100));
        }
        String channelId = parts[2];
        if (!channelId.matches("UC[A-Za-z0-9_-]{22}")) return protobuf(new byte[0]);
        int offset = tokenOffset(parts);
        if (COMMUNITY_TOKEN.equals(parts[0])) return communityPage(channelId, offset, config, context);
        if (PLAYLISTS_TOKEN.equals(parts[0])) return playlistsPage(channelId, offset, config, context);
        if (POPULAR_TOKEN.equals(parts[0]) || OLDEST_TOKEN.equals(parts[0])) {
            return sortedUploadsPage(channelId, parts[0], offset, config, context);
        }
        if (!UPLOADS_TOKEN.equals(parts[0])) {
            android.util.Log.i(TAG, "No answer for this continuation");
            return protobuf(new byte[0]);
        }
        String key = "uploads_" + channelId + "_" + offset;
        byte[] cached = cached(context, key, 30L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        android.util.Log.i(TAG, "uploads of " + channelId + " from " + offset);
        ChannelEndpoint.Uploads uploads = ChannelEndpoint.loadUploads(channelId, offset + PAGE_SIZE, config);
        List<InnertubeEndpoint.Video> page = slice(uploads.videos, offset, PAGE_SIZE);
        for (InnertubeEndpoint.Video video : page) {
            if (video.channel.isEmpty()) video.channel = uploads.channelName;
            if (video.channelId.isEmpty()) video.channelId = channelId;
        }
        boolean more = uploads.hasMore || uploads.videos.size() > offset + page.size();
        String next = nextToken(UPLOADS_TOKEN, offset, page.size(), more, channelId);
        String avatar;
        synchronized (AVATARS) {
            avatar = AVATARS.get(channelId);
        }
        // Offset 0 only comes back as the "Sort by" menu's newest-first choice: the reloaded list
        // carries the menu again, with that choice ticked.
        byte[] answer = YoutubeiResponses.browseVideosContinuation(page, avatar,
                System.currentTimeMillis(), next, null);
        if (!page.isEmpty()) store(context, key, answer);
        if (!next.isEmpty()) {
            PREFETCHERS.execute(new UploadsPrefetch(channelId, offset + 2 * PAGE_SIZE, config));
        }
        return protobuf(answer);
    }

    private static final long POPULAR_MAX_AGE_MS = 60L * 60 * 1000;

    private static final java.util.Map<String, Object[]> POPULAR = new java.util.HashMap<String, Object[]>();

    /**
     * Popular videos, shared for an hour by every tab and app version, so Home and Trending
     * show the same chart (YouTube's ranking shifts a little between two searches).
     */
    private static List<InnertubeEndpoint.Video> popular(String gl, String category, int limit,
                                                         Config config) {
        String key = gl + "|" + category + "|" + limit;
        synchronized (POPULAR) {
            Object[] cached = POPULAR.get(key);
            if (cached != null && System.currentTimeMillis() - (Long) cached[1] < POPULAR_MAX_AGE_MS) {
                @SuppressWarnings("unchecked")
                List<InnertubeEndpoint.Video> videos = (List<InnertubeEndpoint.Video>) cached[0];
                return videos;
            }
        }
        try {
            List<InnertubeEndpoint.Video> videos = InnertubeEndpoint.popularVideos(gl, category, limit, config);
            if (!videos.isEmpty()) {
                synchronized (POPULAR) {
                    POPULAR.put(key, new Object[]{videos, System.currentTimeMillis()});
                }
            }
            return videos;
        } catch (Exception e) {
            android.util.Log.w(TAG, "Popular videos unavailable (" + gl + " " + category + "): " + e);
            return new ArrayList<InnertubeEndpoint.Video>();
        }
    }

    /**
     * Loads the page after the one just answered, so the next scroll is served from the cache.
     * Started only once a list has actually been scrolled, so a list nobody scrolls costs
     * nothing.
     */
    private static final class UploadsPrefetch implements Runnable {
        private final String channelId;
        private final int needed;
        private final Config config;

        UploadsPrefetch(String channelId, int needed, Config config) {
            this.channelId = channelId;
            this.needed = needed;
            this.config = config;
        }

        @Override
        public void run() {
            try {
                ChannelEndpoint.loadUploads(channelId, needed, config);
            } catch (Exception e) {
                android.util.Log.i(TAG, "Prefetch of uploads of " + channelId + " failed: " + e);
            }
        }
    }

    private static final class RelatedPrefetch implements Runnable {
        private final String videoId;
        private final int offset;
        private final Config config;

        RelatedPrefetch(String videoId, int offset, Config config) {
            this.videoId = videoId;
            this.offset = offset;
            this.config = config;
        }

        @Override
        public void run() {
            try {
                InnertubeEndpoint.relatedPage(videoId, offset, PAGE_SIZE, config);
            } catch (Exception e) {
                android.util.Log.i(TAG, "Prefetch of related videos of " + videoId + " failed: " + e);
            }
        }
    }

    /**
     * The lookups a request fans out to. The pool is bounded: ten answers of a megabyte being
     * parsed at the same time is what runs an old phone out of memory, and what does not fit
     * runs on the request's own thread instead of waiting in a queue.
     */
    private static final ExecutorService LOADERS =
            MemoryBudget.pool("youtubei-loader", 6, Thread.NORM_PRIORITY, 32);

    /** Reading the next page of a list ahead; dropped when the phone has better things to do. */
    private static final ExecutorService PREFETCHERS = MemoryBudget.prefetchPool("youtubei-ahead");


    /** The posts of a channel's Community tab. */
    private static final class CommunityTask implements Callable<List<ChannelEndpoint.Post>> {
        private final String channelId;
        private final Config config;

        CommunityTask(String channelId, Config config) {
            this.channelId = channelId;
            this.config = config;
        }

        @Override
        public List<ChannelEndpoint.Post> call() throws Exception {
            return ChannelEndpoint.loadCommunity(channelId, COMMUNITY_POSTS, config);
        }
    }

    /**
     * Posts of a channel's Community tab. Each one carries a picture of its own, and a phone of
     * 2013 decoding twenty of them at once is what made that tab crawl.
     */
    private static final int COMMUNITY_POSTS = 10;


    /** The params of a Trending category ("vtpcat:Gaming"). */
    private static final String CATEGORY_PARAMS = "vtpcat:";

    /** The categories over the Trending tab, as the 2018 apps had them (query words). */
    private static final String[] TRENDING_CATEGORIES = {"Music", "Gaming", "News", "Movies", "Fashion"};

    /**
     * The Trending categories' bar, with the pictures the proxy draws (IconEndpoint); each entry
     * browses back to {@code browseId} (FEtrending, or FEexplore for the apps whose tab is Explore).
     */
    private static com.viitube.proxy.proto.ChannelBarProto categoryBar(String browseId) {
        List<com.viitube.proxy.proto.ChannelBarProto.Channel> entries =
                new ArrayList<com.viitube.proxy.proto.ChannelBarProto.Channel>();
        for (String name : TRENDING_CATEGORIES) {
            entries.add(new com.viitube.proxy.proto.ChannelBarProto.Channel(browseId,
                    YoutubeiResponses.tr(name), "http://127.0.0.1:8080/proxy/icon/category_" + name + ".png",
                    CATEGORY_PARAMS + name));
        }
        return new com.viitube.proxy.proto.ChannelBarProto(entries).withTitles();
    }

    private static final class ChannelInfoTask implements Callable<ChannelEndpoint.ChannelInfo> {
        private final String channelId;
        private final Config config;

        ChannelInfoTask(String channelId, Config config) {
            this.channelId = channelId;
            this.config = config;
        }

        @Override
        public ChannelEndpoint.ChannelInfo call() throws Exception {
            return ChannelEndpoint.fetchChannelInfo(channelId, config);
        }
    }

    private static final class PlaylistsTask implements Callable<ChannelEndpoint.ChannelPlaylists> {
        private final String channelId;
        private final Config config;

        PlaylistsTask(String channelId, Config config) {
            this.channelId = channelId;
            this.config = config;
        }

        @Override
        public ChannelEndpoint.ChannelPlaylists call() throws Exception {
            return ChannelEndpoint.loadPlaylists(channelId, 30, config);
        }
    }

    /**
     * Reads ahead what the app is likely to ask for next, when the setting asks for it: the
     * stream and the page of the video that follows this one, and the newest upload of the
     * channel of the video being watched. Nobody waits for any of it.
     */
    private static void preload(Context context, Config config, String videoId,
                                InnertubeEndpoint.WatchPage page, YoutubeiResponses.Queue queue) {
        if (!config.getBool("preload", false)) return;
        String next = "";
        if (queue != null && queue.next() >= 0) next = queue.videos.get(queue.next()).id;
        else if (!page.related.isEmpty()) next = page.related.get(0).id;
        if (!next.isEmpty()) PREFETCHERS.execute(new WatchPrefetch(next, config, context));
        String channelId = page.video.channelId;
        if (channelId.startsWith("UC")) {
            PREFETCHERS.execute(new UploadsPrefetch(channelId, PAGE_SIZE, config));
        }
    }

    /** The page and the stream of a video, read before it is asked for. */
    private static final class WatchPrefetch implements Runnable {
        private final String videoId;
        private final Config config;
        private final Context context;

        WatchPrefetch(String videoId, Config config, Context context) {
            this.videoId = videoId;
            this.config = config;
            this.context = context;
        }

        /**
         * Nothing is read ahead while the video the person is watching starts. On an old phone
         * those seconds are all the processor there is, and a page read ahead then is a video
         * that stutters now.
         */
        private static final long SETTLE_MS = 15000;

        @Override
        public void run() {
            try {
                Thread.sleep(SETTLE_MS);
                InnertubeEndpoint.watchPage(videoId, PAGE_SIZE, config, context);
                PlayerLookup.fetchPlaybackPlayer(videoId, config, "360p");
            } catch (Exception e) {
                android.util.Log.i(TAG, "Reading " + videoId + " ahead failed: " + e);
            }
        }
    }

    /** More posts of a channel's Community tab. */
    private NanoHTTPD.Response communityPage(String channelId, int offset, Config config,
                                             Context context) throws Exception {
        String key = "community_" + channelId + "_" + offset;
        byte[] cached = cached(context, key, 30L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        ChannelEndpoint.Posts loaded = ChannelEndpoint.communityPage(channelId,
                offset + ChannelEndpoint.POSTS_PER_PAGE, config);
        List<ChannelEndpoint.Post> page = new ArrayList<ChannelEndpoint.Post>();
        for (int i = offset; i < loaded.posts.size()
                && page.size() < ChannelEndpoint.POSTS_PER_PAGE; i++) {
            page.add(loaded.posts.get(i));
        }
        boolean more = !loaded.continuation.isEmpty()
                || loaded.posts.size() > offset + page.size();
        String next = nextToken(COMMUNITY_TOKEN, offset, page.size(), more, channelId);
        byte[] answer = YoutubeiResponses.communityContinuation(page, next);
        if (!page.isEmpty()) store(context, key, answer);
        return protobuf(answer);
    }

    /** More playlists of a channel. */
    private NanoHTTPD.Response playlistsPage(String channelId, int offset, Config config,
                                             Context context) throws Exception {
        String key = "channelplaylists_" + channelId + "_" + offset;
        byte[] cached = cached(context, key, 30L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        ChannelEndpoint.ChannelPlaylists loaded = ChannelEndpoint.loadPlaylists(channelId,
                offset + ChannelEndpoint.PLAYLISTS_PER_PAGE, config);
        List<ChannelEndpoint.PlaylistSummary> page =
                new ArrayList<ChannelEndpoint.PlaylistSummary>();
        for (int i = offset; i < loaded.playlists.size()
                && page.size() < ChannelEndpoint.PLAYLISTS_PER_PAGE; i++) {
            page.add(loaded.playlists.get(i));
        }
        boolean more = !loaded.continuation.isEmpty()
                || loaded.playlists.size() > offset + page.size();
        String next = nextToken(PLAYLISTS_TOKEN, offset, page.size(), more, channelId);
        byte[] answer = YoutubeiResponses.playlistsContinuation(page, loaded.channelName,
                channelId, next);
        if (!page.isEmpty()) store(context, key, answer);
        return protobuf(answer);
    }

    /** A feed built from what was searched for is read again sooner than the chart. */
    private static final long PROFILE_MAX_AGE_MS = 15L * 60 * 1000;
    /** Videos taken from each of the searches this phone made. */
    private static final int PER_SEARCH = 5;
    /** How many of the newest searches the feed is built out of. */
    private static final int SEARCHES_USED = 4;
    /** How many of the last watched videos bring their related videos along. */
    private static final int WATCHED_USED = 2;
    /** How many of the last watched channels have their newest uploads shown. */
    private static final int CHANNELS_USED = 2;
    /** How many videos the home feed holds. */
    private static final int FEED_SIZE = 30;

    /**
     * The home feed of someone who has used this phone: the newest searches are asked for again,
     * the video last opened brings its related videos along, and the chart fills the rest. The
     * sources take turns, so the feed is not one search followed by another.
     */
    private static List<InnertubeEndpoint.Video> profiledFeed(TasteProfile taste, String region,
                                                              Config config, Context context) {
        List<List<InnertubeEndpoint.Video>> sources = new ArrayList<List<InnertubeEndpoint.Video>>();
        for (String query : taste.searches(SEARCHES_USED)) {
            try {
                InnertubeEndpoint.SearchPage page = InnertubeEndpoint.searchPage(query, 1,
                        PER_SEARCH, config, context);
                sources.add(InnertubeEndpoint.completeFeedVideos(page.videos));
            } catch (Exception e) {
                android.util.Log.i(TAG, "Nothing for " + query + " in the home feed: " + e);
            }
        }
        // What the last videos watched lead to, which is how YouTube's own feed is mostly built.
        for (String watched : taste.lastVideos(WATCHED_USED)) {
            try {
                sources.add(InnertubeEndpoint.relatedPage(watched, 0, PER_SEARCH, config).videos);
            } catch (Exception e) {
                android.util.Log.i(TAG, "No related videos for the home feed: " + e);
            }
        }
        // The newest videos of the channels watched: the part of the feed that changes by itself.
        for (String channelId : taste.watchedChannels(CHANNELS_USED)) {
            try {
                ChannelEndpoint.Uploads uploads = ChannelEndpoint.loadUploads(channelId,
                        PER_SEARCH, config);
                List<InnertubeEndpoint.Video> newest = slice(uploads.videos, 0, PER_SEARCH);
                for (InnertubeEndpoint.Video video : newest) {
                    if (video.channel.isEmpty()) video.channel = uploads.channelName;
                    if (video.channelId.isEmpty()) video.channelId = channelId;
                }
                sources.add(newest);
            } catch (Exception e) {
                android.util.Log.i(TAG, "No uploads of " + channelId + " for the home feed: " + e);
            }
        }

        // The sources take turns, so the feed is not one search followed by another.
        List<InnertubeEndpoint.Video> feed = new ArrayList<InnertubeEndpoint.Video>();
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (int round = 0; feed.size() < FEED_SIZE; round++) {
            boolean added = false;
            for (List<InnertubeEndpoint.Video> source : sources) {
                if (round >= source.size() || feed.size() >= FEED_SIZE) continue;
                InnertubeEndpoint.Video video = source.get(round);
                if (video == null || video.id.isEmpty() || !seen.add(video.id)) continue;
                feed.add(video);
                added = true;
            }
            if (!added) break;
        }
        // The chart only fills what is left: it is the same for everyone, so a feed of someone's
        // own ends up as theirs and not as a list of whatever the world watched this week.
        int profiled = feed.size();
        if (profiled < FEED_SIZE) {
            try {
                for (InnertubeEndpoint.Video video : popular(region, "", FEED_SIZE, config)) {
                    if (feed.size() >= FEED_SIZE) break;
                    if (video.id.isEmpty() || !seen.add(video.id)) continue;
                    feed.add(video);
                }
            } catch (Exception e) {
                android.util.Log.w(TAG, "No chart for the home feed: " + e);
            }
        }
        android.util.Log.i(TAG, "home feed from " + taste.searchCount() + " searches: " + profiled
                + " videos out of " + sources.size() + " sources, " + (feed.size() - profiled)
                + " from the chart");
        return feed;
    }

    /** Channel page; the header, uploads and playlists are three requests made in parallel. */
    private static byte[] channel(String channelId, Config config, Context context, long now,
                                  int clientMajorVersion) throws Exception {
        return channel(channelId, config, context, now, clientMajorVersion, -1);
    }

    /** {@code sort} -1: the channel as it opens; 0-2: with its Videos tab selected and sorted. */
    private static byte[] channel(String channelId, Config config, Context context, long now,
                                  int clientMajorVersion, int sort) throws Exception {
        boolean withCommunity = clientMajorVersion >= YoutubeiResponses.COMMUNITY_TAB_VERSION;
        AccountActions.refreshSubscriptions(config);
        String key = "channel_" + channelId + (withCommunity ? "_c" : "")
                + (AppVersion.current().hasModernLayoutFamily() ? "_v16m1" : "")
                + (sort >= 0 ? "_sort" + sort : "")
                + (YouTubeAuth.signedIn() ? "_s" + AccountActions.subscriptionsVersion() : "");
        byte[] cached = cached(context, key, 30L * 60 * 1000);
        if (cached != null) return cached;
        Future<ChannelEndpoint.ChannelInfo> infoTask = LOADERS.submit(new ChannelInfoTask(channelId, config));
        Future<ChannelEndpoint.ChannelPlaylists> playlistsTask =
                LOADERS.submit(new PlaylistsTask(channelId, config));
        // The Community tab is one more request, made next to the others.
        Future<List<ChannelEndpoint.Post>> postsTask = withCommunity
                ? LOADERS.submit(new CommunityTask(channelId, config)) : null;
        ChannelEndpoint.Uploads uploads = sort > 0
                ? ChannelEndpoint.loadSortedUploads(channelId, sort, CHANNEL_UPLOADS, config)
                : ChannelEndpoint.loadUploads(channelId, CHANNEL_UPLOADS, config);

        ChannelEndpoint.ChannelInfo info;
        try {
            info = infoTask.get(15, TimeUnit.SECONDS);
        } catch (Exception e) {
            android.util.Log.w(TAG, "Channel header unavailable for " + channelId + ": " + e);
            info = new ChannelEndpoint.ChannelInfo();
            info.id = channelId;
        }
        if (info.id.isEmpty()) info.id = channelId;
        if (info.name.isEmpty()) info.name = uploads.channelName;
        List<ChannelEndpoint.PlaylistSummary> playlists = new ArrayList<ChannelEndpoint.PlaylistSummary>();
        try {
            playlists = playlistsTask.get(15, TimeUnit.SECONDS).playlists;
        } catch (Exception e) {
            android.util.Log.w(TAG, "Channel playlists unavailable for " + channelId + ": " + e);
        }
        for (InnertubeEndpoint.Video video : uploads.videos) {
            if (video.channel.isEmpty()) video.channel = info.name;
            if (video.channelId.isEmpty()) video.channelId = info.id;
        }
        synchronized (AVATARS) {
            if (!info.avatar.isEmpty()) AVATARS.put(channelId, info.avatar);
        }
        // What the Videos tab loads when it is scrolled to the end.
        boolean more = uploads.hasMore || uploads.videos.size() >= CHANNEL_UPLOADS;
        String uploadsToken = nextToken(sort == ChannelEndpoint.SORT_POPULAR ? POPULAR_TOKEN
                : sort == ChannelEndpoint.SORT_OLDEST ? OLDEST_TOKEN : UPLOADS_TOKEN,
                0, uploads.videos.size(), more, channelId);
        List<ChannelEndpoint.Post> posts = new ArrayList<ChannelEndpoint.Post>();
        if (postsTask != null) {
            try {
                posts = postsTask.get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                android.util.Log.w(TAG, "Channel posts unavailable for " + channelId + ": " + e);
            }
        }
        String communityToken = posts.isEmpty() ? ""
                : nextToken(COMMUNITY_TOKEN, 0, posts.size(), true, channelId);
        String playlistsToken = playlists.isEmpty() ? ""
                : nextToken(PLAYLISTS_TOKEN, 0, playlists.size(), true, channelId);
        if (YouTubeAuth.signedIn()) ownChannel(config);   // known before the subscribe button is decided
        byte[] answer = YoutubeiResponses.channel(info, uploads.videos, playlists, now, uploadsToken,
                posts, clientMajorVersion, communityToken, playlistsToken, sort);
        if (!uploads.videos.isEmpty()) store(context, key, answer);
        return answer;
    }

    // ------------------------------------------------------------------ next, player, search

    private NanoHTTPD.Response next(BareAndroidRequestProto.Root request, byte[] body,
                                    NanoHTTPD.IHTTPSession session, Config config, Context context)
            throws Exception {
        // The apps send the continuation of the related videos in the /next request's field 8.
        String continuation = request.getNextContinuation().isEmpty()
                ? request.getContinuation() : request.getNextContinuation();
        if (continuation.startsWith(InnertubeEndpoint.RELATED_CHIP)) {
            List<InnertubeEndpoint.Video> videos = InnertubeEndpoint.chipFeed("next",
                    continuation.substring(InnertubeEndpoint.RELATED_CHIP.length()), 20, config, null);
            fillRelatedAvatars(videos, config);
            return protobuf(YoutubeiResponses.relatedChipContinuation(videos, System.currentTimeMillis()));
        }
        if (!continuation.isEmpty()) {
            String[] token = parseToken(continuation);
            if (token != null && EMPTY_TOKEN.equals(token[0])) {
                return protobuf(YoutubeiResponses.commentsSection(new ArrayList<InnertubeEndpoint.Comment>(),
                        System.currentTimeMillis(), "", null, false, token[2]));
            }
            if (token != null && REPLIES_TOKEN.equals(token[0])) {
                String[] replyArgs = token[2].split("\\|", 2);
                if (replyArgs.length != 2 || !InnertubeEndpoint.isValidVideoId(replyArgs[0])) {
                    return protobuf(new byte[0]);
                }
                String videoId = replyArgs[0];
                String commentId = replyArgs[1];
                boolean forcedReload = commentsReloadPending(videoId);
                if (forcedReload && YouTubeAuth.signedIn()) ownChannel(config);
                InnertubeEndpoint.ReplyPage page = skipEmptyReplies(
                        InnertubeEndpoint.firstRepliesPage(videoId, commentId, config), videoId, commentId, config);
                InnertubeEndpoint.Comment parent = InnertubeEndpoint.findComment(videoId, commentId, config);
                if (parent != null) parent.renderMedia = AppVersion.current().atLeast(15, 33);
                String next = page.continuation.isEmpty() ? ""
                        : repliesPageToken(videoId, commentId, page.continuation);
                return protobuf(YoutubeiResponses.repliesPage(parent, page.comments,
                        System.currentTimeMillis(), videoId, next));
            }
            if (token != null && REPLIES_PAGE_TOKEN.equals(token[0])) {
                String[] replyArgs = token[2].split("\\|", 3);
                if (replyArgs.length != 3 || !InnertubeEndpoint.isValidVideoId(replyArgs[0])) {
                    return protobuf(new byte[0]);
                }
                final String upstream;
                try {
                    byte[] decoded = android.util.Base64.decode(replyArgs[2],
                            android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
                    upstream = new String(decoded, java.nio.charset.Charset.forName("UTF-8"));
                } catch (IllegalArgumentException invalidToken) {
                    return protobuf(new byte[0]);
                }
                if (upstream.isEmpty()) return protobuf(new byte[0]);
                InnertubeEndpoint.ReplyPage page = skipEmptyReplies(
                        InnertubeEndpoint.nextRepliesPage(replyArgs[0], replyArgs[1], upstream, config),
                        replyArgs[0], replyArgs[1], config);
                String next = page.continuation.isEmpty() || page.continuation.equals(upstream) ? ""
                        : repliesPageToken(replyArgs[0], replyArgs[1], page.continuation);
                return protobuf(YoutubeiResponses.repliesContinuation(page.comments, next, replyArgs[0]));
            }
            if (token != null && (COMMENTS_TOKEN.equals(token[0]) || NEWEST_COMMENTS_TOKEN.equals(token[0])
                    || TOP_COMMENTS_SORT_TOKEN.equals(token[0]) || SECTION_COMMENTS_TOKEN.equals(token[0]))) {
                return commentsContinuation(token, config, context);
            }
            return relatedContinuation(continuation, config, context);
        }

        String videoId = request.getBrowseId();
        if (!InnertubeEndpoint.isValidVideoId(videoId)) {
            android.util.Log.i(TAG, "next request without a video id");
            return protobuf(new byte[0]);
        }
        long commentReloadEpoch = commentsReloadEpoch(videoId);
        int version = clientMajorVersion(request, session);
        boolean slim = version >= YoutubeiResponses.PIVOT_BAR_VERSION;
        boolean withComments = slim && config.getBool("show_comments", true);
        boolean renderCommentImages = withComments && AppVersion.current().atLeast(15, 33);
        // The playlist a video is opened from, which the apps send along with it: field 4 of the
        // request is the playlist, field 7 the place in it.
        String playlistId = "";
        int playlistIndex = 0;
        try {
            AndroidNextRequestProto.Root watch = AndroidNextRequestProto.Root.parseFrom(body);
            playlistId = watch.getPlaylistId();
            playlistIndex = watch.getPlaylistIndex();
        } catch (IOException e) {
            android.util.Log.i(TAG, "next request without playlist fields: " + e);
        }
        String key = "next_" + videoId + (YoutubeiResponses.shortsShelfEnabled() ? "_rc90s" : "_rc90") + (slim ? "_v12" : "") + (withComments ? "_c3" : "")
                + (version >= 14 ? "_v14" : "")
                // 15.33's watch page has the app's own Download button: a different answer.
                // m3 switches 16.x to the shared 17.x watch-page layout.
                + (AppVersion.current().hasNewPivotIcons() ? "_v16m3" : AppVersion.current().hasNativeDownload() ? "_v15" : "")
                + (version >= 17 ? "_v17z2" : "")
                // Up next as wide cards with the channel picture (15.33+).
                + (AppVersion.current().hasWideVideoCards() ? "_w1" : "")
                + (config != null && config.getBool("new_layout", false) ? "_nl" : "")
                + (renderCommentImages ? "_ci1" : "_ci0")
                + (playlistId.isEmpty() ? "" : "_" + playlistId + "_" + playlistIndex);
        // The subscribe button shows the account's real state, so the answer is per version of it.
        AccountActions.refreshSubscriptions(config);
        if (YouTubeAuth.signedIn()) {
            key += "_s" + AccountActions.subscriptionsVersion() + "_r" + AccountActions.ratingsVersion();
        }
        byte[] cached = cached(context, key, 10L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        // Loaded next to the watch page, not after it, and only waited for briefly: a video
        // whose comments are slow still opens at once, without them. Off unless the settings
        // ask for them, because they sit under the video whether they fit there or not.
        Future<List<InnertubeEndpoint.Comment>> commentTask = withComments
                ? LOADERS.submit(new CommentsTask(videoId, COMMENT_PAGE, config)) : null;
        InnertubeEndpoint.WatchPage page = InnertubeEndpoint.watchPage(videoId, PAGE_SIZE, config, context);
        TasteProfile.get(context).rememberWatch(videoId, page.video.channelId);
        TasteProfile.get(context).rememberWatched(page.video.title, page.video.channel);
        List<InnertubeEndpoint.Comment> comments = new ArrayList<InnertubeEndpoint.Comment>();
        if (commentTask != null) {
            try {
                comments = commentTask.get(4, TimeUnit.SECONDS);
            } catch (Exception e) {
                android.util.Log.i(TAG, "Comments of " + videoId + " were not ready: " + e);
            }
        }
        // With comments switched on the token of the list belongs to them from the start, even
        // when the first ones were too slow to arrive: a list that still carried the token of
        // the related videos went on loading those under the comments.
        String relatedToken = withComments
                && !(DateFilter.active() && version >= YoutubeiResponses.PIVOT_BAR_VERSION) ? ""
                : nextToken(RELATED_TOKEN, 0, page.related.size(), true, videoId);
        // From 12 on the comments continue in their own section, under a sort menu; the older
        // apps continue them as the end of the watch page's list.
        boolean sortable = version >= YoutubeiResponses.PIVOT_BAR_VERSION;
        // Comments turned off: no list to continue, the watch page shows the "disabled" line instead.
        boolean commentsOff = withComments && comments.isEmpty()
                && !InnertubeEndpoint.commentsMessage(videoId).isEmpty();
        String moreComments = !withComments || commentsOff ? ""
                : continuationToken(sortable ? SECTION_COMMENTS_TOKEN : COMMENTS_TOKEN, comments.size(), videoId);
        YoutubeiResponses.Queue queue = queue(videoId, playlistId, playlistIndex, config);
        if (YouTubeAuth.signedIn()) ownChannel(config);   // known before the subscribe button is decided
        fillRelatedAvatars(page.related, config);
        byte[] answer = YoutubeiResponses.next(page, System.currentTimeMillis(), version,
                relatedToken, moreComments, comments, queue, config);
        preload(context, config, videoId, page, queue);
        if (!page.video.title.isEmpty()) {
            storeForVideo(context, key, answer, videoId, commentReloadEpoch, false);
        }
        return protobuf(answer);
    }

    /**
     * The queue of the playlist a video is played as part of, or null. The apps play their way
     * down this list on their own, so it is also what makes the next video of a playlist start.
     */
    private static YoutubeiResponses.Queue queue(String videoId, String playlistId, int index,
                                                 Config config) {
        if (playlistId.isEmpty() || !playlistId.matches("[A-Za-z0-9_-]{2,60}")) return null;
        // A mix (RD...) is made up by YouTube for one video and cannot be read as a playlist.
        if (playlistId.startsWith("RD")) return null;
        PlaylistEndpoint.Playlist playlist;
        try {
            playlist = PlaylistEndpoint.fetchPlaylist(playlistId, QUEUE_SIZE, config);
        } catch (Exception e) {
            android.util.Log.w(TAG, "No queue for " + playlistId + ": " + e);
            return null;
        }
        YoutubeiResponses.Queue queue = new YoutubeiResponses.Queue();
        queue.playlistId = playlistId;
        queue.title = playlist.title;
        queue.author = playlist.author;
        queue.total = Math.max(playlist.total, playlist.videos.size());
        queue.videos.addAll(playlist.videos);
        // The place the app sent is used when it is the video being watched; it can be off when
        // a playlist changed since, and then the video itself says where in the list it is.
        queue.index = index >= 0 && index < queue.videos.size()
                && videoId.equals(queue.videos.get(index).id) ? index : -1;
        if (queue.index < 0) {
            for (int i = 0; i < queue.videos.size(); i++) {
                if (videoId.equals(queue.videos.get(i).id)) {
                    queue.index = i;
                    break;
                }
            }
        }
        if (queue.index < 0) return null;
        return queue;
    }

    /** How much of a playlist the queue of the watch page carries. */
    private static final int QUEUE_SIZE = 100;

    /** The comments of a video, which the app asks for with the token of its watch page. */
    /** Date filter: reads past reply pages that hold only too-new replies, for up to 10 seconds. */
    private static InnertubeEndpoint.ReplyPage skipEmptyReplies(InnertubeEndpoint.ReplyPage page,
            String videoId, String commentId, Config config) throws Exception {
        long deadline = System.currentTimeMillis() + 10000L;
        while (DateFilter.active() && page.comments.isEmpty() && !page.continuation.isEmpty()
                && System.currentTimeMillis() < deadline) {
            InnertubeEndpoint.ReplyPage next = InnertubeEndpoint.nextRepliesPage(videoId, commentId,
                    page.continuation, config);
            if (next.continuation.equals(page.continuation)) next.continuation = "";
            page = next;
        }
        return page;
    }

    private NanoHTTPD.Response commentsContinuation(String[] token, Config config, Context context)
            throws Exception {
        String videoId = token[2];
        if (!InnertubeEndpoint.isValidVideoId(videoId)) return protobuf(new byte[0]);
        long reloadEpoch = commentsReloadEpoch(videoId);
        boolean forcedReload = reloadEpoch != 0L;
        int offset = forcedReload ? 0 : tokenOffset(token);
        boolean newest = NEWEST_COMMENTS_TOKEN.equals(token[0]);
        boolean renderCommentImages = AppVersion.current().atLeast(15, 33);
        String key = "comments_v8_" + videoId + "_" + offset + "_" + token[0]
                + (DateFilter.active() ? "_d" + DateFilter.cutoff() : "")
                + (YouTubeAuth.signedIn() ? "_a" : "")
                + (renderCommentImages ? "_images" : "_filenames");
        byte[] cached = forcedReload ? null : cached(context, key, 15L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        if (YouTubeAuth.signedIn()) ownChannel(config);
        android.util.Log.i(TAG, "comments of " + videoId + " from " + offset
                + (forcedReload ? " (full reload after comment write)" : ""));
        List<InnertubeEndpoint.Comment> loaded = InnertubeEndpoint.comments(videoId,
                offset + COMMENT_PAGE, config, newest);
        List<InnertubeEndpoint.Comment> page = new ArrayList<InnertubeEndpoint.Comment>();
        for (int i = offset; i < loaded.size() && page.size() < COMMENT_PAGE; i++) {
            page.add(loaded.get(i));
        }
        // YouTube is asked, not the page that was just read: a page filled to the last comment
        // still has more behind it, and the list would otherwise end there.
        boolean more = InnertubeEndpoint.hasMoreComments(videoId, offset + page.size(), newest);
        boolean inSection = !COMMENTS_TOKEN.equals(token[0]);
        String kind = newest ? NEWEST_COMMENTS_TOKEN : inSection ? SECTION_COMMENTS_TOKEN : COMMENTS_TOKEN;
        // Nothing old enough yet but YouTube has more: ask for the same place again, do not end the list.
        String next = page.isEmpty() && more && DateFilter.active()
                ? continuationToken(kind, offset, videoId)
                : nextToken(kind, offset, page.size(), more, videoId);
        // A write must replace the entire section (including the panel header and sort state),
        // not append a corrected first page to rows which may still contain the deleted comment.
        boolean reload = forcedReload || offset == 0 && (NEWEST_COMMENTS_TOKEN.equals(token[0])
                || TOP_COMMENTS_SORT_TOKEN.equals(token[0]));
        byte[] answer = reload && AppVersion.current().major >= 15
                ? YoutubeiResponses.commentsPanelReload(page, System.currentTimeMillis(), next, newest, videoId)
                : inSection
                ? YoutubeiResponses.commentsSection(page, System.currentTimeMillis(), next,
                        reload ? videoId : null, newest, videoId)
                : YoutubeiResponses.commentsContinuation(page, System.currentTimeMillis(), next, videoId);
        if (page.isEmpty() && offset == 0 && next.isEmpty() && YoutubeiResponses.hasZeroState()
                && InnertubeEndpoint.commentsMessage(videoId).isEmpty()) {
            answer = YoutubeiResponses.commentsZeroState(reload, inSection, videoId, newest);
        }
        // An answer that still has a "@handle" is not kept, so the next open tries the name again.
        boolean handles = false;
        if (AppVersion.current().atLeast(16, 1)) {
            for (InnertubeEndpoint.Comment comment : page) handles |= comment.author.startsWith("@");
        }
        if (!handles && !page.isEmpty() || reloadEpoch != 0L) {
            // If another write arrived while this page was being fetched, it must not replace the
            // newer invalidation with an older response. Empty first pages are also durable: they
            // need to clear a successful deletion's refresh marker rather than refetch forever.
            storeForVideo(context, key, answer, videoId, reloadEpoch, true);
        }
        // The new answer is persisted asynchronously; its marker clears only after the fresh
        // first page is on disk, so a racing request cannot fall back to an old page.
        // The page after this one is read while this one is on screen, so the list does not stop
        // to wait for it when it is scrolled on.
        if (!next.isEmpty()) {
            PREFETCHERS.execute(new CommentsPrefetch(videoId, offset + page.size() + COMMENT_PAGE,
                    newest, config));
        }
        return protobuf(answer);
    }

    /** Reads the comments after the ones just sent into the cache; nobody waits for it. */
    private static final class CommentsPrefetch implements Runnable {
        /** Worker threads do not have the request's app version: taken along. */
        private final AppVersion version = AppVersion.current();
        private final String videoId;
        private final int limit;
        private final boolean newest;
        private final Config config;

        CommentsPrefetch(String videoId, int limit, boolean newest, Config config) {
            this.videoId = videoId;
            this.limit = limit;
            this.newest = newest;
            this.config = config;
        }

        @Override
        public void run() {
            AppVersion.set(version);
            try {
                InnertubeEndpoint.comments(videoId, limit, config, newest);
            } catch (Exception e) {
                android.util.Log.i(TAG, "Prefetch of comments of " + videoId + " failed: " + e);
            }
        }
    }

    private static final class CommentsTask implements Callable<List<InnertubeEndpoint.Comment>> {
        /** Worker threads do not have the request's app version: taken along. */
        private final AppVersion version = AppVersion.current();
        private final String videoId;
        private final int limit;
        private final Config config;

        CommentsTask(String videoId, int limit, Config config) {
            this.videoId = videoId;
            this.limit = limit;
            this.config = config;
        }

        @Override
        public List<InnertubeEndpoint.Comment> call() throws Exception {
            AppVersion.set(version);
            List<InnertubeEndpoint.Comment> comments;
            try {
                comments = InnertubeEndpoint.comments(videoId, limit, config);
            } catch (Exception e) {
                comments = new ArrayList<InnertubeEndpoint.Comment>();
            }
            // Nothing could be read: ask whether the comments are turned off (the answer is kept).
            if (comments.isEmpty()) InnertubeEndpoint.checkCommentsOff(videoId, config);
            return comments;
        }
    }

    /** Comments per page; the apps ask for the next ones as the list is scrolled. */
    private static final int COMMENT_PAGE = 20;

    /** More related videos under a video, following YouTube's own continuations. */
    private NanoHTTPD.Response relatedContinuation(String token, Config config, Context context)
            throws Exception {
        String[] parts = parseToken(token);
        if (parts == null || !RELATED_TOKEN.equals(parts[0])
                || !InnertubeEndpoint.isValidVideoId(parts[2])) {
            android.util.Log.i(TAG, "No answer for this next continuation");
            return protobuf(new byte[0]);
        }
        String videoId = parts[2];
        int offset = tokenOffset(parts);
        String key = "related_" + videoId + "_" + offset
                + (AppVersion.current().hasWideVideoCards() ? "_w1" : "");
        byte[] cached = cached(context, key, 15L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        android.util.Log.i(TAG, "related videos of " + videoId + " from " + offset);
        InnertubeEndpoint.RelatedPage page = InnertubeEndpoint.relatedPage(videoId, offset, PAGE_SIZE, config);
        String next = nextToken(RELATED_TOKEN, offset, page.videos.size(), page.hasMore, videoId);
        fillRelatedAvatars(page.videos, config);
        byte[] answer = YoutubeiResponses.relatedContinuation(page.videos, System.currentTimeMillis(), next);
        if (!page.videos.isEmpty()) store(context, key, answer);
        if (!next.isEmpty()) {
            PREFETCHERS.execute(new RelatedPrefetch(videoId, offset + page.videos.size(), config));
        }
        return protobuf(answer);
    }

    /**
     * The highest quality up to {@code max} the link can carry without stalling, the way
     * YouTube's own automatic quality picks: the muxed file's bitrate must stay under 85% of
     * what the last downloads measured. Before anything was measured the highest one is taken.
     */
    /** Longest video still muxed: a 21-minute one (370 fragments) was ready in about 38 s. */
    private static final int MUX_MAX_SECONDS = 22 * 60;

    private static int bestHeight(InvidiousLookup.Streams streams, int max) {
        double link = Mp4Mux.linkBytesPerSecond();
        int best = 0;
        int lowest = 0;
        for (Integer value : streams.heights) {
            int h = value.intValue();
            if (h > max) continue;
            if (lowest == 0 || h < lowest) lowest = h;
            long needed = streams.bytesPerSecond(h);
            boolean fits = link <= 0 || needed <= 0 || needed <= link * 0.85;
            if (fits && h > best) best = h;
        }
        if (best == 0) best = lowest > 0 ? lowest : 720;
        if (link > 0) {
            android.util.Log.i(TAG, "link " + Math.round(link / 1024) + " KB/s: " + best + "p");
        }
        return best;
    }

    /**
     * Video details and stream URLs. The 360p file is linked directly on googlevideo.com, like
     * the real API did; the experimental 720p mode adds the stream muxed by this proxy.
     */
    /**
     * The Shorts player (15.33 layout). ReelItemWatchResponse, read from the client dex:
     * overlay = 3 {139970731 reelPlayerOverlayRenderer {2: title}}, playerResponse = 4, status = 7.
     */
    private NanoHTTPD.Response reelItemWatch(byte[] body, NanoHTTPD.IHTTPSession session,
                                             Config config, Context context) throws Exception {
        BareAndroidRequestProto.Root request = null;
        com.viitube.proxy.proto.ProtoReader reader = new com.viitube.proxy.proto.ProtoReader(body, 0, body.length);
        int tag;
        while (request == null && reader.hasMore() && (tag = reader.readTag()) != 0) {
            if ((tag & 7) != 2 || (tag >>> 3) == 1) {
                reader.skip(tag);
                continue;
            }
            try {
                BareAndroidRequestProto.Root nested =
                        BareAndroidRequestProto.Root.parseFrom(reader.readBytes());
                if (InnertubeEndpoint.isValidVideoId(nested.getBrowseId())) request = nested;
            } catch (IOException ignored) {
                // Not the player request.
            }
        }
        if (request == null) {
            android.util.Log.i(TAG, "reel_item_watch without a video id");
            return protobuf(new byte[0]);
        }
        java.io.InputStream in = player(request, session, config).getData();
        java.io.ByteArrayOutputStream playerBytes = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        for (int n; (n = in.read(chunk)) > 0; ) playerBytes.write(chunk, 0, n);

        // The Shorts player crashes on tap (ysf.<init> NPE) without playbackTracking:
        // PlayerResponse 9 {1 videostatsPlaybackUrl, 3 videostatsWatchtimeUrl}, each {1 baseUrl}.
        ProtoWriter tracking = new ProtoWriter();
        for (int[] url : new int[][]{{1, 0}, {3, 1}}) {
            ProtoWriter base = new ProtoWriter();
            base.writeString(1, "https://s.youtube.com/api/stats/"
                    + (url[1] == 0 ? "playback" : "watchtime") + "?docid=" + request.getBrowseId());
            tracking.writeBytes(url[0], base.toByteArray());
        }
        playerBytes.write(bytesField(9, tracking.toByteArray()));

        InnertubeEndpoint.WatchPage page = new InnertubeEndpoint.WatchPage();
        try {
            page = InnertubeEndpoint.watchPage(request.getBrowseId(), PAGE_SIZE, config, context);
        } catch (Exception e) {
            android.util.Log.i(TAG, "No Short details: " + e);
        }

        List<InnertubeEndpoint.Comment> reelComments = new ArrayList<InnertubeEndpoint.Comment>();
        if (AppVersion.current().hasShortsPivot()) {
            try {
                reelComments = InnertubeEndpoint.comments(request.getBrowseId(), 20, config);
            } catch (Exception e) {
                android.util.Log.i(TAG, "No Short comments: " + e);
            }
        }

        ProtoWriter out = new ProtoWriter();
        out.writeBytes(3, bytesField(139970731,
                YoutubeiResponses.reelOverlay(page, request.getBrowseId(), reelComments)));
        out.writeBytes(4, playerBytes.toByteArray());
        out.writeInt32(7, 1);
        // Swiping: 5 is the NEXT command, 6 the PREVIOUS one (client's navigator, enum NEXT/PREVIOUS).
        String[] around = reelNeighbours(request.getBrowseId(), config, context);
        if (around[1] != null) out.writeBytes(5, reelCommand(around[1]));
        if (around[0] != null) out.writeBytes(6, reelCommand(around[0]));
        // 13 replacementEndpoint: the player only pages through a reel_watch_sequence, asked for when
        // the endpoint has sequenceProvider (12) = RPC (2) and sequenceParams (13).
        ProtoWriter watch = new ProtoWriter();
        watch.writeString(1, request.getBrowseId());
        watch.writeInt32(12, 2);
        watch.writeString(13, "reel:" + request.getBrowseId());
        out.writeBytes(13, bytesField(139608561, watch.toByteArray()));
        return protobuf(out.toByteArray());
    }

    /** reel_watch_sequence: ReelWatchSequenceResponse 2 = repeated entry {1 command}. */
    private NanoHTTPD.Response reelWatchSequence(byte[] body, Config config, Context context) {
        Matcher m = Pattern.compile("reel:([A-Za-z0-9_-]{11})")
                .matcher(new String(body, java.nio.charset.Charset.forName("ISO-8859-1")));
        ProtoWriter out = new ProtoWriter();
        if (!m.find()) {
            android.util.Log.i(TAG, "reel_watch_sequence without our params");
            return protobuf(new byte[0]);
        }
        String start = m.group(1);
        reelNeighbours(start, config, context);
        synchronized (REELS) {
            for (int i = REELS.indexOf(start) + 1; i < REELS.size(); i++) {
                out.writeBytes(2, bytesField(1, reelCommand(REELS.get(i))));
            }
        }
        return protobuf(out.toByteArray());
    }

    /** The Shorts feed in swipe order, kept while the proxy runs. */
    private static final List<String> REELS = new ArrayList<String>();
    private static int reelPage = 1;

    private static byte[] reelCommand(String videoId) {
        ProtoWriter watch = new ProtoWriter();
        watch.writeString(1, videoId);
        return bytesField(139608561, watch.toByteArray());  // reelWatchEndpoint
    }

    /** {previous, next} of a Short; either may be null. Loads more when near the end. */
    private String[] reelNeighbours(String videoId, Config config, Context context) {
        synchronized (REELS) {
            if (!REELS.contains(videoId)) REELS.add(videoId);
            int at = REELS.indexOf(videoId);
            if (at >= REELS.size() - 2) {
                for (InnertubeEndpoint.Video v : InnertubeEndpoint.recentShorts(config)) {
                    if (!REELS.contains(v.id)) REELS.add(v.id);
                }
            }
            return new String[]{at > 0 ? REELS.get(at - 1) : null,
                    at + 1 < REELS.size() ? REELS.get(at + 1) : null};
        }
    }

    private NanoHTTPD.Response player(BareAndroidRequestProto.Root request, NanoHTTPD.IHTTPSession session,
                                      Config config) throws Exception {
        String videoId = request.getBrowseId();
        YoutubeiResponses.PlayerInfo info = new YoutubeiResponses.PlayerInfo();
        if (!InnertubeEndpoint.isValidVideoId(videoId)) {
            // The app shows this instead of starting the player, which beats an HTTP error.
            android.util.Log.i(TAG, "player request without a video id");
            info.error = "This video cannot be played through the proxy";
            return protobuf(YoutubeiResponses.player(info));
        }
        info.videoId = videoId;
        if (BlockList.videoBlocked(videoId)) {
            info.error = "This video is unavailable";
            return protobuf(YoutubeiResponses.player(info));
        }
        JSONObject player;
        try {
            player = PlayerLookup.fetchPlaybackPlayer(videoId, config, "360p");
        } catch (Exception e) {
            android.util.Log.w(TAG, "No player response for " + videoId + ": " + e);
            info.error = "YouTube did not answer; try again";
            return protobuf(YoutubeiResponses.player(info));
        }
        JSONObject details = player.optJSONObject("videoDetails");
        if (details == null) {
            try {
                details = PlayerLookup.fetchUploadMetadata(videoId, config, null).optJSONObject("videoDetails");
            } catch (Exception e) {
                android.util.Log.w(TAG, "No metadata for " + videoId + ": " + e);
            }
        }
        if (details != null) {
            info.title = details.optString("title", "");
            info.lengthSeconds = details.optInt("lengthSeconds", 0);
            info.channelId = details.optString("channelId", "");
            info.author = details.optString("author", "");
            info.description = details.optString("shortDescription", "");
            info.viewCount = details.optLong("viewCount", 0);
        }
        // The subtitle tracks of the video, pointed back at this proxy: the apps fetch the link
        // of a track as it is, and this proxy turns YouTube's answer into what they can read.
        String base = "http://" + host(session);
        for (CaptionsEndpoint.Track track : config.getBool("show_captions", true)
                ? CaptionsEndpoint.tracksOf(player)
                : java.util.Collections.<CaptionsEndpoint.Track>emptyList()) {
            info.captions.add(new YoutubeiResponses.CaptionTrack(
                    CaptionsEndpoint.proxyUrl(base, videoId, track), track.languageName,
                    track.languageCode, track.vssId, track.translatable));
        }
        // These apps switch to the file with only sound the moment the screen goes off, so it
        // is made ready here, while the video is still being asked for.
        // The next video of a playlist is asked about while this one plays: nothing is prepared
        // for it then, so the playing one keeps the link to itself.
        boolean prefetch = NowPlaying.otherThan(videoId);
        if (!prefetch) AudioWarmup.prepare(videoId, config, player);
        String url = PlayerLookup.findProgressive360pUrl(player);
        // Which qualities the app offers and which one it starts with. 360p comes straight from
        // YouTube; everything above it is muxed by this proxy out of the streams of the Invidious
        // instance, so those exist only when an instance is set. The app plays the first format
        // in the list, so the playback format of the settings decides the order.
        String mode = config.getString("playback_mode", "360p");
        InvidiousLookup.Streams streams = InvidiousLookup.streams(videoId, config);
        boolean withInstance = streams != null;
        String proxy = "http://" + host(session) + "/video/" + videoId;
        YoutubeiResponses.StreamFormat small = url != null ? YoutubeiResponses.progressive360p(proxy)
                : withInstance && !streams.progressive.isEmpty()
                        ? YoutubeiResponses.progressive360p(proxy) : null;
        // A muxed file has to read the header of every fragment before its first byte can go out
        // (about 17 fragments a minute, a few seconds each over the phone's link). Past
        // MUX_MAX_SECONDS that takes longer than the app waits: it freezes on the spinner and
        // then shows a black screen. Such videos are played from the direct 360p file only.
        // The account's own private video has only the signed 360p file: the muxer's clients
        // are not signed in and instances cannot see it.
        boolean tooLongToMux = small != null && (info.lengthSeconds > MUX_MAX_SECONDS
                || PlayerLookup.isOwnPrivate(videoId));
        // Below Android 6.0 a long video is tried as YouTube's own HLS playlist. The address
        // has to say m3u8, which is how these players know what they were given.
        boolean hls = android.os.Build.VERSION.SDK_INT < 23 && info.lengthSeconds > MUX_MAX_SECONDS
                && !PlayerLookup.isOwnPrivate(videoId) && HlsEndpoint.prepare(videoId, config);
        if (hls) {
            info.formats.add(YoutubeiResponses.progressive360p(
                    "http://" + host(session) + "/hls/" + videoId + "/index.m3u8?v=1"));
        } else if (tooLongToMux && !"360p".equals(mode)) {
            android.util.Log.i(TAG, videoId + ": " + info.lengthSeconds + "s, private or too long to mux, 360p only");
            info.formats.add(small);
        } else if (withInstance && "select".equals(mode)) {
            // Every quality the instance has, climbing from 144p. The apps sort the formats and
            // then drop each one whose quality is lower than the entry before it, so a falling
            // list leaves a single item and no menu at all. 360p stays the direct YouTube link.
            List<Integer> heights = new ArrayList<Integer>(streams.heights);
            java.util.Collections.sort(heights);
            boolean has360 = false;
            // 1080p is listed like the others (itag 37); the app itself keeps it only on phones
            // whose decoder it judges able to play it.
            for (Integer height : heights) {
                int value = height.intValue();
                if (value == 360 && small != null) {
                    info.formats.add(small);
                    has360 = true;
                } else if (value <= 1080) {
                    info.formats.add(YoutubeiResponses.muxedQuality(value, proxy + "?q=" + value));
                }
            }
            if (!has360 && small != null) info.formats.add(0, small);
            // The app keeps picking the quality it picked last time; that one is built ahead.
            int picked = VideoRedirectEndpoint.lastSelected;
            if (!prefetch && picked > 0 && (picked != 360 || small == null)) {
                VideoRedirectEndpoint.warm(videoId, config, picked,
                        VideoRedirectEndpoint.newPlayer(session.getHeaders().get("user-agent")));
            }
        } else if (!"360p".equals(mode) && (withInstance || small != null)) {
            // A format chosen in the settings: only that one, so nothing else can be picked.
            // 1080p is the highest the video has up to 1080 (720p when it has no 1080p).
            int height = VideoRedirectEndpoint.defaultHeight(mode);
            if (withInstance && "mux1080".equals(mode)) height = bestHeight(streams, 1080);
            if (height > 720) {
                // 720p first: a phone the app does not trust with 1080p drops that entry and
                // plays 720p instead of failing; the others are given 1080p.
                info.formats.add(YoutubeiResponses.muxedQuality(720, proxy + "?q=720"));
            }
            info.formats.add(height == 720 && !"mux1080".equals(mode)
                    ? YoutubeiResponses.muxed720p(proxy)
                    : YoutubeiResponses.muxedQuality(height, proxy + "?q=" + height));
            // The muxed file is built now, while the app is still opening the video, so the
            // request for it finds the work done or under way.
            if (!prefetch && withInstance && (mode.startsWith("mux"))) {
                VideoRedirectEndpoint.warm(videoId, config,
                        VideoRedirectEndpoint.appCapsAt720 ? Math.min(720, height) : height,
                        VideoRedirectEndpoint.newPlayer(session.getHeaders().get("user-agent")));
            }
        } else if (small != null) {
            info.formats.add(small);
        } else {
            info.formats.add(YoutubeiResponses.progressive360p("http://" + host(session) + "/video/" + videoId));
        }
        // Whether the video can be watched at all; the sound added below does not make it so.
        boolean playable = !info.formats.isEmpty();
        // Playing in the background needs a file with only sound in it, otherwise the app says
        // "No streaming data available for background playback" and stops. It reads that file
        // out of the adaptive list of the answer and wants itag 139 or 140 there, so the file
        // is listed with the ranges of its header and of its index. The instance has one; with
        // no instance the audio stream of YouTube itself is used.
        YoutubeiResponses.StreamFormat audio = withInstance
                ? adaptiveAudio(streams.audio, streams.audioUrl) : null;
        if (audio == null) {
            JSONObject youtubeAudio = PlayerLookup.findAudioFormat(player);
            audio = youtubeAudio == null ? null
                    : adaptiveAudio(youtubeAudio, PlayerLookup.formatUrl(youtubeAudio));
        }
        // The plain list of the answer gets the sound as well: that is where the apps look when
        // they play only the audio of a video without going to the background. Without a file of
        // its own the 360p one is named there, which carries its video along but does play.
        String audioUrl = audio != null ? audio.url
                : withInstance && !streams.audioUrl.isEmpty() ? streams.audioUrl
                : small != null ? small.url : null;
        if (audioUrl != null) info.formats.add(YoutubeiResponses.audioOnly(audioUrl));
        if (audio != null) info.formats.add(audio);
        if (!playable) {
            JSONObject playability = player.optJSONObject("playabilityStatus");
            String reason = playability == null ? "" : playability.optString("reason", "");
            info.error = reason.isEmpty() ? "No playable stream for this video" : reason;
            info.formats.clear();
            android.util.Log.w(TAG, "No 360p stream for " + videoId + ": " + info.error);
        }
        return protobuf(YoutubeiResponses.player(info));
    }

    /**
     * One audio stream of a player answer - YouTube's own or an Invidious one - as the adaptive
     * format the background player needs. Null when the stream has no header and index ranges,
     * because nothing can be played out of it then.
     */
    private static YoutubeiResponses.StreamFormat adaptiveAudio(JSONObject format, String url) {
        if (format == null || url == null || url.isEmpty()) return null;
        int[] init = rangeOf(format.optJSONObject("initRange"));
        int[] index = rangeOf(format.optJSONObject("indexRange"));
        if (init == null || index == null) return null;
        long bitrate = numberOf(format, "averageBitrate", numberOf(format, "bitrate", 0));
        return YoutubeiResponses.adaptiveAudio((int) numberOf(format, "itag", 140), url,
                format.optString("mimeType", ""), (int) bitrate,
                numberOf(format, "contentLength", 0), init, index);
    }

    /** "initRange": {"start": "0", "end": "739"} as a pair of numbers, or null. */
    private static int[] rangeOf(JSONObject range) {
        if (range == null) return null;
        long end = numberOf(range, "end", -1);
        if (end < 0) return null;
        return new int[]{(int) numberOf(range, "start", 0), (int) end};
    }

    /** A number of a player answer, which writes some of them as strings. */
    private static long numberOf(JSONObject holder, String name, long fallback) {
        Object value = holder.opt(name);
        if (value instanceof Number) return ((Number) value).longValue();
        if (value instanceof String) {
            try {
                return Long.parseLong(((String) value).trim());
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    /** The watched videos whose title has every word of the query. */
    private static List<InnertubeEndpoint.Video> historyMatches(String query, Config config) {
        List<InnertubeEndpoint.Video> matches = new ArrayList<InnertubeEndpoint.Video>();
        String[] words = query.toLowerCase(java.util.Locale.getDefault()).split("\\s+");
        for (InnertubeEndpoint.Video video : InnertubeEndpoint.watchHistory(40, config)) {
            String title = video.title.toLowerCase(java.util.Locale.getDefault());
            boolean all = true;
            for (String word : words) all &= title.contains(word);
            if (all) matches.add(video);
        }
        return matches;
    }

    /** Takes out of a list what its Shorts shelf already shows. */
    private static void removeShorts(List<InnertubeEndpoint.Video> videos,
                                     List<InnertubeEndpoint.Video> shorts) {
        for (java.util.Iterator<InnertubeEndpoint.Video> it = videos.iterator(); it.hasNext(); ) {
            String id = it.next().id;
            for (InnertubeEndpoint.Video s : shorts) {
                if (s.id.equals(id)) { it.remove(); break; }
            }
        }
    }

    private NanoHTTPD.Response search(byte[] body, Config config, Context context) throws Exception {
        AndroidSearchRequestProto.Root request;
        try {
            request = AndroidSearchRequestProto.Root.parseFrom(body);
        } catch (IOException e) {
            android.util.Log.w(TAG, "Unreadable search request (" + body.length + " bytes): " + e);
            return protobuf(new byte[0]);
        }
        // A continuation holds the query and how far the list got; a first request the query and,
        // with filters, SearchRequestParams.index as the offset of the page (page number * 20).
        String[] parts = parseToken(request.getContinuation());
        boolean continuation = parts != null && SEARCH_TOKEN.equals(parts[0]);
        String query;
        int offset;
        List<String> chosen = new ArrayList<String>();
        String filters = "";
        if (continuation) {
            query = parts[2];
            // "\u0001params\u0001query" for a filtered search.
            if (query.startsWith("\u0001")) {
                int end = query.indexOf('\u0001', 1);
                filters = query.substring(1, end);
                query = query.substring(end + 1);
            }
            offset = tokenOffset(parts);
        } else if (!request.getContinuation().isEmpty()) {
            // A token from somewhere else; an empty answer ends the list instead of showing an error.
            android.util.Log.i(TAG, "No answer for this search continuation");
            return protobuf(new byte[0]);
        } else {
            query = request.getQuery().trim();
            if (query.isEmpty()) {
                // The apps send one of these while the search box is still empty.
                android.util.Log.i(TAG, "search request without a query");
                return protobuf(YoutubeiResponses.search(
                        new ArrayList<InnertubeEndpoint.Video>(),
                        new ArrayList<InnertubeEndpoint.SearchChannel>(),
                        new ArrayList<InnertubeEndpoint.SearchPlaylist>(),
                        System.currentTimeMillis(), ""));
            }
            // The History page's search box: only the watched videos that match.
            if (new String(body, "ISO-8859-1").contains(YoutubeiResponses.HISTORY_SEARCH_PARAMS)) {
                return protobuf(YoutubeiResponses.search(historyMatches(query, config),
                        new ArrayList<InnertubeEndpoint.SearchChannel>(),
                        new ArrayList<InnertubeEndpoint.SearchPlaylist>(),
                        System.currentTimeMillis(), ""));
            }
            offset = request.hasParams() ? Math.max(0, request.getParams().getIndex()) : 0;
            chosen = SearchFilters.chosen(body);
            filters = SearchFilters.params(chosen);
            // What is searched for is what the home feed is built out of later on.
            TasteProfile.get(context).rememberSearch(query);
        }
        // v87: a Shorts shelf on the first page.
        boolean searchShelf = !continuation && filters.isEmpty() && AppVersion.current().hasWideVideoCards()
                && YoutubeiResponses.shortsShelfEnabled();
        String key = "search_" + query + "_" + offset + (continuation ? "_more" : "")
                + (AppVersion.current().hasWideVideoCards() ? "_w3" : "")
                + (searchShelf ? "_shelf87" : "")
                + "_f90" + filters;
        String searched = filters.isEmpty() ? query : query + "\u0001" + filters;
        boolean filterMenu = !continuation && AppVersion.current().atLeast(15, 0);
        byte[] cached = cached(context, key, 30L * 60 * 1000);
        if (cached != null) return protobuf(cached);
        InnertubeEndpoint.SearchPage page = InnertubeEndpoint.searchPage(
                searched, offset + 1, DateFilter.active() ? DateFilter.BATCH : PAGE_SIZE, config, context);
        if (DateFilter.active()) {
            DateFilter.lookAhead(searched, offset + page.videos.size() + DateFilter.BATCH + 1, config);
        }
        List<InnertubeEndpoint.Video> videos = InnertubeEndpoint.completeFeedVideos(page.videos);
        List<InnertubeEndpoint.Video> shorts = new ArrayList<InnertubeEndpoint.Video>();
        if (searchShelf) {
            shorts = InnertubeEndpoint.searchShorts(query, config);
            videos = new ArrayList<InnertubeEndpoint.Video>(videos);
            removeShorts(videos, shorts);
        }
        // Entries that were skipped still count, so the next page starts after them.
        String next = page.videos.isEmpty() ? ""
                : nextToken(SEARCH_TOKEN, offset, page.videos.size(), page.hasMore,
                        filters.isEmpty() ? query : "\u0001" + filters + "\u0001" + query);
        long now = System.currentTimeMillis();
        byte[] answer;
        try {
            if (!shorts.isEmpty()) YoutubeiResponses.LIST_SHELF.set(YoutubeiResponses.shortsShelf(shorts));
            answer = continuation ? YoutubeiResponses.searchContinuation(videos, now, next)
                    : YoutubeiResponses.search(videos, page.channels, page.playlists, now, next);
        } finally {
            YoutubeiResponses.LIST_SHELF.remove();
        }
        if (filterMenu) {
            byte[] header = SearchFilters.header(chosen);
            byte[] both = java.util.Arrays.copyOf(answer, answer.length + header.length);
            System.arraycopy(header, 0, both, answer.length, header.length);
            answer = both;
        }
        if (!videos.isEmpty()) store(context, key, answer);
        return protobuf(answer);
    }

    // ------------------------------------------------------------------ resolve_url, config

    private NanoHTTPD.Response resolveUrl(String url, Config config) throws Exception {
        if (url.isEmpty()) {
            android.util.Log.i(TAG, "resolve_url request without a URL");
            return protobuf(YoutubeiResponses.resolveBrowse("FEwhat_to_watch"));
        }
        String path = url.replaceFirst("^[a-z]+://[^/]+", "");
        if (isNotificationsId(path)) {
            return protobuf(YoutubeiResponses.resolveBrowse("FEnotifications_inbox"));
        }
        String videoId = queryParameter(path, "v");
        if (videoId.isEmpty()) {
            java.util.regex.Matcher shortLink = java.util.regex.Pattern
                    .compile("(?:youtu\\.be/|/shorts/|/embed/|/v/)([A-Za-z0-9_-]{11})").matcher(url);
            if (shortLink.find()) videoId = shortLink.group(1);
        }
        if (InnertubeEndpoint.isValidVideoId(videoId)) return protobuf(YoutubeiResponses.resolveVideo(videoId));
        String list = queryParameter(path, "list");
        if (!list.isEmpty()) return protobuf(YoutubeiResponses.resolveBrowse("VL" + list));
        String query = queryParameter(path, "search_query");
        if (!query.isEmpty()) return protobuf(YoutubeiResponses.resolveSearch(query));
        java.util.regex.Matcher channel = java.util.regex.Pattern
                .compile("^/(?:channel/(UC[A-Za-z0-9_-]{22})|(?:user|c)/([^/?#]+)|(@[^/?#]+))").matcher(path);
        if (channel.find()) {
            if (channel.group(1) != null) return protobuf(YoutubeiResponses.resolveBrowse(channel.group(1)));
            String name = URLDecoder.decode(channel.group(2) != null ? channel.group(2) : channel.group(3), "UTF-8");
            String id = ChannelEndpoint.resolveChannelId(name, config);
            // A name YouTube does not know is looked up with a search instead.
            return protobuf(id.matches("UC[A-Za-z0-9_-]{22}") ? YoutubeiResponses.resolveBrowse(id)
                    : YoutubeiResponses.resolveSearch(name.startsWith("@") ? name.substring(1) : name));
        }
        return protobuf(YoutubeiResponses.resolveBrowse("FEwhat_to_watch"));
    }

    /**
     * The Activity / Notifications page: FEnotifications_inbox, FEnotifications, FENotifications,
     * FEactivity (any case, any prefix or suffix). The 15.33 app knows the page under both
     * FEactivity and FEnotifications_inbox; both open the notification inbox.
     */
    static boolean isNotificationsId(String id) {
        if (id == null) return false;
        String lower = id.toLowerCase(java.util.Locale.US);
        return lower.contains("notification") || lower.equals("feactivity") || lower.startsWith("feactivity");
    }

    private static String queryParameter(String path, String name) {
        int query = path.indexOf('?');
        if (query < 0) return "";
        for (String pair : path.substring(query + 1).split("[&#]")) {
            int equals = pair.indexOf('=');
            if (equals > 0 && name.equals(pair.substring(0, equals))) {
                try {
                    return URLDecoder.decode(pair.substring(equals + 1), "UTF-8");
                } catch (Exception e) {
                    return "";
                }
            }
        }
        return "";
    }

    /** JSON, as the reference server answered; the apps only need a visitor id from it. */
    private static NanoHTTPD.Response config(NanoHTTPD.IHTTPSession session) throws Exception {
        String visitor = session.getHeaders().get("x-goog-visitor-id");
        if (visitor == null || visitor.isEmpty()) visitor = session.getRemoteIpAddress();
        AppVersion version = AppVersion.current();
        if (version.major == 1) {
            // TV 1.x parses this endpoint as protobuf; the phone client's JSON config is invalid
            // for that parser. An empty message lets the TV client retain its built-in defaults.
            return protobuf(new byte[0]);
        }
        // 16.01 and later draw the outlined bottom bar icons only when this flag (field 590 of the
        // client flags message, field 131749530 of the config) is on; the app reads it from the
        // cold config, the older apps have no use for it.
        String cold = version.hasNewPivotIcons() ? "0unK9gMD8CQB" : "";
        boolean tapPauses = version.major >= 16;
        JSONObject answer = new JSONObject().put("responseContext", new JSONObject()
                .put("globalConfigGroup", new JSONObject()
                        .put("coldConfigData", cold)
                        .put("hotConfigData", tapPauses ? tapToPauseHotConfig() : "")
                        .put("coldHashData", COLD_HASH)
                        .put("hotHashData", tapPauses ? HOT_HASH : COLD_HASH))
                .put("visitorData", visitor));
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "application/json",
                answer.toString());
    }

    private static final String COLD_HASH = "b25iYm1pbmRlY2hhbm5lbA==";
    /** Change this whenever the hot config changes: the app skips a config whose hash it has. */
    private static final String HOT_HASH = "shorts-tap-pause-1";

    /**
     * Hot config (17.03.38 Lagix): field 210561608 {23: true}. Without this flag the Shorts player
     * treats a tap as previous/next video (Lgqy.c); with it a tap pauses and resumes.
     */
    private static String tapToPauseHotConfig() {
        ProtoWriter reels = new ProtoWriter();
        reels.writeInt32(23, 1);
        ProtoWriter hot = new ProtoWriter();
        hot.writeBytes(210561608, reels.toByteArray());
        return android.util.Base64.encodeToString(hot.toByteArray(), android.util.Base64.URL_SAFE
                | android.util.Base64.NO_PADDING | android.util.Base64.NO_WRAP);
    }

    /**
     * Appends responseContext (1) {globalConfigGroup (16)} to a protobuf answer of a 16+ app.
     * Protobuf merges it with any responseContext already there. The cold config goes along,
     * or the app would replace the one it has with an empty one.
     */
    private static NanoHTTPD.Response withTapToPause(NanoHTTPD.Response response) throws Exception {
        AppVersion version = AppVersion.current();
        if (version.major < 16) return response;
        ProtoWriter group = new ProtoWriter();
        if (version.hasNewPivotIcons()) {
            group.writeString(1, "0unK9gMD8CQB");           // cold config, as in config()
            group.writeString(5, COLD_HASH);
        }
        group.writeString(3, tapToPauseHotConfig());
        group.writeString(4, HOT_HASH);
        ProtoWriter responseContext = new ProtoWriter();
        responseContext.writeBytes(16, group.toByteArray());
        ProtoWriter extra = new ProtoWriter();
        extra.writeBytes(1, responseContext.toByteArray());
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        InputStream in = response.getData();
        byte[] chunk = new byte[8192];
        for (int n; (n = in.read(chunk)) > 0; ) body.write(chunk, 0, n);
        body.write(extra.toByteArray());
        return protobuf(body.toByteArray());
    }

    // ------------------------------------------------------------------ helpers

    /** The app version of a request whose body is not parsed as a BareAndroidRequest (guide). */
    private static int guideVersion(byte[] body, NanoHTTPD.IHTTPSession session) {
        return appVersion(body, session).major;
    }

    /** The app's major.minor for a request whose body may not be a BareAndroidRequest at all. */
    private static AppVersion appVersion(byte[] body, NanoHTTPD.IHTTPSession session) {
        BareAndroidRequestProto.Root request = new BareAndroidRequestProto.Root();
        try {
            request = BareAndroidRequestProto.Root.parseFrom(body);
        } catch (IOException e) {
            android.util.Log.i(TAG, "Request without a readable context: " + e);
        }
        return clientVersion(request, session);
    }

    private static int clientMajorVersion(BareAndroidRequestProto.Root request, NanoHTTPD.IHTTPSession session) {
        return clientVersion(request, session).major;
    }

    private static volatile String lastClientVersion = "";

    /** context.client.clientVersion (field 17) of the request, else the x-youtube-client-version header. */
    private static AppVersion clientVersion(BareAndroidRequestProto.Root request, NanoHTTPD.IHTTPSession session) {
        String version = "";
        if (request.getContextCount() > 0 && request.getContext(0).getClientCount() > 0) {
            version = request.getContext(0).getClient(0).getClientVersion();
        }
        if (version.isEmpty()) {
            String header = session.getHeaders().get("x-youtube-client-version");
            if (header != null) version = header;
        }
        if (version.isEmpty()) {
            // Only the YouTube app's own token: "youtube/17.03.38". Any other number in a user-agent
            // (Mozilla/5.0, Android 14...) is not the app's version and would make the answer
            // (the pivot bar in particular) the wrong one.
            String ua = session.getHeaders().get("user-agent");
            if (ua != null) {
                Matcher matcher = Pattern.compile("youtube/(\\d+\\.\\d+(?:\\.\\d+)?)",
                        Pattern.CASE_INSENSITIVE).matcher(ua);
                if (matcher.find()) {
                    version = matcher.group(1);
                }
            }
        }
        if (version.isEmpty()) {
            // A request with no version at all (an account switch, a refresh): the app is the one
            // that asked last, not an older one.
            version = lastClientVersion.isEmpty() ? "17.03" : lastClientVersion;
        } else {
            lastClientVersion = version;
        }
        return AppVersion.parse(version);
    }

    private static String requestRegion(BareAndroidRequestProto.Root request) {
        if (request.getContextCount() > 0 && request.getContext(0).getClientCount() > 0) {
            String gl = request.getContext(0).getClient(0).getGl();
            if (gl.matches("[A-Za-z]{2}")) return gl.toUpperCase(Locale.US);
        }
        return null;
    }

    private static byte[] readBody(NanoHTTPD.IHTTPSession session) throws IOException {
        String header = session.getHeaders().get("content-length");
        int length;
        try {
            length = header == null ? 0 : Integer.parseInt(header.trim());
        } catch (NumberFormatException e) {
            throw new IOException("Bad Content-Length: " + header);
        }
        if (length < 0 || length > MAX_BODY) throw new IOException("Request body too large: " + length);
        byte[] body = new byte[length];
        InputStream in = session.getInputStream();
        int read = 0;
        while (read < length) {
            int count = in.read(body, read, length - read);
            if (count < 0) throw new IOException("Request body ended after " + read + " of " + length + " bytes");
            read += count;
        }
        if ("gzip".equalsIgnoreCase(session.getHeaders().get("content-encoding"))) {
            InputStream gzip = new java.util.zip.GZIPInputStream(new ByteArrayInputStream(body));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = gzip.read(buffer)) > 0) {
                out.write(buffer, 0, count);
                if (out.size() > MAX_BODY) throw new IOException("Request body too large");
            }
            body = out.toByteArray();
        }
        return body;
    }

    /**
     * Finished answers. Every page of an endless list has its own key, so a few lists being
     * scrolled fill this quickly; the entries keep a scrolled-back list in memory instead of
     * reading and decoding it from disk again, and how many of them a phone with little heap
     * can afford is {@link MemoryBudget}'s to say.
     */
    private static final int MEMORY_ENTRIES = MemoryBudget.entries(64);
    private static final java.util.Map<String, Object[]> MEMORY =
            new java.util.LinkedHashMap<String, Object[]>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Object[]> eldest) {
                    return size() > MEMORY_ENTRIES;
                }
            };

    /** Finished answers, kept in memory and on disk (base64, like the other caches' text files). */
    /**
     * Where the finished answers are kept. They are written as the bytes they are: the earlier
     * copies were base64 text, which cost a third more room and turned every read into a string
     * of twice the size of the answer before it could be decoded. The name is a new one so those
     * older files are not read as if they were bytes; they go on the next cache clear.
     */
    private static final String ANSWER_CACHE = "youtubei_v2";
    /** A successful comment write invalidates the section; its next continuation must reload page one. */
    private static final java.util.Map<String, Long> COMMENTS_RELOAD_PENDING =
            new java.util.LinkedHashMap<String, Long>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Long> eldest) {
                    return size() > 100;
                }
            };

    /**
     * Invalidates every serialized page for the video's comments and cached watch page, and marks
     * the next comments continuation as a full first-page reload. Disk deletion runs after earlier
     * cache writes on WRITERS, preventing an old queued write from reappearing after invalidation.
     */
    static void invalidateCommentAnswers(final Context context, final String videoId) {
        if (videoId == null || !InnertubeEndpoint.isValidVideoId(videoId)) return;
        InnertubeEndpoint.invalidateComments(videoId);
        final String commentsPrefix = "comments_v8_" + videoId + "_";
        final String watchPrefix = "next_" + videoId + "_";
        // Same lock order as storeForVideo: an old request cannot put a stale answer back in
        // memory after this invalidation has cleared it.
        synchronized (COMMENTS_RELOAD_PENDING) {
            long epoch = System.nanoTime();
            COMMENTS_RELOAD_PENDING.put(videoId, epoch == 0L ? 1L : epoch);
            synchronized (MEMORY) {
                java.util.Iterator<String> keys = MEMORY.keySet().iterator();
                while (keys.hasNext()) {
                    String key = keys.next();
                    if (key.startsWith(commentsPrefix) || key.startsWith(watchPrefix)) keys.remove();
                }
            }
        }
        if (context != null) {
            WRITERS.execute(new Runnable() {
                @Override
                public void run() {
                    java.io.File directory = new java.io.File(context.getCacheDir(), ANSWER_CACHE);
                    java.io.File[] files = directory.listFiles();
                    if (files == null) return;
                    for (java.io.File file : files) {
                        String name = file.getName();
                        if (name.startsWith(commentsPrefix) || name.startsWith(watchPrefix)) {
                            // cacheFile replaces only punctuation; these prefixes are already safe.
                            if (!file.delete() && file.exists()) {
                                android.util.Log.w(TAG, "Could not invalidate comment cache " + name);
                            }
                        }
                    }
                }
            });
        }
    }

    private static long commentsReloadEpoch(String videoId) {
        synchronized (COMMENTS_RELOAD_PENDING) {
            Long at = COMMENTS_RELOAD_PENDING.get(videoId);
            if (at == null) return 0L;
            if (System.nanoTime() - at > 10L * 60 * 1000 * 1000000L) {
                COMMENTS_RELOAD_PENDING.remove(videoId);
                return 0L;
            }
            return at;
        }
    }

    private static boolean commentsReloadPending(String videoId) {
        return commentsReloadEpoch(videoId) != 0L;
    }

    private static boolean cacheKeyHasPendingCommentWrite(String key) {
        synchronized (COMMENTS_RELOAD_PENDING) {
            long now = System.nanoTime();
            java.util.Iterator<java.util.Map.Entry<String, Long>> it = COMMENTS_RELOAD_PENDING.entrySet().iterator();
            while (it.hasNext()) {
                java.util.Map.Entry<String, Long> entry = it.next();
                if (now - entry.getValue() > 10L * 60 * 1000 * 1000000L) {
                    it.remove();
                    continue;
                }
                String videoId = entry.getKey();
                if (key.startsWith("comments_v8_" + videoId + "_")
                        || key.startsWith("next_" + videoId + "_")) return true;
            }
        }
        return false;
    }

    private static byte[] cached(Context context, String key, long maxAgeMs) {
        synchronized (MEMORY) {
            Object[] entry = MEMORY.get(key);
            if (entry != null && System.currentTimeMillis() - (Long) entry[1] < maxAgeMs
                    && (Long) entry[1] > BlockList.changedAt()) {
                return (byte[]) entry[0];
            }
        }
        // The old disk file may still be queued for deletion on WRITERS. Never read it while a
        // write-triggered refresh is pending, even if the delete worker has not run yet.
        if (cacheKeyHasPendingCommentWrite(key)) return null;
        java.io.File file = HttpClient.cacheFile(context.getCacheDir(), ANSWER_CACHE, key);
        if (!HttpClient.isFresh(file, maxAgeMs) || file.lastModified() < BlockList.changedAt()) return null;
        try {
            byte[] answer = HttpClient.readBytes(file);
            synchronized (MEMORY) {
                MEMORY.put(key, new Object[]{answer, file.lastModified()});
            }
            return answer;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Stores a watch-page or comments response only when no newer comment write invalidated it
     * while it was being fetched. A fresh comments first page clears its own reload marker only
     * after the disk copy is durable; a watch-page response never clears that marker because an
     * already-open comments panel still needs its full first-page reload.
     */
    private static boolean storeForVideo(final Context context, final String key, final byte[] answer,
                                         final String videoId, final long requestEpoch,
                                         final boolean clearsReload) {
        synchronized (COMMENTS_RELOAD_PENDING) {
            Long current = COMMENTS_RELOAD_PENDING.get(videoId);
            long currentEpoch = current == null ? 0L : current;
            if (currentEpoch != requestEpoch) return false; // an older request finished after a write
            synchronized (MEMORY) {
                MEMORY.put(key, new Object[]{answer, System.currentTimeMillis()});
            }
            WRITERS.execute(new Runnable() {
                @Override
                public void run() {
                    boolean written = false;
                    try {
                        HttpClient.writeBytes(
                                HttpClient.cacheFile(context.getCacheDir(), ANSWER_CACHE, key), answer);
                        written = true;
                    } catch (Exception e) {
                        android.util.Log.w(TAG, "Could not cache " + key + ": " + e);
                    }
                    if (written && clearsReload && requestEpoch != 0L) {
                        synchronized (COMMENTS_RELOAD_PENDING) {
                            Long latest = COMMENTS_RELOAD_PENDING.get(videoId);
                            if (latest != null && latest.longValue() == requestEpoch) {
                                COMMENTS_RELOAD_PENDING.remove(videoId);
                            }
                        }
                    }
                }
            });
            return true;
        }
    }

    /** One thread for the disk copies, so they never hold up an answer or each other. */
    private static final ExecutorService WRITERS = Executors.newSingleThreadExecutor(
            new java.util.concurrent.ThreadFactory() {
                @Override
                public Thread newThread(Runnable task) {
                    Thread thread = new Thread(task, "youtubei-cache");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.MIN_PRIORITY);
                    return thread;
                }
            });

    /** Stores unrelated endpoint answers with the ordinary memory + disk cache behaviour. */
    private static void store(final Context context, final String key, final byte[] answer) {
        synchronized (MEMORY) {
            MEMORY.put(key, new Object[]{answer, System.currentTimeMillis()});
        }
        WRITERS.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    HttpClient.writeBytes(
                            HttpClient.cacheFile(context.getCacheDir(), ANSWER_CACHE, key), answer);
                } catch (Exception e) {
                    android.util.Log.w(TAG, "Could not cache " + key + ": " + e);
                }
            }
        });
    }

    /** Forgets every answer kept in memory; the disk copies are removed by CacheReset. */
    static void clearMemory() {
        synchronized (MEMORY) {
            MEMORY.clear();
        }
        synchronized (AVATARS) {
            AVATARS.clear();
        }
        synchronized (POPULAR) {
            POPULAR.clear();
        }
    }

    private static NanoHTTPD.Response protobuf(byte[] body) {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, PROTOBUF,
                new ByteArrayInputStream(body), body.length);
    }

    private static String host(NanoHTTPD.IHTTPSession session) {
        String host = session.getHeaders().get("host");
        return host == null || host.isEmpty() ? "127.0.0.1" : host;
    }

    private static String randomId(int length) {
        String chars = "qwertyuiopasdfghjklzxcvbnm1234567890";
        java.util.Random random = new java.util.Random();
        StringBuilder id = new StringBuilder(length);
        for (int i = 0; i < length; i++) id.append(chars.charAt(random.nextInt(chars.length())));
        return id.toString();
    }

    /**
     * The videos of the Library's Recent shelf: the watch history or, when there is none, the
     * videos in Watch later. The playlist is only read.
     */
    private static List<InnertubeEndpoint.Video> recentVideos(Config config) {
        int size = YoutubeiResponses.RECENT_SHELF_SIZE;
        StringBuilder report = new StringBuilder();
        report.append("app version: ").append(AppVersion.current()).append('\n');
        List<InnertubeEndpoint.Video> raw = InnertubeEndpoint.watchHistory(size * 3, config);
        report.append("history entries: ").append(raw.size()).append(" (signed in: ")
                .append(YouTubeAuth.signedIn()).append(")\n");
        List<InnertubeEndpoint.Video> recent = new java.util.ArrayList<InnertubeEndpoint.Video>();
        for (InnertubeEndpoint.Video video : raw) {
            // The same test as the Watch later list: removed, private and Shorts entries have no
            // channel and nothing the shelf can draw.
            boolean ok = InnertubeEndpoint.isValidVideoId(video.id) && !video.title.trim().isEmpty()
                    && !video.channel.trim().isEmpty();
            report.append(ok ? "  ok   " : "  skip ").append(video.id).append(" | ").append(video.title)
                    .append(" | channel=").append(video.channel).append(" | duration=").append(video.duration)
                    .append(" | watched=").append(video.percentWatched).append("%\n");
            if (ok && recent.size() < size) recent.add(video);
        }
        if (recent.isEmpty() && YouTubeAuth.signedIn()) {
            report.append("no usable history entry: Watch later is listed instead\n");
            try {
                for (InnertubeEndpoint.Video video
                        : PlaylistEndpoint.fetchPlaylist("WL", size * 2, config).videos) {
                    if (!InnertubeEndpoint.isValidVideoId(video.id) || video.title.trim().isEmpty()
                            || video.channel.trim().isEmpty()) continue;
                    recent.add(video);
                    if (recent.size() >= size) break;
                }
            } catch (Exception e) {
                android.util.Log.w(TAG, "Recent: Watch later failed: " + e);
                report.append("Watch later failed: ").append(e).append('\n');
            }
        }
        report.append("shelf videos: ").append(recent.size()).append('\n');
        RECENT_REPORT = report.toString();
        return recent;
    }

    /** What the last Library answer put in the Recent shelf (GET /proxy/recent). */
    static volatile String RECENT_REPORT = "Open the Library page first.\n";
}

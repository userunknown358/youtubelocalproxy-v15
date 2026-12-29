# Developing this proxy by hand

How to carry the project on without AI: how a feature reaches the YouTube app, how to find out what the
app will accept, and how to add, test and debug it. File paths under `java/` mean
`app/src/main/java/com/viitube/proxy/`. Line numbers move, so search for the names given here.

## 1. The one idea

The YouTube app is a viewer. It asks a server for data and draws it with layouts compiled into the APK.
This proxy is that server. So:

- You **can** change what the app is told: which lists, titles, pictures, buttons and commands.
- You **cannot** change how the app draws a renderer: its fonts, spacing, icons and position are fixed in
  the APK. (Server-sent "elements" are an exception, see section 9.)
- The app silently **skips** fields it does not know. A wrong guess usually shows nothing, not an error.

Project rule (`PLS_READ.md`): never modify the client APK; make changes in the proxy.

Before building a feature, answer one question: **does this app version already contain a renderer that
looks like what I want?** If not, the proxy cannot invent one.

## 2. Tools

| Tool | What for |
|---|---|
| JDK 11 or 17, Android SDK 33 | building |
| `adb` | install, logs, pulling dumps |
| A test phone per app version you care about | the only real test |
| `protoc` (protobuf compiler) | `protoc --decode_raw` shows any binary message |
| `jadx` | reading the YouTube APK as Java |
| `dexdump` (Android build tools) | what the scripts in `tools/apk_check/` read |
| Android Studio or any editor, `grep` | finding things |

Build and install:

```sh
./gradlew :app:assembleDebug          # Windows: gradlew.bat
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -s ProxyServer YoutubeiEndpoint Mp4Mux VideoRedirect Hls
```

Signing uses `debug.keystore` in the project root. It is deliberately not in the public repo; keep your own
copy. A different key means uninstalling the old build first. `tools/build_nogradle.sh` has paths from the
machine that wrote it; edit them before using it.

## 3. How a request flows

`ProxyService` starts `ProxyServer` (port 8080). `ProxyServer.registerRoutes()` maps paths to classes that
implement `Endpoint`. In a pattern, `*` matches one path segment and a final `**` matches the rest. The first
match wins, so put specific routes above general ones.

| Clients | Format | Code |
|---|---|---|
| 2012-2014 apps | Atom/XML (`/feeds/api/...`) | `InnertubeEndpoint`, `ChannelEndpoint`, `PlaylistEndpoint`, `XmlUtil`, `assets/templates/` |
| Apps 10 to 17.x | protobuf (`/youtubei/v1/...`) | `YoutubeiEndpoint` (decides), `YoutubeiResponses` (builds) |
| YouTube TV 1.3.11 | protobuf | `TvResponses`, `TvDeviceKey` |

Where the data comes from: `InnertubeEndpoint.request(endpoint, payload, config)` calls YouTube's web API
and returns JSON. The parsers next to it turn that into plain objects such as `InnertubeEndpoint.Video`.
The builders turn those objects into the app's format. Keep these three steps separate.

## 4. Protobuf in five minutes

A message is a list of fields. Each field is a number plus a value; there are no names on the wire.

- A tag is `(field_number << 3) | wire_type`, written as a varint.
- Wire type 0: varint (ints, bools). 1: 8 bytes. 2: length + bytes (strings, nested messages). 5: 4 bytes.
- A nested message, a string and raw bytes all look the same. You only know which from context.
- A very large field number (for example `89018663`) is an **extension**: it says which renderer this is.

So a renderer is usually `wrapper { <renderer number>: { fields... } }`.

Three ways to write one here:

1. Classes in `java/proto/`. Most are generated from `app/src/main/proto/` by `tools/protoc_java.py`;
   some are written by hand. **Never regenerate the whole directory** without checking the diff, or you lose
   the hand-written changes.
2. `ProtoWriter`, for anything small. This builds a text with one run, `{1: {1: "Hello"}}`:

```java
ProtoWriter run = new ProtoWriter();
run.writeString(1, "Hello");
ProtoWriter text = new ProtoWriter();
text.writeBytes(1, run.toByteArray());
byte[] formattedString = text.toByteArray();
```

3. `RawFieldsMessage`, when a `ProtoMessage` object is needed: `new RawFieldsMessage().addString(1, "x")`.

To wrap something in a renderer: `outer.writeBytes(RENDERER_NUMBER, inner)`.
`YoutubeiResponses` already has helpers such as `rawField`, `formattedBytes`, `reelText` and `iconBytes`.

## 5. Finding out what the app accepts

Use these in order. Copying something the app has already sent or accepted beats guessing.

### 5.1 Look in the project first
`YoutubeiResponses.java` already builds most renderers. `HANDOFF.md` and `CHANGELOG.md` record what was
tried and what failed. Read the entries about your area before starting.

### 5.2 Dump what the app sends
Settings, Mod Menu: **Protobuf dump support** (and **Force dump** for unhandled paths). Or open
`http://127.0.0.1:8080/proxy/dump?on=1&force=1` on the phone. Then use the app and pull the files:

```sh
adb pull /sdcard/Android/data/net.truehosting.ytproxy/files/dump
protoc --decode_raw < dump/SOMEFILE.pb
```

These are **requests**. They show browse ids, params, continuation tokens, client version and the commands
the app sends back when a button is pressed. Cookies and authorization are hidden, but bodies can still
hold personal data: do not publish dumps, and switch dumping off afterwards.

### 5.3 See what YouTube itself returns
On the phone: `http://127.0.0.1:8080/proxy/raw?endpoint=browse&browseId=FElibrary`. This is the web API's
JSON, so it shows what data exists, **not** the protobuf field numbers the app wants.

### 5.4 Renderer numbers and icons
- `tools/apk_check/yt17_03_38_extensions.tsv`: extension number, obfuscated class, defining class for
  17.03.38.
- `tools/apk_check/yt17_03_38_icons.json`: icon names and numbers for 17.03.38.

Numbers and icons can differ between versions. An icon the version lacks draws nothing or crashes.

### 5.5 Read the APK
Use a copy of the APK only to read it.

1. Open it in `jadx`.
2. Find the renderer's class from the `.tsv`, or search for its number.
3. The class's message info lists its field numbers. `tools/pbinfo2.py` and `tools/apk_check/` decode this
   from the dex; `tools/apk_check/README.md` gives the order. Check the paths at the top of each script.
4. Search for code that **uses** the class. That shows which fields are read, what is required, and which
   layout XML draws it. This is the step that tells you whether the look you want is possible.

## 6. Adding a feature, step by step

1. Pick one app version and write down what should appear and where.
2. Find an existing screen that already draws something like it. Read its builder.
3. Get the data. Add a parser near `InnertubeEndpoint.request` if needed.
4. Add the builder in `YoutubeiResponses`. Start with the fewest fields possible: title only.
5. Call it from `YoutubeiEndpoint` (`browse`, `next`, `player`, `search`, `guide`).
6. Gate it by version, so other versions keep working:

```java
if (AppVersion.current().atLeast(17, 0)) { /* new shape */ }
```

7. Change the cache key if the answer's shape changed (section 7).
8. Test on the phone. Then add one field at a time.
9. Try an older and a newer version.
10. Update `HANDOFF.md`, `CHANGELOG.md` and `versionCode` / `versionName` in `app/build.gradle`.

### Common recipes

**A new browse page.** Choose an id such as `FEmything`. In `YoutubeiEndpoint.browse`, above the more
general checks:

```java
if ("FEmything".equals(id)) {
    List<InnertubeEndpoint.Video> videos = InnertubeEndpoint.homeRecommendations(30, config, gl);
    return protobuf(YoutubeiResponses.videoList("FEmything", "My thing", videos, now));
}
```

Then link to it from something tappable: a drawer entry in `YoutubeiResponses.guide`, a chip, or a button
whose command is a browse command with that id (copy how an existing one is built, for example
`browseNavigation`).

**A button that does something.** A button carries a command. The app sends it back as a browse id or to a
`/youtubei/v1/...` path. Handle it in `YoutubeiEndpoint` or `AccountActions`. Note that the apps drop a
zero-length answer for some actions; see the comment in the `unknown` branch of `YoutubeiEndpoint`.

**A new plain HTTP endpoint.**

```java
public class HelloEndpoint implements Endpoint {
    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] pathParams,
                                     Config config, Context context) {
        return NanoHTTPD.newFixedLengthResponse("hello");
    }
}
```

```java
register("/proxy/hello", new HelloEndpoint());   // in ProxyServer.registerRoutes()
```

**A new setting.** In `SettingsActivity`: add a field for the control, create it in the right category
method with `option(screen, name, control, description)`, and save it in `apply()` under the same category.
Read it with `config.getBool("my_key", false)`. If it changes what feeds show, call `BlockList.touch()` so
cached answers are rebuilt. For a new category, also add a `row(...)` and a constant like `DATEFILTER`.

**A list that loads more.** The answer carries a continuation token; the app sends it back and you return
the next page. Follow `browseContinuation` and the README section "Endless lists".

## 7. Caches will fool you

`YoutubeiEndpoint` keeps finished answers in memory and on disk (`cached(...)` / `store(...)`). After
changing a builder you can keep seeing the old screen. Change the version text in that answer's cache key
(for example `_v3_` to `_v4_`), or use Settings, Storage, Clear cache. The YouTube app also caches: pull to
refresh, force stop it, or clear its data.

## 8. Debugging

Always get the log first: `adb logcat > log.txt`, reproduce, stop, search for `Exception`, `FATAL` and the
proxy's tags.

| Symptom | Likely cause |
|---|---|
| Item or screen is just missing | wrong renderer or field number, unsupported by this version, or a required field left out |
| "There was a problem with the server [400/500]" | the proxy threw or refused; see `ProxyServer` lines |
| App crashes | wrong wire type, unknown icon, or a command with nothing to act on; read the `FATAL EXCEPTION` trace |
| Old content still shows | cache (section 7) |
| Endless spinner | answer too slow, or a continuation that never ends |
| Works on one version only | field numbers or layouts differ; add a version gate |

When stuck, **cut the answer in half**: remove parts until it draws, then add them back one by one. Keep
the last working zip or git commit so you can always go back:

```sh
git add -A && git commit -m "what changed"
git revert HEAD        # undo the last commit safely
```

To check the bytes you produce, save them to a file and run `protoc --decode_raw` on it, then compare with
a message you know works.

## 9. Elements (server-driven layouts)

Newer apps can draw `elementRenderer`: the server sends a compiled layout template with the data. The
`comments_box*.bin` and `zero_state*.bin` assets are captured templates with text and sizes edited by the
proxy (`tools/make_comments_box_assets.py`).

This is the hardest part of the project. The format is only partly understood, and a bad edit can blank the
whole section. Change one value at a time, keep the previous file, and do not invent component types. To add
a new element you need a real captured one that already contains the parts you want.

## 10. Java traps in this project

- It builds for Android 2.3 (`minSdkVersion 9`). Newer Android APIs need an `SDK_INT` check.
- The old dexer can fail on anonymous inner classes that hold their outer instance. Use named `static`
  classes, as the README explains.
- Gradle 7.5 needs JDK 17 or older.
- Requests run in parallel threads. Do not keep per-request state in a plain static field.
- Never log or commit cookies, tokens or the keystore.

## 11. Where to learn more

- Protocol Buffers encoding: https://protobuf.dev/programming-guides/encoding/
- jadx: https://github.com/skylot/jadx
- Android logcat: https://developer.android.com/tools/logcat
- NanoHTTPD: https://github.com/NanoHttpd/nanohttpd

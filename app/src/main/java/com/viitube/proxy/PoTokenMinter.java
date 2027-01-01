package com.viitube.proxy;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.JavascriptInterface;
import android.webkit.JsPromptResult;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Mints the proof-of-origin token YouTube now wants with a stream. The token is made by a
 * program of YouTube's own that only runs in a browser, so a hidden WebView runs it: the page
 * is loaded with www.youtube.com as its address, asks for the program, runs it and mints a
 * token for one identifier - the video a stream belongs to, or the visitor of a session.
 *
 * <p>Without a token the server serves the first minute of a video and nothing more. Android 6
 * and newer load {@code po_token.html}; older releases load {@code po_token_legacy.html}, which
 * is ES5, has its requests made by {@link HttpClient} and talks back through {@code prompt()}.
 * Whether YouTube's program runs in a given old WebView is only known by trying.
 */
final class PoTokenMinter {

    private static final String TAG = "PoToken";
    /** Older than Android 6, the WebView gets the ES5 page. */
    private static final boolean LEGACY = Build.VERSION.SDK_INT < Build.VERSION_CODES.M;
    /** A token is good for hours; this is how long one is kept. */
    private static final long MAX_AGE_MS = 6L * 60 * 60 * 1000;
    private static final long MINT_TIMEOUT_MS = 40000;
    /** The client gives up on a request after 15 s; an old phone goes on without by then. */
    private static final long LEGACY_WAIT_MS = 10000;
    /** How long an old phone is left alone after a failure, so playback does not keep waiting. */
    private static final long LEGACY_RETRY_MS = 10L * 60 * 1000;
    private static final String PROMPT_PREFIX = "ytpo:";

    private static PoTokenMinter instance;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, String> tokens = new HashMap<String, String>();
    private final Map<String, Long> minted = new HashMap<String, Long>();
    private final Map<String, Waiter> waiting = new HashMap<String, Waiter>();
    private WebView page;
    private volatile boolean ready;
    private volatile long retryAt;
    private String userAgent = "";
    private int nextId;

    private PoTokenMinter(Context context) {
        this.context = context.getApplicationContext();
    }

    static synchronized PoTokenMinter get(Context context) {
        if (instance == null) instance = new PoTokenMinter(context);
        return instance;
    }

    /** Whether this phone can run the program at all. */
    static boolean supported(Config config) {
        // Off unless it is asked for: what it unlocks needs the browser's own links, which this
        // proxy cannot sign, so with it on nothing is gained and the phone does extra work.
        return config.getBool("po_token", true);
    }

    /** One caller waiting for its token. */
    private static final class Waiter {
        final String identifier;
        final CountDownLatch done = new CountDownLatch(1);
        String token = "";
        String error = "";

        Waiter(String identifier) {
            this.identifier = identifier;
        }
    }

    /**
     * The token for an identifier - a video id for a stream, the visitor id for a session - or
     * "" when this phone cannot mint one. Kept for six hours, and minted once at a time.
     */
    String token(String identifier) {
        if (identifier == null || identifier.isEmpty()) return "";
        // Its own lock: mint() holds this object's while the answer is being stored.
        synchronized (tokens) {
            String known = tokens.get(identifier);
            Long when = minted.get(identifier);
            if (known != null && when != null
                    && System.currentTimeMillis() - when.longValue() < MAX_AGE_MS) {
                return known;
            }
        }
        if (SystemClock.elapsedRealtime() < retryAt) return "";
        try {
            return mint(identifier);
        } catch (Exception e) {
            android.util.Log.w(TAG, "No token for " + identifier + ": " + e);
            return "";
        }
    }

    private synchronized String mint(String identifier) throws InterruptedException {
        Waiter waiter = null;
        String callbackId = null;
        synchronized (waiting) {
            // An old phone may still be working on this one from an earlier call.
            for (Waiter pending : waiting.values()) {
                if (pending.identifier.equals(identifier)) waiter = pending;
            }
            if (waiter == null) {
                waiter = new Waiter(identifier);
                callbackId = Integer.toString(++nextId);
                waiting.put(callbackId, waiter);
            }
        }
        if (callbackId != null) {
            main.post(new Mint(this, identifier, callbackId));
            main.postDelayed(new GiveUp(this, callbackId), MINT_TIMEOUT_MS);
        }
        if (!waiter.done.await(LEGACY ? LEGACY_WAIT_MS : MINT_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            android.util.Log.w(TAG, "the page did not answer in time");
            return "";
        }
        return waiter.token;
    }

    /** Ends a call the page never answered, and drops the page so the next one starts clean. */
    private static final class GiveUp implements Runnable {
        private final PoTokenMinter minter;
        private final String callbackId;

        GiveUp(PoTokenMinter minter, String callbackId) {
            this.minter = minter;
            this.callbackId = callbackId;
        }

        @Override
        public void run() {
            if (minter.fail(callbackId, "the page never answered") && minter.page != null) {
                minter.page.destroy();
                minter.page = null;
                minter.ready = false;
            }
        }
    }

    /** Runs on the interface thread, which is the only place a WebView may be touched. */
    private static final class Mint implements Runnable {
        private final PoTokenMinter minter;
        private final String identifier;
        private final String callbackId;

        Mint(PoTokenMinter minter, String identifier, String callbackId) {
            this.minter = minter;
            this.identifier = identifier;
            this.callbackId = callbackId;
        }

        @Override
        public void run() {
            try {
                minter.open();
                minter.call(identifier, callbackId);
            } catch (Throwable error) {
                minter.fail(callbackId, String.valueOf(error));
            }
        }
    }

    /** Builds the page once; it stays loaded, so later tokens cost one call. */
    private void open() {
        if (page != null) return;
        WebView webView = new WebView(context);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        if (LEGACY) {
            userAgent = webView.getSettings().getUserAgentString();
            webView.setWebChromeClient(new PromptBridge(this));
            webView.setWebViewClient(new StayPut());
        } else {
            webView.addJavascriptInterface(new Bridge(this), "PoTokenBridge");
        }
        String html = TemplateStore.loadRaw(context,
                LEGACY ? "po_token_legacy.html" : "po_token.html");
        webView.loadDataWithBaseURL("https://www.youtube.com/", html, "text/html", "utf-8", null);
        page = webView;
    }

    private void call(String identifier, String callbackId) {
        synchronized (waiting) {
            if (!waiting.containsKey(callbackId)) return;
        }
        if (page == null) {
            fail(callbackId, "no page");
            return;
        }
        if (!ready) {
            // The page says when it is ready; until then the call waits a moment and tries again.
            main.postDelayed(new Mint(this, identifier, callbackId), 250);
            return;
        }
        run("mintPoToken(" + quote(identifier) + "," + quote(callbackId) + ");");
    }

    /** Interface thread only. */
    private void run(String script) {
        if (page == null) return;
        if (Build.VERSION.SDK_INT >= 19) {
            page.evaluateJavascript(script, null);
        } else {
            page.loadUrl("javascript:" + script);
        }
    }

    /**
     * A JavaScript string. A javascript: address is percent-decoded and cut at "#" by some old
     * WebViews, and a visitor id holds "%3D", so both are written as escapes.
     */
    private static String quote(String value) {
        return JSONObject.quote(value).replace("%", "\\u0025").replace("#", "\\u0023")
                .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    }

    /** True when somebody was still waiting for this call. */
    boolean fail(String callbackId, String message) {
        Waiter waiter;
        synchronized (waiting) {
            waiter = waiting.remove(callbackId);
        }
        if (waiter == null) return false;
        android.util.Log.w(TAG, "the page could not mint a token: " + message);
        if (LEGACY) retryAt = SystemClock.elapsedRealtime() + LEGACY_RETRY_MS;
        waiter.error = message;
        waiter.done.countDown();
        return true;
    }

    void succeed(String callbackId, String token) {
        Waiter waiter;
        synchronized (waiting) {
            waiter = waiting.remove(callbackId);
        }
        if (waiter == null) return;
        waiter.token = token == null ? "" : token;
        // Kept here and not by the caller, which on an old phone may have stopped waiting.
        if (!waiter.token.isEmpty()) {
            synchronized (tokens) {
                tokens.put(waiter.identifier, waiter.token);
                minted.put(waiter.identifier, Long.valueOf(System.currentTimeMillis()));
            }
            android.util.Log.i(TAG, "minted a token for " + waiter.identifier
                    + " (" + waiter.token.length() + " characters)");
        }
        waiter.done.countDown();
    }

    void pageReady() {
        ready = true;
    }

    /** What the page calls back into. */
    public static final class Bridge {
        private final PoTokenMinter minter;

        Bridge(PoTokenMinter minter) {
            this.minter = minter;
        }

        @JavascriptInterface
        public void onReady() {
            minter.pageReady();
        }

        @JavascriptInterface
        public void onToken(String callbackId, String token) {
            minter.succeed(callbackId, token);
        }

        @JavascriptInterface
        public void onError(String callbackId, String message) {
            minter.fail(callbackId, message);
        }
    }

    /** The old page's way back into the app. */
    private static final class PromptBridge extends WebChromeClient {
        private final PoTokenMinter minter;

        PromptBridge(PoTokenMinter minter) {
            this.minter = minter;
        }

        @Override
        public boolean onJsPrompt(WebView view, String url, String message, String defaultValue,
                                  JsPromptResult result) {
            // Answered at once in every case: nobody can see a dialog of this page.
            result.confirm("");
            if (message == null || !message.startsWith(PROMPT_PREFIX)) return true;
            try {
                JSONObject request = new JSONObject(message.substring(PROMPT_PREFIX.length()));
                String type = request.getString("type");
                if ("ready".equals(type)) {
                    minter.pageReady();
                } else if ("token".equals(type)) {
                    minter.succeed(request.getString("id"), request.getString("token"));
                } else if ("error".equals(type)) {
                    minter.fail(request.getString("id"), request.getString("message"));
                } else if ("post".equals(type)) {
                    String path = request.getString("path");
                    // Only the two calls of the protocol, whatever the page asks for.
                    if ("Create".equals(path) || "GenerateIT".equals(path)) {
                        new Thread(new Post(minter, request.getString("id"), path,
                                request.getString("body")), "po-token-http").start();
                    }
                }
            } catch (Exception e) {
                android.util.Log.w(TAG, "bad message from the page: " + e);
            }
            return true;
        }
    }

    /** One request of the old page, made off the interface thread. */
    private static final class Post implements Runnable {
        private final PoTokenMinter minter;
        private final String id;
        private final String path;
        private final String body;

        Post(PoTokenMinter minter, String id, String path, String body) {
            this.minter = minter;
            this.id = id;
            this.path = path;
            this.body = body;
        }

        @Override
        public void run() {
            boolean ok = false;
            String answer;
            try {
                Map<String, String> headers = new HashMap<String, String>();
                headers.put("Content-Type", "application/json+protobuf");
                headers.put("x-goog-api-key", "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw");
                headers.put("x-user-agent", "grpc-web-javascript/0.1");
                headers.put("Origin", "https://www.youtube.com");
                headers.put("Referer", "https://www.youtube.com/");
                answer = HttpClient.postJson("https://www.youtube.com/api/jnn/v1/" + path,
                        body, minter.userAgent, headers);
                ok = true;
            } catch (Exception e) {
                answer = String.valueOf(e.getMessage());
            }
            minter.main.post(new Answer(minter, "poTokenResponse(" + quote(id) + "," + ok + ","
                    + quote(answer) + ");"));
        }
    }

    private static final class Answer implements Runnable {
        private final PoTokenMinter minter;
        private final String script;

        Answer(PoTokenMinter minter, String script) {
            this.minter = minter;
            this.script = script;
        }

        @Override
        public void run() {
            minter.run(script);
        }
    }

    /** The page never needs to go anywhere. */
    private static final class StayPut extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return true;
        }
    }
}

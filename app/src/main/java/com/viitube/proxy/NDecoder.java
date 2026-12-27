package com.viitube.proxy;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Solves the "n" and signature challenges of browser stream links by running YouTube's player
 * script in a hidden WebView, with the solver of yt-dlp/ejs (Unlicense; bundles meriyah, ISC,
 * and astring, MIT). Android 6+. Calls block, so never from the interface thread.
 */
final class NDecoder {
    private static final String TAG = "NDecoder";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, String> SOLVED = new HashMap<String, String>();
    private static WebView page;
    private static volatile boolean ready;
    private static volatile String playerId = "";
    private static volatile String playerJs = "";
    private static volatile CountDownLatch latch;
    private static volatile String callId = "";
    private static volatile String result = "";
    private static int nextCall;
    private static long failedAt;

    static synchronized String solve(final Context context, String id, final String type,
                                     final String challenge) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M || id.isEmpty()
                || Looper.myLooper() == Looper.getMainLooper()) return "";
        String key = id + type + challenge;
        String known = SOLVED.get(key);
        if (known != null) return known;
        // After a failure, wait a minute instead of stalling every link.
        if (System.currentTimeMillis() - failedAt < 60000) return "";
        try {
            if (!id.equals(playerId)) {
                // id is a player hash, or a hash followed by the path of another variant.
                String js = download("https://www.youtube.com/s/player/" + id
                        + (id.indexOf('/') < 0 ? "/player_ias.vflset/en_US/base.js" : ""));
                if (js.isEmpty()) throw new java.io.IOException("player script not fetched");
                playerJs = js;
                playerId = id;
            }
            latch = new CountDownLatch(1);
            result = "";
            callId = Integer.toString(++nextCall);
            final String call = "solve('" + callId + "'," + org.json.JSONObject.quote(id) + ","
                    + org.json.JSONObject.quote(type) + "," + org.json.JSONObject.quote(challenge)
                    + ");";
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    NDecoder.run(context.getApplicationContext(), call, 0);
                }
            });
            if (!latch.await(60, TimeUnit.SECONDS)) {
                android.util.Log.w(TAG, "no answer from the page in time");
            }
        } catch (Exception e) {
            android.util.Log.w(TAG, "could not solve " + type + ": " + e);
        }
        if (result.isEmpty()) {
            failedAt = System.currentTimeMillis();
            return "";
        }
        android.util.Log.i(TAG, "solved " + type + " with player " + id);
        SOLVED.put(key, result);
        return result;
    }

    private static String download(String address) throws java.io.IOException {
        java.net.HttpURLConnection conn =
                (java.net.HttpURLConnection) new java.net.URL(address).openConnection();
        conn.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(20000);
        try {
            if (conn.getResponseCode() != 200) {
                throw new java.io.IOException("HTTP " + conn.getResponseCode());
            }
            java.io.InputStream in = conn.getInputStream();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(3 << 20);
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            in.close();
            return out.toString("UTF-8");
        } finally {
            conn.disconnect();
        }
    }

    private static void run(final Context context, final String call, final int tries) {
        try {
            if (page == null) {
                page = new WebView(context);
                page.getSettings().setJavaScriptEnabled(true);
                page.addJavascriptInterface(new Bridge(), "NBridge");
                String html = "<!doctype html><script>" + TemplateStore.loadRaw(context, "ejs_lib.min.js")
                        + "\nObject.assign(window, lib.lib || lib);"
                        + "window.require=function(n){return window[n];};</script><script>"
                        + TemplateStore.loadRaw(context, "ejs_core.min.js") + "</script><script>"
                        + TemplateStore.loadRaw(context, "n_solver.js") + "</script>";
                page.loadDataWithBaseURL("https://www.youtube.com/", html, "text/html", "utf-8", null);
            }
            if (ready) {
                page.evaluateJavascript(call, null);
            } else if (tries < 100) {
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        NDecoder.run(context, call, tries + 1);
                    }
                }, 200);
            } else {
                android.util.Log.w(TAG, "the solver page never became ready (old WebView?)");
                page.destroy();
                page = null;
                latch.countDown();
            }
        } catch (Throwable e) {
            android.util.Log.w(TAG, "solver page failed: " + e);
            latch.countDown();
        }
    }

    public static final class Bridge {
        @JavascriptInterface
        public void ready() {
            ready = true;
        }

        @JavascriptInterface
        public String player(String id) {
            return playerJs;
        }

        @JavascriptInterface
        public void done(String id, String value, String error) {
            if (!id.equals(callId)) return;
            if (!error.isEmpty()) android.util.Log.w(TAG, "solver: " + error);
            result = value;
            latch.countDown();
        }
    }
}

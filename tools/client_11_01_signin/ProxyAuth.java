package proxyhook;

import android.accounts.Account;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Sign-in bridge of the patched YouTube 11.01.70 client (package com.yotob.eleven). The app's auth
 * layer (interface gmn, classes gmr/gmu/ent = GoogleAuthUtil) is redirected here: the account and
 * the token come from the YouTube Proxy app on http://127.0.0.1:8080 (ProxyLoginEndpoint), the
 * same two calls the 17.03 client uses. Every network call runs on its own thread, so callers on
 * the main thread do not hit NetworkOnMainThreadException.
 */
public final class ProxyAuth {

    private static final String BASE = "http://127.0.0.1:8080";
    private static final String ACCOUNT_TYPE = "com.google";
    private static final String PROXY_PACKAGE = "net.truehosting.ytproxy";
    private static final String LOGIN_ACTIVITY = "com.viitube.proxy.LoginActivity";
    /** Account name when the proxy is signed in but could not read the e-mail address. */
    private static final String FALLBACK_NAME = "youtube.user@proxy.local";

    private static final String TAG = "ProxyAuth";

    private static volatile boolean active;

    private ProxyAuth() {
    }

    private static final class Fetch implements Callable<String> {
        private final String path;

        Fetch(String path) {
            this.path = path;
        }

        @Override
        public String call() throws Exception {
            HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
            try {
                c.setConnectTimeout(3000);
                c.setReadTimeout(4000);
                c.setUseCaches(false);
                if (c.getResponseCode() != 200) return null;
                InputStream in = c.getInputStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[512];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return new String(out.toByteArray(), "UTF-8").trim();
            } finally {
                c.disconnect();
            }
        }
    }

    /** Body of a proxy answer, or null when the proxy cannot be reached. */
    private static String fetch(String path) {
        try {
            FutureTask<String> task = new FutureTask<String>(new Fetch(path));
            Thread t = new Thread(task, "ProxyAuth");
            t.setDaemon(true);
            t.start();
            return task.get(6, TimeUnit.SECONDS);
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * The proxy's signed-in account, as the app's account list. null = leave the answer to the
     * original code (other account type, or the proxy is not running); empty = proxy signed out.
     */
    public static Account[] accounts(String type) {
        if (!ACCOUNT_TYPE.equals(type)) return null;
        String email = fetch("/proxy/account");
        if (email == null) {
            // The phone's own Google accounts cannot be used by a re-signed app (token requests
            // end in UNREGISTERED_ON_API_CONSOLE), so do not show them: no account.
            Log.w(TAG, "accounts(): proxy on 127.0.0.1:8080 not reachable");
            return new Account[0];
        }
        if (email.length() == 0) {
            if ("1".equals(fetch("/proxy/signedin"))) email = FALLBACK_NAME;
            else {
                Log.i(TAG, "accounts(): proxy reachable, not signed in");
                return new Account[0];
            }
        }
        Log.i(TAG, "accounts(): proxy account " + email);
        return new Account[] { new Account(email, ACCOUNT_TYPE) };
    }

    /** The token the proxy accepts (its value is not checked), null when signed out / not running. */
    public static String token() {
        String t = fetch("/proxy/token");
        active = t != null && t.length() > 0;
        Log.i(TAG, "token(): " + (t == null ? "proxy not reachable" : active ? "token handed out" : "proxy signed out"));
        return active ? t : null;
    }

    /** True once the proxy has handed out a token: clearing it is then a no-op. */
    public static boolean active() {
        return active;
    }

    /** "Add account": opens the proxy's own Google sign-in page instead of the system dialog. */
    public static boolean startLogin(Activity activity) {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(PROXY_PACKAGE, LOGIN_ACTIVITY));
            activity.startActivity(i);
            Log.i(TAG, "startLogin(): proxy LoginActivity started");
            return true;
        } catch (Throwable e) {
            Log.w(TAG, "startLogin() failed: " + e);
            return false;
        }
    }
}

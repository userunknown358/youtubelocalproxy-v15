package com.viitube.proxy;

import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

/** Reads the version-scoped settings exported by Proto Layout Designer. */
final class LayoutProfile {
    private static final String TAG = "LayoutProfile";
    private static final String CONFIG_KEY = "layout_profile_json";

    private LayoutProfile() { }

    static String getString(Config config, String key, String fallback) {
        JSONObject settings = settingsForCurrentVersion(config);
        if (settings != null && settings.has(key)) return settings.optString(key, fallback);
        return config == null ? fallback : config.getString(key, fallback);
    }

    static boolean getBool(Config config, String key, boolean fallback) {
        JSONObject settings = settingsForCurrentVersion(config);
        if (settings != null && settings.has(key)) return settings.optBoolean(key, fallback);
        return config == null ? fallback : config.getBool(key, fallback);
    }

    private static JSONObject settingsForCurrentVersion(Config config) {
        if (config == null) return null;
        String raw = config.getString(CONFIG_KEY, "");
        if (raw.isEmpty()) return null;

        try {
            JSONObject profile = new JSONObject(raw);
            if (!"viitube-layout".equals(profile.optString("format"))
                    || profile.optInt("schemaVersion", -1) != 1) {
                throw new IllegalStateException("Unsupported imported layout profile format");
            }
            JSONObject versions = profile.optJSONObject("clientVersion");
            JSONObject settings = profile.optJSONObject("proxySettings");
            if (versions == null || settings == null) {
                throw new IllegalStateException("Imported layout profile is missing version or proxy settings");
            }
            AppVersion minimum = AppVersion.parse(versions.optString("min"));
            AppVersion maximum = AppVersion.parse(versions.optString("max"));
            AppVersion current = AppVersion.current();
            if (!minimum.inKnownRange() || !maximum.inKnownRange()
                    || compare(current, minimum) < 0 || compare(current, maximum) > 0) {
                return null;
            }
            return settings;
        } catch (JSONException e) {
            Log.e(TAG, "Could not parse imported layout profile", e);
            throw new IllegalStateException("Could not parse imported layout profile", e);
        }
    }

    private static int compare(AppVersion left, AppVersion right) {
        if (left.major != right.major) return left.major < right.major ? -1 : 1;
        if (left.minor == right.minor) return 0;
        return left.minor < right.minor ? -1 : 1;
    }
}

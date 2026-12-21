package com.viitube.proxy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;

/**
 * Exports the proxy's sign-in data (the saved session: cookies, account name, e-mail, ...) and its
 * app settings (config.json) as one JSON file, written wherever the person chooses. The file holds
 * the login cookies, so it must be kept as private as a password.
 */
final class DataExport {
    static final String FILE_NAME = "YoutubeLocalProxy-export.json";
    private static final String AUTH_PREFS = "youtube_auth";

    private DataExport() { }

    /** The export file's content. */
    static byte[] build(Context context) throws IOException {
        try {
            JSONObject root = new JSONObject();
            root.put("format", "youtube-local-proxy-export");
            root.put("version", 1);

            JSONObject signIn = new JSONObject();
            SharedPreferences prefs = context.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE);
            for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
                signIn.put(entry.getKey(), entry.getValue());
            }
            root.put("sign_in", signIn);

            JSONObject settings = new JSONObject();
            File file = new File(context.getFilesDir(), "config.json");
            if (file.exists()) {
                settings = new JSONObject(new String(readAll(file), "UTF-8"));
            }
            root.put("settings", settings);
            return root.toString(2).getBytes("UTF-8");
        } catch (JSONException e) {
            throw new IOException("Could not build the export: " + e);
        }
    }

    /**
     * Reads an export file and replaces the saved session and the settings with its content
     * (a part the file does not have is left as it is). Returns what was restored.
     */
    static String importFrom(Context context, InputStream in) throws IOException {
        String text;
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) > 0) buffer.write(chunk, 0, n);
            text = new String(buffer.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
        JSONObject root;
        try {
            root = new JSONObject(text);
        } catch (JSONException e) {
            throw new IOException("Not an export file");
        }
        if (!"youtube-local-proxy-export".equals(root.optString("format"))) {
            throw new IOException("Not an export file of this app");
        }
        JSONObject signIn = root.optJSONObject("sign_in");
        JSONObject settings = root.optJSONObject("settings");
        if (signIn == null && settings == null) throw new IOException("The file has no data");

        StringBuilder done = new StringBuilder();
        if (signIn != null) {
            YouTubeAuth.init(context);
            SharedPreferences.Editor editor = context.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE).edit();
            editor.clear();
            java.util.Iterator<String> keys = signIn.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = signIn.opt(key);
                if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
                else if (value instanceof Integer) editor.putInt(key, (Integer) value);
                else if (value instanceof Long) editor.putLong(key, (Long) value);
                else if (value instanceof Double) editor.putFloat(key, ((Double) value).floatValue());
                else if (value instanceof String) editor.putString(key, (String) value);
            }
            editor.commit();
            YouTubeAuth.reload();
            done.append("sign-in data");
        }
        if (settings != null) {
            Config.get(context).replaceAll(settings);
            if (done.length() > 0) done.append(" and ");
            done.append("settings");
        }
        return done.toString();
    }

    /** Writes the export to a stream the person picked (and closes it). */
    static void write(Context context, OutputStream out) throws IOException {
        try {
            out.write(build(context));
            out.flush();
        } finally {
            out.close();
        }
    }

    private static byte[] readAll(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            byte[] data = new byte[(int) file.length()];
            int off = 0;
            while (off < data.length) {
                int n = in.read(data, off, data.length - off);
                if (n < 0) break;
                off += n;
            }
            return data;
        } finally {
            in.close();
        }
    }
}

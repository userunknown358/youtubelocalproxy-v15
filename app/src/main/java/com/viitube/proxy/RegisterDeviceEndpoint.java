package com.viitube.proxy;

import android.content.Context;
import fi.iki.elonen.NanoHTTPD;

import java.util.Random;

/**
 * Odpowiednik upload_hex()/register_device() z Pythona - musi odpowiedzieć,
 * żeby spatchowana appka YouTube w ogóle wystartowała.
 */
public class RegisterDeviceEndpoint implements Endpoint {

    private static final String CHARSET = "qwertyuiopasdfghjklzxcvbnm1234567890";

    public static synchronized String getPersistentDeviceId(Context context) {
        if (context == null) return "ytdevice01";
        android.content.SharedPreferences prefs = context.getSharedPreferences("yt_proxy_device", Context.MODE_PRIVATE);
        String id = prefs.getString("device_id", "");
        if (id.isEmpty()) {
            Random r = new Random();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 9; i++) {
                sb.append(CHARSET.charAt(r.nextInt(CHARSET.length())));
            }
            id = sb.toString();
            prefs.edit().putString("device_id", id).apply();
        }
        return id;
    }

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                      Config config, Context context) {
        String deviceId = getPersistentDeviceId(context);
        String body = "DeviceId=" + deviceId + "\nDeviceKey=ULxlVAAVMhZ2GeqZA/X1GgqEEIP1ibcd3S+42pkWfmk=";
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/plain", body);
    }

    private String randomId(int len) {
        Random r = new Random();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) {
            sb.append(CHARSET.charAt(r.nextInt(CHARSET.length())));
        }
        return sb.toString();
    }
}

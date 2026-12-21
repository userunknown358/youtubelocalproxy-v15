package com.viitube.proxy;

import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Builds the "key" field of the /deviceregistration/v1/devices answer for YouTube Leanback (TV) 1.3.11.
 *
 * The TV app does not take that value as it is: it decrypts it with its own project key and throws
 * "Project key signature does not match." (then "Giving up device auth after 5 tries") when the value
 * was made for another app. Layout, read from the TV app's DEX (class fsu, method a):
 *
 *   byte 0        0
 *   bytes 1-4     first 4 bytes of SHA-1( long 16 | AES key | long 16 | HMAC key )
 *   bytes 5-12    IV (8 bytes; the app pads it to 16 with zeros)
 *   next          the device key, AES-128-CTR encrypted
 *   last 4 bytes  first 4 bytes of HMAC-SHA1( 0x53 00*8 | everything before them )
 *
 * The project key is the app's production key (fsp/frp: first of its two keys); the first 16 bytes are the
 * AES key and the rest the HMAC key.
 */
final class TvDeviceKey {
    // The app's production project key, Base64 "TwxqWDedENkVcXn5a1TxHAWdsPMaFOxGpqBLPy8IYMc=" in hex.
    private static final byte[] PROJECT_KEY = hex(
            "4f0c6a58379d10d9157179f96b54f11c059db0f31a14ec46a6a04b3f2f0860c7");

    private static byte[] hex(String text) {
        byte[] out = new byte[text.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(text.substring(2 * i, 2 * i + 2), 16);
        return out;
    }

    private TvDeviceKey() {}

    /** Encrypts a device key (any length) for the TV app; returns the raw blob (the caller Base64-encodes it). */
    static byte[] mint(byte[] deviceKey) throws Exception {
        byte[] aes = new byte[16];
        byte[] hmacKey = new byte[PROJECT_KEY.length - 16];
        System.arraycopy(PROJECT_KEY, 0, aes, 0, 16);
        System.arraycopy(PROJECT_KEY, 16, hmacKey, 0, hmacKey.length);

        java.nio.ByteBuffer sigInput = java.nio.ByteBuffer.allocate(PROJECT_KEY.length + 16);
        sigInput.putLong(16).put(aes).putLong(hmacKey.length).put(hmacKey);
        byte[] sig = MessageDigest.getInstance("SHA1").digest(sigInput.array());

        byte[] iv = new byte[8];
        new SecureRandom().nextBytes(iv);
        byte[] counter = new byte[16];
        System.arraycopy(iv, 0, counter, 0, 8);
        Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aes, "AES"), new IvParameterSpec(counter));
        byte[] encrypted = cipher.doFinal(deviceKey);

        byte[] body = new byte[1 + 4 + 8 + encrypted.length];
        body[0] = 0;
        System.arraycopy(sig, 0, body, 1, 4);
        System.arraycopy(iv, 0, body, 5, 8);
        System.arraycopy(encrypted, 0, body, 13, encrypted.length);

        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(hmacKey, "HmacSHA1"));
        mac.update((byte) 0x53);
        mac.update(new byte[8]);
        byte[] tag = mac.doFinal(body);

        byte[] blob = new byte[body.length + 4];
        System.arraycopy(body, 0, blob, 0, body.length);
        System.arraycopy(tag, 0, blob, body.length, 4);
        return blob;
    }

    static byte[] randomDeviceKey() {
        byte[] key = new byte[20];
        new SecureRandom().nextBytes(key);
        return key;
    }
}

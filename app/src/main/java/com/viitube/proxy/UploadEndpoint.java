package com.viitube.proxy;

import android.content.Context;
import android.util.Log;

import fi.iki.elonen.NanoHTTPD;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;

/**
 * Stage 1 of video upload: the app's resumable (Scotty) upload, sent here by the patched client.
 * The file is kept on the phone; nothing is sent to YouTube yet.
 */
public class UploadEndpoint implements Endpoint {

    private static final String BASE = "http://localhost:8080/upload/youtubei/";

    @Override
    public synchronized NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                                  Config config, Context context) throws Exception {
        String command = header(session, "x-goog-upload-command");
        String uri = session.getUri();
        String id = uri.substring(uri.lastIndexOf('/') + 1);
        File folder = new File(context.getExternalFilesDir(null), "uploads");
        folder.mkdirs();
        Log.i("Upload", session.getMethod() + " " + uri + " command=" + command + " offset="
                + header(session, "x-goog-upload-offset") + " length=" + header(session, "content-length"));
        if (command.contains("start")) {
            // Files over a day old are dropped; newer ones may still be asked about by the app.
            File[] old = folder.listFiles();
            if (old != null) for (File file : old) {
                if (System.currentTimeMillis() - file.lastModified() > 24L * 60 * 60 * 1000) file.delete();
            }
            id = Long.toString(System.currentTimeMillis());
            drain(session, null, 0);
            new File(folder, id + ".video").createNewFile();
            NanoHTTPD.Response response = ok("active", "");
            response.addHeader("X-Goog-Upload-URL", BASE + id);
            // The app takes the video's resource id from THIS reply (client class Laqye) and needs
            // it to create the video afterwards.
            response.addHeader("X-Goog-Upload-Header-Scotty-Resource-Id", "proxy-" + id);
            response.addHeader("X-Goog-Upload-Chunk-Granularity", "262144");
            return response;
        }
        File file = new File(folder, id.replaceAll("[^0-9]", "") + ".video");
        if (!file.isFile()) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, "text/plain", "no upload");
        }
        if (command.contains("upload")) {
            String offset = header(session, "x-goog-upload-offset");
            drain(session, file, offset.isEmpty() ? 0 : Long.parseLong(offset));
        }
        boolean done = command.contains("finalize") || new File(folder, id + ".done").isFile();
        NanoHTTPD.Response response;
        if (done) {
            new File(folder, id + ".done").createNewFile();
            Log.i("Upload", "received " + file.length() + " bytes: " + file);
            response = ok("final", "proxy-" + id);
            response.addHeader("X-Goog-Upload-Header-Scotty-Resource-Id", "proxy-" + id);
        } else {
            response = ok("active", "");
        }
        response.addHeader("X-Goog-Upload-Size-Received", Long.toString(file.length()));
        return response;
    }

    private static NanoHTTPD.Response ok(String status, String body) {
        NanoHTTPD.Response response = NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "text/plain", body);
        response.addHeader("X-Goog-Upload-Status", status);
        return response;
    }

    private static String header(NanoHTTPD.IHTTPSession session, String name) {
        String value = session.getHeaders().get(name);
        return value == null ? "" : value.trim();
    }

    /** Reads exactly the request body, writing it at the offset when there is a file. */
    private static void drain(NanoHTTPD.IHTTPSession session, File file, long offset) throws Exception {
        String length = header(session, "content-length");
        long left = length.isEmpty() ? 0 : Long.parseLong(length);
        InputStream in = session.getInputStream();
        RandomAccessFile out = file == null ? null : new RandomAccessFile(file, "rw");
        try {
            if (out != null) out.seek(offset);
            byte[] buffer = new byte[65536];
            while (left > 0) {
                int read = in.read(buffer, 0, (int) Math.min(buffer.length, left));
                if (read < 0) throw new java.io.IOException("upload cut off");
                if (out != null) out.write(buffer, 0, read);
                left -= read;
            }
        } finally {
            if (out != null) out.close();
        }
    }
}

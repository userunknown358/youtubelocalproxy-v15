package com.viitube.proxy;

import android.content.Context;

import fi.iki.elonen.NanoHTTPD;

/** GET /proxy/recent: which videos the last Library answer offered the Recent shelf, and why some were skipped. */
public class RecentReportEndpoint implements Endpoint {
    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "text/plain; charset=utf-8", YoutubeiEndpoint.RECENT_REPORT);
    }
}

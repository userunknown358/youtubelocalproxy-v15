package com.viitube.proxy;

import android.content.Context;

import fi.iki.elonen.NanoHTTPD;

/** GET /proxy/names: the last comment name lookups and their errors. */
public class NamesReportEndpoint implements Endpoint {
    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) {
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "text/plain; charset=utf-8", AuthorNames.report());
    }
}

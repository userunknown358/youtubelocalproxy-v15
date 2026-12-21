package com.viitube.proxy;

import android.content.Context;
import fi.iki.elonen.NanoHTTPD;

/**
 * Serves the public certificate (never the key) of the local HTTPS server, so it can be saved and
 * installed as a user CA. Apps with targetSdk 23 or lower, such as YouTube TV 1.3.11, trust those.
 */
final class CertificateEndpoint implements Endpoint {

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] params,
                                     Config config, Context context) throws Exception {
        NanoHTTPD.Response response = NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                "application/x-x509-ca-cert", LocalCertificate.loadOrCreate(context).toPem());
        response.addHeader("Content-Disposition", "attachment; filename=\"ytproxy-ca.crt\"");
        return response;
    }
}

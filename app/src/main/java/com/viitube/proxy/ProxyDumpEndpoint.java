package com.viitube.proxy;

import android.content.Context;

import fi.iki.elonen.NanoHTTPD;

/**
 * GET /proxy/dump?on=1&force=1 (from this phone only): switches the protobuf dump of Settings -> Mod Menu
 * on or off, so the Client Patcher app can turn it on. Without parameters it only reports the state.
 */
public class ProxyDumpEndpoint implements Endpoint {
    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session, String[] pathParams,
                                     Config config, Context context) {
        String remote = session.getRemoteIpAddress();
        if (remote == null || !(remote.startsWith("127.") || remote.equals("0:0:0:0:0:0:0:1") || remote.equals("::1"))) {
            return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.FORBIDDEN, "text/plain", "local only");
        }
        java.util.Map<String, String> q = session.getParms();
        if (q.containsKey("on")) config.setBool("dump_protobufs", "1".equals(q.get("on")));
        if (q.containsKey("force")) config.setBool("dump_force", "1".equals(q.get("force")));
        return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK, "text/plain",
                "dump=" + (config.getBool("dump_protobufs", false) ? 1 : 0)
                        + " force=" + (config.getBool("dump_force", false) ? 1 : 0));
    }
}

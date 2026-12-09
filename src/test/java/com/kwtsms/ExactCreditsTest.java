/*
 * FILE:      src/test/java/com/kwtsms/ExactCreditsTest.java
 * CREATED:   2026-12-09 15:35 +03
 * TASK:      #2172
 * WHAT:      *-exact credit fields: the plain key takes the exact value; answers without them are unchanged.
 * WHY:       accounts with a credit factor above 1.00 get rounded plain fields plus decimal *-exact fields.
 */
package com.kwtsms;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

class ExactCreditsTest {

    private Map<String, Object> call(String endpoint, String json) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/API/" + endpoint + "/", ex -> {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/API";
            return ApiRequest.post(base, endpoint, new LinkedHashMap<>(), "", KwtSMS.buildUserAgent(null));
        } finally {
            server.stop(0);
        }
    }

    // 2026-12-09 15:35 +03: prefer *-exact credit fields (#2172)
    @Test
    void balance_exactWins() throws Exception {
        Map<String, Object> r = call("balance",
                "{\"result\":\"OK\",\"available\":44,\"purchased\":0,\"available-exact\":44.5,\"purchased-exact\":0}");
        assertEquals(44.5, KwtSMS.objToDouble(r.get("available")));
        assertEquals(0.0, KwtSMS.objToDouble(r.get("purchased")));
        assertEquals(44.5, KwtSMS.objToDouble(r.get("available-exact")));
    }

    // 2026-12-09 15:35 +03: prefer *-exact credit fields (#2172)
    @Test
    void send_exactWins() throws Exception {
        Map<String, Object> r = call("send",
                "{\"result\":\"OK\",\"msg-id\":\"x\",\"numbers\":1,\"points-charged\":3,\"balance-after\":44,"
                + "\"unix-timestamp\":1796814663,\"points-charged-exact\":2.5,\"balance-after-exact\":44.5}");
        assertEquals(2.5, KwtSMS.objToDouble(r.get("points-charged")));
        assertEquals(44.5, KwtSMS.objToDouble(r.get("balance-after")));
        assertEquals(2.5, KwtSMS.objToDouble(r.get("points-charged-exact")));
    }

    // 2026-12-09 15:35 +03: prefer *-exact credit fields (#2172)
    @Test
    void noExactKeys_unchanged() throws Exception {
        Map<String, Object> r = call("send",
                "{\"result\":\"OK\",\"numbers\":1,\"points-charged\":3,\"balance-after\":44}");
        assertEquals(3.0, KwtSMS.objToDouble(r.get("points-charged")));
        assertEquals(44.0, KwtSMS.objToDouble(r.get("balance-after")));
        assertFalse(r.containsKey("points-charged-exact"));
    }
}

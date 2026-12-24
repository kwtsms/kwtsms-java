package com.kwtsms;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** ERR038 and "blocked-numbers", against a local server; no internet. */
class BlockedNumbersTest {

    private static final String PHONE = "96550000001";
    private static final String OTHER = "96550000002";

    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) server.stop(0);
    }

    /** Client of a server that gives the nth request the nth body; the last body repeats. */
    private KwtSMS client(int status, String... bodies) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.createContext("/", exchange -> {
            int n = requests.incrementAndGet();
            while (exchange.getRequestBody().read() >= 0) {
                // drain the request
            }
            byte[] body = bodies[Math.min(n, bodies.length) - 1].getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        KwtSMS sms = new KwtSMS("java_your_api_user", "java_your_api_pass", "TEST", true, "");
        sms.baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/API";
        return sms;
    }

    private static List<String> many() {
        List<String> phones = new ArrayList<>();
        for (int i = 0; i <= 200; i++) phones.add(Long.toString(96550000100L + i));
        return phones;
    }

    @Test
    void allBlockedIsFinal() throws IOException {
        KwtSMS sms = client(406, "{\"result\": \"ERROR\", \"code\": \"ERR038\", \"description\": \"Blocked.\"}");
        SendResult r = sms.send(PHONE, "Hello", null, "ref");
        assertEquals("ERROR", r.getResult());
        assertEquals("ERR038", r.getCode());
        assertEquals("Blocked.", r.getDescription());
        assertEquals(ApiErrors.API_ERRORS.get("ERR038"), r.getAction());
        assertEquals(1, requests.get());
        // The reference is free: other content with it is sent, not refused as reused.
        assertEquals("ERR038", sms.send(PHONE, "Other", null, "ref").getCode());
        assertEquals(2, requests.get());
    }

    @Test
    void blockedNumbersOfOkAnswerAreReadableAndKeptForTheReference() throws IOException {
        KwtSMS sms = client(200, "{\"result\":\"OK\",\"msg-id\":\"abc\",\"blocked-numbers\":[\"" + OTHER
                + "\"],\"new-field\":{\"a\":1}}");
        SendResult r = sms.send(PHONE + "," + OTHER, "Hello", null, "ref");
        assertEquals("OK", r.getResult());
        assertEquals(Collections.singletonList(OTHER), r.getBlockedNumbers());
        SendResult again = sms.send(PHONE + "," + OTHER, "Hello", null, "ref");
        assertTrue(again.isAlreadySent());
        assertEquals(Collections.singletonList(OTHER), again.getBlockedNumbers());
        assertEquals(1, requests.get());
    }

    @Test
    void noBlockedNumbersIsAnEmptyList() throws IOException {
        SendResult r = client(200, "{\"result\":\"OK\",\"msg-id\":\"abc\"}").send(PHONE, "Hello");
        assertEquals("OK", r.getResult());
        assertTrue(r.getBlockedNumbers().isEmpty());
    }

    @Test
    void blockedNumbersOfAllBatchesAreJoined() throws IOException {
        String first = "{\"result\":\"OK\",\"msg-id\":\"a\",\"blocked-numbers\":[\"first\"]}";
        String second = "{\"result\":\"OK\",\"msg-id\":\"b\",\"blocked-numbers\":[\"second\"]}";
        KwtSMS sms = client(200, first, second, first, second);
        assertEquals(Arrays.asList("first", "second"), sms.send(many(), "Hello").getBlockedNumbers());
        assertEquals(Arrays.asList("first", "second"), sms.sendBulk(many(), "Hello").getBlockedNumbers());
    }
}

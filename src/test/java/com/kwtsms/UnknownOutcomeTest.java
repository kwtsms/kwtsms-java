/*
 * FILE:      src/test/java/com/kwtsms/UnknownOutcomeTest.java
 * AUTHOR:    M Alhassoun
 * WHAT:      Unit tests for UNKNOWN_OUTCOME and the client reference on send.
 * WHY:       A send with a lost answer must be reported as unknown and must leave the process at most once.
 * USAGE:     bash ./gradlew test --tests com.kwtsms.UnknownOutcomeTest
 * DEPENDS:   JUnit 5; a local socket server on 127.0.0.1; no internet.
 */
package com.kwtsms;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class UnknownOutcomeTest {

    private static final String PHONE = "96550000001";
    private static final String OK = "{\"result\":\"OK\",\"msg-id\":\"abc\",\"numbers\":1,"
            + "\"points-charged\":1,\"balance-after\":9}";

    /** How the fake server answers one request. A null answer closes the connection. */
    private interface Script {
        String answer(int requestNumber, Socket socket) throws Exception;
    }

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private ServerSocket server;

    @AfterEach
    void stop() throws IOException {
        if (server != null) server.close();
    }

    private static String http(int status, String body) {
        return "HTTP/1.1 " + status + " X\r\nContent-Type: application/json\r\nContent-Length: "
                + body.getBytes(StandardCharsets.UTF_8).length + "\r\nConnection: close\r\n\r\n" + body;
    }

    private String serve(Script script) throws IOException {
        server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        Thread thread = new Thread(() -> {
            while (!server.isClosed()) {
                try {
                    Socket socket = server.accept();
                    new Thread(() -> handle(socket, script)).start();
                } catch (IOException e) {
                    return;
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
        return "http://127.0.0.1:" + server.getLocalPort() + "/API";
    }

    private void handle(Socket socket, Script script) {
        try (Socket s = socket) {
            InputStream in = s.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            while (!head.toString("ISO-8859-1").endsWith("\r\n\r\n")) {
                int b = in.read();
                if (b < 0) return;
                head.write(b);
            }
            int length = 0;
            for (String line : head.toString("ISO-8859-1").split("\r\n")) {
                if (line.toLowerCase().startsWith("content-length:")) {
                    length = Integer.parseInt(line.substring(15).trim());
                }
            }
            byte[] body = new byte[length];
            for (int read = 0; read < length; ) {
                int n = in.read(body, read, length - read);
                if (n < 0) return;
                read += n;
            }
            int number;
            synchronized (requests) {
                requests.add(new String(body, StandardCharsets.UTF_8));
                number = requests.size();
            }
            String answer = script.answer(number, s);
            if (answer != null) {
                s.getOutputStream().write(answer.getBytes(StandardCharsets.UTF_8));
                s.getOutputStream().flush();
            }
        } catch (Exception ignored) {
            // the client hanging up is part of some tests
        }
    }

    private static KwtSMS client(String baseUrl) {
        KwtSMS sms = new KwtSMS("java_your_api_user", "java_your_api_pass", "TEST", true, "");
        sms.baseUrl = baseUrl;
        sms.timeoutMs = 3000;
        return sms;
    }

    private static void assertUnknown(SendResult r) {
        assertEquals("ERROR", r.getResult());
        assertEquals("UNKNOWN_OUTCOME", r.getCode(), r.getDescription());
        assertEquals(ApiErrors.UNKNOWN_OUTCOME_ACTION, r.getAction());
        assertNotNull(r.getDescription());
    }

    private void assertUnknownAfterOneRequest(Script script) throws Exception {
        assertUnknown(client(serve(script)).send(PHONE, "Hello"));
        Thread.sleep(200);
        assertEquals(1, requests.size(), "the send must leave exactly once");
    }

    // ── no clear answer ──

    @Test
    void readTimeoutIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> {
            Thread.sleep(5000);
            return null;
        });
    }

    @Test
    void closedConnectionIsUnknownAndNotResent() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> null);
    }

    @Test
    void resetConnectionIsUnknownAndNotResent() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> {
            s.setSoLinger(true, 0);
            return null;
        });
    }

    @Test
    void truncatedBodyIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) ->
                "HTTP/1.1 200 X\r\nContent-Length: 100\r\nConnection: close\r\n\r\n{\"res");
    }

    @Test
    void serverErrorIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> http(502, "<html>Bad gateway</html>"));
    }

    @Test
    void serverErrorWithoutErrCodeIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> http(500, OK));
    }

    @Test
    void emptyReplyIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> http(200, ""));
    }

    @Test
    void nonJsonReplyIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> http(200, "<html>hello</html>"));
    }

    @Test
    void oversizedReplyIsUnknown() throws Exception {
        String big = String.join("", Collections.nCopies(1_100_000, "a"));
        assertUnknownAfterOneRequest((n, s) -> http(200, big));
    }

    @Test
    void replyWithoutResultIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> http(200, "{\"foo\":1}"));
    }

    @Test
    void unauthorizedWithoutReadableBodyIsUnknown() throws Exception {
        assertUnknownAfterOneRequest((n, s) -> http(401, "{}"));
    }

    // ── the request never left ──

    private static void assertNetworkError(String baseUrl) {
        SendResult r = client(baseUrl).send(PHONE, "Hello", null, "ref");
        assertEquals("ERROR", r.getResult());
        assertNull(r.getCode(), r.getDescription());
        assertNotNull(r.getDescription());
    }

    @Test
    void refusedConnectionKeepsNetworkError() throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        assertNetworkError("http://127.0.0.1:" + port + "/API");
    }

    @Test
    void dnsFailureKeepsNetworkError() {
        assertNetworkError("http://no-such-host.invalid/API");
    }

    @Test
    void tlsHandshakeFailureKeepsNetworkError() throws Exception {
        server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        Thread thread = new Thread(() -> {
            try (Socket s = server.accept()) {
                s.getOutputStream().write("not tls\r\n".getBytes(StandardCharsets.US_ASCII));
                Thread.sleep(500);
            } catch (Exception ignored) {
                // the client aborts the handshake
            }
        });
        thread.setDaemon(true);
        thread.start();
        assertNetworkError("https://127.0.0.1:" + server.getLocalPort() + "/API");
    }

    // ── API errors and other calls ──

    @Test
    void errCodeStaysAtAnyStatus() throws Exception {
        String base = serve((n, s) -> http(n == 1 ? 200 : n == 2 ? 403 : 500,
                "{\"result\":\"ERROR\",\"code\":\"ERR003\",\"description\":\"Authentication error\"}"));
        KwtSMS sms = client(base);
        for (int i = 0; i < 3; i++) {
            SendResult r = sms.send(PHONE, "Hello");
            assertEquals("ERR003", r.getCode());
        }
        assertEquals(3, requests.size());
    }

    @Test
    void otherCallsKeepTheirErrors() throws Exception {
        String base = serve((n, s) -> n == 1 ? http(502, "<html></html>") : http(500, "{\"foo\":1}"));
        ApiException e = assertThrows(ApiException.class,
                () -> ApiRequest.post(base, "balance", new LinkedHashMap<>(), "", "t"));
        assertFalse(e instanceof UnknownOutcomeException);
        assertEquals(1, ApiRequest.post(base, "balance", new LinkedHashMap<>(), "", "t").get("foo"));
    }

    @Test
    void unreadableReplyNamesTheHttpStatus() throws Exception {
        KwtSMS sms = client(serve((n, s) -> http(502, n == 1 ? "<html>Bad Gateway</html>" : "")));
        for (int i = 0; i < 2; i++) {
            SendResult r = sms.send(PHONE, "Hello");
            assertUnknown(r);
            assertEquals("kwtSMS gave an answer that could not be read (HTTP 502)", r.getDescription());
        }
        assertEquals(2, requests.size());
    }

    // ── bulk ──

    @Test
    void sendOfManyNumbersListsTheFailedBatches() throws Exception {
        KwtSMS sms = client(serve((n, s) -> n == 2 ? null : http(200, OK)));
        SendResult r = sms.send(numbers(1050), "Hello", null);
        assertEquals("PARTIAL", r.getResult());
        assertEquals(1, r.getErrors().size());
        assertEquals(2, r.getErrors().get(0).getBatch());
        assertEquals("UNKNOWN_OUTCOME", r.getErrors().get(0).getCode());
        assertNotNull(r.getErrors().get(0).getDescription());
    }

    private static List<String> numbers(int count) {
        List<String> list = new ArrayList<>();
        for (int i = 1; i <= count; i++) list.add(String.valueOf(96550000000L + i));
        return list;
    }

    @Test
    void bulkListsTheLostBatchAndContinues() throws Exception {
        KwtSMS sms = client(serve((n, s) -> n == 2 ? null : http(200, OK)));
        BulkSendResult r = sms.sendBulk(numbers(1050), "Hello");
        assertEquals("PARTIAL", r.getResult());
        assertEquals(3, r.getBatches());
        assertEquals(2, r.getMsgIds().size());
        assertEquals(1, r.getErrors().size());
        assertEquals(2, r.getErrors().get(0).getBatch());
        assertEquals("UNKNOWN_OUTCOME", r.getErrors().get(0).getCode());
        assertEquals(3, requests.size());
    }

    @Test
    void bulkWithNothingAcceptedAndOneLostIsUnknown() throws Exception {
        KwtSMS sms = client(serve((n, s) -> n == 2
                ? null : http(200, "{\"result\":\"ERROR\",\"code\":\"ERR010\"}")));
        BulkSendResult r = sms.sendBulk(numbers(1050), "Hello");
        assertEquals("ERROR", r.getResult());
        assertEquals("UNKNOWN_OUTCOME", r.getCode());
        assertEquals("ERR010", r.getErrors().get(0).getCode());
        SendResult viaSend = sms.send(numbers(1050), "Hello");
        assertNotEquals("UNKNOWN_OUTCOME", viaSend.getCode(), "no batch was lost on the second run");
    }

    @Test
    void sendOverTwoHundredShowsTheLostBatch() throws Exception {
        KwtSMS sms = client(serve((n, s) -> n == 2 ? null : http(200, OK)));
        SendResult r = sms.send(numbers(1050), "Hello");
        assertEquals("PARTIAL", r.getResult());
        assertEquals("UNKNOWN_OUTCOME", r.getCode());
        assertEquals(ApiErrors.UNKNOWN_OUTCOME_ACTION, r.getAction());
        assertEquals(3, requests.size());
    }

    // ── redirect and reused reference ──

    @Test
    void redirectIsAnUnknownOutcomeAndIsNotFollowed() throws Exception {
        String redirect = http(307, OK).replace("Connection: close", "Location: /again\r\nConnection: close");
        assertUnknownAfterOneRequest((n, s) -> redirect);
    }

    private static void assertReused(SendResult r) {
        assertEquals("REFERENCE_REUSED", r.getCode());
        assertEquals("This client reference was already used for a different message.", r.getDescription());
        assertEquals("Use a new reference for each new message.", r.getAction());
    }

    @Test
    void finishedReferenceWithOtherContentIsRefused() throws Exception {
        KwtSMS sms = client(serve((n, s) -> n == 1 ? http(200, OK) : null));
        assertEquals("OK", sms.send(PHONE, "Hello", null, "a").getResult());
        assertReused(sms.send(PHONE, "Another code", null, "a"));
        assertReused(sms.send("96550000002", "Hello", null, "a"));
        assertReused(sms.send(PHONE, "Hello", "OTHER", "a"));
        // The refusals left the first result in place.
        assertTrue(sms.send(PHONE, "Hello", null, "a").isAlreadySent());
        assertEquals(1, requests.size());

        // The same holds for a reference with an unknown outcome.
        assertUnknown(sms.send(PHONE, "Hello", null, "b"));
        assertReused(sms.send(PHONE, "Another code", null, "b"));
        assertEquals(2, requests.size());
    }

    @Test
    void numberOrderAndDuplicatesAreTheSameContent() throws Exception {
        KwtSMS sms = client(serve((n, s) -> http(200, OK)));
        sms.send(PHONE + ",96550000002", "Hello", null, "a");
        assertTrue(sms.send("96550000002,+" + PHONE + ",96550000002", "Hello", null, "a").isAlreadySent());
        assertReused(sms.send(PHONE, "Hello", null, "a"));
        assertEquals(1, requests.size());
    }

    @Test
    void runningReferenceIsComparedAndNeverDropped() throws Exception {
        CountDownLatch arrived = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        KwtSMS sms = client(serve((n, s) -> {
            if (n == 1) {
                arrived.countDown();
                release.await(120, TimeUnit.SECONDS);
            }
            return http(200, OK);
        }));
        sms.timeoutMs = 120_000;
        AtomicReference<SendResult> first = new AtomicReference<>();
        Thread thread = new Thread(() -> first.set(sms.send(PHONE, "Hello", null, "a")));
        thread.start();
        assertTrue(arrived.await(10, TimeUnit.SECONDS));
        try {
            assertReused(sms.send(PHONE, "Another code", null, "a"));
            for (int i = 0; i < 1000; i++) sms.send(PHONE, "Hello", null, String.valueOf(i));
            assertEquals("SEND_IN_PROGRESS", sms.send(PHONE, "Hello", null, "a").getCode());
            // The oldest finished reference made room instead.
            assertFalse(sms.send(PHONE, "Hello", null, "0").isAlreadySent());
        } finally {
            release.countDown();
            thread.join(10_000);
        }
        assertEquals("OK", first.get().getResult());
    }

    // ── client reference ──

    @Test
    void badClientRefSendsNothing() throws Exception {
        KwtSMS sms = client(serve((n, s) -> http(200, OK)));
        for (String ref : new String[] {"", String.join("", Collections.nCopies(129, "a"))}) {
            assertEquals("ERR_INVALID_INPUT", sms.send(PHONE, "Hello", null, ref).getCode());
        }
        assertEquals("ERR_INVALID_INPUT", sms.send(numbers(501), "Hello", null, "r").getCode());
        assertEquals(0, requests.size());
        assertEquals("OK", sms.send(PHONE, "Hello", null, String.join("", Collections.nCopies(128, "a"))).getResult());
    }

    @Test
    void repeatAfterOkReturnsFirstResult() throws Exception {
        KwtSMS sms = client(serve((n, s) -> http(200, OK)));
        SendResult first = sms.send(PHONE, "Hello", null, "order-1");
        SendResult second = sms.send(PHONE, "Hello", null, "order-1");
        assertEquals("abc", second.getMsgId());
        assertFalse(first.isAlreadySent());
        assertTrue(second.isAlreadySent());
        assertEquals(1, requests.size());
        assertFalse(requests.get(0).contains("order-1"), "the reference is never sent");
    }

    @Test
    void repeatAfterUnknownSendsNothing() throws Exception {
        KwtSMS sms = client(serve((n, s) -> null));
        assertUnknown(sms.send(PHONE, "Hello", null, "order-1"));
        assertUnknown(sms.send(PHONE, "Hello", null, "order-1"));
        assertEquals(1, requests.size());
    }

    @Test
    void apiErrorFreesTheReference() throws Exception {
        KwtSMS sms = client(serve((n, s) -> n == 1
                ? http(200, "{\"result\":\"ERROR\",\"code\":\"ERR028\"}") : http(200, OK)));
        assertEquals("ERR028", sms.send(PHONE, "Hello", null, "order-1").getCode());
        assertEquals("OK", sms.send(PHONE, "Hello", null, "order-1").getResult());
        assertEquals(2, requests.size());
    }

    @Test
    void networkErrorFreesTheReference() throws Exception {
        KwtSMS sms = client("http://no-such-host.invalid/API");
        assertNull(sms.send(PHONE, "Hello", null, "order-1").getCode());
        sms.baseUrl = serve((n, s) -> http(200, OK));
        assertEquals("OK", sms.send(PHONE, "Hello", null, "order-1").getResult());
    }

    @Test
    void sameReferenceWhileRunningIsRefused() throws Exception {
        CountDownLatch arrived = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        KwtSMS sms = client(serve((n, s) -> {
            arrived.countDown();
            release.await(2, TimeUnit.SECONDS);
            return http(200, OK);
        }));
        AtomicReference<SendResult> first = new AtomicReference<>();
        Thread thread = new Thread(() -> first.set(sms.send(PHONE, "Hello", null, "order-1")));
        thread.start();
        assertTrue(arrived.await(2, TimeUnit.SECONDS));
        assertEquals("SEND_IN_PROGRESS", sms.send(PHONE, "Hello", null, "order-1").getCode());
        release.countDown();
        thread.join(5000);
        assertEquals("OK", first.get().getResult());
        assertEquals(1, requests.size());
    }

    @Test
    void onlyTheLastThousandReferencesAreKept() throws Exception {
        KwtSMS sms = client(serve((n, s) -> http(200, OK)));
        for (int i = 0; i <= 1000; i++) sms.send(PHONE, "Hello", null, "r" + i);
        assertEquals(1001, requests.size());
        assertTrue(sms.send(PHONE, "Hello", null, "r1000").isAlreadySent());
        assertFalse(sms.send(PHONE, "Hello", null, "r0").isAlreadySent());
        assertEquals(1002, requests.size());
    }

    @Test
    void repliesThatAreNoVerdict() throws Exception {
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(300, "{\"result\":\"ERROR\",\"code\":\"ERR010\",\"description\":\"x\"}"));
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(307, "{\"result\":\"ERROR\",\"code\":\"ERR010\",\"description\":\"x\"}"));
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(307, "{\"result\":\"OK\",\"msg-id\":\"m1\",\"numbers\":1,\"points-charged\":1,\"balance-after\":9}"));
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(200, "{\"result\":null,\"code\":\"ERR010\"}"));
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(500, "{\"result\":null,\"code\":\"ERR010\"}"));
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(200, "{\"result\":null}"));
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(500, "{\"result\":\"OK\",\"msg-id\":\"m1\",\"numbers\":1,\"points-charged\":1,\"balance-after\":9}"));
        requests.clear();
        assertUnknownAfterOneRequest((n, s) -> http(503, "{\"result\":\"ERROR\",\"code\":\"X1\"}"));
    }
}

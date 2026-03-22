package io.openclaw.gateway;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.config.OpenClawConfig;
import io.openclaw.gateway.handlers.ConnectHandler;
import io.openclaw.protocol.FrameCodec;
import io.openclaw.protocol.frame.EventFrame;
import io.openclaw.protocol.frame.Frame;
import io.openclaw.protocol.frame.RequestFrame;
import io.openclaw.protocol.frame.ResponseFrame;
import io.openclaw.security.AuthManager;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for the full connect-handshake flow.
 */
class HandshakeTest {

    private static final String VALID_TOKEN = "test-secret-token-1234";

    private GatewayServer server;
    private int port;

    @BeforeEach
    void setUp() throws Exception {
        port = findFreePort();

        OpenClawConfig config = new OpenClawConfig();
        config.getGateway().setHost("127.0.0.1");
        config.getGateway().setPort(port);
        config.getGateway().getAuth().setToken(VALID_TOKEN);

        AuthManager authManager = new AuthManager(VALID_TOKEN);
        RpcDispatcher dispatcher = new RpcDispatcher();
        dispatcher.register("connect", new ConnectHandler(authManager));
        dispatcher.register("ping", (conn, params) -> java.util.Map.of("pong", true));

        server = new GatewayServer(config, dispatcher);
        server.start();
        Thread.sleep(150);
    }

    @AfterEach
    void tearDown() throws Exception {
        server.stop(500);
    }

    // -------------------------------------------------------------------------
    // Successful handshake
    // -------------------------------------------------------------------------

    @Test
    void validTokenReturnsHelloOk() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());

        // Expect 2 frames: challenge + hello-ok
        CountDownLatch latch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, latch);
        client.connectBlocking(2, TimeUnit.SECONDS);

        // Wait for challenge
        waitForFrames(received, 1, 3_000);

        // Send connect with valid token
        client.send(FrameCodec.encode(buildConnectRequest("conn-1", VALID_TOKEN, 3, 3)));

        assertTrue(latch.await(3, TimeUnit.SECONDS), "Did not receive hello-ok");

        ResponseFrame res = (ResponseFrame) received.get(1);
        assertEquals("conn-1", res.getId());
        assertTrue(res.isOk(), "Expected ok=true for valid token");

        // Verify hello-ok payload structure
        assertEquals("hello-ok", res.getPayload().get("type").asText());
        assertEquals(3, res.getPayload().get("protocol").asInt());
        assertNotNull(res.getPayload().get("auth").get("deviceToken"));
        assertEquals("operator", res.getPayload().get("auth").get("role").asText());

        client.closeBlocking();
    }

    @Test
    void authenticatedConnectionHasOperatorRole() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, latch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        client.send(FrameCodec.encode(buildConnectRequest("conn-2", VALID_TOKEN, 3, 3)));
        assertTrue(latch.await(3, TimeUnit.SECONDS));

        ResponseFrame res = (ResponseFrame) received.get(1);
        assertTrue(res.isOk());
        assertEquals("operator", res.getPayload().get("auth").get("role").asText());

        client.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Invalid token
    // -------------------------------------------------------------------------

    @Test
    void invalidTokenReturnsUnauthorized() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, latch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        client.send(FrameCodec.encode(buildConnectRequest("conn-3", "wrong-token", 3, 3)));
        assertTrue(latch.await(3, TimeUnit.SECONDS));

        ResponseFrame res = (ResponseFrame) received.get(1);
        assertEquals("conn-3", res.getId());
        assertFalse(res.isOk());
        assertEquals("UNAUTHORIZED", res.getError().getCode());

        client.closeBlocking();
    }

    @Test
    void nullTokenReturnsUnauthorized() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, latch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        // Build connect without auth field
        ObjectNode params = FrameCodec.mapper().createObjectNode();
        params.put("minProtocol", 3);
        params.put("maxProtocol", 3);
        params.put("role", "operator");
        // No auth field
        RequestFrame req = new RequestFrame("conn-null", "connect", params);
        client.send(FrameCodec.encode(req));

        assertTrue(latch.await(3, TimeUnit.SECONDS));
        ResponseFrame res = (ResponseFrame) received.get(1);
        assertFalse(res.isOk());
        assertEquals("UNAUTHORIZED", res.getError().getCode());

        client.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Protocol version negotiation
    // -------------------------------------------------------------------------

    @Test
    void incompatibleMinProtocolReturnsVersionMismatch() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, latch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        // Client requires protocol >= 99
        client.send(FrameCodec.encode(buildConnectRequest("conn-v", VALID_TOKEN, 99, 99)));
        assertTrue(latch.await(3, TimeUnit.SECONDS));

        ResponseFrame res = (ResponseFrame) received.get(1);
        assertFalse(res.isOk());
        assertEquals("VERSION_MISMATCH", res.getError().getCode());

        client.closeBlocking();
    }

    @Test
    void wideProtocolRangeIsAccepted() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, latch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        // Client accepts protocols 1-10 — server's v3 is in range
        client.send(FrameCodec.encode(buildConnectRequest("conn-wide", VALID_TOKEN, 1, 10)));
        assertTrue(latch.await(3, TimeUnit.SECONDS));

        ResponseFrame res = (ResponseFrame) received.get(1);
        assertTrue(res.isOk());
        assertEquals(3, res.getPayload().get("protocol").asInt());

        client.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Duplicate connect
    // -------------------------------------------------------------------------

    @Test
    void duplicateConnectAfterAuthReturnsAlreadyConnected() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch firstLatch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, firstLatch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        // First connect — should succeed
        client.send(FrameCodec.encode(buildConnectRequest("conn-d1", VALID_TOKEN, 3, 3)));
        assertTrue(firstLatch.await(3, TimeUnit.SECONDS));
        assertTrue(((ResponseFrame) received.get(1)).isOk());

        // Second connect on same connection — should fail
        CountDownLatch secondLatch = new CountDownLatch(1);
        received.clear();
        SimpleClient dupClient = new SimpleClient(port, received, secondLatch) {};

        // Send second connect on the SAME client (reuse)
        client.send(FrameCodec.encode(buildConnectRequest("conn-d2", VALID_TOKEN, 3, 3)));
        waitForFrames(received, 1, 3_000);

        ResponseFrame res2 = (ResponseFrame) received.get(0);
        assertFalse(res2.isOk());
        assertEquals("ALREADY_CONNECTED", res2.getError().getCode());

        client.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Unauthenticated access guard
    // -------------------------------------------------------------------------

    @Test
    void unauthenticatedCallToNonConnectReturnsUnauthorized() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, latch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        // Send ping WITHOUT authenticating first
        RequestFrame ping = new RequestFrame("ping-unauth", "ping", null);
        client.send(FrameCodec.encode(ping));
        assertTrue(latch.await(3, TimeUnit.SECONDS));

        ResponseFrame res = (ResponseFrame) received.get(1);
        assertFalse(res.isOk());
        assertEquals("UNAUTHORIZED", res.getError().getCode());

        client.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Idempotency cache
    // -------------------------------------------------------------------------

    @Test
    void duplicateRequestIdReturnsIdenticalResponse() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch authLatch = new CountDownLatch(2);
        SimpleClient client = new SimpleClient(port, received, authLatch);
        client.connectBlocking(2, TimeUnit.SECONDS);
        waitForFrames(received, 1, 3_000);

        // Authenticate
        client.send(FrameCodec.encode(buildConnectRequest("idem-1", VALID_TOKEN, 3, 3)));
        assertTrue(authLatch.await(3, TimeUnit.SECONDS));

        // Send ping twice with the same id
        RequestFrame ping = new RequestFrame("ping-idem-42", "ping", null);
        client.send(FrameCodec.encode(ping));
        waitForFrames(received, 3, 3_000);

        client.send(FrameCodec.encode(ping));  // duplicate id
        waitForFrames(received, 4, 3_000);

        ResponseFrame first  = (ResponseFrame) received.get(2);
        ResponseFrame second = (ResponseFrame) received.get(3);

        assertEquals(first.getId(),            second.getId());
        assertEquals(first.isOk(),             second.isOk());
        assertEquals(first.getPayload().toString(), second.getPayload().toString());

        client.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static RequestFrame buildConnectRequest(
            String id, String token, int min, int max) {

        ObjectNode params = FrameCodec.mapper().createObjectNode();
        params.put("minProtocol", min);
        params.put("maxProtocol", max);
        params.put("role", "operator");

        ObjectNode auth = FrameCodec.mapper().createObjectNode();
        auth.put("token", token);
        params.set("auth", auth);

        ObjectNode clientInfo = FrameCodec.mapper().createObjectNode();
        clientInfo.put("id", "test-cli");
        clientInfo.put("version", "0.1.0");
        params.set("client", clientInfo);

        return new RequestFrame(id, "connect", params);
    }

    private static void waitForFrames(List<Frame> received, int count, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (received.size() < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(30);
        }
    }

    private static int findFreePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) { return s.getLocalPort(); }
    }

    static class SimpleClient extends WebSocketClient {
        private final List<Frame> received;
        private final CountDownLatch latch;

        SimpleClient(int port, List<Frame> received, CountDownLatch latch) throws Exception {
            super(new URI("ws://127.0.0.1:" + port));
            this.received = received;
            this.latch    = latch;
        }

        @Override public void onOpen(ServerHandshake h) {}

        @Override
        public void onMessage(String msg) {
            try { received.add(FrameCodec.decode(msg)); }
            catch (Exception e) { received.add(null); }
            finally { latch.countDown(); }
        }

        @Override public void onClose(int c, String r, boolean remote) {}
        @Override public void onError(Exception e) {}
    }
}

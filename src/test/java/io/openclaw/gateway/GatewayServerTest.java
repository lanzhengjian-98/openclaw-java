package io.openclaw.gateway;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.openclaw.config.OpenClawConfig;
import io.openclaw.gateway.handlers.ConnectHandler;
import io.openclaw.protocol.FrameCodec;
import io.openclaw.security.AuthManager;
import io.openclaw.protocol.frame.EventFrame;
import io.openclaw.protocol.frame.Frame;
import io.openclaw.protocol.frame.RequestFrame;
import io.openclaw.protocol.frame.ResponseFrame;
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

class GatewayServerTest {

    private static final String TEST_TOKEN = "gw-test-token";

    private GatewayServer server;
    private int port;

    @BeforeEach
    void setUp() throws Exception {
        port = findFreePort();
        OpenClawConfig config = new OpenClawConfig();
        config.getGateway().setHost("127.0.0.1");
        config.getGateway().setPort(port);

        // Register connect handler so tests can authenticate when needed
        AuthManager authManager = new AuthManager(TEST_TOKEN);
        RpcDispatcher dispatcher = new RpcDispatcher();
        dispatcher.register("connect", new ConnectHandler(authManager));

        server = new GatewayServer(config, dispatcher);
        server.start();
        // Give the server thread a moment to bind
        Thread.sleep(150);
    }

    @AfterEach
    void tearDown() throws Exception {
        server.stop(500);
    }

    // -------------------------------------------------------------------------
    // Connection and challenge
    // -------------------------------------------------------------------------

    @Test
    void connectReceivesChallengeEvent() throws Exception {
        List<Frame> received = new ArrayList<>();
        CountDownLatch latch = new CountDownLatch(1);

        TestClient client = new TestClient(port, received, latch, 1);
        client.connectBlocking(2, TimeUnit.SECONDS);

        assertTrue(latch.await(3, TimeUnit.SECONDS), "Did not receive challenge within 3s");

        assertEquals(1, received.size());
        assertInstanceOf(EventFrame.class, received.get(0));

        EventFrame event = (EventFrame) received.get(0);
        assertEquals("connect.challenge", event.getEvent());
        assertEquals(0L, event.getSeq());
        assertNotNull(event.getPayload().get("nonce"));
        assertNotNull(event.getPayload().get("ts"));

        client.closeBlocking();
    }

    @Test
    void challengeNonceIsUnique() throws Exception {
        // Two separate connections should receive different nonces
        List<Frame> received1 = new ArrayList<>();
        List<Frame> received2 = new ArrayList<>();
        CountDownLatch latch1 = new CountDownLatch(1);
        CountDownLatch latch2 = new CountDownLatch(1);

        TestClient c1 = new TestClient(port, received1, latch1, 1);
        TestClient c2 = new TestClient(port, received2, latch2, 1);
        c1.connectBlocking(2, TimeUnit.SECONDS);
        c2.connectBlocking(2, TimeUnit.SECONDS);

        assertTrue(latch1.await(3, TimeUnit.SECONDS));
        assertTrue(latch2.await(3, TimeUnit.SECONDS));

        String nonce1 = ((EventFrame) received1.get(0)).getPayload().get("nonce").asText();
        String nonce2 = ((EventFrame) received2.get(0)).getPayload().get("nonce").asText();
        assertNotEquals(nonce1, nonce2, "Challenge nonces must be unique per connection");

        c1.closeBlocking();
        c2.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Malformed input
    // -------------------------------------------------------------------------

    @Test
    void nonJsonMessageClosesConnection() throws Exception {
        CountDownLatch closeLatch = new CountDownLatch(1);
        List<Frame> received = new ArrayList<>();
        CountDownLatch msgLatch = new CountDownLatch(1);

        TestClient client = new TestClient(port, received, msgLatch, 1) {
            @Override
            public void onClose(int code, String reason, boolean remote) {
                closeLatch.countDown();
            }
        };
        client.connectBlocking(2, TimeUnit.SECONDS);
        // Wait for challenge to arrive first
        assertTrue(msgLatch.await(3, TimeUnit.SECONDS));

        // Send garbage
        client.send("this is not json {{{");

        assertTrue(closeLatch.await(3, TimeUnit.SECONDS),
                "Connection should have been closed after malformed frame");
    }

    @Test
    void invalidJsonObjectClosesConnection() throws Exception {
        CountDownLatch challengeLatch = new CountDownLatch(1);
        CountDownLatch closeLatch    = new CountDownLatch(1);
        List<Frame> received = new ArrayList<>();

        TestClient client = new TestClient(port, received, challengeLatch, 1) {
            @Override
            public void onClose(int code, String reason, boolean remote) {
                closeLatch.countDown();
            }
        };
        client.connectBlocking(2, TimeUnit.SECONDS);
        assertTrue(challengeLatch.await(3, TimeUnit.SECONDS));

        // Valid JSON but unknown "type" → FrameDecodeException
        client.send("{\"type\":\"bogus\",\"id\":\"1\"}");

        assertTrue(closeLatch.await(3, TimeUnit.SECONDS),
                "Connection should have been closed after unknown frame type");
    }

    // -------------------------------------------------------------------------
    // RPC dispatch
    // -------------------------------------------------------------------------

    @Test
    void unknownMethodReturnsMethodNotFoundError() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch challengeLatch = new CountDownLatch(1);

        TestClient client = new TestClient(port, received, challengeLatch, 1);
        client.connectBlocking(2, TimeUnit.SECONDS);
        assertTrue(challengeLatch.await(3, TimeUnit.SECONDS));

        // Authenticate first — auth guard blocks unknown methods for unauthenticated conns
        client.send(FrameCodec.encode(buildConnect("auth-001", TEST_TOKEN)));
        waitUntil(received, 2, 3_000);
        assertTrue(((ResponseFrame) received.get(1)).isOk(), "Authentication should succeed");

        // Now call an unknown method on an authenticated connection
        client.send(FrameCodec.encode(new RequestFrame("req-001", "no.such.method", null)));
        waitUntil(received, 3, 3_000);

        ResponseFrame res = (ResponseFrame) received.get(2);
        assertEquals("req-001", res.getId());
        assertFalse(res.isOk());
        assertEquals("METHOD_NOT_FOUND", res.getError().getCode());

        client.closeBlocking();
    }

    @Test
    void blankMethodReturnsInvalidRequestError() throws Exception {
        List<Frame> received = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch challengeLatch = new CountDownLatch(1);

        TestClient client = new TestClient(port, received, challengeLatch, 1);
        client.connectBlocking(2, TimeUnit.SECONDS);
        assertTrue(challengeLatch.await(3, TimeUnit.SECONDS));

        // Blank method check happens before auth guard → INVALID_REQUEST
        RequestFrame req = new RequestFrame("req-002", "", null);
        client.send(FrameCodec.encode(req));

        waitUntil(received, 2, 3_000);

        assertInstanceOf(ResponseFrame.class, received.get(1));
        ResponseFrame res = (ResponseFrame) received.get(1);
        assertFalse(res.isOk());
        assertEquals("INVALID_REQUEST", res.getError().getCode());

        client.closeBlocking();
    }

    // -------------------------------------------------------------------------
    // Server stop
    // -------------------------------------------------------------------------

    @Test
    void serverStopClosesConnections() throws Exception {
        CountDownLatch challengeLatch = new CountDownLatch(1);
        CountDownLatch closeLatch     = new CountDownLatch(1);
        List<Frame> received = new ArrayList<>();

        TestClient client = new TestClient(port, received, challengeLatch, 1) {
            @Override
            public void onClose(int code, String reason, boolean remote) {
                closeLatch.countDown();
            }
        };
        client.connectBlocking(2, TimeUnit.SECONDS);
        assertTrue(challengeLatch.await(3, TimeUnit.SECONDS));

        server.stop(1000);

        assertTrue(closeLatch.await(3, TimeUnit.SECONDS),
                "Client connection should close when server stops");
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static int findFreePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    private static void waitUntil(List<Frame> received, int count, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (received.size() < count && System.currentTimeMillis() < deadline) {
            Thread.sleep(30);
        }
    }

    private static RequestFrame buildConnect(String id, String token) {
        ObjectNode params = FrameCodec.mapper().createObjectNode();
        params.put("minProtocol", 3);
        params.put("maxProtocol", 3);
        params.put("role", "operator");
        ObjectNode auth = FrameCodec.mapper().createObjectNode();
        auth.put("token", token);
        params.set("auth", auth);
        return new RequestFrame(id, "connect", params);
    }

    /** A simple test WebSocket client that collects decoded frames. */
    static class TestClient extends WebSocketClient {

        private final List<Frame> received;
        private final CountDownLatch latch;
        private final int latchCount;

        TestClient(int port, List<Frame> received, CountDownLatch latch, int latchCount)
                throws Exception {
            super(new URI("ws://127.0.0.1:" + port));
            this.received   = received;
            this.latch      = latch;
            this.latchCount = latchCount;
        }

        @Override public void onOpen(ServerHandshake h) {}

        @Override
        public void onMessage(String msg) {
            try {
                Frame frame = FrameCodec.decode(msg);
                received.add(frame);
            } catch (Exception e) {
                // Store raw as null marker so size still increments
                received.add(null);
            } finally {
                if (received.size() >= latchCount) latch.countDown();
            }
        }

        @Override public void onClose(int code, String reason, boolean remote) {}
        @Override public void onError(Exception e) {}
    }
}

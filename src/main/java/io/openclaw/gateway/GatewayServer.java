package io.openclaw.gateway;

import io.openclaw.config.OpenClawConfig;
import io.openclaw.protocol.FrameCodec;
import io.openclaw.protocol.frame.EventFrame;
import io.openclaw.protocol.frame.Frame;
import io.openclaw.protocol.frame.RequestFrame;
import io.openclaw.protocol.frame.ResponseFrame;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gateway WebSocket control plane.
 *
 * <p>All OpenClaw clients (CLI, WebChat, mobile nodes, channel adapters) connect
 * here. On connect, the server sends a {@code connect.challenge} event containing
 * a nonce for authentication. Messages are routed to the {@link RpcDispatcher}.
 *
 * <p>Default address: {@code ws://127.0.0.1:18789}
 */
public class GatewayServer extends WebSocketServer {

    private static final Logger log = LoggerFactory.getLogger(GatewayServer.class);

    private final OpenClawConfig config;
    private final RpcDispatcher dispatcher;
    private final SecureRandom random = new SecureRandom();

    /** All live connections, keyed by the underlying WebSocket. */
    private final ConcurrentHashMap<WebSocket, ClientConnection> connections =
            new ConcurrentHashMap<>();

    // -------------------------------------------------------------------------
    // Construction
    // -------------------------------------------------------------------------

    public GatewayServer(OpenClawConfig config, RpcDispatcher dispatcher) {
        super(new InetSocketAddress(config.getGateway().getHost(),
                                    config.getGateway().getPort()));
        this.config     = config;
        this.dispatcher = dispatcher;
        setReuseAddr(true);
    }

    // -------------------------------------------------------------------------
    // WebSocketServer lifecycle
    // -------------------------------------------------------------------------

    @Override
    public void onStart() {
        setConnectionLostTimeout(60);
        log.info("Gateway listening on ws://{}:{}",
                config.getGateway().getHost(), config.getGateway().getPort());
    }

    @Override
    public void onOpen(WebSocket ws, ClientHandshake handshake) {
        ClientConnection conn = new ClientConnection(ws);
        connections.put(ws, conn);
        log.info("Client connected: {}", conn.remoteAddress());

        // Send challenge nonce — client must respond with a connect request
        sendChallenge(conn);
    }

    @Override
    public void onClose(WebSocket ws, int code, String reason, boolean remote) {
        ClientConnection conn = connections.remove(ws);
        if (conn != null) {
            log.info("Client disconnected: {} (code={}, reason={})",
                    conn.remoteAddress(), code, reason);
        }
    }

    @Override
    public void onMessage(WebSocket ws, String rawMessage) {
        ClientConnection conn = connections.get(ws);
        if (conn == null) {
            log.warn("Message from unregistered connection, closing");
            ws.close(1002, "Unregistered connection");
            return;
        }

        Frame frame;
        try {
            frame = FrameCodec.decode(rawMessage);
        } catch (FrameCodec.FrameDecodeException e) {
            log.warn("Malformed frame from {}: {}", conn.remoteAddress(), e.getMessage());
            ws.close(1002, "Malformed frame: " + e.getMessage());
            return;
        }

        if (!(frame instanceof RequestFrame req)) {
            // Only request frames are valid client→server messages
            log.warn("Non-request frame from {}: type={}", conn.remoteAddress(), frame.getType());
            ws.close(1002, "Only request frames are accepted from clients");
            return;
        }

        log.debug("RPC {} from {}: {}", req.getMethod(), conn.remoteAddress(), req.getId());
        ResponseFrame response = dispatcher.dispatch(conn, req);
        conn.send(response);
    }

    @Override
    public void onError(WebSocket ws, Exception ex) {
        String addr = ws != null
                ? (ws.getRemoteSocketAddress() != null ? ws.getRemoteSocketAddress().toString() : "<unknown>")
                : "<server>";
        log.error("WebSocket error on {}: {}", addr, ex.getMessage(), ex);
    }

    // -------------------------------------------------------------------------
    // Server-push helpers
    // -------------------------------------------------------------------------

    /**
     * Push an event to all currently authenticated operator connections.
     */
    public void broadcastEvent(EventFrame event) {
        for (ClientConnection conn : connections.values()) {
            if (conn.isAuthenticated() && conn.isOperator()) {
                conn.send(event);
            }
        }
    }

    /**
     * Push an event to a specific connection (regardless of auth state).
     */
    public void sendEvent(WebSocket ws, EventFrame event) {
        ClientConnection conn = connections.get(ws);
        if (conn != null) {
            conn.send(event);
        }
    }

    // -------------------------------------------------------------------------
    // Active connection accessors
    // -------------------------------------------------------------------------

    /** Snapshot of all live {@link ClientConnection}s. */
    public Collection<ClientConnection> getClientConnections() {
        return connections.values();
    }

    /** Number of currently connected clients. */
    public int getConnectionCount() {
        return connections.size();
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private void sendChallenge(ClientConnection conn) {
        byte[] nonceBytes = new byte[24];
        random.nextBytes(nonceBytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes);

        record ChallengePayload(String nonce, long ts) {}
        EventFrame challenge = FrameCodec.event(
                "connect.challenge",
                new ChallengePayload(nonce, Instant.now().toEpochMilli()),
                conn.nextSeq());

        conn.setPendingNonce(nonce);
        conn.send(challenge);
        log.debug("Sent connect.challenge to {}", conn.remoteAddress());
    }
}

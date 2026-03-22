package io.openclaw.gateway;

import io.openclaw.protocol.FrameCodec;
import io.openclaw.protocol.frame.Frame;
import org.java_websocket.WebSocket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Holds state for a single connected WebSocket client.
 *
 * <p>Instances are created on {@code onOpen} and removed on {@code onClose}.
 * All fields except {@code authenticated}, {@code role}, {@code clientId}, and
 * {@code deviceId} are set at construction time and never change.
 */
public class ClientConnection {

    private static final Logger log = LoggerFactory.getLogger(ClientConnection.class);

    private final WebSocket ws;
    private final Instant connectedAt;
    private final AtomicLong seq = new AtomicLong(0);

    // Mutable: set during / after the connect handshake
    private volatile String clientId;
    private volatile ClientRole role = ClientRole.UNKNOWN;
    private volatile boolean authenticated = false;
    private volatile String deviceId;
    /** Nonce sent in the connect.challenge event; consumed during authentication. */
    private volatile String pendingNonce;

    public ClientConnection(WebSocket ws) {
        this.ws = ws;
        this.connectedAt = Instant.now();
    }

    // -------------------------------------------------------------------------
    // Behaviour
    // -------------------------------------------------------------------------

    /** Returns the next monotonically increasing sequence number for event frames. */
    public long nextSeq() {
        return seq.getAndIncrement();
    }

    /**
     * Serialize and send a frame to this client.
     * Silently drops the message if the connection is no longer open.
     */
    public void send(Frame frame) {
        if (!ws.isOpen()) return;
        try {
            ws.send(FrameCodec.encode(frame));
        } catch (Exception e) {
            log.warn("Failed to send frame to {}: {}", remoteAddress(), e.getMessage());
        }
    }

    /** Close the underlying WebSocket with the given code and reason. */
    public void close(int code, String reason) {
        ws.close(code, reason);
    }

    /** @return {@code true} if this client has the OPERATOR role. */
    public boolean isOperator() {
        return role == ClientRole.OPERATOR;
    }

    /** Human-readable remote address, for logging. */
    public String remoteAddress() {
        var addr = ws.getRemoteSocketAddress();
        return addr != null ? addr.toString() : "<unknown>";
    }

    // -------------------------------------------------------------------------
    // Getters / setters
    // -------------------------------------------------------------------------

    public WebSocket getWs()           { return ws; }
    public Instant getConnectedAt()    { return connectedAt; }

    public String getClientId()              { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    public ClientRole getRole()            { return role; }
    public void setRole(ClientRole role)   { this.role = role; }

    public boolean isAuthenticated()                 { return authenticated; }
    public void setAuthenticated(boolean authenticated) { this.authenticated = authenticated; }

    public String getDeviceId()              { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public String getPendingNonce()                { return pendingNonce; }
    public void setPendingNonce(String pendingNonce){ this.pendingNonce = pendingNonce; }
}

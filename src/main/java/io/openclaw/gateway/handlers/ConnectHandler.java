package io.openclaw.gateway.handlers;

import com.fasterxml.jackson.databind.JsonNode;
import io.openclaw.gateway.ClientConnection;
import io.openclaw.gateway.ClientRole;
import io.openclaw.gateway.RpcHandler;
import io.openclaw.protocol.ProtocolConstants;
import io.openclaw.protocol.FrameCodec;
import io.openclaw.protocol.rpc.connect.ConnectParams;
import io.openclaw.protocol.rpc.connect.ConnectResult;
import io.openclaw.security.AuthManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

/**
 * Handles the {@code connect} RPC method — the first message a client must send
 * after receiving the {@code connect.challenge} event.
 *
 * <p>Validates:
 * <ul>
 *   <li>Protocol version range covers {@link ProtocolConstants#PROTOCOL_VERSION}</li>
 *   <li>Auth token matches the configured gateway token</li>
 *   <li>Connection is not already authenticated</li>
 * </ul>
 *
 * <p>On success, marks the connection as authenticated and returns a
 * {@link ConnectResult} ({@code hello-ok}).
 */
public class ConnectHandler implements RpcHandler {

    private static final Logger log = LoggerFactory.getLogger(ConnectHandler.class);

    private final AuthManager authManager;

    public ConnectHandler(AuthManager authManager) {
        this.authManager = authManager;
    }

    @Override
    public Object handle(ClientConnection conn, JsonNode params) throws RpcException {
        // Already authenticated — reject duplicate connect
        if (conn.isAuthenticated()) {
            throw new RpcException("ALREADY_CONNECTED", "Connection is already authenticated");
        }

        // Deserialize params
        ConnectParams cp;
        try {
            cp = FrameCodec.mapper().treeToValue(params, ConnectParams.class);
        } catch (Exception e) {
            throw new RpcException("INVALID_PARAMS", "Cannot parse connect params: " + e.getMessage());
        }

        if (cp == null) {
            throw new RpcException("INVALID_PARAMS", "Connect params must not be null");
        }

        // Protocol version negotiation
        int server = ProtocolConstants.PROTOCOL_VERSION;
        if (cp.getMinProtocol() > server || cp.getMaxProtocol() < server) {
            throw new RpcException("VERSION_MISMATCH",
                    "Server protocol " + server + " not in client range ["
                    + cp.getMinProtocol() + ", " + cp.getMaxProtocol() + "]");
        }

        // Auth token verification
        String token = cp.getAuth() != null ? cp.getAuth().getToken() : null;
        if (!authManager.verifyToken(token)) {
            log.warn("Authentication failed for {}", conn.remoteAddress());
            throw new RpcException("UNAUTHORIZED", "Invalid or missing auth token");
        }

        // Update connection state
        ClientRole role = "node".equalsIgnoreCase(cp.getRole())
                ? ClientRole.NODE : ClientRole.OPERATOR;
        conn.setRole(role);
        conn.setAuthenticated(true);

        String deviceId = (cp.getDevice() != null && cp.getDevice().getId() != null)
                ? cp.getDevice().getId()
                : UUID.randomUUID().toString();
        conn.setDeviceId(deviceId);

        if (cp.getClient() != null) {
            conn.setClientId(cp.getClient().getId());
        }

        String deviceToken = authManager.issueDeviceToken(deviceId);

        List<String> scopes = (cp.getScopes() != null && !cp.getScopes().isEmpty())
                ? cp.getScopes()
                : defaultScopesFor(role);

        log.info("Client authenticated: {} role={} device={}", conn.remoteAddress(), role, deviceId);

        return new ConnectResult(
                server,
                new ConnectResult.PolicyInfo(15_000),
                new ConnectResult.AuthResult(deviceToken, cp.getRole(), scopes)
        );
    }

    private static List<String> defaultScopesFor(ClientRole role) {
        return switch (role) {
            case OPERATOR -> List.of("operator.read", "operator.write");
            case NODE     -> List.of("node.read", "node.write");
            default       -> List.of();
        };
    }
}

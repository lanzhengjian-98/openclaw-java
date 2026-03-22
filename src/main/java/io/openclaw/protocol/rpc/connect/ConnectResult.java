package io.openclaw.protocol.rpc.connect;

import java.util.List;

/**
 * Payload returned in the {@code hello-ok} response to a successful {@code connect} request.
 *
 * <pre>{@code
 * {
 *   "type":     "hello-ok",
 *   "protocol": 3,
 *   "policy":   { "tickIntervalMs": 15000 },
 *   "auth":     { "deviceToken": "...", "role": "operator", "scopes": [...] }
 * }
 * }</pre>
 */
public class ConnectResult {

    private final String type = "hello-ok";
    private final int protocol;
    private final PolicyInfo policy;
    private final AuthResult auth;

    public ConnectResult(int protocol, PolicyInfo policy, AuthResult auth) {
        this.protocol = protocol;
        this.policy   = policy;
        this.auth     = auth;
    }

    public String getType()       { return type; }
    public int getProtocol()      { return protocol; }
    public PolicyInfo getPolicy() { return policy; }
    public AuthResult getAuth()   { return auth; }

    // -------------------------------------------------------------------------
    // Nested types
    // -------------------------------------------------------------------------

    public static class PolicyInfo {
        private final int tickIntervalMs;
        public PolicyInfo(int tickIntervalMs) { this.tickIntervalMs = tickIntervalMs; }
        public int getTickIntervalMs()        { return tickIntervalMs; }
    }

    public static class AuthResult {
        private final String deviceToken;
        private final String role;
        private final List<String> scopes;

        public AuthResult(String deviceToken, String role, List<String> scopes) {
            this.deviceToken = deviceToken;
            this.role        = role;
            this.scopes      = scopes;
        }

        public String getDeviceToken()   { return deviceToken; }
        public String getRole()          { return role; }
        public List<String> getScopes()  { return scopes; }
    }
}

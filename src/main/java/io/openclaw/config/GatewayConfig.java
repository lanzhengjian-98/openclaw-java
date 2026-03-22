package io.openclaw.config;

/**
 * Configuration for the Gateway WebSocket control plane.
 */
public class GatewayConfig {

    private String host = "127.0.0.1";
    private int port = 18789;
    private AuthConfig auth = new AuthConfig();

    public String getHost() { return host; }
    public void setHost(String host) { this.host = host; }

    public int getPort() { return port; }
    public void setPort(int port) { this.port = port; }

    public AuthConfig getAuth() { return auth; }
    public void setAuth(AuthConfig auth) { this.auth = auth; }

    /** Authentication settings for the Gateway. */
    public static class AuthConfig {
        /** Bearer token for client authentication. Empty string = auto-generate on first start. */
        private String token = "";

        public String getToken() { return token; }
        public void setToken(String token) { this.token = token; }
    }
}

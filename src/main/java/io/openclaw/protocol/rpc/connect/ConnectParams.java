package io.openclaw.protocol.rpc.connect;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Parameters for the {@code connect} RPC method (client → server).
 *
 * <pre>{@code
 * {
 *   "minProtocol": 3,
 *   "maxProtocol": 3,
 *   "client": { "id": "cli", "version": "1.0.0", "platform": "windows", "mode": "operator" },
 *   "role":   "operator",
 *   "scopes": ["operator.read", "operator.write"],
 *   "auth":   { "token": "<gateway-token>" },
 *   "device": { "id": "<device-fingerprint>" }
 * }
 * }</pre>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ConnectParams {

    private int minProtocol = 3;
    private int maxProtocol = 3;
    private ClientInfo client;
    private String role = "operator";
    private List<String> scopes = List.of();
    private AuthInfo auth;
    private DeviceInfo device;

    // -------------------------------------------------------------------------
    // Getters / setters
    // -------------------------------------------------------------------------

    public int getMinProtocol()                { return minProtocol; }
    public void setMinProtocol(int minProtocol){ this.minProtocol = minProtocol; }

    public int getMaxProtocol()                { return maxProtocol; }
    public void setMaxProtocol(int maxProtocol){ this.maxProtocol = maxProtocol; }

    public ClientInfo getClient()              { return client; }
    public void setClient(ClientInfo client)   { this.client = client; }

    public String getRole()                    { return role; }
    public void setRole(String role)           { this.role = role; }

    public List<String> getScopes()            { return scopes; }
    public void setScopes(List<String> scopes) { this.scopes = scopes; }

    public AuthInfo getAuth()                  { return auth; }
    public void setAuth(AuthInfo auth)         { this.auth = auth; }

    public DeviceInfo getDevice()              { return device; }
    public void setDevice(DeviceInfo device)   { this.device = device; }

    // -------------------------------------------------------------------------
    // Nested types
    // -------------------------------------------------------------------------

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ClientInfo {
        private String id;
        private String version;
        private String platform;
        private String mode;

        public String getId()              { return id; }
        public void setId(String id)       { this.id = id; }
        public String getVersion()                 { return version; }
        public void setVersion(String version)     { this.version = version; }
        public String getPlatform()                { return platform; }
        public void setPlatform(String platform)   { this.platform = platform; }
        public String getMode()                    { return mode; }
        public void setMode(String mode)           { this.mode = mode; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AuthInfo {
        private String token;
        public String getToken()           { return token; }
        public void setToken(String token) { this.token = token; }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DeviceInfo {
        private String id;
        public String getId()              { return id; }
        public void setId(String id)       { this.id = id; }
    }
}

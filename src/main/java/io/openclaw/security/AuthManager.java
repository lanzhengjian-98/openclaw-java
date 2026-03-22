package io.openclaw.security;

import io.openclaw.config.OpenClawConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

/**
 * Manages Gateway authentication: token loading/generation, nonce generation,
 * and device-token issuance/verification.
 *
 * <p>Gateway token resolution order:
 * <ol>
 *   <li>Explicit value in {@code gateway.auth.token} config field</li>
 *   <li>Token file at {@code ~/.openclaw/token}</li>
 *   <li>Auto-generated UUID (written back to the token file)</li>
 * </ol>
 */
public class AuthManager {

    private static final Logger log = LoggerFactory.getLogger(AuthManager.class);

    private static final Path DEFAULT_TOKEN_FILE =
            Path.of(System.getProperty("user.home"), ".openclaw", "token");

    private final SecureRandom random = new SecureRandom();
    private final String gatewayToken;

    public AuthManager(OpenClawConfig config) {
        this.gatewayToken = resolveOrGenerateToken(config);
    }

    /** Constructor that accepts an explicit token (used in tests). */
    public AuthManager(String token) {
        this.gatewayToken = token;
    }

    // -------------------------------------------------------------------------
    // Token management
    // -------------------------------------------------------------------------

    /**
     * Returns the active gateway authentication token.
     * Clients must supply this value in their {@code connect} request.
     */
    public String getGatewayToken() {
        return gatewayToken;
    }

    /**
     * Verify a token using a constant-time comparison to prevent timing attacks.
     *
     * @return {@code true} if the supplied token matches the gateway token
     */
    public boolean verifyToken(String candidate) {
        if (candidate == null) return false;
        byte[] expected = gatewayToken.getBytes(StandardCharsets.UTF_8);
        byte[] actual   = candidate.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    // -------------------------------------------------------------------------
    // Nonce generation (for connect.challenge)
    // -------------------------------------------------------------------------

    /**
     * Generate a cryptographically random nonce for the connect challenge.
     * Returns a URL-safe base64-encoded string (32 bytes → 43 characters).
     */
    public String generateNonce() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // -------------------------------------------------------------------------
    // Device token issuance / verification
    // -------------------------------------------------------------------------

    /**
     * Issue an opaque device token for the given device ID.
     * For MVP this is a random UUID; a future version can use HMAC-SHA256.
     */
    public String issueDeviceToken(String deviceId) {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * Verify a previously issued device token.
     * MVP: always returns {@code true} (stateless, no revocation list yet).
     * F08+ will add a persistent device store with revocation support.
     */
    public boolean verifyDeviceToken(String deviceId, String token) {
        return token != null && !token.isBlank();
    }

    // -------------------------------------------------------------------------
    // Internal
    // -------------------------------------------------------------------------

    private static String resolveOrGenerateToken(OpenClawConfig config) {
        // 1. Explicit config value
        String configured = config.getGateway().getAuth().getToken();
        if (configured != null && !configured.isBlank()) {
            log.debug("Using token from config");
            return configured;
        }

        // 2. Token file
        if (Files.exists(DEFAULT_TOKEN_FILE)) {
            try {
                String stored = Files.readString(DEFAULT_TOKEN_FILE).strip();
                if (!stored.isBlank()) {
                    log.debug("Loaded token from {}", DEFAULT_TOKEN_FILE);
                    return stored;
                }
            } catch (IOException e) {
                log.warn("Cannot read token file {}: {}", DEFAULT_TOKEN_FILE, e.getMessage());
            }
        }

        // 3. Auto-generate and persist
        String newToken = UUID.randomUUID().toString().replace("-", "");
        try {
            Files.createDirectories(DEFAULT_TOKEN_FILE.getParent());
            Files.writeString(DEFAULT_TOKEN_FILE, newToken);
            log.info("Generated new gateway token → {}", DEFAULT_TOKEN_FILE);
        } catch (IOException e) {
            log.warn("Cannot persist token to {}: {}", DEFAULT_TOKEN_FILE, e.getMessage());
        }
        return newToken;
    }
}

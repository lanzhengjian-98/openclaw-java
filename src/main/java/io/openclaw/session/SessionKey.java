package io.openclaw.session;

import java.util.Objects;

/**
 * Identifies a single conversation session.
 *
 * <p>Supported key formats:
 * <ul>
 *   <li>MAIN    — {@code agent:<agentId>:main}</li>
 *   <li>DM      — {@code agent:<agentId>:<channel>:dm:<peerId>}</li>
 *   <li>GROUP   — {@code agent:<agentId>:<channel>:group:<groupId>}</li>
 *   <li>CHANNEL — {@code agent:<agentId>:<channel>:channel:<channelId>}</li>
 *   <li>CRON    — {@code cron:<jobId>}</li>
 * </ul>
 */
public final class SessionKey {

    private final SessionScope scope;
    private final String agentId;
    private final String channel;   // null for MAIN and CRON
    private final String targetId;  // peerId / groupId / channelId / jobId

    // -------------------------------------------------------------------------
    // Private constructors
    // -------------------------------------------------------------------------

    private SessionKey(SessionScope scope, String agentId, String channel, String targetId) {
        this.scope    = scope;
        this.agentId  = agentId;
        this.channel  = channel;
        this.targetId = targetId;
    }

    // -------------------------------------------------------------------------
    // Factory: parse
    // -------------------------------------------------------------------------

    /**
     * Parses a session key string into a {@link SessionKey}.
     *
     * @param key the key string (must not be null or blank)
     * @return the parsed {@link SessionKey}
     * @throws IllegalArgumentException if the format is unrecognised
     */
    public static SessionKey parse(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Session key must not be blank");
        }

        if (key.startsWith("cron:")) {
            // cron:<jobId>
            String jobId = key.substring(5);
            if (jobId.isBlank()) {
                throw new IllegalArgumentException("CRON session key missing jobId: " + key);
            }
            return new SessionKey(SessionScope.CRON, null, null, jobId);
        }

        if (key.startsWith("agent:")) {
            // agent:<agentId>:<rest...>
            String rest = key.substring(6); // strip "agent:"
            int firstColon = rest.indexOf(':');
            if (firstColon < 0) {
                throw new IllegalArgumentException("Invalid agent session key: " + key);
            }
            String agentId = rest.substring(0, firstColon);
            if (agentId.isBlank()) {
                throw new IllegalArgumentException("Agent session key missing agentId: " + key);
            }
            String suffix = rest.substring(firstColon + 1);

            if (suffix.equals("main")) {
                // agent:<agentId>:main
                return new SessionKey(SessionScope.MAIN, agentId, null, null);
            }

            // agent:<agentId>:<channel>:<scope>:<targetId>
            int scopeColon = suffix.indexOf(':');
            if (scopeColon < 0) {
                throw new IllegalArgumentException("Invalid agent session key: " + key);
            }
            String channel = suffix.substring(0, scopeColon);
            if (channel.isBlank()) {
                throw new IllegalArgumentException("Agent session key missing channel: " + key);
            }
            String scopedPart = suffix.substring(scopeColon + 1);

            if (scopedPart.startsWith("dm:")) {
                String peerId = scopedPart.substring(3);
                if (peerId.isBlank()) {
                    throw new IllegalArgumentException("DM session key missing peerId: " + key);
                }
                return new SessionKey(SessionScope.DM, agentId, channel, peerId);
            }

            if (scopedPart.startsWith("group:")) {
                String groupId = scopedPart.substring(6);
                if (groupId.isBlank()) {
                    throw new IllegalArgumentException("GROUP session key missing groupId: " + key);
                }
                return new SessionKey(SessionScope.GROUP, agentId, channel, groupId);
            }

            if (scopedPart.startsWith("channel:")) {
                String channelId = scopedPart.substring(8);
                if (channelId.isBlank()) {
                    throw new IllegalArgumentException("CHANNEL session key missing channelId: " + key);
                }
                return new SessionKey(SessionScope.CHANNEL, agentId, channel, channelId);
            }

            throw new IllegalArgumentException("Unknown agent session scope in key: " + key);
        }

        throw new IllegalArgumentException("Unrecognised session key prefix: " + key);
    }

    // -------------------------------------------------------------------------
    // Static factory helpers
    // -------------------------------------------------------------------------

    public static SessionKey main(String agentId) {
        requireNonBlank(agentId, "agentId");
        return new SessionKey(SessionScope.MAIN, agentId, null, null);
    }

    public static SessionKey dm(String agentId, String channel, String peerId) {
        requireNonBlank(agentId, "agentId");
        requireNonBlank(channel, "channel");
        requireNonBlank(peerId, "peerId");
        return new SessionKey(SessionScope.DM, agentId, channel, peerId);
    }

    public static SessionKey group(String agentId, String channel, String groupId) {
        requireNonBlank(agentId, "agentId");
        requireNonBlank(channel, "channel");
        requireNonBlank(groupId, "groupId");
        return new SessionKey(SessionScope.GROUP, agentId, channel, groupId);
    }

    public static SessionKey channel(String agentId, String channelName, String channelId) {
        requireNonBlank(agentId, "agentId");
        requireNonBlank(channelName, "channelName");
        requireNonBlank(channelId, "channelId");
        return new SessionKey(SessionScope.CHANNEL, agentId, channelName, channelId);
    }

    public static SessionKey cron(String jobId) {
        requireNonBlank(jobId, "jobId");
        return new SessionKey(SessionScope.CRON, null, null, jobId);
    }

    // -------------------------------------------------------------------------
    // Serialization
    // -------------------------------------------------------------------------

    /**
     * Returns the canonical string representation of this key (round-trips through {@link #parse}).
     */
    public String toKeyString() {
        return switch (scope) {
            case MAIN    -> "agent:" + agentId + ":main";
            case DM      -> "agent:" + agentId + ":" + channel + ":dm:" + targetId;
            case GROUP   -> "agent:" + agentId + ":" + channel + ":group:" + targetId;
            case CHANNEL -> "agent:" + agentId + ":" + channel + ":channel:" + targetId;
            case CRON    -> "cron:" + targetId;
        };
    }

    @Override
    public String toString() {
        return toKeyString();
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    public SessionScope getScope() { return scope; }

    /** The agent ID. {@code null} for CRON sessions. */
    public String getAgentId() { return agentId; }

    /** The channel name. Present only for DM, GROUP, and CHANNEL scopes. */
    public String getChannel() { return channel; }

    /**
     * Scope-specific target identifier:
     * <ul>
     *   <li>DM      → peerId</li>
     *   <li>GROUP   → groupId</li>
     *   <li>CHANNEL → channelId</li>
     *   <li>CRON    → jobId</li>
     *   <li>MAIN    → {@code null}</li>
     * </ul>
     */
    public String getTargetId() { return targetId; }

    // -------------------------------------------------------------------------
    // Equals / hashCode
    // -------------------------------------------------------------------------

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SessionKey other)) return false;
        return scope == other.scope
                && Objects.equals(agentId,  other.agentId)
                && Objects.equals(channel,  other.channel)
                && Objects.equals(targetId, other.targetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(scope, agentId, channel, targetId);
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private static void requireNonBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}

package io.openclaw.protocol;

/** Shared constants for the OpenClaw WebSocket protocol. */
public final class ProtocolConstants {

    private ProtocolConstants() {}

    /** Current protocol version negotiated during handshake. */
    public static final int PROTOCOL_VERSION = 3;

    /** Default Gateway WebSocket port. */
    public static final int DEFAULT_PORT = 18789;

    /** Frame type identifier for request frames. */
    public static final String TYPE_REQ = "req";

    /** Frame type identifier for response frames. */
    public static final String TYPE_RES = "res";

    /** Frame type identifier for server-push event frames. */
    public static final String TYPE_EVENT = "event";
}

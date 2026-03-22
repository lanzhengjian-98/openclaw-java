package io.openclaw.gateway;

/** Role declared by the client during the connect handshake. */
public enum ClientRole {
    /** CLI, Web UI, macOS App — full control-plane access. */
    OPERATOR,
    /** Mobile or headless device node — limited capability set. */
    NODE,
    /** Role not yet declared (pre-authentication state). */
    UNKNOWN
}

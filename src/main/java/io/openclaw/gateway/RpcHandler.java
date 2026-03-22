package io.openclaw.gateway;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Handler for a single RPC method.
 *
 * <p>Implementations are registered via {@link RpcDispatcher#register}.
 * Return values are serialized as the response payload by the dispatcher.
 * Throw {@link RpcException} to produce a structured error response.
 */
@FunctionalInterface
public interface RpcHandler {

    /**
     * Handle an RPC request.
     *
     * @param conn   the originating client connection
     * @param params the request {@code params} field (may be null)
     * @return the value to serialize as the response payload (may be null → empty object)
     * @throws RpcException to produce a structured error response
     */
    Object handle(ClientConnection conn, JsonNode params) throws RpcException;

    // -------------------------------------------------------------------------
    // Typed exception
    // -------------------------------------------------------------------------

    /** Signals a handled RPC error; the dispatcher converts this into an error response frame. */
    class RpcException extends Exception {
        private final String code;

        public RpcException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() { return code; }
    }
}
